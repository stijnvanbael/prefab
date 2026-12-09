package eventsonly;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class EventConformanceApplicationBehaviorTest {
    @Test
    void schemaFirstContractCanOptOutOfBothConformanceTests() {
        var loader = getClass().getClassLoader();

        assertThat(loader.getResource("eventsonly/contract/IgnoredShipmentEventConformanceTest.class")).isNull();
        assertThat(loader.getResource("eventsonly/contract/IgnoredShipmentEventFormatConformanceTest.class")).isNull();
    }

    @Test
    void generatesOnlyStandaloneTestsWithoutAnApplication() {
        var loader = getClass().getClassLoader();

        assertThat(loader.getResource("eventsonly/OrderCreatedEventConformanceTest.class")).isNull();
        assertThat(loader.getResource("eventsonly/OrderCreatedEventFormatConformanceTest.class")).isNotNull();
    }
}
