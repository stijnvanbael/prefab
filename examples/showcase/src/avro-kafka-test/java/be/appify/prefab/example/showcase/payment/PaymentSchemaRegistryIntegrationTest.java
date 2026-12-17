package be.appify.prefab.example.showcase.payment;

import be.appify.prefab.example.showcase.support.SchemaRegistrySubjects;
import be.appify.prefab.test.IntegrationTest;
import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.kafka.autoconfigure.KafkaProperties;
import org.springframework.data.domain.Pageable;

import static java.time.Duration.ofSeconds;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

/** Code-first Avro events on Kafka are registered in the schema registry. */
@IntegrationTest
class PaymentSchemaRegistryIntegrationTest {

    @Autowired
    PaymentClient payments;
    @Autowired
    ReceiptClient receipts;
    @Autowired
    KafkaProperties kafkaProperties;

    @Test
    void createPayment_registersTheEventSchemaInTheSchemaRegistry() throws Exception {
        var paymentId = payments.createPayment(UUID.randomUUID().toString(), BigDecimal.TEN, PaymentMethod.CASH);
        await().atMost(ofSeconds(30)).until(
                () -> receipts.findReceipts(Pageable.unpaged(), paymentId).getContent().stream().findFirst(),
                found -> found.isPresent());

        assertThat(SchemaRegistrySubjects.list(kafkaProperties))
                .as("schema registry subjects")
                .contains("showcase.payment-value");
    }
}
