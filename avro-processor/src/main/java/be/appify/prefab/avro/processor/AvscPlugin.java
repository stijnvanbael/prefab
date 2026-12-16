package be.appify.prefab.avro.processor;

import be.appify.prefab.core.annotations.Avsc;
import be.appify.prefab.core.annotations.AvscInterface;
import be.appify.prefab.core.annotations.Event;
import be.appify.prefab.core.annotations.Generate;
import be.appify.prefab.core.annotations.OutputTarget;
import be.appify.prefab.core.api.PrefabInternal;
import be.appify.prefab.processor.PrefabContext;
import be.appify.prefab.processor.CompilerResources;
import be.appify.prefab.processor.PrefabPlugin;
import be.appify.prefab.processor.TypeManifest;
import be.appify.prefab.processor.error.NameSuggestions;
import be.appify.prefab.processor.error.PrefabProcessingException;
import be.appify.prefab.processor.event.PartitioningKeySupport;
import com.palantir.javapoet.AnnotationSpec;
import com.palantir.javapoet.ClassName;
import com.palantir.javapoet.TypeName;
import java.io.IOException;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;
import javax.lang.model.element.Element;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.TypeElement;
import javax.lang.model.type.MirroredTypeException;
import javax.lang.model.type.TypeMirror;
import javax.tools.Diagnostic;
import org.apache.avro.Schema;


/** Plugin that processes {@link Avsc}-annotated types and generates Java records from AVSC schema files. */
@PrefabInternal
public class AvscPlugin implements PrefabPlugin {

    private PrefabContext context;

    @Override
    public void initContext(PrefabContext context) {
        this.context = context;
    }

    @Override
    public void writeEventFiles() {
        var registry = new AvscRecordRegistry(context.processingEnvironment());
        context.avscElementsFromCurrentCompilation()
                .forEach(element -> processElement(element, element.getAnnotation(Avsc.class), registry));
    }

    private void processElement(Element element, Avsc annotation, AvscRecordRegistry registry) {
        var eventAnnotation = element.getAnnotation(Event.class);
        if (eventAnnotation == null) {
            context.processingEnvironment().getMessager().printMessage(
                    Diagnostic.Kind.ERROR,
                    "@Avsc requires @Event to be present on the same type. "
                            + "Add @Event(topic = \"...\", format = AvroFormat.class).",
                    element);
            return;
        }
        var avscFiles = AvscFiles.resolve(annotation);
        if (avscFiles.hasErrors()) {
            avscFiles.errors().forEach(error -> context.processingEnvironment().getMessager().printMessage(
                    Diagnostic.Kind.ERROR, error, element));
            return;
        }
        var typeElement = (TypeElement) element;
        var contractPackage = context.processingEnvironment()
                .getElementUtils()
                .getPackageOf(element)
                .getQualifiedName()
                .toString();
        var contractInterface = ClassName.get(contractPackage, typeElement.getSimpleName().toString());
        var eventManifest = TypeManifest.of(typeElement.asType(), context.processingEnvironment());
        var generateAnnotationSpecs = buildGenerateAnnotationSpecs(typeElement);
        var hasSharedPartitioningKey = PartitioningKeySupport.hasPartitioningKey(eventManifest);
        var sharedPartitioningKey = PartitioningKeySupport.partitioningKey(eventManifest, context);
        if (hasSharedPartitioningKey && sharedPartitioningKey.isEmpty()) {
            return;
        }
        var sharedPartitioningProperty = sharedPartitioningKey
                .filter(key -> !key.synthetic())
                .map(PartitioningKeySupport.PartitioningKeyMethod::propertyName);
        var schemas = parseSchemas(avscFiles, element);
        var interfaceImplementations = resolveInterfaceImplementations(
                typeElement, schemas.values(), schemas.size() == avscFiles.definitions().size());
        var writer = new AvscEventWriter(context);
        for (var definition : avscFiles.definitions()) {
            var schema = schemas.get(definition);
            if (schema == null) continue;
            var effectivePartitioningProperty = definition.keyProperty().or(() -> sharedPartitioningProperty);
            if (effectivePartitioningProperty.isPresent() && schema.getField(effectivePartitioningProperty.orElseThrow()) == null) {
                context.processingEnvironment().getMessager().printMessage(
                        Diagnostic.Kind.ERROR,
                        missingPartitioningPropertyMessage(definition, effectivePartitioningProperty.orElseThrow(),
                                sharedPartitioningProperty, schema),
                        element);
                continue;
            }
            var missingContractMethod = definition.keyProperty().isEmpty()
                    && sharedPartitioningKey.filter(PartitioningKeySupport.PartitioningKeyMethod::synthetic).isPresent()
                    ? hasMissingContractMethod(schema, eventManifest)
                    : Optional.<String>empty();
            if (missingContractMethod.isPresent()) {
                context.processingEnvironment().getMessager().printMessage(
                        Diagnostic.Kind.ERROR,
                        missingContractMethodMessage(definition.path(), missingContractMethod.orElseThrow(), schema),
                        element);
                continue;
            }
            var javaTypeName = capitalize(schema.getName());
            if (javaTypeName.equals(contractInterface.simpleName())) {
                context.processingEnvironment().getMessager().printMessage(
                        Diagnostic.Kind.ERROR,
                        "The capitalised AVSC record name '" + javaTypeName + "' conflicts with the contract interface name. "
                                + "Rename the interface or the AVSC record to avoid the collision.",
                        element);
                continue;
            }
            registry.registerAll(definition.path(), schema, element);
            writer.writeAll(schema, eventAnnotation.topic(), eventAnnotation.platform(), contractPackage, contractInterface,
                    generateAnnotationSpecs, interfaceImplementations, typeElement);
        }
    }

    private Optional<String> hasMissingContractMethod(Schema schema, TypeManifest eventManifest) {
        return PartitioningKeySupport.abstractContractMethods(eventManifest).stream()
                .map(method -> method.getSimpleName().toString())
                .filter(methodName -> schema.getField(methodName) == null)
                .findFirst();
    }

    private String missingPartitioningPropertyMessage(AvscFiles.Definition definition, String property,
                                                      Optional<String> sharedPartitioningProperty, Schema schema) {
        var fieldNames = fieldNames(schema);
        if (definition.keyProperty().isPresent()) {
            return NameSuggestions.withHint("AVSC file '%s' does not define field '%s' required by @Avsc keyProperty."
                    .formatted(definition.path(), property), property, fieldNames);
        }
        if (sharedPartitioningProperty.isPresent()) {
            return NameSuggestions.withHint(
                    "AVSC file '%s' does not define field '%s' required by the @PartitioningKey method on the @Avsc contract."
                            .formatted(definition.path(), property), property, fieldNames);
        }
        return NameSuggestions.withHint("AVSC file '%s' does not define field '%s'."
                .formatted(definition.path(), property), property, fieldNames);
    }

    private String missingContractMethodMessage(String path, String methodName, Schema schema) {
        return NameSuggestions.withHint(
                "AVSC file '%s' is missing field '%s' required by the shared @Avsc contract method '%s()'."
                        .formatted(path, methodName, methodName), methodName, fieldNames(schema));
    }

    private static List<String> fieldNames(Schema schema) {
        return schema.getFields().stream().map(Schema.Field::name).toList();
    }

    private List<AnnotationSpec> buildGenerateAnnotationSpecs(TypeElement element) {
        return Stream.of(element.getAnnotationsByType(Generate.class))
                .map(this::toAnnotationSpec)
                .toList();
    }

    private Map<AvscFiles.Definition, Schema> parseSchemas(AvscFiles.Resolution avscFiles, Element element) {
        var schemas = new LinkedHashMap<AvscFiles.Definition, Schema>();
        for (var definition : avscFiles.definitions()) {
            var schema = parseSchema(definition.path(), element);
            if (schema != null) {
                schemas.put(definition, schema);
            }
        }
        return schemas;
    }

    /**
     * Resolves the {@link AvscInterface} declarations of the contract against the named types of all its schemas, so
     * that a blank namespace can be inferred from the only type that has the name.
     */
    private Map<String, List<ClassName>> resolveInterfaceImplementations(
            TypeElement element, Collection<Schema> schemas, boolean allSchemasParsed
    ) {
        var namedTypes = new LinkedHashMap<String, Schema>();
        schemas.forEach(schema -> AvscNamedTypes.collectInto(schema, namedTypes));
        var mappings = Stream.of(element.getAnnotationsByType(AvscInterface.class))
                .map(annotation -> toMapping(annotation, element))
                .flatMap(Optional::stream)
                .toList();
        return new AvscInterfaceResolver(namedTypes, context.processingEnvironment().getMessager(), element)
                .resolve(mappings, allSchemasParsed);
    }

    private Optional<AvscInterfaceResolver.Mapping> toMapping(AvscInterface annotation, TypeElement originatingElement) {
        var typeMirror = interfaceTypeMirror(annotation);
        var resolvedElement = context.processingEnvironment().getTypeUtils().asElement(typeMirror);
        if (!(resolvedElement instanceof TypeElement typeElement) || typeElement.getKind() != ElementKind.INTERFACE) {
            context.processingEnvironment().getMessager().printMessage(
                    Diagnostic.Kind.ERROR,
                    "@AvscInterface.type must reference a Java interface.",
                    originatingElement);
            return Optional.empty();
        }
        return Optional.of(AvscInterfaceResolver.Mapping.of(annotation, ClassName.get(typeElement)));
    }

    private TypeMirror interfaceTypeMirror(AvscInterface annotation) {
        try {
            var type = annotation.type();
            var typeElement = context.processingEnvironment().getElementUtils().getTypeElement(type.getCanonicalName());
            if (typeElement == null) {
                throw new PrefabProcessingException(null, "@AvscInterface",
                        "type() '%s' cannot be resolved.".formatted(type.getCanonicalName()),
                        "make sure the interface exists, is spelled correctly and is on the compile classpath",
                        null);
            }
            return typeElement.asType();
        } catch (MirroredTypeException e) {
            return e.getTypeMirror();
        }
    }

    private AnnotationSpec toAnnotationSpec(Generate generate) {
        TypeName pluginTypeName;
        try {
            pluginTypeName = ClassName.get(generate.plugin());
        } catch (MirroredTypeException e) {
            pluginTypeName = TypeName.get(e.getTypeMirror());
        }
        var builder = AnnotationSpec.builder(Generate.class)
                .addMember("plugin", "$T.class", pluginTypeName);
        if (!generate.enabled()) {
            builder.addMember("enabled", "$L", false);
        }
        if (generate.target() != OutputTarget.DEFAULT) {
            builder.addMember("target", "$T.$L", ClassName.get(OutputTarget.class), generate.target().name());
        }
        return builder.build();
    }

    private Schema parseSchema(String path, Element originatingElement) {
        try (var stream = CompilerResources.open(context.processingEnvironment().getFiler(), path, getClass().getClassLoader()).orElse(null)) {
            if (stream == null) {
                context.processingEnvironment().getMessager().printMessage(
                        Diagnostic.Kind.ERROR,
                        "AVSC file not found: '" + path + "'. "
                                + "Ensure it is on the classpath (e.g. src/main/resources/" + path + ").",
                        originatingElement);
                return null;
            }
            return new Schema.Parser().parse(stream);
        } catch (IOException e) {
            context.processingEnvironment().getMessager().printMessage(
                    Diagnostic.Kind.ERROR,
                    "Failed to read or parse AVSC file '" + path + "': " + e.getMessage(),
                    originatingElement);
            return null;
        }
    }

    private static String capitalize(String name) {
        if (name == null || name.isEmpty()) return name;
        return Character.toUpperCase(name.charAt(0)) + name.substring(1);
    }

}
