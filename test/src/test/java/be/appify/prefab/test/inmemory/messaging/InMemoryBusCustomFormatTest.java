package be.appify.prefab.test.inmemory.messaging;

import be.appify.prefab.core.domain.TypedEvent;
import be.appify.prefab.core.format.JsonFormat;
import be.appify.prefab.core.format.SerializationFormat;
import be.appify.prefab.core.format.SerializationFormats;
import be.appify.prefab.kafka.DynamicDeserializer;
import be.appify.prefab.kafka.DynamicSerializer;
import be.appify.prefab.core.messaging.EventRegistry;
import be.appify.prefab.core.versioning.EventMigrator;
import be.appify.prefab.test.inmemory.InMemoryTransactionManager;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.boot.kafka.autoconfigure.KafkaProperties;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;

/** The in-memory bus round-trips an event in a format that Prefab does not know, like every transport does. */
class InMemoryBusCustomFormatTest {

    /** Test-only format: the single string component of a record is the payload. */
    static final class SingleTextFormat implements SerializationFormat {
        @Override
        public String contentType() {
            return "text/x-single";
        }

        @Override
        public boolean binary() {
            return false;
        }

        @Override
        public Encoded encode(EncodeContext context) {
            var value = context.publication() instanceof TypedEvent<?> typed ? typed.value() : context.publication();
            try {
                var component = value.getClass().getRecordComponents()[0];
                component.getAccessor().setAccessible(true);
                return Encoded.of(component.getAccessor().invoke(value).toString().getBytes(StandardCharsets.UTF_8));
            } catch (ReflectiveOperationException e) {
                throw new IllegalArgumentException("Cannot encode " + value, e);
            }
        }

        @Override
        public Payload read(DecodeContext context) {
            return new Payload() {
                @Override
                public Target target() {
                    return context.target();
                }

                @Override
                public Object value() {
                    try {
                        var constructor = context.target().type().getDeclaredConstructor(String.class);
                        constructor.setAccessible(true);
                        return constructor.newInstance(new String(context.payload(), StandardCharsets.UTF_8));
                    } catch (ReflectiveOperationException e) {
                        throw new IllegalArgumentException("Cannot decode " + context.target().type(), e);
                    }
                }

                @Override
                public JsonNode tree() {
                    return JsonMapper.builder().build().createObjectNode()
                            .put("text", new String(context.payload(), StandardCharsets.UTF_8));
                }
            };
        }

        @Override
        public byte[] encodeKey(EncodeKeyContext context) {
            return context.key().toString().getBytes(StandardCharsets.UTF_8);
        }

        @Override
        public <K> K decodeKey(DecodeKeyContext<K> context) {
            return context.keyType().cast(new String(context.bytes(), StandardCharsets.UTF_8));
        }
    }

    record NoteAdded(String text) {
    }

    @Test
    void deliversTheEventThroughTheEncodedBytesOfTheCustomFormat() {
        var registry = new EventRegistry();
        registry.register("notes", NoteAdded.class, SingleTextFormat.class);
        var formats = SerializationFormats.of(new JsonFormat(JsonMapper.builder().build()), new SingleTextFormat());
        var properties = new KafkaProperties();
        var codec = new KafkaMessageCodec(
                new DynamicSerializer(properties, formats, registry),
                new DynamicDeserializer(properties, formats, registry, EventMigrator.none()),
                registry);
        var transactionManager = new InMemoryTransactionManager();
        var outsideTransaction = new TransactionTemplate(transactionManager);
        outsideTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_NOT_SUPPORTED);
        var bus = new InMemoryEventBus(registry, List.of(codec), outsideTransaction);
        var received = new ArrayList<Object>();
        var payloads = new ArrayList<String>();
        bus.subscribe("notes", "listener", message -> {
            payloads.add(new String(message.payload(), StandardCharsets.UTF_8));
            received.add(message.decode());
        });

        bus.dispatch(new NoteAdded("call the vet"));

        assertThat(payloads).containsExactly("call the vet");
        assertThat(received).containsExactly(new NoteAdded("call the vet"));
    }
}
