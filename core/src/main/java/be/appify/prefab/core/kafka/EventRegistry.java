package be.appify.prefab.core.kafka;

import be.appify.prefab.core.annotations.Event;
import be.appify.prefab.core.annotations.PreviousName;
import be.appify.prefab.core.annotations.PublishTo;
import be.appify.prefab.core.api.PrefabApi;
import be.appify.prefab.core.domain.EventType;
import be.appify.prefab.core.domain.TypedEvent;
import be.appify.prefab.core.format.JsonFormat;
import be.appify.prefab.core.format.SerializationFormat;
import be.appify.prefab.core.serialization.ConcreteEventSupport;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArraySet;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Central registry for event types, their associated topics/channels, partitioning key extractors,
 * and serialization formats.
 *
 * <p>Acts as the single source of truth used at both publish time (topic, key and serialization
 * format resolution) and consume time (JSON type resolution and class-name allowlisting).
 *
 * <p>Instances are populated during application startup via {@link EventRegistryCustomizer} beans
 * collected by {@code PrefabRegistryConfiguration}. Once the bean is returned by that
 * configuration class all customizers have been applied atomically, so any bean that receives an
 * {@code EventRegistry} via constructor injection is guaranteed to see a fully-populated registry.
 */
@PrefabApi
public class EventRegistry {
    private final Map<EventType<?>, Set<String>> concreteTopics = new ConcurrentHashMap<>();
    private final Map<String, Set<String>> concreteTopicAliases = new ConcurrentHashMap<>();
    private final Map<String, EventType<?>> concreteTypes = new ConcurrentHashMap<>();
    private final Map<EventType<?>, PublishTo> concretePublishTo = new ConcurrentHashMap<>();
    private final Map<EventType<?>, Function<Object, String>> concreteKeys = new ConcurrentHashMap<>();
    private final Map<String, Class<?>> types = new ConcurrentHashMap<>();
    private final Map<String, Set<Class<?>>> topicTypes = new ConcurrentHashMap<>();
    private final Map<Class<?>, Set<String>> typeTopics = new ConcurrentHashMap<>();
    private final Set<String> allowedClassNames = ConcurrentHashMap.newKeySet();
    private final Map<String, Class<?>> classNameToType = new ConcurrentHashMap<>();
    private final Map<Class<?>, Function<Object, String>> keyExtractors = new ConcurrentHashMap<>();
    private final Map<String, Class<? extends SerializationFormat>> formats = new ConcurrentHashMap<>();
    private final Map<Class<?>, PublishTo> publishToStrategies = new ConcurrentHashMap<>();

    /** Constructs a new EventRegistry. */
    public EventRegistry() {
    }

    /**
     * Registers an explicit concrete event binding.
     *
     * @param topic topic name
     * @param type concrete event token
     * @param format payload format class
     * @param <E> event type
     */
    @SuppressWarnings("unchecked")
    public <E> void register(String topic, EventType<E> type, Class<? extends SerializationFormat> format) {
        if (type.type() instanceof Class<?> raw) {
            register(topic, (Class<E>) raw, format);
            return;
        }
        var existing = formats.putIfAbsent(topic, format);
        if (existing != null && existing != format) {
            throw new IllegalArgumentException("Conflicting formats for topic: " + topic);
        }
        concreteTypes.putIfAbsent(type.id(), type);
        concreteTopics.computeIfAbsent(type, ignored -> new CopyOnWriteArraySet<>()).add(topic);
        addToAllowedClassNames(type.rawType());
    }

    /**
     * Registers a concrete binding with a partitioning key extractor.
     *
     * @param topic topic name
     * @param type concrete event token
     * @param format payload format class
     * @param extractor partitioning key extractor
     * @param <E> event type
     */
    @SuppressWarnings("unchecked")
    public <E> void register(String topic, EventType<E> type, Class<? extends SerializationFormat> format,
                             Function<E, String> extractor) {
        if (type.type() instanceof Class<?> raw) {
            register(topic, (Class<E>) raw, format, extractor);
            return;
        }
        register(topic, type, format);
        concreteKeys.put(type, value -> extractor.apply((E) value));
    }

    /**
     * Registers the fan-out strategy of one concrete binding.
     *
     * @param type concrete event token
     * @param strategy fan-out strategy
     */
    public void registerPublishTo(EventType<?> type, PublishTo strategy) {
        concretePublishTo.put(type, strategy);
    }

    /**
     * Resolves the topics of a concrete event binding.
     *
     * @param type concrete event token
     * @return the configured topics
     */
    public Set<String> topicsForType(EventType<?> type) {
        if (type.type() instanceof Class<?> raw) {
            return topicsForType(raw);
        }
        return Set.copyOf(concreteTopics.getOrDefault(type, Set.of()));
    }

    /**
     * Resolves a concrete binding with exactly one topic.
     *
     * @param type concrete event token
     * @return its topic
     */
    public String topicForType(EventType<?> type) {
        var topics = topicsForType(type);
        if (topics.size() != 1) {
            throw new IllegalArgumentException("Expected one topic for " + type + ", found " + topics);
        }
        return topics.iterator().next();
    }

    /**
     * Resolves only locally registered concrete identities; never loads classes from message metadata.
     *
     * @param topic source topic
     * @param id canonical message identity
     * @return a registered concrete token
     */
    public EventType<?> concreteTypeFor(String topic, String id) {
        var type = concreteTypeFor(id);
        if (!topicsForType(type).contains(topic)
                && !concreteTopicAliases.getOrDefault(id, Set.of()).contains(topic)) {
            throw new UnknownEventTypeException(id);
        }
        return type;
    }

    /**
     * Resolves a locally registered concrete identity independently of its source topic.
     *
     * @param id canonical message identity
     * @return the registered concrete token
     * @throws UnknownEventTypeException if the identity is not registered
     */
    public EventType<?> concreteTypeFor(String id) {
        var type = concreteTypes.get(id);
        if (type == null) {
            throw new UnknownEventTypeException(id);
        }
        return type;
    }

    /**
     * Registers an explicit topic alias for stream output without changing an event's default dispatch topics.
     *
     * @param topic alias topic
     * @param type event class
     * @param format format class of the topic
     */
    public void registerTopicAlias(String topic, Class<?> type, Class<? extends SerializationFormat> format) {
        registerAliasFormat(topic, format);
        addAliasTopicType(topic, type);
    }

    /**
     * Registers a concrete event alias without changing its default dispatch topics.
     *
     * @param topic alias topic
     * @param type registered concrete event binding
     * @param format format class of the topic
     */
    public void registerTopicAlias(String topic, EventType<?> type, Class<? extends SerializationFormat> format) {
        if (type.type() instanceof Class<?> raw) {
            registerTopicAlias(topic, raw, format);
            return;
        }
        concreteTypeFor(type.id());
        registerAliasFormat(topic, format);
        concreteTopicAliases.computeIfAbsent(type.id(), ignored -> ConcurrentHashMap.newKeySet()).add(topic);
    }

    private void registerAliasFormat(String topic, Class<? extends SerializationFormat> format) {
        var existing = formats.putIfAbsent(topic, format);
        if (existing != null && existing != format) {
            throw new IllegalArgumentException("Conflicting formats for topic: " + topic);
        }
    }

    private void addAliasTopicType(String topic, Class<?> type) {
        topicTypes.computeIfAbsent(topic, ignored -> new CopyOnWriteArraySet<>()).add(type);
        addToAllowedClassNames(type);
        if (type.isSealed()) {
            for (var subtype : type.getPermittedSubclasses()) {
                addAliasTopicType(topic, subtype);
            }
        }
    }

    /**
     * Returns whether a topic contains concrete generic bindings.
     *
     * @param topic topic name
     * @return whether the topic has generic bindings
     */
    public boolean hasConcreteTypes(String topic) {
        return concreteTopics.values().stream().anyMatch(topics -> topics.contains(topic));
    }

    /**
     * Returns every resolved topic belonging to a concrete binding on the given platform.
     * @param platform target broker
     * @return unique resolved topics, including publisher-only bindings and all fan-out targets
     */
    public Set<String> concreteTopicsFor(Event.Platform platform) {
        return concreteTopics.entrySet().stream()
                .filter(entry -> ConcreteEventSupport.usesPlatform(entry.getKey(), platform))
                .flatMap(entry -> entry.getValue().stream()).collect(Collectors.toUnmodifiableSet());
    }

    /**
     * Returns the Java class registered for the given topic.
     *
     * @param topic the topic or channel name
     * @return the registered Java class
     * @throws IllegalArgumentException if no type is registered for the topic
     */
    public Class<?> typeFor(String topic) {
        var type = types.get(topic);
        if (type == null) {
            throw new IllegalArgumentException("No type registered for topic: " + topic);
        }
        return type;
    }

    /**
     * Returns whether a Java type is registered for the given topic.
     *
     * @param topic the topic or channel name
     * @return {@code true} if a type has been registered for the topic
     */
    public boolean hasTypeForTopic(String topic) {
        return types.containsKey(topic);
    }

    /**
     * Registers a Java type and its serialization format for a specific topic.
     *
     * @param <E>           the event type
     * @param topic         the topic or channel name
     * @param type          the Java class type to register
     * @param format the format class used for this topic
     */
    public <E> void register(String topic, Class<E> type, Class<? extends SerializationFormat> format) {
        registerType(topic, type);
        formats.put(topic, format);
    }

    /**
     * Registers a Java type, serialization format, and key extractor for a specific topic.
     *
     * @param <E>           the event type
     * @param topic         the topic or channel name
     * @param type          the Java class type to register
     * @param format the format class used for this topic
     * @param keyExtractor  a function that returns the partitioning key for a given event instance
     */
    public <E> void register(String topic, Class<E> type, Class<? extends SerializationFormat> format,
                             Function<E, String> keyExtractor) {
        registerType(topic, type, keyExtractor);
        formats.put(topic, format);
    }

    /**
     * Registers the serialization format for a topic without an associated Java type.
     * Useful for transports where type resolution is handled externally (e.g. PubSub, SNS/SQS).
     *
     * @param topic         the topic or channel name
     * @param format the format class used for this topic
     */
    public void register(String topic, Class<? extends SerializationFormat> format) {
        formats.put(topic, format);
    }

    /**
     * Returns whether a format is registered for the given topic.
     *
     * @param topic the topic or channel name
     * @return {@code true} if a format has been registered for the topic
     */
    public boolean contains(String topic) {
        return formats.containsKey(topic);
    }

    /**
     * Returns the format class registered for the given topic.
     *
     * @param topic the topic or channel name
     * @return the registered format class
     * @throws IllegalStateException if no format is registered for the topic
     */
    public Class<? extends SerializationFormat> format(String topic) {
        var result = formats.get(topic);
        if (result == null) {
            throw new IllegalStateException("No serialization format registered for topic [%s]".formatted(topic));
        }
        return result;
    }

    /**
     * Returns the format class registered for the given topic, or the JSON format for an unregistered topic.
     *
     * @param topic the topic or channel name
     * @return the registered format class, {@link JsonFormat} by default
     */
    public Class<? extends SerializationFormat> formatOrDefault(String topic) {
        return formats.getOrDefault(topic, JsonFormat.class);
    }

    /**
     * Returns whether any topic is registered with the given format.
     *
     * @param format the format class to check
     * @return {@code true} if at least one topic uses this format
     */
    public boolean hasFormat(Class<? extends SerializationFormat> format) {
        return formats.containsValue(format);
    }

    /**
     * Returns all topics registered with the given format.
     *
     * @param format the format class to match
     * @return immutable set of topic names
     */
    public Set<String> topicsWithFormat(Class<? extends SerializationFormat> format) {
        return formats.entrySet().stream()
                .filter(entry -> entry.getValue() == format)
                .map(Map.Entry::getKey)
                .collect(java.util.stream.Collectors.toUnmodifiableSet());
    }

    /**
     * Registers a Java type for a specific topic.
     * If the type is a sealed interface, all permitted subtypes are recursively added to the allowlist.
     *
     * @param topic the topic or channel name
     * @param type  the Java class type to register
     */
    public void registerType(String topic, Class<?> type) {
        types.put(topic, type);
        addToTopicTypes(topic, type);
    }

    /**
     * Registers a Java type for a specific topic together with a function that extracts the
     * partitioning key from an event of that type.
     *
     * @param <E>          the event type
     * @param topic        the topic or channel name
     * @param type         the Java class type to register
     * @param keyExtractor a function that returns the partitioning key for a given event instance
     */
    @SuppressWarnings("unchecked")
    public <E> void registerType(String topic, Class<E> type, Function<E, String> keyExtractor) {
        registerType(topic, type);
        keyExtractors.put(type, (Function<Object, String>) (Function<?, String>) keyExtractor);
    }

    /**
     * Returns the partitioning key for the given event, if a key extractor has been registered
     * for its type or any of its supertypes.
     *
     * @param event the event instance
     * @return an {@link Optional} containing the partitioning key, or empty if no extractor is registered
     */
    public Optional<String> keyFor(Object event) {
        if (event instanceof TypedEvent<?> typed) {
            var extractor = concreteKeys.get(typed.type());
            if (extractor != null) {
                return Optional.ofNullable(extractor.apply(typed.value()));
            }
            return findExtractor(typed.type().rawType()).map(keyExtractor -> keyExtractor.apply(typed.value()));
        }
        return findExtractor(event.getClass()).map(extractor -> extractor.apply(event));
    }

    /**
     * Checks whether a partitioning-key extractor is registered for the event type.
     *
     * @param event event instance or typed publication
     * @return whether the event is configured for per-key ordering
     */
    public boolean hasPartitioningKey(Object event) {
        if (event instanceof TypedEvent<?> typed) {
            return hasPartitioningKey(typed.type());
        }
        return hasPartitioningKey(event.getClass());
    }

    /**
     * Checks whether a partitioning-key extractor is registered for a concrete event binding.
     *
     * @param type event binding
     * @return whether a matching extractor is registered
     */
    public boolean hasPartitioningKey(EventType<?> type) {
        return concreteKeys.containsKey(type) || hasPartitioningKey(type.rawType());
    }

    /**
     * Checks whether a partitioning-key extractor is registered for the type or one of its supertypes.
     *
     * @param type event class
     * @return whether a matching extractor is registered
     */
    public boolean hasPartitioningKey(Class<?> type) {
        return keyExtractors.keySet().stream().anyMatch(registeredType -> registeredType.isAssignableFrom(type));
    }

    private Optional<Function<Object, String>> findExtractor(Class<?> type) {
        var extractor = keyExtractors.get(type);
        if (extractor != null) {
            return Optional.of(extractor);
        }
        Function<Object, String> selected = null;
        Integer selectedDistance = null;
        for (var entry : keyExtractors.entrySet()) {
            if (!entry.getKey().isAssignableFrom(type)) {
                continue;
            }
            var distance = hierarchyDistance(type, entry.getKey());
            if (distance.isEmpty()) {
                continue;
            }
            if (selectedDistance == null || distance.get() < selectedDistance) {
                selectedDistance = distance.get();
                selected = entry.getValue();
            } else if (distance.get().equals(selectedDistance) && !entry.getValue().equals(selected)) {
                throw new IllegalStateException("Ambiguous key extractors registered for type: " + type.getName());
            }
        }
        return Optional.ofNullable(selected);
    }

    private static Optional<Integer> hierarchyDistance(Class<?> source, Class<?> target) {
        if (source.equals(target)) {
            return Optional.of(0);
        }
        if (!target.isAssignableFrom(source)) {
            return Optional.empty();
        }
        var queue = new ArrayDeque<Class<?>>();
        var distances = new HashMap<Class<?>, Integer>();
        queue.add(source);
        distances.put(source, 0);
        while (!queue.isEmpty()) {
            var current = queue.remove();
            var distance = distances.get(current);
            if (current.equals(target)) {
                return Optional.of(distance);
            }
            var superclass = current.getSuperclass();
            if (superclass != null && distances.putIfAbsent(superclass, distance + 1) == null) {
                queue.add(superclass);
            }
            for (var iface : current.getInterfaces()) {
                if (distances.putIfAbsent(iface, distance + 1) == null) {
                    queue.add(iface);
                }
            }
        }
        return Optional.empty();
    }

    /**
     * Resolves the single registered topic for a Java type, if one is registered.
     *
     * @param type the event type
     * @return an {@link Optional} containing the topic, or empty if none are registered
     * @throws IllegalStateException if multiple topics are registered for the type
     */
    public Optional<String> tryTopicForType(Class<?> type) {
        var topics = Set.copyOf(typeTopics.getOrDefault(type, Set.of()));
        if (topics.isEmpty()) {
            return Optional.empty();
        }
        if (topics.size() > 1) {
            throw new IllegalStateException("Multiple topics registered for type " + type.getName() + ": " + topics);
        }
        return Optional.of(topics.iterator().next());
    }

    private void addToTopicTypes(String topic, Class<?> type) {
        topicTypes.computeIfAbsent(topic, ignored -> new CopyOnWriteArraySet<>()).add(type);
        typeTopics.computeIfAbsent(type, ignored -> new CopyOnWriteArraySet<>()).add(topic);
        addToAllowedClassNames(type);
        if (type.isSealed()) {
            for (Class<?> subtype : type.getPermittedSubclasses()) {
                addToTopicTypes(topic, subtype);
            }
        }
    }

    /**
     * Returns registered event classes for a topic.
     *
     * @param topic the topic or channel name
     * @return registered classes for the topic, or an empty set if none were registered
     */
    public Set<Class<?>> registeredTypesForTopic(String topic) {
        return Set.copyOf(topicTypes.getOrDefault(topic, Set.of()));
    }

    /**
     * Returns whether at least one topic is registered for the given Java type.
     *
     * @param type the event type
     * @return {@code true} if a topic has been registered for the type
     */
    public boolean hasTopicForType(Class<?> type) {
        return !typeTopics.getOrDefault(type, Set.of()).isEmpty()
                || concreteTopics.keySet().stream().anyMatch(token -> token.rawType().equals(type));
    }

    /**
     * Returns all topics registered for the given Java type.
     *
     * @param type the event type
     * @return an immutable set of registered topic names; empty if none are registered
     */
    public Set<String> topicsForType(Class<?> type) {
        return Set.copyOf(typeTopics.getOrDefault(type, Set.of()));
    }

    /**
     * Stores the publish-to strategy for an event type.
     * Called by generated registrar beans during application startup.
     *
     * @param type      the event type
     * @param publishTo the strategy that governs which topics are targeted at dispatch time
     */
    public void registerPublishTo(Class<?> type, PublishTo publishTo) {
        publishToStrategies.put(type, publishTo);
    }

    /**
     * Resolves the topics to which the given event should be dispatched, applying the registered
     * {@link PublishTo} strategy. Defaults to {@link PublishTo#FIRST} when no strategy is registered.
     *
     * @param event the event instance
     * @return the ordered list of target topic names
     * @throws IllegalArgumentException if no topics are registered for the event type
     */
    public List<String> topicsForDispatch(Object event) {
        if (event instanceof TypedEvent<?> typed) {
            var topics = concreteTopics.getOrDefault(typed.type(), Set.of());
            if (topics.isEmpty()) {
                throw new IllegalArgumentException("No topics registered for concrete event type: " + typed.type());
            }
            return concretePublishTo.getOrDefault(typed.type(), PublishTo.FIRST) == PublishTo.ALL
                    ? List.copyOf(topics) : List.of(topics.iterator().next());
        }
        if (event.getClass().getTypeParameters().length > 0) {
            throw new IllegalArgumentException("Generic event publication requires an explicit EventType: "
                    + event.getClass().getName());
        }
        var type = event.getClass();
        var topics = typeTopics.getOrDefault(type, Set.of());
        if (topics.isEmpty()) {
            throw new IllegalArgumentException("No topics registered for type: " + type.getName());
        }

        var strategy = publishToStrategies.get(type);
        if (strategy == null) {
            PublishTo selected = null;
            Integer selectedDistance = null;
            for (var entry : publishToStrategies.entrySet()) {
                if (!entry.getKey().isAssignableFrom(type)) {
                    continue;
                }
                var distance = hierarchyDistance(type, entry.getKey());
                if (distance.isEmpty()) {
                    continue;
                }
                if (selectedDistance == null || distance.get() < selectedDistance) {
                    selectedDistance = distance.get();
                    selected = entry.getValue();
                } else if (distance.get().equals(selectedDistance) && entry.getValue() != selected) {
                    throw new IllegalStateException("Ambiguous publishTo strategies registered for type: " + type.getName());
                }
            }
            strategy = selected != null ? selected : PublishTo.FIRST;
        }

        return switch (strategy) {
            case ALL -> List.copyOf(topics);
            case FIRST -> List.of(topics.iterator().next());
        };
    }

    /**
     * Resolves the single registered topic for a Java type.
     *
     * @param type the event type
     * @return the single registered topic name
     * @throws IllegalArgumentException if no topic is registered for the type
     * @throws IllegalStateException    if multiple topics are registered for the type
     */
    public String topicForType(Class<?> type) {
        var topics = Set.copyOf(typeTopics.getOrDefault(type, Set.of()));
        if (topics.isEmpty()) {
            throw new IllegalArgumentException("No topic registered for type: " + type.getName());
        }
        if (topics.size() > 1) {
            throw new IllegalStateException("Multiple topics registered for type " + type.getName() + ": " + topics);
        }
        return topics.iterator().next();
    }

    private void addToAllowedClassNames(Class<?> type) {
        allowedClassNames.add(type.getName());
        classNameToType.put(type.getName(), type);
        previousClassNames(type).forEach(previousName -> classNameToType.putIfAbsent(previousName, type));
        if(type.isInterface()) {
            if (type.isSealed()) {
                for (Class<?> subtype : type.getPermittedSubclasses()) {
                    addToAllowedClassNames(subtype);
                }
            } else {
                throw new IllegalArgumentException("Only sealed interfaces are supported for event types: " + type.getName());
            }
        }
    }

    private static Set<String> previousClassNames(Class<?> type) {
        var annotation = type.getAnnotation(PreviousName.class);
        if (annotation == null) {
            return Set.of();
        }
        var names = new LinkedHashSet<String>();
        for (var name : annotation.value()) {
            names.add(name);
            if (!name.contains(".")) {
                names.add(type.getPackageName() + "." + name);
            }
        }
        return names;
    }

    /**
     * Registers a previous name of an event type, so that messages that name the old type resolve to the current one.
     *
     * @param name the previous fully-qualified or simple type name
     * @param type the current event type
     */
    public void registerTypeAlias(String name, Class<?> type) {
        classNameToType.putIfAbsent(name, type);
        if (!name.contains(".")) {
            classNameToType.putIfAbsent(type.getPackageName() + "." + name, type);
        }
    }

    /**
     * Looks up the registered Java class for the given fully-qualified class name.
     *
     * <p>Only classes that have been registered via {@link #registerType} are resolvable.
     * This method is the safe alternative to reflection-based class loading for deserialization allowlist checks.
     *
     * @param className the fully-qualified class name
     * @return an {@link Optional} containing the class, or empty if not registered
     */
    public Optional<Class<?>> typeByClassName(String className) {
        return Optional.ofNullable(classNameToType.get(className));
    }

    /**
     * Returns the set of all registered event class names for allowlist validation.
     *
     * @return set of fully-qualified class names of registered event types
     */
    public Set<String> allowedClassNames() {
        return allowedClassNames;
    }

    /**
     * Returns the set of all registered event classes.
     *
     * @return set of registered event classes
     */
    public Set<Class<?>> registeredTypes() {
        return Set.copyOf(types.values());
    }

    /**
     * Registers an event for a topic with a legacy {@link Event.Serialization} constant.
     *
     * @param topic         the topic or channel name
     * @param type          the event type
     * @param serialization the legacy serialization constant
     * @param <E>           the event type
     * @deprecated use {@link #register(String, Class, Class)} with a {@link SerializationFormat} class
     */
    @Deprecated(forRemoval = true)
    @SuppressWarnings("deprecation")
    public <E> void register(String topic, Class<E> type, Event.Serialization serialization) {
        register(topic, type, formatOf(serialization));
    }

    /**
     * Registers an event with a key extractor for a topic with a legacy {@link Event.Serialization} constant.
     *
     * @param topic         the topic or channel name
     * @param type          the event type
     * @param serialization the legacy serialization constant
     * @param keyExtractor  returns the partitioning key of an event
     * @param <E>           the event type
     * @deprecated use {@link #register(String, Class, Class, Function)} with a {@link SerializationFormat} class
     */
    @Deprecated(forRemoval = true)
    @SuppressWarnings("deprecation")
    public <E> void register(String topic, Class<E> type, Event.Serialization serialization,
            Function<E, String> keyExtractor) {
        register(topic, type, formatOf(serialization), keyExtractor);
    }

    /**
     * Registers a concrete binding for a topic with a legacy {@link Event.Serialization} constant.
     *
     * @param topic         the topic or channel name
     * @param type          the concrete binding
     * @param serialization the legacy serialization constant
     * @param <E>           the event type
     * @deprecated use {@link #register(String, EventType, Class)} with a {@link SerializationFormat} class
     */
    @Deprecated(forRemoval = true)
    @SuppressWarnings("deprecation")
    public <E> void register(String topic, EventType<E> type, Event.Serialization serialization) {
        register(topic, type, formatOf(serialization));
    }

    /**
     * Registers the legacy serialization constant of a topic without a type.
     *
     * @param topic         the topic or channel name
     * @param serialization the legacy serialization constant
     * @deprecated use {@link #register(String, Class)} with a {@link SerializationFormat} class
     */
    @Deprecated(forRemoval = true)
    @SuppressWarnings("deprecation")
    public void register(String topic, Event.Serialization serialization) {
        register(topic, formatOf(serialization));
    }

    /**
     * The format an {@link Event} declaration selects at runtime: its {@code format}, otherwise the format that its
     * legacy {@code serialization} constant stands for. The compiler option that sets the default of a module is only
     * known to the annotation processor, which records the resolved format in the generated registrars.
     *
     * @param declaration the annotation
     * @return the format class
     */
    @SuppressWarnings("deprecation")
    public static Class<? extends SerializationFormat> declaredFormat(Event declaration) {
        return declaration.format() != SerializationFormat.Unspecified.class
                ? declaration.format() : formatOf(declaration.serialization());
    }

    /**
     * Maps a legacy serialization constant to the format class that replaces it.
     *
     * @param serialization the constant
     * @return the format class
     */
    @SuppressWarnings("deprecation")
    public static Class<? extends SerializationFormat> formatOf(Event.Serialization serialization) {
        if (serialization != Event.Serialization.AVRO) {
            return JsonFormat.class;
        }
        try {
            return Class.forName("be.appify.prefab.avro.format.AvroFormat")
                    .asSubclass(SerializationFormat.class);
        } catch (ClassNotFoundException e) {
            throw new IllegalStateException("AVRO event serialization requires the prefab-avro module", e);
        }
    }
}
