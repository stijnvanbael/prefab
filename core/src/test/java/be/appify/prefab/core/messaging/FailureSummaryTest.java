package be.appify.prefab.core.messaging;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class FailureSummaryTest {

    @Test
    void namesTheExceptionTypesButNotTheirMessages() {
        var failure = new IllegalStateException("outer: ada@example.com",
                new IllegalArgumentException("inner: 4111 1111 1111 1111"));

        var summary = FailureSummary.of(failure);

        assertThat(summary).isEqualTo("java.lang.IllegalStateException caused by java.lang.IllegalArgumentException");
    }

    @Test
    void stopsAtAFixedNumberOfCauses() {
        Throwable failure = new RuntimeException();
        for (var i = 0; i < 10; i++) {
            failure = new RuntimeException(failure);
        }

        assertThat(FailureSummary.of(failure).split(" caused by ")).hasSize(5);
    }
}
