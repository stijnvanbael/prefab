package be.appify.prefab.example.showcase.payment;

import be.appify.prefab.avro.format.AvroFormat;
import be.appify.prefab.core.format.Wire;
import be.appify.prefab.example.showcase.support.OlderPaymentEvents;
import be.appify.prefab.example.showcase.payment.infrastructure.http.ReceiptResponse;
import be.appify.prefab.pubsub.PubSubMessageEncoder;
import be.appify.prefab.pubsub.PubSubUtil;
import be.appify.prefab.test.IntegrationTest;
import com.google.cloud.spring.pubsub.core.PubSubTemplate;
import com.google.protobuf.ByteString;
import com.google.pubsub.v1.PubsubMessage;
import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.convert.ConversionService;
import org.springframework.data.domain.Pageable;

import static java.time.Duration.ofSeconds;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

/**
 * A message that was written with an older version of an Avro event is read on Pub/Sub. It carries the fingerprint of
 * its writer schema, so the consumer resolves it against the current schema. This runs against the Pub/Sub emulator,
 * like the rest of this variant.
 */
@IntegrationTest
class OlderPaymentVersionPubSubIntegrationTest {

    @Autowired
    PaymentClient payments;
    @Autowired
    ReceiptClient receipts;
    @Autowired
    AvroFormat avro;
    @Autowired
    ConversionService conversion;
    @Autowired
    PubSubTemplate pubSubTemplate;
    @Autowired
    PubSubUtil pubSubUtil;

    @Test
    void refundWrittenWithAnOlderSchemaVoidsTheReceipt() throws Exception {
        var paymentId = payments.createPayment(UUID.randomUUID().toString(), BigDecimal.TEN, PaymentMethod.CASH);
        await().atMost(ofSeconds(30)).until(() -> receiptOf(paymentId) != null);
        var encoded = OlderPaymentEvents.refunded(avro, conversion, Wire.pubSub(), paymentId);

        pubSubTemplate.publish(pubSubUtil.ensureTopicExists(OlderPaymentEvents.TOPIC), PubsubMessage.newBuilder()
                .setData(ByteString.copyFrom(encoded.payload()))
                .putAttributes(PubSubMessageEncoder.TYPE_ATTRIBUTE, PaymentEvent.Refunded.class.getName())
                .putAllAttributes(encoded.metadata())
                .build()).get();

        await().atMost(ofSeconds(30)).untilAsserted(() -> assertThat(receiptOf(paymentId).voided()).isTrue());
    }

    private ReceiptResponse receiptOf(String paymentId) throws Exception {
        return receipts.findReceipts(Pageable.unpaged(), paymentId).getContent().stream().findFirst().orElse(null);
    }
}
