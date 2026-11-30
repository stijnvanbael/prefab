package be.appify.prefab.streams.kafka.testing;

import be.appify.prefab.avro.format.AvroFormat;
import be.appify.prefab.core.format.JsonFormat;
import be.appify.prefab.core.format.SerializationFormat;
import be.appify.prefab.core.format.SerializationFormats;
import be.appify.prefab.core.versioning.EventMigrator;
import be.appify.prefab.core.kafka.DynamicDeserializer;
import be.appify.prefab.core.kafka.DynamicSerializer;
import be.appify.prefab.core.kafka.EventRegistry;
import be.appify.prefab.core.kafka.KafkaSchemaRegistrySupport;
import be.appify.prefab.streams.PrefabStreams;
import be.appify.prefab.streams.kafka.KafkaPrefabStreams;
import be.appify.prefab.streams.kafka.KafkaStateStoreAccess;
import be.appify.prefab.streams.kafka.KafkaTopicResolver;
import be.appify.prefab.streams.testing.TopologySession;
import be.appify.prefab.streams.testing.TopologyTestHarness;
import be.appify.prefab.streams.tracing.TracingConfig;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Properties;
import java.util.ServiceLoader;
import org.apache.kafka.streams.StreamsBuilder;
import org.apache.kafka.streams.StreamsConfig;
import org.apache.kafka.streams.TopologyTestDriver;
import org.springframework.boot.kafka.autoconfigure.KafkaProperties;
import org.springframework.core.convert.support.DefaultConversionService;
import tools.jackson.databind.json.JsonMapper;

/**
 * Runs topologies in-process with Kafka Streams' {@link TopologyTestDriver}. Besides JSON and Avro it knows every
 * {@link SerializationFormat} that is listed in {@code META-INF/services/be.appify.prefab.core.format.SerializationFormat}
 * (public class with a no-argument constructor).
 */
public final class KafkaTopologyTestHarness implements TopologyTestHarness {
    private final EventRegistry eventRegistry = new EventRegistry();
    private final StreamsBuilder streamsBuilder = new StreamsBuilder();
    private final DynamicSerializer serializer;
    private final DynamicDeserializer deserializer;
    private final AutoRegisterPrefabStreamsTestDecorator streams;
    private final String appId;
    private final boolean tracing;

    /**
     * Constructs a new KafkaTopologyTestHarness.
     *
     * @param appId the application id, used to derive topic names
     */
    public KafkaTopologyTestHarness(String appId) {
        this(appId, false);
    }

    /**
     * Constructs a new KafkaTopologyTestHarness.
     *
     * @param appId   the application id, used to derive topic names
     * @param tracing whether message and correlation IDs are tracked
     */
    public KafkaTopologyTestHarness(String appId, boolean tracing) {
        this(appId, tracing, ServiceLoader.load(SerializationFormat.class).stream()
                .map(ServiceLoader.Provider::get)
                .toList());
    }

    /**
     * Constructs a new KafkaTopologyTestHarness that also knows the given formats, next to JSON and Avro. Events are
     * written and read in the format they declare with {@code @Event(format = ...)}.
     *
     * @param appId   the application id, used to derive topic names
     * @param tracing whether message and correlation IDs are tracked
     * @param formats extra formats, such as a format that an application defines itself
     */
    public KafkaTopologyTestHarness(String appId, boolean tracing, Collection<? extends SerializationFormat> formats) {
        this.appId = appId;
        this.tracing = tracing;
        var conversionService = new DefaultConversionService();
        var kafkaProperties = new KafkaProperties();
        KafkaSchemaRegistrySupport.enableMockSchemaRegistry(kafkaProperties);
        var all = new ArrayList<SerializationFormat>(
                List.of(new JsonFormat(), new AvroFormat(conversionService, eventRegistry)));
        formats.stream()
                .filter(format -> all.stream().noneMatch(known -> known.getClass().equals(format.getClass())))
                .forEach(all::add);
        var serializationFormats = new SerializationFormats(all);
        serializer = new DynamicSerializer(kafkaProperties, serializationFormats, eventRegistry);
        deserializer = new DynamicDeserializer(
                kafkaProperties, serializationFormats, eventRegistry, EventMigrator.none());
        streams = new AutoRegisterPrefabStreamsTestDecorator(
                new KafkaPrefabStreams(
                        streamsBuilder,
                        new KafkaTopicResolver(eventRegistry),
                        serializer,
                        deserializer,
                        JsonMapper.builder().findAndAddModules().build(),
                        conversionService,
                        kafkaProperties.buildProducerProperties(),
                        tracing ? TracingConfig.withTracing() : TracingConfig.disabled()),
                eventRegistry,
                appId);
    }

    @Override
    public PrefabStreams streams() {
        return streams;
    }

    @Override
    public TopologySession start() {
        var properties = new Properties();
        properties.put(StreamsConfig.APPLICATION_ID_CONFIG, appId);
        properties.put(StreamsConfig.BOOTSTRAP_SERVERS_CONFIG, "dummy:9092");
        var topology = streamsBuilder.build();
        var driver = new TopologyTestDriver(topology, properties);
        streams.globalStores().stream()
                .filter(KafkaStateStoreAccess.class::isInstance)
                .map(KafkaStateStoreAccess.class::cast)
                .forEach(store -> store.attach(driver.getKeyValueStore(store.storeName())));
        return new KafkaTopologySession(topology, driver, eventRegistry, serializer, deserializer);
    }

    /** Registers {@link KafkaTopologyTestHarness} as the harness for Kafka Streams. */
    public static final class Factory implements TopologyTestHarness.Factory {
        @Override
        public String backendName() {
            return "kafka";
        }

        @Override
        public TopologyTestHarness create(String appId, boolean tracing) {
            return new KafkaTopologyTestHarness(appId, tracing);
        }
    }
}
