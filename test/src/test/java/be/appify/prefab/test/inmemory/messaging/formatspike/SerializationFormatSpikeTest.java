package be.appify.prefab.test.inmemory.messaging.formatspike;

import be.appify.prefab.core.annotations.Event;
import be.appify.prefab.core.annotations.EventMigration;
import be.appify.prefab.core.kafka.EventRegistry;
import be.appify.prefab.core.versioning.EventMigrator;
import be.appify.prefab.core.versioning.EventVersions;
import be.appify.prefab.core.versioning.Migration;
import be.appify.prefab.test.inmemory.InMemoryTransactionManager;
import be.appify.prefab.test.inmemory.messaging.EncodedMessage;
import be.appify.prefab.test.inmemory.messaging.InMemoryEventBus;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * TASK-407 acceptance criterion #3: a throw-away format round-trips an event over the in-memory bus through the
 * contract proposed in decision-015. TASK-408 removes this package when the real contract lands.
 */
class SerializationFormatSpikeTest {
    private static final String TOPIC = "patients";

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

    private final List<EncodedMessage> received = new ArrayList<>();
    private FormatMessageCodec codec;
    private InMemoryEventBus bus;

    @BeforeEach
    void setUp() {
        var registry = new EventRegistry();
        registry.registerType(TOPIC, PatientAdmitted.class);
        var format = new KeyValueTextFormat(JsonMapper.builder().build());
        codec = new FormatMessageCodec(registry, Map.of(TOPIC, format), new EventMigrator(List.of(new JoinNames())));
        var outsideTransaction = new TransactionTemplate(new InMemoryTransactionManager());
        outsideTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_NOT_SUPPORTED);
        bus = new InMemoryEventBus(registry, List.of(codec), outsideTransaction);
        bus.subscribe(TOPIC, "ward-board", received::add);
    }

    @Test
    void roundTripsAnEventOverTheInMemoryBus() {
        var event = new PatientAdmitted("Ada\\Lovelace\nKing", "cardiology", 7, true);

        bus.dispatch(event);

        assertThat(received).singleElement().satisfies(message -> {
            assertThat(new String(message.payload(), StandardCharsets.UTF_8))
                    .startsWith("fullName=Ada\\\\Lovelace\\nKing\nward=cardiology\n");
            assertThat(message.headers())
                    .containsEntry(FormatMessageCodec.CONTENT_TYPE_HEADER, KeyValueTextFormat.CONTENT_TYPE)
                    .containsEntry(FormatMessageCodec.TYPE_HEADER, PatientAdmitted.class.getName())
                    .containsEntry(EventVersions.EVENT_VERSION_HEADER, "2.0.0");
            assertThat(message.decode()).isEqualTo(event).isNotSameAs(event);
        });
    }

    @Test
    void migratesAnOlderMessageThroughTheDecodedTree() {
        var payload = "firstName=Ada\nlastName=Lovelace\nward=cardiology\nbed=7\nemergency=false\n";
        var message = new EncodedMessage(TOPIC, Map.of(
                EventVersions.EVENT_VERSION_HEADER, "1.0.0",
                FormatMessageCodec.CONTENT_TYPE_HEADER, KeyValueTextFormat.CONTENT_TYPE),
                payload.getBytes(StandardCharsets.UTF_8), codec);

        assertThat(message.decode()).isEqualTo(new PatientAdmitted("Ada Lovelace", "cardiology", 7, false));
    }

    @Test
    void rejectsAMessageInAnotherFormat() {
        var message = new EncodedMessage(TOPIC, Map.of(FormatMessageCodec.CONTENT_TYPE_HEADER, "application/json"),
                "{}".getBytes(StandardCharsets.UTF_8), codec);

        assertThatThrownBy(message::decode)
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("expects " + KeyValueTextFormat.CONTENT_TYPE);
    }
}
