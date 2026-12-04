package be.appify.prefab.processor;

import be.appify.prefab.core.annotations.Aggregate;
import be.appify.prefab.core.annotations.Event;
import be.appify.prefab.core.api.PrefabInternal;
import be.appify.prefab.core.domain.EventType;
import be.appify.prefab.core.domain.TypedEvent;
import be.appify.prefab.processor.event.EventBindings;
import be.appify.prefab.processor.operation.AggregateOperations;
import com.palantir.javapoet.AnnotationSpec;
import com.palantir.javapoet.ClassName;
import com.palantir.javapoet.CodeBlock;
import com.palantir.javapoet.FieldSpec;
import com.palantir.javapoet.MethodSpec;
import com.palantir.javapoet.ParameterizedTypeName;
import com.palantir.javapoet.TypeSpec;
import com.palantir.javapoet.TypeName;
import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;
import javax.lang.model.element.Modifier;
import javax.lang.model.element.PackageElement;
import javax.lang.model.element.TypeElement;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * Generates event serialization checks and delegates frontend conformance checks.
 */
@PrefabInternal
public final class ConformanceTestPlugin implements PrefabPlugin {
    private static final ClassName INTEGRATION_TEST =
            ClassName.get("be.appify.prefab.test", "IntegrationTest");
    private static final ClassName TEST_PROPERTY_SOURCE =
            ClassName.get("org.springframework.test.context", "TestPropertySource");
    private static final ClassName ASSERTIONS = ClassName.get("org.assertj.core.api", "Assertions");
    private static final ClassName JUNIT_TEST = ClassName.get("org.junit.jupiter.api", "Test");
    private static final ClassName MESSAGE_CODEC =
            ClassName.get("be.appify.prefab.test.inmemory.messaging", "MessageCodec");

    private PrefabContext context;
    private TestJavaFileWriter writer;
    private final java.util.Set<String> writtenTests = new java.util.HashSet<>();

    @Override
    public void initContext(PrefabContext context) {
        this.context = context;
        writer = new TestJavaFileWriter(context, null);
    }

    @Override
    public void writeAdditionalFiles(List<AggregateManifest> manifests) {
        writeAdditionalFiles(manifests, List.of());
    }

    @Override
    public void writeAdditionalFiles(
            List<AggregateManifest> manifests, List<PolymorphicAggregateManifest> polymorphicManifests) {
        if (context.processingEnvironment().getElementUtils().getTypeElement(INTEGRATION_TEST.canonicalName()) == null
                && writer.getRootPath().isEmpty()) {
            return;
        }
        var frontends = context.frontends();
        if (!frontends.plugins().isEmpty()) {
            var operations = Stream.concat(
                    manifests.stream().filter(manifest ->
                                    manifest.type().asElement().getAnnotation(Aggregate.class).conformanceTest())
                            .map(AggregateOperations::of),
                    polymorphicManifests.stream().filter(manifest ->
                                    manifest.type().asElement().getAnnotation(Aggregate.class).conformanceTest())
                            .map(AggregateOperations::of)).toList();
            frontends.plugins().forEach(frontend ->
                    frontend.writeConformanceTests(frontends.exposedBy(frontend, operations)));
        }
        context.eventElements().forEach(this::writeEventTests);
    }

    private void writeEventTests(TypeElement eventElement) {
        var bindings = EventBindings.typesOf(eventElement, context).toList();
        for (var binding : bindings) {
            var event = EventBindings.annotationFor(binding);
            if (!event.conformanceTest()) {
                continue;
            }
            var payloadTypes = binding.isSealed()
                    ? binding.permittedSubtypes().stream().filter(TypeManifest::isRecord).toList()
                    : binding.isRecord() ? List.of(binding) : List.<TypeManifest>of();
            if (payloadTypes.isEmpty()) {
                continue;
            }
            var identity = binding.asTypeName().toString() + ":events";
            if (!writtenTests.add(identity)) {
                continue;
            }
            writeEventTest(binding, event, payloadTypes, eventElement);
        }
    }

    private void writeEventTest(
            TypeManifest binding,
            Event event,
            List<TypeManifest> payloadTypes,
            TypeElement originatingElement
    ) {
        var testName = binding.simpleName().replace(".", "") + EventBindings.suffix(binding)
                + "EventConformanceTest";
        var type = TypeSpec.classBuilder(testName)
                .addModifiers(Modifier.PUBLIC)
                .addAnnotation(INTEGRATION_TEST)
                .addAnnotation(inMemoryTestProperty())
                .addField(FieldSpec.builder(ParameterizedTypeName.get(ClassName.get(List.class), MESSAGE_CODEC),
                                "codecs", Modifier.PRIVATE)
                        .addAnnotation(Autowired.class)
                        .build());
        int index = 0;
        for (var payloadType : payloadTypes) {
            for (var topic : event.topic()) {
                type.addMethod(eventRoundTripTest(binding, payloadType, topic, index++));
            }
        }
        writer.setPreferredElement(originatingElement);
        writer.writeFile(binding.packageName(), testName, type.build());
    }

    private static AnnotationSpec inMemoryTestProperty() {
        return AnnotationSpec.builder(TEST_PROPERTY_SOURCE)
                .addMember("properties", "$S", "prefab.test.containers=false")
                .build();
    }

    private MethodSpec eventRoundTripTest(TypeManifest binding, TypeManifest payloadType, String topic, int index) {
        var simpleName = payloadType.simpleName().replace(".", "");
        var eventMotherName = simpleName + EventBindings.suffix(payloadType) + "Mother";
        var eventTypeName = typeName(payloadType);
        var motherName = ClassName.get(payloadType.packageName(), eventMotherName);
        var factory = "create" + capitalize(simpleName);
        var type = typeName(binding);
        var expected = CodeBlock.of("$T.$N()", motherName, factory);
        var publication = binding.parameters().isEmpty()
                ? CodeBlock.of("expected")
                : CodeBlock.of("new $T<>(new $T<$T>() {}, expected)", TypedEvent.class, EventType.class, type);
        return MethodSpec.methodBuilder("roundTrips" + capitalize(simpleName) + "OnTopic" + index)
                .addModifiers(Modifier.PUBLIC)
                .addAnnotation(JUNIT_TEST)
                .addException(Exception.class)
                .addStatement("$T expected = $L", eventTypeName, expected)
                .addStatement("var codec = codecs.stream().filter(candidate -> candidate.supports(new $T<$T>() {}))"
                        + ".findFirst().orElseThrow()", EventType.class, type)
                .addStatement("$T actual = ($T) codec.encode($S, $L).decode()",
                        type, type, topic, publication)
                .addStatement("$T.assertThat(actual).as($S).usingRecursiveComparison()"
                                + ".withComparatorForType($T::compareTo, $T.class).isEqualTo(expected)",
                        ASSERTIONS, "Event %s should round-trip through the platform serializer on topic %s"
                                .formatted(binding.simpleName(), topic), BigDecimal.class, BigDecimal.class)
                .build();
    }

    private static TypeName typeName(TypeManifest type) {
        var typeElement = (TypeElement) type.asElement();
        var className = className(typeElement);
        if (type.parameters().isEmpty()) {
            return className;
        }
        return ParameterizedTypeName.get(className,
                type.parameters().stream().map(TypeManifest::asTypeName).toArray(TypeName[]::new));
    }

    private static ClassName className(TypeElement element) {
        if (element.getEnclosingElement() instanceof TypeElement enclosingType) {
            return className(enclosingType).nestedClass(element.getSimpleName().toString());
        }
        var packageName = element.getEnclosingElement() instanceof PackageElement packageElement
                ? packageElement.getQualifiedName().toString()
                : "";
        return ClassName.get(packageName, element.getSimpleName().toString());
    }

    private static String capitalize(String value) {
        if (value.isEmpty()) {
            return value;
        }
        return value.substring(0, 1).toUpperCase(Locale.ROOT) + value.substring(1);
    }
}
