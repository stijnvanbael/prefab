package be.appify.prefab.processor.event.kafka;

import be.appify.prefab.processor.event.EventHandlerConfigs;
import be.appify.prefab.core.annotations.Avsc;
import be.appify.prefab.avro.processor.AvscFiles;
import be.appify.prefab.core.annotations.Event;
import be.appify.prefab.core.annotations.EventHandlerConfig;
import be.appify.prefab.core.api.PrefabInternal;
import be.appify.prefab.processor.ClassManifest;
import be.appify.prefab.processor.AggregateManifest;
import be.appify.prefab.processor.CompilerResources;
import be.appify.prefab.processor.PrefabContext;
import be.appify.prefab.processor.PrefabPlugin;
import be.appify.prefab.processor.error.NameSuggestions;
import be.appify.prefab.processor.TypeManifest;
import be.appify.prefab.processor.event.EventBindings;
import be.appify.prefab.processor.event.EventTypeRegistrarWriter;
import be.appify.prefab.processor.event.PartitioningKeySupport;
import com.palantir.javapoet.ClassName;
import com.palantir.javapoet.CodeBlock;
import org.apache.avro.Schema;
import static be.appify.prefab.processor.event.EventPlatformPluginSupport.derivedPlatform;
import static be.appify.prefab.processor.event.EventPlatformPluginSupport.filteredEventHandlersByOwner;
import static be.appify.prefab.processor.event.EventPlatformPluginSupport.isMultiplePlatformsDetected;
import static be.appify.prefab.processor.event.EventPlatformPluginSupport.setDerivedPlatform;
import static java.util.Objects.requireNonNull;

import javax.lang.model.element.Element;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.TypeElement;
import javax.lang.model.element.VariableElement;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Prefab plugin to generate Kafka producers and consumers based on event annotations.
 */
@PrefabInternal
public class KafkaPlugin implements PrefabPlugin {
    private KafkaConsumerWriter kafkaConsumerWriter;
    private EventTypeRegistrarWriter eventTypeRegistrarWriter;
    private PrefabContext context;

    /** Constructs a new KafkaPlugin. */
    public KafkaPlugin() {
        setDerivedPlatform(Event.Platform.KAFKA);
    }

    @Override
    public void initContext(PrefabContext context) {
        this.context = context;
        kafkaConsumerWriter = new KafkaConsumerWriter(context);
        eventTypeRegistrarWriter = new EventTypeRegistrarWriter(context);
    }

    @Override
    public void writeAdditionalFiles(List<AggregateManifest> aggregates) {
        writePublishers();
        writeConsumerConfigs();
        writeConsumers();
    }

    @Override
    public PrefabContext.EventScope additionalFileEventScope() {
        return PrefabContext.EventScope.CURRENT_COMPILATION_AND_CONSUMED_DEPENDENCIES;
    }

    private void writeConsumerConfigs() {
        filteredEventHandlersByOwner(context, this::isKafkaEvent)
                .entrySet()
                .stream()
                .filter(KafkaPlugin::hasCustomConfig)
                .forEach(entry ->
                        new KafkaConsumerConfigWriter()
                                .writeConsumerConfig(entry.getKey(), entry.getValue(), context));
    }

    private static boolean hasCustomConfig(Map.Entry<TypeManifest, List<ExecutableElement>> entry) {
        return entry.getKey().inheritedAnnotationsOfType(EventHandlerConfig.class).stream()
                .anyMatch(EventHandlerConfigs::hasCustomConfig);
    }

    private void writeConsumers() {
        filteredEventHandlersByOwner(context, this::isKafkaEvent)
                .forEach((owner, eventHandlers) ->
                        kafkaConsumerWriter.writeKafkaConsumer(owner, eventHandlers));
    }

    private boolean isKafkaEvent(ExecutableElement method) {
        return method.getParameters().stream()
                .anyMatch(parameter -> isKafkaEventParameter(parameter, method));
    }

    private boolean isKafkaEventParameter(VariableElement parameter, ExecutableElement method) {
        if (TypeManifest.containsUnresolvedType(parameter.asType())) {
            return true;
        }
        var type = TypeManifest.of(parameter.asType(), context.processingEnvironment());
        if (!type.parameters().isEmpty() && !type.annotationsOfType(Event.class).isEmpty()) {
            return platformIsKafka(EventBindings.annotationFor(type), method, context);
        }
        return type.inheritedAnnotationsOfType(Event.class)
                .stream()
                .anyMatch(event -> platformIsKafka(event, method, context));
    }

    private void writePublishers() {
        writeAvscRegistrars();
    }

    private void writeAvscRegistrars() {
        context.avscElementsFromCurrentCompilation()
                .filter(e -> platformIsKafka(requireNonNull(e.getAnnotation(Event.class)), e, context))
                .forEach(this::writeAvscRegistrarsForElement);
    }

    private void writeAvscRegistrarsForElement(TypeElement element) {
        var avsc = element.getAnnotation(Avsc.class);
        var event = requireNonNull(element.getAnnotation(Event.class));
        var avscFiles = AvscFiles.resolve(requireNonNull(avsc));
        if (avscFiles.hasErrors()) {
            avscFiles.errors().forEach(error -> context.logError(error, element));
            return;
        }
        var packageName = context.processingEnvironment().getElementUtils()
                .getPackageOf(element).getQualifiedName().toString();
        var eventManifest = TypeManifest.of(element.asType(), context.processingEnvironment());
        var hasSharedPartitioningKey = PartitioningKeySupport.hasPartitioningKey(eventManifest);
        var sharedPartitioningKey = PartitioningKeySupport.partitioningKey(eventManifest, context);
        if (hasSharedPartitioningKey && sharedPartitioningKey.isEmpty()) {
            return;
        }
        var sharedPartitioningProperty = sharedPartitioningKey
                .filter(key -> !key.synthetic())
                .map(PartitioningKeySupport.PartitioningKeyMethod::propertyName);
        var sharedKeyExtractor = sharedPartitioningKey.map(PartitioningKeySupport.PartitioningKeyMethod::extractor);
        for (var definition : avscFiles.definitions()) {
            var schema = parseAvscSchema(definition.path(), element);
            if (schema == null)
                continue;
            var effectivePartitioningProperty = definition.keyProperty().or(() -> sharedPartitioningProperty);
            if (effectivePartitioningProperty.isPresent() && schema.getField(effectivePartitioningProperty.orElseThrow()) == null) {
                context.logError(
                        missingPartitioningPropertyMessage(definition, effectivePartitioningProperty.orElseThrow(),
                                sharedPartitioningProperty, schema),
                        element);
                continue;
            }
            var missingContractMethod = definition.keyProperty().isEmpty()
                    && sharedPartitioningKey.filter(PartitioningKeySupport.PartitioningKeyMethod::synthetic).isPresent()
                    ? missingContractMethod(schema, eventManifest)
                    : Optional.<String>empty();
            if (missingContractMethod.isPresent()) {
                context.logError(
                        missingContractMethodMessage(definition.path(), missingContractMethod.orElseThrow(), schema),
                        element);
                continue;
            }
            // The record is generated next to the @Avsc contract, whatever namespace the schema declares.
            var eventType = ClassName.get(packageName, schema.getName());
            var keyExtractor = definition.keyProperty()
                    .<CodeBlock>map(property -> CodeBlock.of("event.$L()", property))
                    .or(() -> sharedKeyExtractor);
            eventTypeRegistrarWriter.writeAvscRegistrar(
                    packageName,
                    eventType,
                    event.topic(),
                    event.publishTo(),
                    keyExtractor,
                    Optional.of(eventManifest.asElement()));
        }
    }

    private Optional<String> missingContractMethod(Schema schema, TypeManifest eventManifest) {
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

    private Schema parseAvscSchema(String path, TypeElement originatingElement) {
        try (var stream = CompilerResources.open(context.processingEnvironment().getFiler(), path, getClass().getClassLoader()).orElse(null)) {
            if (stream == null) {
                context.logError("AVSC file not found: '" + path + "'", originatingElement);
                return null;
            }
            return new Schema.Parser().parse(stream);
        } catch (IOException e) {
            context.logError("Failed to read AVSC file '" + path + "': " + e.getMessage(), originatingElement);
            return null;
        }
    }

    static boolean platformIsKafka(Event event, Element element, PrefabContext context) {
        if (event.platform() == Event.Platform.DERIVED && isMultiplePlatformsDetected()) {
            context.logError(
                    "Cannot derive platform for event [%s] because multiple messaging platforms are configured. Please specify the platform explicitly."
                            .formatted(element.getSimpleName()), element);
        }
        return event.platform() == Event.Platform.KAFKA ||
               event.platform() == Event.Platform.DERIVED && derivedPlatform() == Event.Platform.KAFKA;
    }
}
