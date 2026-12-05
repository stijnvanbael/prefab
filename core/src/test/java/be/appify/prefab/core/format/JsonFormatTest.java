package be.appify.prefab.core.format;

import be.appify.prefab.core.domain.EventType;
import be.appify.prefab.core.domain.TypedEvent;
import be.appify.prefab.core.format.SerializationFormat.DecodeKeyContext;
import be.appify.prefab.core.format.SerializationFormat.EncodeContext;
import be.appify.prefab.core.format.SerializationFormat.EncodeKeyContext;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JsonFormatTest {
    private final JsonFormat format = new JsonFormat(JsonMapper.builder().build());

    private static Wire wire(Wire.Transport transport) {
        return switch (transport) {
            case KAFKA -> Wire.kafka(Map.of());
            case PUB_SUB -> Wire.pubSub();
            case SNS_SQS -> Wire.snsSqs();
            case STATE -> Wire.state();
        };
    }

    @Test
    void isTextual() {
        assertThat(format.contentType()).isEqualTo("application/json");
        assertThat(format.binary()).isFalse();
    }

    @ParameterizedTest
    @EnumSource(Wire.Transport.class)
    void roundTripsOnEveryTransport(Wire.Transport transport) {
        var wire = wire(transport);
        var encoded = format.encode(new EncodeContext("topic", new Greeting("hello"), wire));

        var decoded = format.decode(context(encoded.payload(), SerializationFormat.Target.of(Greeting.class), wire));

        assertThat(new String(encoded.payload(), StandardCharsets.UTF_8)).isEqualTo("{\"text\":\"hello\"}");
        assertThat(encoded.metadata()).isEmpty();
        assertThat(decoded).isEqualTo(new Greeting("hello"));
    }

    @Test
    void writesTheValueOfATypedEvent() {
        var type = new EventType<Box<String>>() {
        };

        var encoded = format.encode(new EncodeContext("topic", new TypedEvent<>(type, new Box<>("x")), Wire.pubSub()));

        assertThat(new String(encoded.payload(), StandardCharsets.UTF_8)).isEqualTo("{\"value\":\"x\"}");
    }

    @Test
    void readsAConcreteBindingWithItsGenericArguments() {
        var type = new EventType<Box<Integer>>() {
        };
        var wire = Wire.pubSub();

        var decoded = format.decode(context("{\"value\":7}".getBytes(StandardCharsets.UTF_8),
                SerializationFormat.Target.of(type), wire));

        assertThat(decoded).isEqualTo(new Box<>(7));
    }

    @Test
    void exposesThePayloadAsATree() {
        var tree = format.decodeTree(context("{\"text\":\"hello\"}".getBytes(StandardCharsets.UTF_8),
                SerializationFormat.Target.of(Greeting.class), Wire.snsSqs()));

        assertThat(tree.get("text").asString()).isEqualTo("hello");
    }

    @Test
    void roundTripsKeys() {
        var bytes = format.encodeKey(new EncodeKeyContext("topic", new Greeting("key"), Wire.kafka(Map.of())));

        assertThat(format.decodeKey(new DecodeKeyContext<>("topic", bytes, Greeting.class, Wire.kafka(Map.of()))))
                .isEqualTo(new Greeting("key"));
    }

    @Test
    void theSentinelNeverEncodes() throws ReflectiveOperationException {
        var constructor = SerializationFormat.Unspecified.class.getDeclaredConstructor();
        constructor.setAccessible(true);
        var unspecified = constructor.newInstance();

        assertThatThrownBy(unspecified::contentType).isInstanceOf(UnsupportedOperationException.class);
    }

    private static SerializationFormat.DecodeContext context(byte[] payload, SerializationFormat.Target target,
            Wire wire) {
        return new SerializationFormat.DecodeContext("topic", payload, Map.of(), Optional.empty(), target, wire);
    }

    private record Greeting(String text) {
    }

    private record Box<T>(T value) {
    }
}
