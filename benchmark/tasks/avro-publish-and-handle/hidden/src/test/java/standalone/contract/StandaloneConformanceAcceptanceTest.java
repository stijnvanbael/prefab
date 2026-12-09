package standalone.contract;

import java.time.temporal.ChronoUnit;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class StandaloneConformanceAcceptanceTest {
    @Test
    void generatedAvroFormatTestRunsWithoutAnApplication() throws Exception {
        new ReceiptIssuedEventFormatConformanceTest().roundTripsReceiptIssuedOnTopic0();
        assertThat(getClass().getResource("ReceiptIssuedEventConformanceTest.class")).isNull();
    }

    @Test
    void generatedTestDataOnlyContainsTimestampsAvroCanCarry() {
        var issuedAt = ReceiptIssuedMother.createReceiptIssued().issuedAt();

        assertThat(issuedAt).isEqualTo(issuedAt.truncatedTo(ChronoUnit.MILLIS));
    }
}
