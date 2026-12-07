package standalone.contract;

import org.junit.jupiter.api.Test;

class StandaloneConformanceAcceptanceTest {
    @Test
    void generatedAvroFormatTestRunsWithoutAnApplication() throws Exception {
        new ReceiptIssuedEventFormatConformanceTest().roundTripsReceiptIssuedOnTopic0();
    }
}
