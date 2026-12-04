package be.appify.prefab.processor.event.sns;

import be.appify.prefab.core.annotations.Event;
import be.appify.prefab.core.api.PrefabInternal;
import be.appify.prefab.processor.ClassManifest;
import be.appify.prefab.processor.AggregateManifest;
import be.appify.prefab.processor.PrefabContext;
import be.appify.prefab.processor.PrefabPlugin;
import be.appify.prefab.processor.TypeManifest;
import be.appify.prefab.processor.event.EventPlatformPluginSupport;
import be.appify.prefab.processor.event.EventBindings;
import java.util.Arrays;
import be.appify.prefab.processor.event.EventTypeRegistrarWriter;
import static be.appify.prefab.processor.event.EventPlatformPluginSupport.derivedPlatform;
import static be.appify.prefab.processor.event.EventPlatformPluginSupport.filteredEventHandlersByOwner;
import static be.appify.prefab.processor.event.EventPlatformPluginSupport.isAvscGeneratedRecord;
import static be.appify.prefab.processor.event.EventPlatformPluginSupport.isMultiplePlatformsDetected;
import static be.appify.prefab.processor.event.EventPlatformPluginSupport.setDerivedPlatform;

import javax.lang.model.element.Element;
import javax.lang.model.element.ExecutableElement;
import java.util.List;

/**
 * Prefab plugin to generate SNS publishers and SQS subscribers based on event annotations.
 */
@PrefabInternal
public class SnsPlugin implements PrefabPlugin {
    private EventTypeRegistrarWriter eventTypeRegistrarWriter;
    private SqsSubscriberWriter sqsSubscriberWriter;
    private PrefabContext context;

    /** Constructs a new SnsPlugin. */
    public SnsPlugin() {
        setDerivedPlatform(Event.Platform.SNS_SQS);
    }

    @Override
    public void writeAdditionalFiles(List<AggregateManifest> aggregates) {
        writeRegistrars();
        writeConsumers();
    }

    @Override
    public PrefabContext.EventScope additionalFileEventScope() {
        return PrefabContext.EventScope.CURRENT_COMPILATION_AND_CONSUMED_DEPENDENCIES;
    }

    @Override
    public void initContext(PrefabContext context) {
        this.context = context;
        eventTypeRegistrarWriter = new EventTypeRegistrarWriter(context);
        sqsSubscriberWriter = new SqsSubscriberWriter(context);
    }

    private void writeConsumers() {
        filteredEventHandlersByOwner(context, this::isSnsSqsEvent)
                .forEach((owner, eventHandlers) ->
                        sqsSubscriberWriter.writeSqsSubscriber(owner, eventHandlers));
    }

    private boolean isSnsSqsEvent(ExecutableElement method) {
        return method.getParameters().stream()
                .anyMatch(parameter -> {
                    var type = TypeManifest.of(parameter.asType(), context.processingEnvironment());
                    if (!type.parameters().isEmpty() && !type.annotationsOfType(Event.class).isEmpty()) {
                        return platformIsSnsSqs(EventBindings.annotationFor(type), method, context);
                    }
                    return type.inheritedAnnotationsOfType(Event.class).stream()
                            .anyMatch(event -> platformIsSnsSqs(event, method, context));
                });
    }

    private void writeRegistrars() {
        context.eventElementsIncludingConsumedDependencies()
                .filter(e -> !isAvscGeneratedRecord(e))
                .filter(e -> Arrays.stream(e.getAnnotationsByType(Event.class))
                        .anyMatch(event -> platformIsSnsSqs(event, e, context)))
                .map(element -> TypeManifest.of(element.asType(), context.processingEnvironment()))
                .map(EventPlatformPluginSupport::publisherEventType)
                .distinct()
                .forEach(event -> eventTypeRegistrarWriter.writeRegistrar(event));
    }

    static boolean platformIsSnsSqs(Event event, Element element, PrefabContext context) {
        if (event.platform() == Event.Platform.DERIVED && isMultiplePlatformsDetected()) {
            context.logError(
                    "Cannot derive platform for event [%s] because multiple messaging platforms are configured. Please specify the platform explicitly."
                            .formatted(element.getSimpleName()), element);
        }
        return event.platform() == Event.Platform.SNS_SQS ||
               event.platform() == Event.Platform.DERIVED && derivedPlatform() == Event.Platform.SNS_SQS;
    }
}
