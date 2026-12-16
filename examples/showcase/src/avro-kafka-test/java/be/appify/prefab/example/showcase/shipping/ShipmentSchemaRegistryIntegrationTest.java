package be.appify.prefab.example.showcase.shipping;

import be.appify.prefab.example.showcase.ordering.OrderClient;
import be.appify.prefab.example.showcase.shipping.infrastructure.http.ShipmentResponse;
import be.appify.prefab.example.showcase.support.SchemaRegistrySubjects;
import be.appify.prefab.example.showcase.support.Shop;
import be.appify.prefab.test.IntegrationTest;
import java.math.BigDecimal;
import java.util.Objects;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.kafka.autoconfigure.KafkaProperties;
import org.springframework.data.domain.Pageable;

import static java.time.Duration.ofSeconds;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

/** Schema-first Avro events on Kafka are registered in the schema registry. */
@IntegrationTest
class ShipmentSchemaRegistryIntegrationTest {

    @Autowired
    ShipmentClient shipments;
    @Autowired
    OrderClient orders;
    @Autowired
    Shop shop;
    @Autowired
    KafkaProperties kafkaProperties;

    @Test
    void dispatch_registersTheEventSchemaInTheSchemaRegistry() throws Exception {
        var orderId = orders.createOrder(shop.registerCustomer(), shop.stockedProduct(10).id(), 1, BigDecimal.TEN);
        ShipmentResponse shipment = await().atMost(ofSeconds(20)).until(
                () -> shipments.findShipments(Pageable.unpaged(), orderId).getContent().stream().findFirst()
                        .orElse(null), Objects::nonNull);

        shipments.dispatch(shipment.id().id(), "DHL", "JD0002");

        await().atMost(ofSeconds(30)).untilAsserted(() ->
                assertThat(SchemaRegistrySubjects.list(kafkaProperties))
                        .as("schema registry subjects")
                        .contains("showcase.shipment-value"));
    }
}
