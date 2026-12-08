package be.appify.prefab.processor;

import be.appify.prefab.core.annotations.Aggregate;
import be.appify.prefab.core.annotations.DisplayField;
import be.appify.prefab.core.annotations.Exposure;
import be.appify.prefab.core.annotations.OutputTarget;
import be.appify.prefab.core.annotations.operation.Filter;
import be.appify.prefab.processor.operation.AggregateOperations;
import be.appify.prefab.processor.operation.Operation;
import be.appify.prefab.processor.operation.OperationField;
import be.appify.prefab.processor.operation.SortSpec;
import be.appify.prefab.processor.operation.ViewOperations;
import be.appify.prefab.processor.rest.getlist.GetListUtil;
import com.palantir.javapoet.AnnotationSpec;
import com.palantir.javapoet.ClassName;
import com.palantir.javapoet.CodeBlock;
import com.palantir.javapoet.MethodSpec;
import com.palantir.javapoet.TypeSpec;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;
import javax.lang.model.element.TypeElement;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import static javax.lang.model.element.Modifier.PUBLIC;

/**
 * Generates the OpenAPI vendor extensions ({@code x-prefab-*}) of an exposed aggregate or view as a Spring bean. The
 * annotations that carry this information have source retention, so the processor hands it to the runtime as
 * generated code.
 */
final class OpenApiMetadataWriter {
    private static final String RUNTIME_PACKAGE = "be.appify.prefab.rest";
    private static final ClassName METADATA = ClassName.get(RUNTIME_PACKAGE, "EntityOpenApiMetadata");
    private static final ClassName KIND = METADATA.nestedClass("Kind");
    private static final ClassName CUSTOMIZER = ClassName.get(RUNTIME_PACKAGE, "EntityOpenApiCustomizer");
    private static final Set<Class<?>> SORTABLE_TYPES = Set.of(String.class, Boolean.class, Byte.class, Short.class,
            Integer.class, Long.class, Float.class, Double.class, BigDecimal.class, BigInteger.class, UUID.class,
            Instant.class, LocalDate.class, LocalDateTime.class, LocalTime.class, OffsetDateTime.class,
            ZonedDateTime.class);
    private static final List<String> TITLE_CANDIDATES = List.of("name", "title", "label");

    private final PrefabContext context;
    private final FileOutput fileWriter;

    OpenApiMetadataWriter(PrefabContext context) {
        this.context = context;
        this.fileWriter = new OutputTargetFileOutput(context, "infrastructure.http", OutputTarget.MAIN);
    }

    /**
     * Whether the application being compiled can publish the extensions: the runtime customizer and SpringDoc must be
     * on its compile classpath, which is not necessarily the processor's own.
     *
     * @return {@code true} when both are available to the generated code
     */
    boolean available() {
        var elements = context.processingEnvironment().getElementUtils();
        return elements.getTypeElement(CUSTOMIZER.canonicalName()) != null
                && elements.getTypeElement("org.springdoc.core.customizers.OpenApiCustomizer") != null;
    }

    void writeAggregate(AggregateOperations aggregate, List<Operation> exposed) {
        var source = (TypeElement) aggregate.source();
        var getList = exposed.stream()
                .filter(Operation.GetList.class::isInstance)
                .map(Operation.GetList.class::cast)
                .findFirst();
        var details = aggregate.isPolymorphic() ? AggregateDetails.none() : detailsOf(aggregate, source, getList);
        var kind = source.getAnnotation(Aggregate.class) != null
                && source.getAnnotation(Aggregate.class).exposure() == Exposure.INTERNAL ? "INTERNAL" : "AGGREGATE";
        fileWriter.setOriginatingElements(source);
        write(source, aggregate.simpleName(), aggregate.simpleName() + "Response", kind, Optional.empty(),
                details, getList.map(OpenApiMetadataWriter::defaultSortOf).orElse(List.of()));
    }

    void writeView(ViewOperations view) {
        var source = (TypeElement) view.source();
        fileWriter.setOriginatingElements(source);
        write(source, view.type().simpleName(), view.type().simpleName(), "VIEW",
                Optional.of(view.aggregate().simpleName()), AggregateDetails.none(), List.of());
    }

    private void write(
            TypeElement source,
            String name,
            String schema,
            String kind,
            Optional<String> viewOf,
            AggregateDetails details,
            List<String> defaultSort
    ) {
        var configuration = name + "OpenApiMetadata";
        var bean = MethodSpec.methodBuilder(Character.toLowerCase(name.charAt(0)) + name.substring(1)
                        + "OpenApiCustomizer")
                .addAnnotation(Bean.class)
                .returns(CUSTOMIZER)
                .addStatement("return new $T(new $T($S, $S, $T.$L, $L, $L, $L, $L, $L))", CUSTOMIZER, METADATA, name,
                        schema, KIND, kind, optional(viewOf), strings(details.searchable()),
                        strings(details.sortable()), strings(defaultSort), optional(details.titleField()))
                .build();
        var type = TypeSpec.classBuilder(configuration)
                .addModifiers(PUBLIC)
                .addAnnotation(AnnotationSpec.builder(Configuration.class)
                        .addMember("proxyBeanMethods", "false")
                        .build())
                .addMethod(bean)
                .build();
        fileWriter.writeFile(ClassName.get(source).packageName(), configuration, type);
    }

    private AggregateDetails detailsOf(
            AggregateOperations aggregate,
            TypeElement source,
            Optional<Operation.GetList> getList
    ) {
        var manifest = AggregateManifest.from(source, context.processingEnvironment());
        var responseNames = aggregate.shape().responseFields().stream().map(OperationField::name).toList();
        var exposedFields = manifest.fields().stream()
                .filter(field -> responseNames.contains(field.name()))
                .toList();
        var searchable = getList.stream()
                .flatMap(ignored -> GetListUtil.filterPropertiesOf(manifest).stream())
                .filter(filter -> filter.operator() == Filter.Operator.FULL_TEXT)
                .flatMap(filter -> filter.searchedProperties().stream())
                .filter(responseNames::contains)
                .distinct()
                .toList();
        var sortable = getList.isEmpty() ? List.<String>of() : exposedFields.stream()
                .filter(field -> !field.isTransient() && isSortable(field.type()))
                .map(VariableManifest::name)
                .toList();
        return new AggregateDetails(searchable, sortable, titleFieldOf(source, exposedFields));
    }

    private static boolean isSortable(TypeManifest type) {
        var boxed = type.asBoxed();
        return boxed.isEnum() || SORTABLE_TYPES.stream().anyMatch(boxed::is);
    }

    // Prefer the explicit @DisplayField; otherwise only an unambiguous conventional text field qualifies
    private static Optional<String> titleFieldOf(TypeElement source, List<VariableManifest> fields) {
        var textFields = fields.stream().filter(field -> field.type().is(String.class)).map(VariableManifest::name)
                .toList();
        var configured = Optional.ofNullable(source.getAnnotation(DisplayField.class)).map(DisplayField::value)
                .filter(textFields::contains);
        if (configured.isPresent()) {
            return configured;
        }
        var candidates = TITLE_CANDIDATES.stream().filter(textFields::contains).toList();
        return candidates.size() == 1 ? Optional.of(candidates.getFirst()) : Optional.empty();
    }

    private static List<String> defaultSortOf(Operation.GetList getList) {
        return getList.defaultSort().stream().map(OpenApiMetadataWriter::sortParameter).toList();
    }

    private static String sortParameter(SortSpec sort) {
        return sort.property() + "," + (sort.descending() ? "desc" : "asc");
    }

    private static CodeBlock strings(List<String> values) {
        return values.isEmpty()
                ? CodeBlock.of("$T.of()", List.class)
                : CodeBlock.of("$T.of($L)", List.class, values.stream()
                .map(value -> CodeBlock.of("$S", value))
                .collect(CodeBlock.joining(", ")));
    }

    private static CodeBlock optional(Optional<String> value) {
        return value.map(present -> CodeBlock.of("$T.of($S)", Optional.class, present))
                .orElseGet(() -> CodeBlock.of("$T.empty()", Optional.class));
    }

    private record AggregateDetails(List<String> searchable, List<String> sortable, Optional<String> titleField) {
        static AggregateDetails none() {
            return new AggregateDetails(List.of(), List.of(), Optional.empty());
        }
    }
}
