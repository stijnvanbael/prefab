package be.appify.prefab.kafka;

import be.appify.prefab.avro.format.SchemaRegistrySupport;
import be.appify.prefab.core.format.JsonFormat;
import be.appify.prefab.core.logging.LogCapture;
import be.appify.prefab.avro.format.AvroFormat;
import be.appify.prefab.core.format.SerializationFormats;
import be.appify.prefab.core.versioning.EventMigrator;
import be.appify.prefab.core.annotations.PreviousName;
import be.appify.prefab.core.messaging.EventRegistry;
import be.appify.prefab.core.messaging.UnknownEventTypeException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.apache.avro.Schema;
import org.apache.avro.generic.GenericData;
import org.apache.avro.generic.GenericRecord;
import org.junit.jupiter.api.Test;
import org.springframework.boot.kafka.autoconfigure.KafkaProperties;
import org.springframework.core.convert.support.GenericConversionService;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DynamicDeserializerTest {

    @Test
    void avroToEventDoesNotRequireJsonTypeAllowlist() {
        var conversionService = new GenericConversionService();
        conversionService.addConverter(GenericRecord.class, AvroEvent.class,
                source -> new AvroEvent(source.get("value").toString()));

        var eventRegistry = new EventRegistry();
        eventRegistry.register("avro-topic", AvroEvent.class, AvroFormat.class);
        var deserializer = createDeserializer(conversionService, eventRegistry);
        var genericRecord = recordWithSchema("different.namespace", "DynamicDeserializerTest_AvroEvent", "allowed");

        var event = invokeToEvent(deserializer, genericRecord);

        assertInstanceOf(AvroEvent.class, event);
        assertEquals("allowed", ((AvroEvent) event).value());
    }

    @Test
    void avroToEventThrowsUnknownEventTypeExceptionForUnregisteredSchema() {
        var eventRegistry = new EventRegistry();
        eventRegistry.register("avro-topic", AvroEvent.class, AvroFormat.class);
        var deserializer = createDeserializer(new GenericConversionService(), eventRegistry);
        var genericRecord = recordWithSchema("be.appify.prefab.kafka", "UnknownAvroEvent", "value");

        var exception = assertThrows(UnknownEventTypeException.class, () -> invokeToEvent(deserializer, genericRecord));

        assertEquals("be.appify.prefab.kafka.UnknownAvroEvent", exception.eventTypeName());
    }

    @Test
    void avroToEventFailsWhenConverterIsMissing() {
        var eventRegistry = new EventRegistry();
        eventRegistry.register("avro-topic", AvroEvent.class, AvroFormat.class);
        var deserializer = createDeserializer(new GenericConversionService(), eventRegistry);
        var genericRecord = recordWithSchema("be.appify.prefab.kafka", "DynamicDeserializerTest_AvroEvent", "value");

        try (var log = LogCapture.of(DynamicDeserializer.class)) {
            var exception = assertThrows(IllegalArgumentException.class,
                    () -> invokeToEvent(deserializer, genericRecord));

            assertEquals(
                    "No converter registered for GenericRecord to class be.appify.prefab.kafka.DynamicDeserializerTest$AvroEvent",
                    exception.getMessage()
            );
            assertEquals(List.of(
                    "Failed to deserialize message from topic [avro-topic]: java.lang.IllegalArgumentException"),
                    log.messages());
        }
    }

    @Test
    void avroToEventResolvesPermittedSubclassOfRegisteredSealedInterface() {
        var conversionService = new GenericConversionService();
        conversionService.addConverter(GenericRecord.class, ConcreteAvroEvent.class,
                source -> new ConcreteAvroEvent(source.get("value").toString()));

        var eventRegistry = new EventRegistry();
        eventRegistry.register("avro-topic", SealedAvroEvents.class, AvroFormat.class);
        var deserializer = createDeserializer(conversionService, eventRegistry);
        var genericRecord = recordWithSchema(
                "be.appify.prefab.kafka",
                "DynamicDeserializerTest_ConcreteAvroEvent",
                "payload");

        var event = invokeToEvent(deserializer, genericRecord);

        assertInstanceOf(ConcreteAvroEvent.class, event);
        assertEquals("payload", ((ConcreteAvroEvent) event).value());
    }

    @Test
    void jsonDeserializationFailsForUnregisteredTopicType() {
        var eventRegistry = new EventRegistry();
        eventRegistry.register("json-topic", JsonFormat.class);

        var deserializer = new DynamicDeserializer(
                new KafkaProperties(),
                SerializationFormats.of(new JsonFormat()),
                eventRegistry,
                EventMigrator.none()
        );

        var payload = "{}".getBytes(StandardCharsets.UTF_8);

        try (var log = LogCapture.of(DynamicDeserializer.class)) {
            var exception = assertThrows(IllegalArgumentException.class,
                    () -> deserializer.deserialize("json-topic", payload));

            assertEquals("No type registered for topic: json-topic", exception.getMessage());
            assertEquals(List.of(
                    "Failed to deserialize message from topic [json-topic]: java.lang.IllegalArgumentException"),
                    log.messages());
        }
    }

    @Test
    void avroToEventAppliesReaderSchemaDefaultsToOlderMessages() {
        var eventRegistry = registryWithReaderSchema(EvolvedEvent.class, """
                {"type":"record","name":"DynamicDeserializerTest_EvolvedEvent","namespace":"be.appify.prefab.kafka",
                 "fields":[{"name":"value","type":"string"},{"name":"label","type":"string","default":"unknown"}]}""");
        var deserializer = createDeserializer(evolvedConverters(), eventRegistry);

        var event = invokeToEvent(deserializer, recordWithSchema("be.appify.prefab.kafka",
                "DynamicDeserializerTest_EvolvedEvent", "v"));

        assertEquals(new EvolvedEvent("v", "unknown"), event);
    }

    @Test
    void avroToEventAppliesFieldAliasesAndTypePromotion() {
        var eventRegistry = registryWithReaderSchema(EvolvedEvent.class, """
                {"type":"record","name":"DynamicDeserializerTest_EvolvedEvent","namespace":"be.appify.prefab.kafka",
                 "fields":[{"name":"value","type":"string","aliases":["oldValue"]}]}""");
        var deserializer = createDeserializer(evolvedConverters(), eventRegistry);
        var writer = new Schema.Parser().parse("""
                {"type":"record","name":"DynamicDeserializerTest_EvolvedEvent","namespace":"be.appify.prefab.kafka",
                 "fields":[{"name":"oldValue","type":"string"}]}""");
        var written = new GenericData.Record(writer);
        written.put("oldValue", "legacy");

        var event = (EvolvedEvent) invokeToEvent(deserializer, written);

        assertEquals("legacy", event.value());
    }

    @Test
    void avroToEventRoutesRenamedRecordThroughReaderSchemaAlias() {
        var eventRegistry = registryWithReaderSchema(EvolvedEvent.class, """
                {"type":"record","name":"DynamicDeserializerTest_EvolvedEvent","namespace":"be.appify.prefab.kafka",
                 "aliases":["legacy.OldEvent"],
                 "fields":[{"name":"value","type":"string"}]}""");
        var deserializer = createDeserializer(evolvedConverters(), eventRegistry);

        var event = (EvolvedEvent) invokeToEvent(deserializer, recordWithSchema("legacy", "OldEvent", "v"));

        assertEquals("v", event.value());
    }

    @Test
    void avroToEventRoutesRenamedRecordThroughPreviousNameAnnotation() {
        var eventRegistry = new EventRegistry();
        eventRegistry.register("avro-topic", RenamedAvroEvent.class, AvroFormat.class);
        var conversionService = new GenericConversionService();
        conversionService.addConverter(GenericRecord.class, RenamedAvroEvent.class,
                source -> new RenamedAvroEvent(source.get("value").toString()));
        var deserializer = createDeserializer(conversionService, eventRegistry);

        assertInstanceOf(RenamedAvroEvent.class, invokeToEvent(deserializer, recordWithSchema("legacy", "OldName", "v")));
        assertInstanceOf(RenamedAvroEvent.class,
                invokeToEvent(deserializer, recordWithSchema("legacy", "Retired", "v")));
    }

    @Test
    void avroToEventConvertsIncompatibleMessageAsWritten() {
        var eventRegistry = registryWithReaderSchema(EvolvedEvent.class, """
                {"type":"record","name":"DynamicDeserializerTest_EvolvedEvent","namespace":"be.appify.prefab.kafka",
                 "fields":[{"name":"value","type":"string"},{"name":"required","type":"string"}]}""");
        var deserializer = createDeserializer(evolvedConverters(), eventRegistry);

        try (var log = LogCapture.of(AvroFormat.class)) {
            var event = (EvolvedEvent) invokeToEvent(deserializer, recordWithSchema("be.appify.prefab.kafka",
                    "DynamicDeserializerTest_EvolvedEvent", "v"));

            assertEquals("v", event.value());
            assertEquals(1, log.messages().size());
            assertTrue(log.messages().getFirst().contains("converting the message as written"));
        }
    }

    private static ReaderSchema registryWithReaderSchema(Class<?> type, String schema) {
        var eventRegistry = new EventRegistry();
        eventRegistry.register("avro-topic", type, AvroFormat.class);
        return new ReaderSchema(eventRegistry, type, new Schema.Parser().parse(schema));
    }

    private record ReaderSchema(EventRegistry registry, Class<?> type, Schema schema) {
    }

    /** Writes a record with the Kafka serializer and reads it back with the deserializer under test. */
    private record Roundtrip(DynamicSerializer serializer, DynamicDeserializer deserializer) {
        Object read(GenericRecord record) {
            return deserializer.deserialize("avro-topic", serializer.serialize("avro-topic", record));
        }
    }

    private static GenericConversionService evolvedConverters() {
        var conversionService = new GenericConversionService();
        conversionService.addConverter(GenericRecord.class, EvolvedEvent.class, source -> new EvolvedEvent(
                source.get("value").toString(),
                source.hasField("label") ? source.get("label").toString() : null));
        return conversionService;
    }
    private static Roundtrip createDeserializer(
            GenericConversionService conversionService,
            ReaderSchema readerSchema
    ) {
        var avro = new AvroFormat(conversionService, readerSchema.registry());
        avro.registerReaderSchema(readerSchema.type(), readerSchema.schema());
        return createDeserializer(conversionService, readerSchema.registry(), avro);
    }

    private static Roundtrip createDeserializer(
            GenericConversionService conversionService,
            EventRegistry eventRegistry
    ) {
        return createDeserializer(conversionService, eventRegistry, new AvroFormat(conversionService, eventRegistry));
    }

    private static Roundtrip createDeserializer(
            GenericConversionService conversionService,
            EventRegistry eventRegistry,
            AvroFormat avro
    ) {
        var kafkaProperties = new KafkaProperties();
        SchemaRegistrySupport.enableMockSchemaRegistry(kafkaProperties.getProperties());
        var formats = SerializationFormats.of(new JsonFormat(), avro);
        return new Roundtrip(new DynamicSerializer(kafkaProperties, formats, eventRegistry),
                new DynamicDeserializer(kafkaProperties, formats, eventRegistry, EventMigrator.none()));
    }

    private static GenericRecord recordWithSchema(String namespace, String name, String value) {
        var schema = new Schema.Parser().parse("""
                {
                  "type": "record",
                  "name": "%s",
                  "namespace": "%s",
                  "fields": [
                    {"name": "value", "type": "string"}
                  ]
                }
                """.formatted(name, namespace));

        var genericRecord = new GenericData.Record(schema);
        genericRecord.put("value", value);
        return genericRecord;
    }

    private static Object invokeToEvent(Roundtrip roundtrip, GenericRecord genericRecord) {
        return roundtrip.read(genericRecord);
    }

    private record AvroEvent(String value) {}

    private record EvolvedEvent(String value, String label) {}

    @PreviousName({"OldName", "legacy.Retired"})
    private record RenamedAvroEvent(String value) {}

    private sealed interface SealedAvroEvents permits ConcreteAvroEvent {}

    private record ConcreteAvroEvent(String value) implements SealedAvroEvents {}
}
