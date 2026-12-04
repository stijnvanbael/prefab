package be.appify.prefab.test.messaging;

import be.appify.prefab.core.format.JsonFormat;
import be.appify.prefab.core.format.SerializationFormat;
import be.appify.prefab.core.format.SerializationFormats;
import be.appify.prefab.core.annotations.Event;
import be.appify.prefab.core.annotations.EventMigration;
import be.appify.prefab.core.kafka.DynamicDeserializer;
import be.appify.prefab.core.kafka.DynamicSerializer;
import be.appify.prefab.core.messaging.EventRegistry;
import be.appify.prefab.core.pubsub.PubSubDeserializer;
import be.appify.prefab.core.pubsub.PubSubSerializer;
import be.appify.prefab.core.sns.SnsSerializer;
import be.appify.prefab.core.sns.SqsDeserializer;
import be.appify.prefab.core.versioning.EventMigrator;
import be.appify.prefab.core.versioning.EventVersions;
import be.appify.prefab.core.versioning.Migration;
import com.google.protobuf.ByteString;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import org.apache.kafka.common.header.internals.RecordHeaders;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.kafka.autoconfigure.KafkaProperties;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * A format that Prefab knows nothing about works on every transport: this is what makes the contract an extension
 * point. The format lives in the tests and is the worked example of the extension point guide.
 */
class CustomFormatTransportTest {
    private static final String TOPIC = "patients";
    private static final String UNREGISTERED = "unregistered";

    @Event(topic = TOPIC, version = "2.0.0")
    public record PatientAdmitted(String fullName, String ward, int bed, boolean emergency) {
    }

    public record PatientAdmittedV1(String firstName, String lastName, String ward, int bed, boolean emergency) {
    }

    @EventMigration(from = "1", to = "2")
    static class JoinNames implements Migration<PatientAdmittedV1, PatientAdmitted> {
        @Override
        public PatientAdmitted migrate(PatientAdmittedV1 old) {
            return new PatientAdmitted(old.firstName() + " " + old.lastName(), old.ward(), old.bed(), old.emergency());
        }
    }

    private final EventRegistry registry = new EventRegistry();
    private final EventMigrator migrator = new EventMigrator(List.of(new JoinNames()));
    private final JsonMapper mapper = JsonMapper.builder().build();
    private final PatientAdmitted event = new PatientAdmitted("Ada\\Lovelace\nKing", "cardiology", 7, true);

    private SerializationFormats formats(boolean binary) {
        registry.register(TOPIC, PatientAdmitted.class, KeyValueTextFormat.class);
        return SerializationFormats.of(new JsonFormat(mapper), new KeyValueTextFormat(binary));
    }

    @Test
    void kafkaStampsTheContentTypeAndFormatMetadataAndKeepsVersionHeaders() {
        var formats = formats(false);
        var headers = new RecordHeaders();

        var payload = new DynamicSerializer(new KafkaProperties(), formats, registry)
                .serialize(TOPIC, headers, event);

        assertThat(new String(payload, StandardCharsets.UTF_8)).startsWith("fullName=Ada\\\\Lovelace\\nKing\n");
        assertThat(header(headers, SerializationFormat.CONTENT_TYPE_HEADER)).isEqualTo(KeyValueTextFormat.CONTENT_TYPE);
        assertThat(header(headers, KeyValueTextFormat.FIELD_COUNT)).isEqualTo("4");
        assertThat(header(headers, EventVersions.EVENT_VERSION_HEADER)).isEqualTo("2.0.0");
        var decoded = new DynamicDeserializer(new KafkaProperties(), formats, registry, migrator)
                .deserialize(TOPIC, headers, payload);
        assertThat(decoded).isEqualTo(event);
    }

    @Test
    void kafkaMigratesAnOlderMessageOnTheTreeOfTheFormat() {
        var formats = formats(false);
        var headers = new RecordHeaders();
        headers.add(EventVersions.EVENT_VERSION_HEADER, "1.0.0".getBytes(StandardCharsets.UTF_8));
        var payload = "firstName=Ada\nlastName=Lovelace\nward=cardiology\nbed=7\nemergency=false\n"
                .getBytes(StandardCharsets.UTF_8);

        var decoded = new DynamicDeserializer(new KafkaProperties(), formats, registry, migrator)
                .deserialize(TOPIC, headers, payload);

        assertThat(decoded).isEqualTo(new PatientAdmitted("Ada Lovelace", "cardiology", 7, false));
    }

    @Test
    void pubSubStampsTheContentTypeAttributeAndDecodes() {
        var formats = formats(true);
        var serializer = new PubSubSerializer(formats, registry);

        var encoded = serializer.encode(TOPIC, event);
        var decoded = new PubSubDeserializer(formats, registry, migrator, mapper)
                .deserialize(TOPIC, ByteString.copyFrom(encoded.payload()), PatientAdmitted.class,
                        Map.of(EventVersions.EVENT_VERSION_HEADER, "2.0.0"));

        assertThat(encoded.metadata())
                .containsEntry(SerializationFormat.CONTENT_TYPE_HEADER, KeyValueTextFormat.CONTENT_TYPE)
                .containsEntry(KeyValueTextFormat.FIELD_COUNT, "4");
        assertThat(decoded).isEqualTo(event);
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void snsBase64EncodesBinaryFormatsOnly(boolean binary) {
        var formats = formats(binary);

        var message = new SnsSerializer(formats, registry).encode(TOPIC, event);
        var decoded = new SqsDeserializer(formats, registry, migrator, mapper)
                .deserialize(TOPIC, notification(message), PatientAdmitted.class);

        var plain = new String(binary ? Base64.getDecoder().decode(message.payload())
                : message.payload().getBytes(StandardCharsets.UTF_8), StandardCharsets.UTF_8);
        assertThat(plain).startsWith("fullName=Ada\\\\Lovelace\\nKing\n");
        assertThat(message.attributes()).containsEntry(SerializationFormat.CONTENT_TYPE_HEADER,
                KeyValueTextFormat.CONTENT_TYPE);
        assertThat(decoded).isEqualTo(event);
    }

    @Test
    void anUnregisteredTopicFallsBackToJsonOnSns() {
        var formats = formats(false);

        var message = new SnsSerializer(formats, registry).encode(UNREGISTERED, new Plain("x"));

        assertThat(message.payload()).isEqualTo("{\"value\":\"x\"}");
        assertThat(message.attributes()).containsEntry(SerializationFormat.CONTENT_TYPE_HEADER, JsonFormat.CONTENT_TYPE);
    }

    @Test
    void aMissingFormatBeanNamesTheFormatClass() {
        var formats = SerializationFormats.of(new JsonFormat(mapper));
        registry.register(TOPIC, PatientAdmitted.class, KeyValueTextFormat.class);

        org.assertj.core.api.Assertions.assertThatThrownBy(
                        () -> new PubSubSerializer(formats, registry).serialize(TOPIC, event))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining(KeyValueTextFormat.class.getName());
    }

    /** The SQS body of an SNS notification, as delivered: the message with its attributes. */
    private String notification(SnsSerializer.Message message) {
        var attributes = new java.util.LinkedHashMap<String, Object>();
        message.attributes().forEach((name, value) -> attributes.put(name, Map.of("Type", "String", "Value", value)));
        attributes.put(EventVersions.EVENT_VERSION_HEADER, Map.of("Type", "String", "Value", "2.0.0"));
        return mapper.writeValueAsString(Map.of("Message", message.payload(),
                "Subject", PatientAdmitted.class.getName(), "MessageAttributes", attributes));
    }

    private static String header(RecordHeaders headers, String name) {
        return new String(headers.lastHeader(name).value(), StandardCharsets.UTF_8);
    }

    private record Plain(String value) {
    }
}
