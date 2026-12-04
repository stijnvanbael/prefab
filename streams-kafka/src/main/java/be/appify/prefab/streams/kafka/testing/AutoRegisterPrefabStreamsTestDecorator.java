package be.appify.prefab.streams.kafka.testing;

import be.appify.prefab.core.format.JsonFormat;
import be.appify.prefab.core.format.StreamStates;
import be.appify.prefab.core.domain.Keyed;
import be.appify.prefab.core.domain.EventType;
import be.appify.prefab.core.messaging.EventRegistry;
import be.appify.prefab.streams.GlobalStore;
import be.appify.prefab.streams.GlobalStoreUpdater;
import be.appify.prefab.streams.PrefabStream;
import be.appify.prefab.streams.PrefabStreams;
import be.appify.prefab.streams.Store;
import be.appify.prefab.streams.TypeReference;
import be.appify.prefab.core.annotations.Event;
import be.appify.prefab.core.format.SerializationFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Function;

import static be.appify.prefab.streams.kafka.KafkaPrefabStreams.toKebabCase;
import static be.appify.prefab.streams.kafka.KafkaPrefabStreams.toStoreName;

public class AutoRegisterPrefabStreamsTestDecorator implements PrefabStreams {
    private final PrefabStreams delegate;
    private final EventRegistry eventRegistry;
    private final String appId;
    private final List<GlobalStore<?, ?>> globalStores = new ArrayList<>();

    public AutoRegisterPrefabStreamsTestDecorator(PrefabStreams delegate, EventRegistry eventRegistry, String appId) {
        this.delegate = delegate;
        this.eventRegistry = eventRegistry;
        this.appId = appId;
    }

    @Override
    public <K, V extends Keyed<K>> PrefabStream<K, V> from(Class<V> type) {
        eventRegistry.register(appId + "-" + toKebabCase(type.getSimpleName()), type, formatOf(type));
        return new AutoRegisterPrefabStreamTestDecorator<>(delegate.from(type), eventRegistry, this, appId);
    }

    @Override
    public <K, V extends Keyed<K>> PrefabStream<K, V> from(EventType<V> type) {
        register(type);
        return new AutoRegisterPrefabStreamTestDecorator<>(delegate.from(type), eventRegistry, this, appId);
    }

    /**
     * The format that a class declares with {@code @Event}, or JSON for classes that are not events. The harness
     * registers it for the topic of the class, so that events are written and read in the format they declare.
     *
     * @param type the class
     * @return the format class
     */
    static Class<? extends SerializationFormat> formatOf(Class<?> type) {
        return Arrays.stream(type.getAnnotationsByType(Event.class))
                .findFirst()
                .map(EventRegistry::declaredFormat)
                .orElse(JsonFormat.class);
    }

    void register(EventType<?> type) {
        if (eventRegistry.topicsForType(type).isEmpty()) {
            var declaration = be.appify.prefab.core.versioning.EventVersions.declarationFor(type);
            for (var topic : declaration.topic()) {
                eventRegistry.register(topic, type, EventRegistry.declaredFormat(declaration));
            }
        }
    }

    @Override
    public <K, M extends Keyed<K>> PrefabStream<K, M> merge(PrefabStream<K, ? extends M> left,
            PrefabStream<K, ? extends M> right) {
        return new AutoRegisterPrefabStreamTestDecorator<>(delegate.merge(left, right), eventRegistry, this, appId);
    }

    @Override
    public <KS, VS extends Keyed<KS>> Store<KS, VS> createStore(TypeReference<VS> type) {
        if (!(type.type() instanceof java.lang.reflect.ParameterizedType)) {
            var changelog = appId + "-" + toStoreName(type.name()) + "-changelog";
            StreamStates.formatOf(type.rawType()).ifPresentOrElse(
                    format -> eventRegistry.register(changelog, format),
                    () -> eventRegistry.register(changelog, type.rawType(), JsonFormat.class));
        }
        return delegate.createStore(type);
    }

    @Override
    public <KS, S extends Keyed<KS>, K, V extends Keyed<K>> GlobalStore<K, V> globalStore(
            String name, EventType<S> sourceType, TypeReference<V> storeType, Function<S, V> mapper) {
        register(sourceType);
        return track(delegate.globalStore(name, sourceType, storeType, mapper));
    }

    @Override
    public <KS, S extends Keyed<KS>, K, V extends Keyed<K>> GlobalStore<K, V> declareGlobalStore(
            String name, EventType<S> sourceType, TypeReference<V> storeType, GlobalStoreUpdater<KS, S, K, V> updater) {
        register(sourceType);
        return track(delegate.declareGlobalStore(name, sourceType, storeType, updater));
    }

    @Override
    public <KS, S extends Keyed<KS>, VS extends Keyed<KS>> GlobalStore<KS, VS> globalStore(
            String name,
            Class<S> sourceType,
            Class<VS> storeType,
            Function<S, VS> mapper
    ) {
        eventRegistry.register(appId + "-" + toKebabCase(sourceType.getSimpleName()), sourceType, formatOf(sourceType));
        return track(delegate.globalStore(name, sourceType, storeType, mapper));
    }

    @Override
    public <KS, S extends Keyed<KS>, K, V extends Keyed<K>> GlobalStore<K, V> declareGlobalStore(
            String name,
            Class<S> sourceType,
            Class<V> storeType,
            GlobalStoreUpdater<KS, S, K, V> updater
    ) {
        eventRegistry.register(appId + "-" + toKebabCase(sourceType.getSimpleName()), sourceType, formatOf(sourceType));
        return track(delegate.declareGlobalStore(name, sourceType, storeType, updater));
    }

    /** Global stores declared through this decorator. */
    public List<GlobalStore<?, ?>> globalStores() {
        return List.copyOf(globalStores);
    }

    private <K, V> GlobalStore<K, V> track(GlobalStore<K, V> store) {
        globalStores.add(store);
        return store;
    }
}
