package be.appify.prefab.test.messaging;

import be.appify.prefab.core.format.JsonFormat;
import be.appify.prefab.core.format.SerializationFormats;
import be.appify.prefab.core.messaging.EventRegistry;
import be.appify.prefab.core.messaging.PayloadLimit;
import be.appify.prefab.core.messaging.PayloadTooLargeException;
import be.appify.prefab.core.versioning.EventMigrator;
import be.appify.prefab.kafka.DynamicDeserializer;
import be.appify.prefab.pubsub.PubSubDeserializer;
import be.appify.prefab.sns.SqsDeserializer;
import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;
import com.google.protobuf.ByteString;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;
import org.apache.kafka.common.header.internals.RecordHeaders;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.kafka.autoconfigure.KafkaProperties;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * A consumer trusts nothing of the payload: it reads the declared event types only, and not a payload that is larger
 * than the limit of the platform. Every transport reads its payload with the same format, so each rule is checked on
 * Kafka, Pub/Sub and SNS/SQS.
 */
class HostilePayloadTransportTest {
    private static final String TOPIC = "shipments";
    private static final String OPAQUE_TOPIC = "opaque";
    private static final String CLASS_TOPIC = "class-typed";
    private static final int LIMIT = 128;

    private final JsonMapper mapper = JsonMapper.builder().build();
    private final EventRegistry registry = new EventRegistry();
    private final SerializationFormats formats = SerializationFormats.of(new JsonFormat(mapper));
    private final Map<String, Function<String, Object>> transports = Map.of(
            "kafka", payload -> new DynamicDeserializer(new KafkaProperties(), formats, registry,
                    EventMigrator.none(), new PayloadLimit(LIMIT))
                    .deserialize(topicOf(payload), new RecordHeaders(), payload.getBytes(StandardCharsets.UTF_8)),
            "pubsub", payload -> new PubSubDeserializer(formats, registry, EventMigrator.none(), mapper,
                    new PayloadLimit(LIMIT))
                    .deserialize(topicOf(payload), ByteString.copyFromUtf8(payload), typeOf(payload), Map.of()),
            "sns-sqs", payload -> new SqsDeserializer(formats, registry, EventMigrator.none(), mapper,
                    new PayloadLimit(LIMIT))
                    .deserialize(topicOf(payload), payload, typeOf(payload)));

    @BeforeEach
    void setUp() {
        Gadget.INSTANCES.set(0);
        registry.register(TOPIC, ShipmentEvent.class, JsonFormat.class);
        registry.register(OPAQUE_TOPIC, OpaqueEvent.class, JsonFormat.class);
        registry.register(CLASS_TOPIC, ClassTypedEvent.class, JsonFormat.class);
    }

    @Test
    void aTypeNameThatIsNotDeclaredIsRejectedAndNeverInstantiated() {
        var payload = "{\"@type\":\"Gadget\",\"command\":\"id\"}";

        transports.forEach((name, transport) -> {
            assertThatThrownBy(() -> transport.apply(payload)).as(name).isInstanceOf(RuntimeException.class);
            assertThat(Gadget.INSTANCES).as(name).hasValue(0);
        });
    }

    @Test
    void aClassNameAsTypeIsRejectedAndNeverInstantiated() {
        var payload = "{\"@type\":\"%s\",\"command\":\"id\"}".formatted(Gadget.class.getName());

        transports.forEach((name, transport) -> {
            assertThatThrownBy(() -> transport.apply(payload)).as(name).isInstanceOf(RuntimeException.class);
            assertThat(Gadget.INSTANCES).as(name).hasValue(0);
        });
    }

    @Test
    void aClassNameThatIsNotASubtypeOfTheDeclaredTypeIsRejectedAndNeverInstantiated() {
        var payload = "{\"@class\":\"%s\",\"command\":\"id\"}".formatted(Gadget.class.getName());

        transports.forEach((name, transport) -> {
            assertThatThrownBy(() -> transport.apply(payload)).as(name).isInstanceOf(RuntimeException.class);
            assertThat(Gadget.INSTANCES).as(name).hasValue(0);
        });
    }

    @Test
    void defaultTypingIsNeverEnabledSoAClassNameInAnObjectFieldStaysData() {
        var payload = "{\"data\":[\"%s\",{\"command\":\"id\"}]}".formatted(Gadget.class.getName());

        transports.forEach((name, transport) -> {
            var event = transport.apply(payload);

            assertThat(event).as(name).isEqualTo(new OpaqueEvent(List.of(Gadget.class.getName(),
                    Map.of("command", "id"))));
            assertThat(Gadget.INSTANCES).as(name).hasValue(0);
        });
    }

    @Test
    void aDeclaredTypeIsStillRead() {
        var payload = "{\"@type\":\"Shipped\",\"id\":\"s-1\"}";

        transports.forEach((name, transport) ->
                assertThat(transport.apply(payload)).as(name).isEqualTo(new Shipped("s-1")));
    }

    @Test
    void aPayloadAboveTheLimitIsRejectedBeforeItIsDecoded() {
        // Not JSON at all: decoding would fail differently, so the size check came first.
        var payload = "x".repeat(LIMIT + 1);

        transports.forEach((name, transport) -> assertThatThrownBy(() -> transport.apply(payload))
                .as(name)
                .isInstanceOfSatisfying(PayloadTooLargeException.class, e -> {
                    assertThat(e.size()).isEqualTo(LIMIT + 1);
                    assertThat(e.limit()).isEqualTo(LIMIT);
                    assertThat(e.getMessage()).doesNotContain("xxx");
                }));
    }

    @Test
    void aPayloadAtTheLimitIsDecoded() {
        var padding = " ".repeat(LIMIT - "{\"@type\":\"Shipped\",\"id\":\"s-1\"}".length());
        var payload = "{\"@type\":\"Shipped\",\"id\":\"s-1\"}" + padding;

        transports.forEach((name, transport) ->
                assertThat(transport.apply(payload)).as(name).isEqualTo(new Shipped("s-1")));
    }

    @Test
    void theLimitCountsBytesNotCharacters() {
        // 'é' takes two bytes in UTF-8: 65 of them are 65 characters and 130 bytes.
        var payload = "é".repeat(LIMIT / 2 + 1);

        transports.forEach((name, transport) -> assertThatThrownBy(() -> transport.apply(payload))
                .as(name)
                .isInstanceOf(PayloadTooLargeException.class));
    }

    private static String topicOf(String payload) {
        return payload.contains("\"data\"") ? OPAQUE_TOPIC : payload.contains("@class") ? CLASS_TOPIC : TOPIC;
    }

    private static Class<?> typeOf(String payload) {
        return switch (topicOf(payload)) {
            case OPAQUE_TOPIC -> OpaqueEvent.class;
            case CLASS_TOPIC -> ClassTypedEvent.class;
            default -> ShipmentEvent.class;
        };
    }

    /** A class that must never be instantiated: it stands for any gadget on the classpath of the application. */
    public static class Gadget {
        static final AtomicInteger INSTANCES = new AtomicInteger();

        public Gadget() {
            INSTANCES.incrementAndGet();
        }

        public void setCommand(String command) {
            INSTANCES.incrementAndGet();
        }
    }

    @JsonTypeInfo(use = JsonTypeInfo.Id.NAME)
    @JsonSubTypes(@JsonSubTypes.Type(value = Shipped.class, name = "Shipped"))
    public sealed interface ShipmentEvent permits Shipped {
    }

    public record Shipped(String id) implements ShipmentEvent {
    }

    public record OpaqueEvent(Object data) {
    }

    @JsonTypeInfo(use = JsonTypeInfo.Id.CLASS, property = "@class")
    public sealed interface ClassTypedEvent permits Declared {
    }

    public record Declared(String id) implements ClassTypedEvent {
    }
}
