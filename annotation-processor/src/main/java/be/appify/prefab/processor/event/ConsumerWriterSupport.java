package be.appify.prefab.processor.event;

import be.appify.prefab.core.annotations.Aggregate;
import be.appify.prefab.core.annotations.Avsc;
import be.appify.prefab.core.annotations.Event;
import be.appify.prefab.core.annotations.EventHandlerConfig;
import be.appify.prefab.processor.PrefabContext;
import be.appify.prefab.processor.TypeManifest;
import be.appify.prefab.processor.observation.ObservationCodeWriter;
import com.palantir.javapoet.ClassName;
import com.palantir.javapoet.CodeBlock;
import com.palantir.javapoet.FieldSpec;
import com.palantir.javapoet.MethodSpec;
import com.palantir.javapoet.ParameterSpec;
import com.palantir.javapoet.TypeSpec;
import io.micrometer.observation.ObservationRegistry;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.TypeElement;
import javax.lang.model.type.DeclaredType;
import org.springframework.stereotype.Component;

import static javax.lang.model.element.Modifier.FINAL;
import static javax.lang.model.element.Modifier.PRIVATE;
import static javax.lang.model.element.Modifier.STATIC;
import static org.apache.commons.lang3.StringUtils.uncapitalize;

/**
 * Support class for writing event consumer classes for different platforms (e.g., Kafka, Pub/Sub).
 */
public class ConsumerWriterSupport {
    private final Event.Platform platform;

    /**
     * Creates a new instance of ConsumerWriterSupport for the specified platform.
     *
     * @param platform event platform
     */
    public ConsumerWriterSupport(Event.Platform platform) {
        this.platform = platform;
    }

    /**
     * Adds fields for all aggregates and components that have event handlers in the given list.
     *
     * @param eventHandlers list of event handler methods
     * @param context       prefab context
     * @param type          type spec builder to add fields to
     * @return set of added field specs
     */
    public Set<FieldSpec> addFields(
            List<ExecutableElement> eventHandlers,
            PrefabContext context,
            TypeSpec.Builder type
    ) {
        var fields = new HashSet<FieldSpec>();
        for (ExecutableElement eventHandler : eventHandlers) {
            var target = TypeManifest.of(eventHandler.getEnclosingElement().asType(), context.processingEnvironment());
            if (!target.annotationsOfType(Aggregate.class).isEmpty()) {
                var serviceClass = ClassName.get(
                        "%s.application".formatted(target.packageName()),
                        "%sService".formatted(target.simpleName())
                );
                var field = FieldSpec.builder(serviceClass, "%sService".formatted(uncapitalize(target.simpleName())),
                        PRIVATE, FINAL).build();
                if (fields.add(field)) {
                    type.addField(field);
                }
            } else if (!target.annotationsOfType(Component.class).isEmpty()) {
                var field = FieldSpec.builder(target.asTypeName(), uncapitalize(target.simpleName()), PRIVATE, FINAL)
                        .build();
                if (fields.add(field)) {
                    type.addField(field);
                }
            } else {
                context.logError(
                        "[@EventHandler] " + eventHandler.getSimpleName() + ": target type must be an @Aggregate or @Component, "
                                + "but " + target.simpleName() + " is neither.\n"
                                + "Suggested fix: annotate " + target.simpleName() + " with @Aggregate or @Component.",
                        eventHandler);
            }
        }
        if (context.configuration().observationsEnabled()) {
            var field = FieldSpec.builder(ObservationRegistry.class, "observationRegistry", PRIVATE, FINAL).build();
            fields.add(field);
            type.addField(field);
        }
        return fields;
    }

    /**
     * Writes an event handler method for the given event type and its associated event handlers.
     *
     * @param context               prefab context
     * @param type                  type spec builder to add the method to
     * @param eventHandlersForEvent map entry containing the event type and its associated event handlers
     * @param listenerParamType     the actual type of the {@code event} parameter on the listener method
     * @param method                method spec builder for the event handler method
     */
    public void writeEventHandler(PrefabContext context, TypeSpec.Builder type,
                                  Map.Entry<TypeManifest, List<ExecutableElement>> eventHandlersForEvent,
                                  TypeManifest listenerParamType, MethodSpec.Builder method) {
        writeEventHandler(context, type, eventHandlersForEvent, listenerParamType, method,
                ParameterSpec.builder(String.class, "topic").build());
    }

    /**
     * Writes an event handler method, including the source-topic parameter when observations are enabled.
     */
    public void writeEventHandler(PrefabContext context, TypeSpec.Builder type,
                                  Map.Entry<TypeManifest, List<ExecutableElement>> eventHandlersForEvent,
                                  TypeManifest listenerParamType, MethodSpec.Builder method,
                                  ParameterSpec topicParameter) {
        var eventHandlers = deduplicateByEventType(context, eventHandlersForEvent.getValue());
        var hierarchyConflict = hierarchyConflict(eventHandlers, context);
        if (hierarchyConflict.isPresent()) {
            context.logError(hierarchyConflict.get(), eventHandlers.getFirst());
            return;
        }
        if (eventHandlers.size() == 1 && sameType(listenerParamType, eventHandlers.getFirst(), context)) {
            singleTypeHandler(context, eventHandlers.getFirst(), method, "event");
        } else {
            multiTypeHandler(context, eventHandlers, method);
        }
        if (context.configuration().observationsEnabled()) {
            method.addParameter(topicParameter);
        }
        var target = TypeManifest.of(eventHandlers.getFirst().getEnclosingElement().asType(),
                context.processingEnvironment());
        var eventType = eventHandlersForEvent.getKey().asElement().getQualifiedName().toString();
        type.addMethod(ObservationCodeWriter.consumerMethod(context, method.build(),
                new ObservationCodeWriter.ConsumerMetadata(target.simpleName(), eventType)));
    }

    private Optional<String> hierarchyConflict(List<ExecutableElement> eventHandlers, PrefabContext context) {
        var typeUtils = context.processingEnvironment().getTypeUtils();
        for (var i = 0; i < eventHandlers.size(); i++) {
            for (var j = i + 1; j < eventHandlers.size(); j++) {
                var first = eventHandlers.get(i);
                var second = eventHandlers.get(j);
                var firstType = first.getParameters().getFirst().asType();
                var secondType = second.getParameters().getFirst().asType();
                if (typeUtils.isSameType(firstType, secondType)) {
                    continue;
                }
                if (typeUtils.isAssignable(firstType, secondType) || typeUtils.isAssignable(secondType, firstType)) {
                    var firstTypeName = TypeManifest.of(firstType, context.processingEnvironment()).simpleName();
                    var secondTypeName = TypeManifest.of(secondType, context.processingEnvironment()).simpleName();
                    return Optional.of(
                            "[@EventHandler] " + first.getSimpleName() + "() and " + second.getSimpleName() + "(): "
                                    + "mixed type hierarchy is not supported. Handler methods with parameter types " + firstTypeName
                                    + " and " + secondTypeName + " overlap.\n"
                                    + "Suggested fix: use either only concrete implementations or only the shared contract type.");
                }
            }
        }
        return Optional.empty();
    }

    private static boolean sameType(TypeManifest listenerParamType, ExecutableElement eventHandler, PrefabContext context) {
        var handlerParamType = eventType(eventHandler, context);
        return Objects.equals(handlerParamType, listenerParamType)
                || isConcreteAvscRecordOf(listenerParamType, handlerParamType);
    }

    private static boolean isConcreteAvscRecordOf(TypeManifest eventRecord, TypeManifest contractInterface) {
        if (eventRecord.asElement() == null || eventRecord.asElement().getKind() != ElementKind.RECORD) {
            return false;
        }
        if (contractInterface.asElement() == null
                || contractInterface.asElement().getAnnotation(Avsc.class) == null) {
            return false;
        }
        return (eventRecord.asElement()).getInterfaces().stream()
                .map(iface -> (TypeElement) ((DeclaredType) iface).asElement())
                .anyMatch(iface -> iface.equals(contractInterface.asElement()));
    }

    private void multiTypeHandler(
            PrefabContext context,
            List<ExecutableElement> eventHandlers,
            MethodSpec.Builder method
    ) {
        method.addCode("switch (event) {\n");
        var sortedHandlers = eventHandlers.stream()
                .sorted(Comparator.comparing(h -> h.getParameters().getFirst().asType().toString()))
                .toList();
        for (ExecutableElement eventHandler : sortedHandlers) {
            var parameter = eventHandler.getParameters().getFirst();
            var type = TypeManifest.of(parameter.asType(), context.processingEnvironment());
            method.addCode("    case $T e -> ", type.asTypeName());
            singleTypeHandler(context, eventHandler, method, "e");
        }
        method.addCode("""
                    default -> {
                    }
                """);
        method.addCode("}");
    }

    private List<ExecutableElement> deduplicateByEventType(
            PrefabContext context,
            List<ExecutableElement> eventHandlers
    ) {
        return eventHandlers.stream()
                .collect(Collectors.groupingBy(handler -> eventType(handler, context), LinkedHashMap::new,
                        Collectors.toList()))
                .values()
                .stream()
                .map(this::preferInvocableHandler)
                .toList();
    }

    private ExecutableElement preferInvocableHandler(List<ExecutableElement> candidates) {
        if (candidates.size() == 1) {
            return candidates.getFirst();
        }
        return candidates.stream()
                .filter(candidate -> !candidate.getModifiers().contains(STATIC))
                .findFirst()
                .orElse(candidates.getFirst());
    }

    private void singleTypeHandler(
            PrefabContext context,
            ExecutableElement eventHandler,
            MethodSpec.Builder method,
            String variableName
    ) {
        var target = TypeManifest.of(eventHandler.getEnclosingElement().asType(), context.processingEnvironment());
        if (!target.annotationsOfType(Aggregate.class).isEmpty()) {
            method.addStatement("$NService.$L($L)",
                    uncapitalize(target.simpleName()), eventHandler.getSimpleName(), variableName);
        } else if (!target.annotationsOfType(Component.class).isEmpty()) {
            method.addStatement("$N.$L($L)",
                    uncapitalize(target.simpleName()), eventHandler.getSimpleName(), variableName);
        } else {
            context.logError(
                    "Cannot write Kafka consumer for %s, it is neither an Aggregate nor a Component".formatted(
                            target.simpleName()),
                    eventHandler);
        }
    }

    private static TypeManifest eventType(ExecutableElement eventHandler, PrefabContext context) {
        return TypeManifest.of(eventHandler.getParameters().getFirst().asType(), context.processingEnvironment());
    }

    /**
     * Determines the common event type for the given event handlers based on the specified topic.
     *
     * @param eventHandlers list of event handler methods
     * @param context       prefab context
     * @param topic         event topic
     * @return common event type manifest
     */
    public TypeManifest eventTypeOf(List<ExecutableElement> eventHandlers, PrefabContext context,
                                    String topic) {
        var eventTypes = eventHandlers.stream()
                .map(e -> rootEventType(e, context))
                .filter(type -> List.of(EventBindings.annotationFor(type).topic()).contains(topic))
                .collect(Collectors.toSet());
        if (eventTypes.size() > 1) {
            if (eventTypes.stream().map(TypeManifest::asElement).distinct().count() == 1) {
                return eventTypes.iterator().next();
            }
            var sharedAncestor = findSharedEventAncestor(new ArrayList<>(eventTypes), topic, context);
            if (sharedAncestor.isPresent()) {
                return sharedAncestor.get();
            }
            reportNoCommonAncestor(eventHandlers, context, topic, eventTypes);
        }
        return eventTypes.stream().findFirst().orElseThrow();
    }

    private Optional<TypeManifest> findSharedEventAncestor(
            List<TypeManifest> types, String topic, PrefabContext context) {
        if (types.isEmpty()) return Optional.empty();
        Set<TypeElement> commonInterfaces = null;
        for (var type : types) {
            if (type.asElement() == null) return Optional.empty();
            var interfaces = type.asElement().getInterfaces().stream()
                    .map(iface -> (TypeElement) ((DeclaredType) iface).asElement())
                    .collect(Collectors.toSet());
            if (commonInterfaces == null) {
                commonInterfaces = new HashSet<>(interfaces);
            } else {
                commonInterfaces.retainAll(interfaces);
            }
        }
        return commonInterfaces.stream()
                .filter(iface -> iface.getAnnotation(Event.class) != null && List.of(iface.getAnnotation(Event.class).topic()).contains(topic))
                .findFirst()
                .map(iface -> TypeManifest.of(iface.asType(), context.processingEnvironment()));
    }

    /**
     * Retrieves the root event type for the given event handler method.
     *
     * @param eventHandler event handler method
     * @param context      prefab context
     * @return root event type manifest
     */
    public TypeManifest rootEventType(ExecutableElement eventHandler, PrefabContext context) {
        var type = eventType(eventHandler, context);
        var annotatedSupertype = type.supertypeWithAnnotation(Event.class);
        if (annotatedSupertype.isPresent()) {
            return annotatedSupertype.get();
        }
        if (type.annotationsOfType(Event.class).isEmpty()) {
            throw new IllegalStateException(
                    "Event parameter type %s or one of its supertypes of method %s is not annotated with @Event".formatted(
                            type.simpleName(),
                            eventHandler.getSimpleName()
                    ));
        }
        return type;
    }

    /**
     * Resolves separate generic bindings sharing a topic, preserving the existing ordinary hierarchy path.
     *
     * @param handlers event handlers
     * @param context processing context
     * @param topic source topic
     * @return concrete bindings or the common ordinary event ancestor
     */
    public List<TypeManifest> subscriptionTypes(List<ExecutableElement> handlers, PrefabContext context, String topic) {
        var bindings = handlers.stream().map(handler -> rootEventType(handler, context))
                .filter(type -> List.of(EventBindings.annotationFor(type).topic()).contains(topic))
                .distinct().toList();
        return bindings.stream().anyMatch(type -> !type.parameters().isEmpty())
                ? bindings : List.of(eventTypeOf(handlers, context, topic));
    }

    private static void reportNoCommonAncestor(List<ExecutableElement> eventHandlers, PrefabContext context,
                                               String topic,
                                               Set<TypeManifest> eventTypes) {
        context.logError(
                "[@EventHandler] " + eventHandlers.getFirst().getSimpleName() + "(): events do not share a common ancestor. "
                        + "Events [" + eventTypes.stream()
                        .map(TypeManifest::simpleName)
                        .collect(Collectors.joining(", "))
                        + "] share topic [" + topic + "] but have no common parent.\n"
                        + "Suggested fix: ensure all events extend the same supertype and the @Event annotation is on the supertype, not on concrete types.",
                eventHandlers.getFirst());
    }

    /**
     * Retrieves the concurrency expression from the EventHandlerConfig annotation of the given owner type.
     *
     * @param owner owner type manifest
     * @return concurrency expression
     */
    public static String concurrencyExpression(TypeManifest owner) {
        return owner.annotationsOfType(EventHandlerConfig.class)
                .stream()
                .findFirst()
                .map(EventHandlerConfig::concurrency)
                .orElse("1");
    }

    /**
     * Returns all concrete generated record types for an {@code @Avsc}-annotated contract interface,
     * or a single-element list containing the original event type if it is not an {@code @Avsc} interface.
     * <p>
     * Multiple records are generated when the {@code @Avsc} annotation lists more than one schema file.
     * All generated records implement the contract interface.
     *
     * @param eventType event type manifest (may be an {@code @Avsc} contract interface)
     * @param context   prefab context
     * @return list of concrete record type manifests, or a single-element list with {@code eventType} if none found
     */
    public List<TypeManifest> concreteEventTypes(TypeManifest eventType, PrefabContext context) {
        if (eventType.asElement() == null || eventType.asElement().getAnnotation(Avsc.class) == null) {
            return List.of(eventType);
        }
        var implementations = context.eventElementsIncludingConsumedDependencies()
                .filter(e -> e.getKind() == ElementKind.RECORD)
                .filter(e -> e.getInterfaces().stream()
                        .map(iface -> (TypeElement) ((DeclaredType) iface).asElement())
                        .anyMatch(iface -> iface.equals(eventType.asElement())))
                .map(e -> TypeManifest.of(e.asType(), context.processingEnvironment()))
                .toList();
        return implementations.isEmpty() ? List.of(eventType) : implementations;
    }

    /**
     * Returns {@code true} when at least one handler's root event type is an {@code @Avsc}-annotated
     * interface for which no concrete record implementation exists yet in the current round.
     * <p>
     * Use this as a round guard: skip consumer generation in round 1 so that the concrete record
     * generated in that round is available when the consumer is written in round 2.
     *
     * @param eventHandlers *         list of event handler methods
     * @param context       prefab context
     * @return {@code true} if any {@code @Avsc} event type still lacks a concrete implementation
     */
    public boolean hasAvscEventWithoutConcreteType(List<ExecutableElement> eventHandlers, PrefabContext context) {
        return eventHandlers.stream().anyMatch(handler -> lacksConcreteType(handler, context));
    }

    private boolean lacksConcreteType(ExecutableElement handler, PrefabContext context) {
        var rootType = rootEventType(handler, context);
        return rootType.asElement() != null
                && rootType.asElement().getAnnotation(Avsc.class) != null
                && context.isFromCurrentCompilation(rootType.asElement())
                && concreteEventTypes(rootType, context).getFirst() == rootType;
    }

    public static Optional<CodeBlock> keyField(TypeManifest event, PrefabContext context) {
        return PartitioningKeySupport.partitioningKey(event, context)
                .map(PartitioningKeySupport.PartitioningKeyMethod::extractor)
                .or(() -> {
                    if (PartitioningKeySupport.hasPartitioningKey(event)) {
                        return Optional.empty();
                    }
                    context.logNote(("No partitioning key found on event %s. Annotate a field with @PartitioningKey if you need " +
                            "guaranteed ordering on all events with the same value for that field.")
                            .formatted(event.simpleName()), event.asElement());
                    return Optional.empty();
                });
    }
}
