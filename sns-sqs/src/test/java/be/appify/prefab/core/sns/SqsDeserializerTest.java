package be.appify.prefab.core.sns;

import be.appify.prefab.core.format.JsonFormat;
import be.appify.prefab.core.format.SerializationFormats;
import be.appify.prefab.core.messaging.EventRegistry;
import be.appify.prefab.core.messaging.UnknownEventTypeException;
import be.appify.prefab.core.spring.JsonUtil;
import be.appify.prefab.core.versioning.EventMigrator;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class SqsDeserializerTest {

    private final JsonUtil jsonUtil = new JsonUtil(JsonMapper.builder().build());
    private final EventRegistry eventRegistry = new EventRegistry();
    private final SerializationFormats formats =
            SerializationFormats.of(new JsonFormat(jsonUtil.mapper()));
    private final SqsDeserializer deserializer = new SqsDeserializer(
            formats, eventRegistry, EventMigrator.none(), jsonUtil.mapper());

    @Test
    void deserializeThrowsUnknownEventTypeExceptionForUnregisteredTypeName() {
        eventRegistry.register("test-topic", KnownEvent.class, JsonFormat.class);

        var snsEnvelope = """
                {"Message":"{\\"field\\":\\"value\\"}", "Subject":"com.example.UnknownEvent"}
                """;

        var exception = assertThrows(UnknownEventTypeException.class,
                () -> deserializer.deserialize("test-topic", snsEnvelope, KnownEvent.class));

        assertEquals("com.example.UnknownEvent", exception.eventTypeName());
    }

    @Test
    void deserializeSucceedsForKnownRegisteredType() {
        eventRegistry.register("test-topic", KnownEvent.class, JsonFormat.class);
        var className = KnownEvent.class.getName();

        var snsEnvelope = """
                {"Message":"{\\"field\\":\\"value\\"}", "Subject":"%s"}
                """.formatted(className);

        var event = deserializer.deserialize("test-topic", snsEnvelope, KnownEvent.class);

        assertEquals("value", event.field());
    }

    @Test
    void deserializeContinuesAfterUnknownEventType() {
        eventRegistry.register("test-topic", KnownEvent.class, JsonFormat.class);

        var unknownEnvelope = """
                {"Message":"{\\"field\\":\\"value\\"}", "Subject":"com.example.UnknownEvent"}
                """;
        var knownEnvelope = """
                {"Message":"{\\"field\\":\\"hello\\"}", "Subject":"%s"}
                """.formatted(KnownEvent.class.getName());

        assertThrows(UnknownEventTypeException.class,
                () -> deserializer.deserialize("test-topic", unknownEnvelope, KnownEvent.class));

        var event = deserializer.deserialize("test-topic", knownEnvelope, KnownEvent.class);
        assertEquals("hello", event.field());
    }

    @Test
    void parseNotificationReadsPayloadSubjectAndAttributesWithoutDeserializing() {
        var snsEnvelope = """
                {"Message":"{\\"field\\":\\"value\\"}", "Subject":"com.example.UnknownEvent",
                 "MessageAttributes":{"prefab-message-id":{"Type":"String","Value":"m-1"}}}
                """;

        var notification = deserializer.parseNotification(snsEnvelope);

        assertEquals("{\"field\":\"value\"}", notification.payload());
        assertEquals("com.example.UnknownEvent", notification.subject());
        assertEquals("m-1", notification.attributes().get("prefab-message-id"));
    }

    @Test
    void parseNotificationReturnsARawBodyAsThePayload() {
        var notification = deserializer.parseNotification("plain body");

        assertEquals("plain body", notification.payload());
        assertEquals(null, notification.subject());
        assertEquals(0, notification.attributes().size());
    }

    private record KnownEvent(String field) {}
}
