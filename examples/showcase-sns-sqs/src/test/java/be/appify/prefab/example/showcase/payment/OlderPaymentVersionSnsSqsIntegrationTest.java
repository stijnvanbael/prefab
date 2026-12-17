package be.appify.prefab.example.showcase.payment;

import be.appify.prefab.avro.format.AvroFormat;
import be.appify.prefab.core.format.Wire;
import be.appify.prefab.example.showcase.payment.infrastructure.http.ReceiptResponse;
import be.appify.prefab.example.showcase.support.OlderPaymentEvents;
import be.appify.prefab.test.IntegrationTest;
import io.awspring.cloud.sns.core.SnsNotification;
import io.awspring.cloud.sns.core.SnsTemplate;
import java.math.BigDecimal;
import java.util.Base64;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.convert.ConversionService;
import org.springframework.data.domain.Pageable;
import software.amazon.awssdk.services.sns.SnsClient;
import software.amazon.awssdk.services.sns.model.CreateTopicRequest;

import static java.time.Duration.ofSeconds;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

/**
 * A message that was written with an older version of an Avro event is read on SNS/SQS. It carries the fingerprint of
 * its writer schema, so the consumer resolves it against the current schema. This runs against LocalStack, like the
 * rest of this variant.
 */
@IntegrationTest
class OlderPaymentVersionSnsSqsIntegrationTest {

    @Autowired
    PaymentClient payments;
    @Autowired
    ReceiptClient receipts;
    @Autowired
    AvroFormat avro;
    @Autowired
    ConversionService conversion;
    @Autowired
    SnsTemplate snsTemplate;
    @Autowired
    SnsClient snsClient;

    @Test
    void refundWrittenWithAnOlderSchemaVoidsTheReceipt() throws Exception {
        var paymentId = payments.createPayment(UUID.randomUUID().toString(), BigDecimal.TEN, PaymentMethod.CASH);
        await().atMost(ofSeconds(30)).until(() -> receiptOf(paymentId) != null);
        var encoded = OlderPaymentEvents.refunded(avro, conversion, Wire.snsSqs(), paymentId);

        // The payment events are partitioned by payment, so their topic is a FIFO topic; SNS names allow no dots.
        // Creating a topic that exists with the same attributes returns it.
        var topicArn = snsClient.createTopic(CreateTopicRequest.builder()
                .name(OlderPaymentEvents.TOPIC.replace('.', '-') + ".fifo")
                .attributes(Map.of("FifoTopic", "true", "ContentBasedDeduplication", "false"))
                .build()).topicArn();
        snsTemplate.sendNotification(topicArn, SnsNotification.builder(Base64.getEncoder().encodeToString(encoded.payload()))
                .subject(PaymentEvent.Refunded.class.getName())
                .headers(Map.<String, Object>copyOf(encoded.metadata()))
                .groupId(paymentId)
                .deduplicationId(UUID.randomUUID().toString())
                .build());

        await().atMost(ofSeconds(30)).untilAsserted(() -> assertThat(receiptOf(paymentId).voided()).isTrue());
    }

    private ReceiptResponse receiptOf(String paymentId) throws Exception {
        return receipts.findReceipts(Pageable.unpaged(), paymentId).getContent().stream().findFirst().orElse(null);
    }
}
