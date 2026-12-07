package be.appify.prefab.core.format;

import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class WireTest {

    @Test
    void createsAWireForATransportPrefabDoesNotShip() {
        var transport = Wire.Transport.named("rabbitmq");

        var wire = Wire.of(transport, Map.of("host", "localhost"));

        assertThat(wire.transport()).isEqualTo(transport);
        assertThat(wire.clientProperties()).containsEntry("host", "localhost");
    }

    @Test
    void copiesTheClientProperties() {
        var properties = new HashMap<String, Object>(Map.of("host", "localhost"));
        var wire = Wire.of(Wire.Transport.named("rabbitmq"), properties);

        properties.put("port", 5672);

        assertThat(wire.clientProperties()).containsOnlyKeys("host");
    }

    @Test
    void hasNoClientPropertiesUnlessGiven() {
        assertThat(Wire.of(Wire.Transport.named("nats")).clientProperties()).isEmpty();
    }

    @Test
    void comparesTransportsByCaseInsensitiveName() {
        assertThat(Wire.Transport.named(" Kafka ")).isEqualTo(Wire.Transport.KAFKA);
        assertThat(Wire.kafka(Map.of()).transport()).isEqualTo(Wire.Transport.KAFKA);
        assertThat(Wire.pubSub().transport()).isEqualTo(Wire.Transport.PUB_SUB);
        assertThat(Wire.snsSqs().transport()).isEqualTo(Wire.Transport.SNS_SQS);
        assertThat(Wire.state().transport()).isEqualTo(Wire.Transport.STATE);
    }

    @Test
    void printsTheTransportByName() {
        assertThat(Wire.Transport.named("RabbitMQ")).hasToString("rabbitmq");
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "  "})
    void rejectsABlankTransportName(String name) {
        assertThatThrownBy(() -> Wire.Transport.named(name))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("name must not be blank");
    }

    @Test
    void rejectsAMissingTransport() {
        assertThatThrownBy(() -> Wire.of(null))
                .isInstanceOf(NullPointerException.class)
                .hasMessage("transport must not be null");
    }

    @Test
    void keepsOneInstancePerBuiltInTransportWithoutClientProperties() {
        assertThat(Wire.pubSub()).isSameAs(Wire.pubSub());
        assertThat(Wire.snsSqs()).isSameAs(Wire.snsSqs());
        assertThat(Wire.state()).isSameAs(Wire.state());
    }
}
