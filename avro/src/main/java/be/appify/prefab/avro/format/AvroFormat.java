package be.appify.prefab.avro.format;

import be.appify.prefab.core.annotations.PreviousName;
import be.appify.prefab.core.api.PrefabApi;
import be.appify.prefab.core.diagnostics.PrefabConfigurationException;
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
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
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
import org.apache.avro.SchemaNormalization;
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
 * {@value SchemaRegistrySupport#MOCK_SCHEMA_REGISTRY_ENABLED}. On Pub/Sub and SNS/SQS a payload is an Avro
 * <a href="https://avro.apache.org/docs/current/specification/#single-object-encoding">single-object</a> message: the
 * marker {@code C3 01}, the CRC-64-AVRO fingerprint of the writer schema and the binary datum. The consumer recovers
 * the writer schema from the fingerprint and resolves it against the reader schema of the event, exactly as it does
 * on Kafka. The writer schemas it knows are the reader schemas of the events it consumes, plus the ones registered
 * with {@link #registerWriterSchema(Schema)}, which is how it reads messages written with an older version.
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

    /**
     * The format metadata entry (a Pub/Sub attribute or SNS message attribute) that marks a single-object payload.
     * Payloads that were published before this encoding existed carry no such entry and are bare binary datums.
     */
    public static final String ENCODING_HEADER = "prefab-avro-encoding";

    /** The value of {@link #ENCODING_HEADER} for Avro single-object encoding. */
    public static final String SINGLE_OBJECT_ENCODING = "single-object";

    private static final byte[] SINGLE_OBJECT_MARKER = {(byte) 0xC3, (byte) 0x01};
    private static final int FINGERPRINT_LENGTH = Long.BYTES;
    private static final int SINGLE_OBJECT_HEADER_LENGTH = SINGLE_OBJECT_MARKER.length + FINGERPRINT_LENGTH;

    private static final Logger log = LoggerFactory.getLogger(AvroFormat.class);

    private final ConversionService conversionService;
    private final Supplier<EventRegistry> eventRegistry;
    private final JsonMapper treeMapper = JsonMapper.builder().build();
    private final Map<Object, Schema> readerSchemas = new ConcurrentHashMap<>();
    private final Map<Long, Schema> writerSchemas = new ConcurrentHashMap<>();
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
            registerWriterSchema(schema);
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
        registerWriterSchema(schema);
    }

    /**
     * Registers a schema that messages on Pub/Sub and SNS/SQS may have been written with. The reader schemas of the
     * events are registered automatically, so this is only needed for older versions of an event that consumers must
     * still read, for example the AVSC file of the previous version. The schema is found by its CRC-64-AVRO
     * fingerprint, which ignores defaults, aliases and documentation.
     *
     * <p>The fingerprint also ignores logical types, so two versions that differ only in a logical type (a decimal
     * with another scale, for example) cannot be told apart on the wire. Registering the second one fails instead of
     * silently decoding values with the wrong scale.
     *
     * @param schema a record schema that an event was published with
     * @throws IllegalArgumentException if another registered schema has the same fingerprint but other logical types
     */
    public void registerWriterSchema(Schema schema) {
        if (schema.getType() != Schema.Type.RECORD) {
            return;
        }
        var fingerprint = SchemaNormalization.parsingFingerprint64(schema);
        var known = writerSchemas.putIfAbsent(fingerprint, schema);
        if (known != null && !logicalTypes(known).equals(logicalTypes(schema))) {
            throw new IllegalArgumentException(("Avro schema %s is ambiguous: it has the fingerprint %d of another "
                    + "registered version and differs from it only in logical types, which the fingerprint does not "
                    + "cover, so a consumer could not tell the versions apart on Pub/Sub and SNS/SQS")
                    .formatted(schema.getFullName(), fingerprint));
        }
    }

    private static String logicalTypes(Schema schema) {
        var identity = new StringBuilder();
        collectLogicalTypes(schema, identity, new HashSet<>());
        return identity.toString();
    }

    private static void collectLogicalTypes(Schema schema, StringBuilder identity, Set<String> visited) {
        for (var property : List.of("logicalType", "precision", "scale")) {
            identity.append(schema.getObjectProp(property)).append('|');
        }
        switch (schema.getType()) {
            case RECORD -> {
                if (visited.add(schema.getFullName())) {
                    schema.getFields().forEach(field -> collectLogicalTypes(field.schema(), identity, visited));
                }
            }
            case ARRAY -> collectLogicalTypes(schema.getElementType(), identity, visited);
            case MAP -> collectLogicalTypes(schema.getValueType(), identity, visited);
            case UNION -> schema.getTypes().forEach(type -> collectLogicalTypes(type, identity, visited));
            default -> {
            }
        }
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
        if (singleObject(context.wire())) {
            return new Encoded(writeSingleObject(record), Map.of(ENCODING_HEADER, SINGLE_OBJECT_ENCODING));
        }
        return Encoded.of(writeBinary(record));
    }

    @Override
    public Payload read(DecodeContext context) {
        if (onKafka(context.wire())) {
            return readKafka(context);
        }
        if (singleObject(context.wire())) {
            if (isSingleObject(context)) {
                return readRecord(context, readSingleObject(context));
            }
            return new BareBinaryPayload(context, hasMarker(context.payload()));
        }
        return new BareBinaryPayload(context, false);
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

    private static boolean singleObject(Wire wire) {
        return Wire.Transport.PUB_SUB.equals(wire.transport()) || Wire.Transport.SNS_SQS.equals(wire.transport());
    }

    /**
     * A payload is single-object when its attribute says so, or when it carries the marker followed by the fingerprint
     * of a schema this format knows. The second check keeps payloads readable when a transport drops the attribute;
     * a bare datum that happens to match both is practically impossible.
     */
    private boolean isSingleObject(DecodeContext context) {
        if (SINGLE_OBJECT_ENCODING.equals(context.metadata().get(ENCODING_HEADER))) {
            return true;
        }
        var payload = context.payload();
        return hasMarker(payload) && writerSchemas.containsKey(fingerprintOf(payload));
    }

    private static boolean hasMarker(byte[] payload) {
        return payload.length >= SINGLE_OBJECT_HEADER_LENGTH && payload[0] == SINGLE_OBJECT_MARKER[0]
                && payload[1] == SINGLE_OBJECT_MARKER[1];
    }

    private static long fingerprintOf(byte[] payload) {
        return ByteBuffer.wrap(payload, SINGLE_OBJECT_MARKER.length, FINGERPRINT_LENGTH)
                .order(ByteOrder.LITTLE_ENDIAN).getLong();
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
        return readRecord(context, record);
    }

    private Payload readRecord(DecodeContext context, GenericRecord record) {
        return switch (context.target()) {
            case Target.ForBinding binding -> new BoundRecord(binding, record);
            case Target.ForClass forClass -> {
                var resolved = isSchemaOf(forClass.type(), record.getSchema())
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

    /** Whether the writer schema is the schema of the class: by its simple name, or by the name of its reader schema. */
    private boolean isSchemaOf(Class<?> type, Schema writer) {
        return typeNameMatchesSchema(type, writer.getName())
                || readerSchemaFor(type).map(reader -> reader.getFullName().equals(writer.getFullName())).orElse(false);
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

    private static byte[] writeSingleObject(GenericRecord record) {
        var datum = writeBinary(record);
        return ByteBuffer.allocate(SINGLE_OBJECT_HEADER_LENGTH + datum.length)
                .order(ByteOrder.LITTLE_ENDIAN)
                .put(SINGLE_OBJECT_MARKER)
                .putLong(SchemaNormalization.parsingFingerprint64(record.getSchema()))
                .put(datum)
                .array();
    }

    /** Reads a datum as it was written, with the schema that its fingerprint identifies. */
    private GenericRecord readSingleObject(DecodeContext context) {
        var payload = context.payload();
        if (!hasMarker(payload)) {
            throw new IllegalArgumentException(
                    "Avro payload on %s is marked %s=%s but does not start with the single-object marker"
                            .formatted(context.wire().transport(), ENCODING_HEADER, SINGLE_OBJECT_ENCODING));
        }
        var fingerprint = fingerprintOf(payload);
        var writer = writerSchemas.get(fingerprint);
        if (writer == null) {
            throw new IllegalArgumentException(("The writer schema with fingerprint %d of an Avro payload on %s is "
                    + "unknown. Register the schema of the version that published it with "
                    + "AvroFormat.registerWriterSchema (an AvroFormatCustomizer does this at startup).")
                    .formatted(fingerprint, context.wire().transport()));
        }
        var decoder = DecoderFactory.get().binaryDecoder(payload, SINGLE_OBJECT_HEADER_LENGTH,
                payload.length - SINGLE_OBJECT_HEADER_LENGTH, null);
        try {
            return new GenericDatumReader<GenericRecord>(writer).read(null, decoder);
        } catch (IOException | AvroRuntimeException e) {
            throw new IllegalArgumentException("Failed to read Avro single-object payload with schema "
                    + writer.getFullName(), e);
        }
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
     * @return validated properties; explicit mock opt-in overrides any configured URL
     * @throws PrefabConfigurationException if Avro is used without a schema registry
     */
    public Map<String, Object> clientProperties(Map<String, Object> kafkaClientProperties) {
        if (avroTopics().isEmpty()) {
            return new HashMap<>(kafkaClientProperties);
        }
        try {
            return SchemaRegistrySupport.resolve(kafkaClientProperties);
        } catch (PrefabConfigurationException cause) {
            var exception = new PrefabConfigurationException(
                    cause.description() + " Affected registrations: " + describeAffectedRegistrations(), cause.action());
            exception.initCause(cause);
            throw exception;
        }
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

        BoundRecord(Target.ForBinding target, GenericRecord record) {
            this.target = target;
            this.record = record;
        }

        @Override
        public Target target() {
            return target;
        }

        /** Bound on demand: an event migration reads {@link #tree()} instead, which the reader schema may not fit. */
        @Override
        public Object value() {
            return bindingValue(target, record);
        }

        @Override
        public JsonNode tree() {
            return AvroTrees.toTree(record, treeMapper);
        }
    }

    /**
     * A bare binary datum, as Pub/Sub and SNS/SQS published before single-object encoding, and as state stores
     * still keep it.
     */
    private final class BareBinaryPayload implements Payload {
        private final DecodeContext context;
        private final boolean markerSeen;

        /**
         * @param context    the payload
         * @param markerSeen whether the bytes start with the single-object marker although nothing says the payload
         *                   is one and its fingerprint is unknown; a bare datum is then only accepted when it
         *                   consumes every byte, and a failure names the likelier cause
         */
        BareBinaryPayload(DecodeContext context, boolean markerSeen) {
            this.context = context;
            this.markerSeen = markerSeen;
        }

        @Override
        public Target target() {
            return context.target();
        }

        @Override
        public Object value() {
            try {
                return switch (context.target()) {
                    case Target.ForBinding binding -> readConcrete(binding.binding());
                    case Target.ForClass forClass -> conversionService.convert(readBinary(forClass.type()),
                            forClass.type());
                };
            } catch (RuntimeException e) {
                throw unknownWriterSchema(e);
            }
        }

        private RuntimeException unknownWriterSchema(RuntimeException cause) {
            if (!markerSeen) {
                return cause;
            }
            return new IllegalArgumentException(("The Avro payload on %s starts with the single-object marker but its "
                    + "writer schema with fingerprint %d is unknown, and it is not a bare datum either. Register the "
                    + "schema of the version that published it with AvroFormat.registerWriterSchema.")
                    .formatted(context.wire().transport(), fingerprintOf(context.payload())), cause);
        }

        @Override
        public JsonNode tree() {
            if (context.target() instanceof Target.ForBinding binding) {
                throw new IllegalArgumentException(
                        "Avro migration of a bare payload on %s requires a writer schema: %s"
                                .formatted(context.wire().transport(), binding.binding()));
            }
            try {
                return AvroTrees.toTree(readBinary(context.target().type()), treeMapper);
            } catch (RuntimeException e) {
                throw unknownWriterSchema(e);
            }
        }

        /**
         * A bare datum carries no writer schema. The reader schema of the class stands in for it, which is exact for
         * state that is read back with the version of the event that wrote it; without one the datum cannot be read.
         */
        private GenericRecord readBinary(Class<?> type) {
            var schema = readerSchemaFor(type).orElseThrow(() -> new IllegalArgumentException(
                    "Avro payload of %s on %s has no writer schema and no reader schema is registered"
                            .formatted(type.getName(), context.wire().transport())));
            var decoder = DecoderFactory.get().binaryDecoder(context.payload(), null);
            try {
                var record = new GenericDatumReader<GenericRecord>(schema).read(null, decoder);
                if (markerSeen && !decoder.isEnd()) {
                    throw new IllegalStateException("The bare Avro datum does not consume the whole payload");
                }
                return record;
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
                if (markerSeen && !decoder.isEnd()) {
                    throw new IllegalStateException("The bare Avro datum does not consume the whole payload");
                }
                return fromAvro(type, record);
            } catch (IOException e) {
                throw new IllegalArgumentException("Failed to read concrete Avro payload for " + type, e);
            }
        }
    }
}
