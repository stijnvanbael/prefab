package be.appify.prefab.avro.format;

import be.appify.prefab.core.api.PrefabApi;
import be.appify.prefab.core.diagnostics.PrefabConfigurationException;
import be.appify.prefab.core.annotations.PreviousName;
import be.appify.prefab.core.domain.EventType;
import be.appify.prefab.core.domain.TypedEvent;
import be.appify.prefab.core.format.SerializationFormat;
import be.appify.prefab.core.format.Wire;
import be.appify.prefab.core.messaging.EventRegistry;
import be.appify.prefab.core.messaging.UnknownEventTypeException;
import io.confluent.kafka.streams.serdes.avro.GenericAvroDeserializer;
import io.confluent.kafka.streams.serdes.avro.GenericAvroSerializer;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import org.apache.avro.AvroRuntimeException;
import org.apache.avro.Schema;
import org.apache.avro.generic.GenericDatumReader;
import org.apache.avro.generic.GenericDatumWriter;
import org.apache.avro.generic.GenericRecord;
import org.apache.avro.io.DecoderFactory;
import org.apache.avro.io.EncoderFactory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.convert.ConversionService;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * The Avro format.
 *
 * <p>On Kafka a payload is a Confluent-framed Avro datum and its writer schema is resolved through a schema registry,
 * which must be configured with {@code schema.registry.url}; tests can opt into Confluent's in-memory registry with
 * {@value SchemaRegistrySupport#MOCK_SCHEMA_REGISTRY_ENABLED}. On Pub/Sub and SNS/SQS a payload is a bare Avro
 * binary datum (TASK-275 makes it self-describing).
 *
 * <p>The format owns the reader schemas and the converters between events and Avro records. Generated
 * {@link AvroFormatCustomizer}s register them at startup.
 *
 * <p>The runtime is supplied by {@code prefab-avro}; its package remains stable for source compatibility.
 */
@PrefabApi
public final class AvroFormat implements SerializationFormat {
    /** The media type of the format. */
    public static final String CONTENT_TYPE = "avro/binary";

    /**
     * The precision of {@code Instant} values on the wire. They are written as Avro {@code timestamp-millis}, so
     * everything below one millisecond is dropped.
     */
    public static final ChronoUnit TEMPORAL_PRECISION = ChronoUnit.MILLIS;

    private static final Logger log = LoggerFactory.getLogger(AvroFormat.class);

    private final ConversionService conversionService;
    private final Supplier<EventRegistry> eventRegistry;
    private final JsonMapper treeMapper = JsonMapper.builder().build();
    private final Map<Object, Schema> readerSchemas = new ConcurrentHashMap<>();
    private final Map<EventType<?>, Function<Object, GenericRecord>> writers = new ConcurrentHashMap<>();
    private final Map<EventType<?>, Function<GenericRecord, ?>> readers = new ConcurrentHashMap<>();
    private final Map<Wire, KafkaCodec> kafkaCodecs = new ConcurrentHashMap<>();

    /**
     * Constructs the format.
     *
     * @param conversionService converts events to and from Avro records
     * @param eventRegistry     the event registry, resolved lazily because registrars populate it at startup
     */
    public AvroFormat(ConversionService conversionService, Supplier<EventRegistry> eventRegistry) {
        this.conversionService = conversionService;
        this.eventRegistry = eventRegistry;
    }

    /**
     * Constructs the format for an event registry that already exists.
     *
     * @param conversionService converts events to and from Avro records
     * @param eventRegistry     the event registry
     */
    public AvroFormat(ConversionService conversionService, EventRegistry eventRegistry) {
        this(conversionService, () -> eventRegistry);
    }

    /**
     * Registers the reader schema of an event class. Kafka consumers resolve the schema a message was written with
     * against it, so defaults, aliases and type promotion apply. Schemas that are not records (unions) are ignored.
     *
     * @param type   the event class
     * @param schema the reader schema
     */
    public void registerReaderSchema(Class<?> type, Schema schema) {
        if (schema.getType() == Schema.Type.RECORD) {
            readerSchemas.put(type, schema);
        }
    }

    /**
     * Registers the reader schema of a concrete event binding.
     *
     * @param type   the binding
     * @param schema the reader schema
     */
    public void registerReaderSchema(EventType<?> type, Schema schema) {
        readerSchemas.put(type, schema);
    }

    /**
     * Looks up the reader schema of an event class.
     *
     * @param type the event class
     * @return the schema, if registered
     */
    public Optional<Schema> readerSchemaFor(Class<?> type) {
        return Optional.ofNullable(readerSchemas.get(type));
    }

    /**
     * Looks up the reader schema of a concrete event binding.
     *
     * @param type the binding
     * @return the schema, if registered
     */
    public Optional<Schema> readerSchemaFor(EventType<?> type) {
        return Optional.ofNullable(readerSchemas.get(type));
    }

    /**
     * Registers converters under the full binding, avoiding Spring's erased converter lookup.
     *
     * @param type   the concrete binding
     * @param writer converts the payload to a record
     * @param reader converts a record to the payload
     * @param <E>    the payload type
     */
    @SuppressWarnings("unchecked")
    public <E> void registerConverters(EventType<E> type, Function<E, GenericRecord> writer,
            Function<GenericRecord, E> reader) {
        writers.put(type, value -> writer.apply((E) value));
        readers.put(type, reader);
    }

    /**
     * Converts a typed publication to its Avro record.
     *
     * @param event the publication
     * @return the record
     */
    public GenericRecord toAvro(TypedEvent<?> event) {
        var writer = writers.get(event.type());
        if (writer == null) {
            throw new IllegalArgumentException("No Avro writer registered for " + event.type());
        }
        return writer.apply(event.value());
    }

    /**
     * Converts a record to the payload of a concrete binding.
     *
     * @param type   the binding
     * @param record the record
     * @param <E>    the payload type
     * @return the payload
     */
    @SuppressWarnings("unchecked")
    public <E> E fromAvro(EventType<E> type, GenericRecord record) {
        var reader = readers.get(type);
        if (reader == null) {
            throw new IllegalArgumentException("No Avro reader registered for " + type);
        }
        return (E) reader.apply(record);
    }

    @Override
    public String contentType() {
        return CONTENT_TYPE;
    }

    @Override
    public boolean binary() {
        return true;
    }

    @Override
    public ChronoUnit temporalPrecision() {
        return TEMPORAL_PRECISION;
    }

    @Override
    public void prepare(Wire wire) {
        if (onKafka(wire) && !avroTopics().isEmpty()) {
            kafkaCodec(wire);
        }
    }

    @Override
    public Encoded encode(EncodeContext context) {
        var record = toRecord(context.publication());
        if (onKafka(context.wire())) {
            return Encoded.of(kafkaCodec(context.wire()).serializer(false).serialize(context.topic(), record));
        }
        return Encoded.of(writeBinary(record));
    }

    @Override
    public Payload read(DecodeContext context) {
        if (onKafka(context.wire())) {
            return readKafka(context);
        }
        return new BareBinaryPayload(context);
    }

    @Override
    public byte[] encodeKey(EncodeKeyContext context) {
        requireKafka(context.wire());
        return kafkaCodec(context.wire()).serializer(true).serialize(context.topic(), toKeyRecord(context.key()));
    }

    @Override
    @SuppressWarnings("unchecked")
    public <K> K decodeKey(DecodeKeyContext<K> context) {
        requireKafka(context.wire());
        var keyType = context.keyType();
        var record = kafkaCodec(context.wire()).deserializer(true).deserialize(context.topic(), context.bytes());
        if (record == null) {
            return null;
        }
        if (conversionService != null && conversionService.canConvert(record.getClass(), keyType)) {
            var converted = conversionService.convert(record, keyType);
            if (converted != null) {
                return converted;
            }
        }
        return AvroKeyRecordMapper.fromGenericRecord(record, keyType);
    }

    private static boolean onKafka(Wire wire) {
        return Wire.Transport.KAFKA.equals(wire.transport());
    }

    private static void requireKafka(Wire wire) {
        if (!onKafka(wire)) {
            throw new UnsupportedOperationException("Avro keys are only supported on Kafka, not on " + wire.transport());
        }
    }

    private GenericRecord toKeyRecord(Object key) {
        if (key instanceof GenericRecord record) {
            return record;
        }
        if (conversionService != null && conversionService.canConvert(key.getClass(), GenericRecord.class)) {
            var converted = conversionService.convert(key, GenericRecord.class);
            if (converted != null) {
                return converted;
            }
        }
        return AvroKeyRecordMapper.toGenericRecord(key);
    }

    private GenericRecord toRecord(Object publication) {
        if (publication instanceof TypedEvent<?> typed) {
            return toAvro(typed);
        }
        if (publication instanceof GenericRecord record) {
            return record;
        }
        var record = conversionService.convert(publication, GenericRecord.class);
        return java.util.Objects.requireNonNull(record, "Cannot convert " + publication + " to an Avro record");
    }

    private Payload readKafka(DecodeContext context) {
        var record = kafkaCodec(context.wire()).deserializer(false).deserialize(context.topic(), context.payload());
        return switch (context.target()) {
            case Target.ForBinding binding -> new BoundRecord(binding, record, bindingValue(binding, record));
            case Target.ForClass forClass -> {
                var resolved = typeNameMatchesSchema(forClass.type(), record.getSchema().getName())
                        ? forClass.type()
                        : resolveTargetClass(context.topic(), record.getSchema().getName(),
                        record.getSchema().getFullName());
                yield new ClassRecord(Target.of(resolved), record);
            }
        };
    }

    private Object bindingValue(Target.ForBinding target, GenericRecord record) {
        var reader = readerSchemaFor(target.binding()).orElseThrow(
                () -> new IllegalArgumentException("No Avro reader schema registered for " + target.binding()));
        return fromAvro(target.binding(), resolve(reader, record));
    }

    private static GenericRecord resolve(Schema reader, GenericRecord record) {
        if (reader.equals(record.getSchema())) {
            return record;
        }
        try {
            return resolveWriterToReader(record, reader);
        } catch (IOException | AvroRuntimeException e) {
            throw new IllegalArgumentException("Cannot resolve concrete Avro schema against " + reader.getFullName(), e);
        }
    }

    /**
     * Applies Avro's reader/writer schema resolution so that defaults, aliases and type promotion declared on the
     * reader schema of the event type apply to messages written with another version of the schema. A message that
     * cannot be resolved is converted as written.
     */
    private GenericRecord resolveLenient(Class<?> targetClass, GenericRecord record) {
        var readerSchema = readerSchemaFor(targetClass).orElse(null);
        if (readerSchema == null || readerSchema.equals(record.getSchema())) {
            return record;
        }
        try {
            return resolveWriterToReader(record, readerSchema);
        } catch (IOException | AvroRuntimeException e) {
            log.warn("Schema [{}] could not be resolved against the schema of {}; converting the message as written",
                    record.getSchema().getFullName(), targetClass.getName(), e);
            return record;
        }
    }

    private static GenericRecord resolveWriterToReader(GenericRecord record, Schema reader) throws IOException {
        var output = new ByteArrayOutputStream();
        var encoder = EncoderFactory.get().binaryEncoder(output, null);
        new GenericDatumWriter<GenericRecord>(record.getSchema()).write(record, encoder);
        encoder.flush();
        var decoder = DecoderFactory.get().binaryDecoder(output.toByteArray(), null);
        return new GenericDatumReader<GenericRecord>(record.getSchema(), reader).read(null, decoder);
    }

    private Class<?> resolveTargetClass(String topic, String schemaName, String schemaFullName) {
        var registeredTypes = eventRegistry.get().registeredTypesForTopic(topic);
        var candidates = matching(registeredTypes, type -> typeNameMatchesSchema(type, schemaName));
        if (candidates.isEmpty()) {
            candidates = matching(registeredTypes, type -> previousNameMatchesSchema(type, schemaName, schemaFullName));
        }
        if (candidates.isEmpty()) {
            throw new UnknownEventTypeException(schemaFullName);
        }
        if (candidates.size() > 1) {
            throw new IllegalArgumentException("Multiple event types registered for schema "
                    + schemaFullName + " on topic " + topic + ": " + candidates);
        }
        return candidates.getFirst();
    }

    private static List<Class<?>> matching(Collection<Class<?>> types, Predicate<Class<?>> predicate) {
        return types.stream().filter(predicate).toList();
    }

    private static boolean typeNameMatchesSchema(Class<?> type, String schemaName) {
        return type.getName().endsWith("." + schemaName.replace('_', '$'));
    }

    private boolean previousNameMatchesSchema(Class<?> type, String schemaName, String schemaFullName) {
        var previousNames = Arrays.stream(type.getAnnotationsByType(PreviousName.class))
                .flatMap(annotation -> Arrays.stream(annotation.value()))
                .toList();
        var readerAliases = readerSchemaFor(type).map(Schema::getAliases).orElseGet(Set::of);
        var declaredAlias = eventRegistry.get().typeByClassName(schemaFullName).filter(type::equals).isPresent();
        return previousNames.stream().anyMatch(name -> name.equals(schemaFullName) || name.equals(schemaName))
                || readerAliases.contains(schemaFullName) || declaredAlias;
    }

    private static byte[] writeBinary(GenericRecord record) {
        var outputStream = new ByteArrayOutputStream();
        var encoder = EncoderFactory.get().binaryEncoder(outputStream, null);
        try {
            var writer = new GenericDatumWriter<GenericRecord>(record.getSchema());
            writer.write(record, encoder);
            encoder.flush();
            return outputStream.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException("Failed to serialize object to Avro", e);
        }
    }

    private KafkaCodec kafkaCodec(Wire wire) {
        return kafkaCodecs.computeIfAbsent(wire, ignored -> new KafkaCodec(clientProperties(wire.clientProperties())));
    }

    /**
     * Returns Kafka client properties that are safe to use for Avro serialization and deserialization.
     *
     * <p>If no topic uses Avro, the input properties are returned unchanged. Otherwise
     * {@value SchemaRegistrySupport#SCHEMA_REGISTRY_URL} is required, unless the caller has explicitly opted
     * into the in-memory mock registry with {@value SchemaRegistrySupport#MOCK_SCHEMA_REGISTRY_ENABLED}.
     *
     * @param kafkaClientProperties the Kafka client properties to validate
     * @return validated properties, with the mock URL injected only after explicit opt-in
     * @throws PrefabConfigurationException if Avro is used without a schema registry
     */
    public Map<String, Object> clientProperties(Map<String, Object> kafkaClientProperties) {
        var properties = new HashMap<>(kafkaClientProperties);
        if (avroTopics().isEmpty()) {
            return properties;
        }
        var url = properties.get(SchemaRegistrySupport.SCHEMA_REGISTRY_URL);
        if (url != null && !url.toString().isBlank()) {
            return properties;
        }
        var mock = properties.get(SchemaRegistrySupport.MOCK_SCHEMA_REGISTRY_ENABLED);
        if (mock != null && Boolean.parseBoolean(mock.toString())) {
            properties.put(SchemaRegistrySupport.SCHEMA_REGISTRY_URL,
                    SchemaRegistrySupport.MOCK_SCHEMA_REGISTRY_URL);
            return properties;
        }
        throw new PrefabConfigurationException(
                "Missing Kafka property '%s' for AVRO event serialization. Affected registrations: %s"
                        .formatted(SchemaRegistrySupport.SCHEMA_REGISTRY_URL, describeAffectedRegistrations()),
                "Configure a real schema registry URL (spring.kafka.properties.%s) before starting the application. "
                        .formatted(SchemaRegistrySupport.SCHEMA_REGISTRY_URL)
                        + "For tests only, explicitly opt into the in-memory mock registry with "
                        + "'spring.kafka.properties.%s=true' (or the producer/consumer/streams-scoped equivalent)."
                        .formatted(SchemaRegistrySupport.MOCK_SCHEMA_REGISTRY_ENABLED));
    }

    private Set<String> avroTopics() {
        var registry = eventRegistry.get();
        return registry == null ? Set.of() : registry.topicsWithFormat(AvroFormat.class);
    }

    private String describeAffectedRegistrations() {
        var registry = eventRegistry.get();
        return avroTopics().stream()
                .sorted()
                .map(topic -> {
                    var registeredTypes = registry.registeredTypesForTopic(topic).stream()
                            .map(Class::getName)
                            .sorted()
                            .collect(Collectors.joining(", "));
                    return registeredTypes.isBlank() ? topic : "%s [%s]".formatted(topic, registeredTypes);
                })
                .collect(Collectors.joining("; "));
    }

    /** The Confluent serializers and deserializers of one Kafka wire. */
    private static final class KafkaCodec {
        private final GenericAvroSerializer valueSerializer = new GenericAvroSerializer();
        private final GenericAvroSerializer keySerializer = new GenericAvroSerializer();
        private final GenericAvroDeserializer valueDeserializer = new GenericAvroDeserializer();
        private final GenericAvroDeserializer keyDeserializer = new GenericAvroDeserializer();

        KafkaCodec(Map<String, Object> properties) {
            valueSerializer.configure(properties, false);
            keySerializer.configure(properties, true);
            valueDeserializer.configure(properties, false);
            keyDeserializer.configure(properties, true);
        }

        GenericAvroSerializer serializer(boolean key) {
            return key ? keySerializer : valueSerializer;
        }

        GenericAvroDeserializer deserializer(boolean key) {
            return key ? keyDeserializer : valueDeserializer;
        }
    }

    private final class ClassRecord implements Payload {
        private final Target target;
        private final GenericRecord record;

        ClassRecord(Target target, GenericRecord record) {
            this.target = target;
            this.record = record;
        }

        @Override
        public Target target() {
            return target;
        }

        @Override
        public Object value() {
            var type = target.type();
            if (!conversionService.canConvert(GenericRecord.class, type)) {
                throw new IllegalArgumentException("No converter registered for GenericRecord to " + type);
            }
            return conversionService.convert(resolveLenient(type, record), type);
        }

        @Override
        public JsonNode tree() {
            return AvroTrees.toTree(record, treeMapper);
        }
    }

    private final class BoundRecord implements Payload {
        private final Target.ForBinding target;
        private final GenericRecord record;
        private final Object value;

        BoundRecord(Target.ForBinding target, GenericRecord record, Object value) {
            this.target = target;
            this.record = record;
            this.value = value;
        }

        @Override
        public Target target() {
            return target;
        }

        @Override
        public Object value() {
            return value;
        }

        @Override
        public JsonNode tree() {
            return AvroTrees.toTree(record, treeMapper);
        }
    }

    /** A bare binary datum, as written on Pub/Sub and SNS/SQS. */
    private final class BareBinaryPayload implements Payload {
        private final DecodeContext context;

        BareBinaryPayload(DecodeContext context) {
            this.context = context;
        }

        @Override
        public Target target() {
            return context.target();
        }

        @Override
        public Object value() {
            return switch (context.target()) {
                case Target.ForBinding binding -> readConcrete(binding.binding());
                case Target.ForClass forClass -> conversionService.convert(readBinary(forClass.type()),
                        forClass.type());
            };
        }

        @Override
        public JsonNode tree() {
            if (context.target() instanceof Target.ForBinding binding) {
                throw new IllegalArgumentException("Avro migration on %s requires a writer schema (TASK-275): %s"
                        .formatted(context.wire().transport(), binding.binding()));
            }
            return AvroTrees.toTree(readBinary(context.target().type()), treeMapper);
        }

        /**
         * A bare datum carries no writer schema. The reader schema of the class stands in for it, which is exact for
         * state that is read back with the version of the event that wrote it; without one the datum cannot be read.
         */
        private GenericRecord readBinary(Class<?> type) {
            var schema = readerSchemaFor(type).orElseThrow(() -> new IllegalArgumentException(
                    "Avro payload of %s on %s has no writer schema and no reader schema is registered (TASK-275)"
                            .formatted(type.getName(), context.wire().transport())));
            var decoder = DecoderFactory.get().binaryDecoder(context.payload(), null);
            try {
                return new GenericDatumReader<GenericRecord>(schema).read(null, decoder);
            } catch (IOException e) {
                throw new IllegalStateException("Failed to deserialize data from Avro", e);
            }
        }

        private Object readConcrete(EventType<?> type) {
            var schema = readerSchemaFor(type).orElseThrow(
                    () -> new IllegalArgumentException("No Avro schema registered for " + type));
            try {
                var decoder = DecoderFactory.get().binaryDecoder(context.payload(), null);
                var record = new GenericDatumReader<GenericRecord>(schema).read(null, decoder);
                return fromAvro(type, record);
            } catch (IOException e) {
                throw new IllegalArgumentException("Failed to read concrete Avro payload for " + type, e);
            }
        }
    }
}
