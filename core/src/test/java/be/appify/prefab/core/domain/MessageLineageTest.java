package be.appify.prefab.core.domain;

import java.util.Map;
import java.util.List;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class MessageLineageTest {

    @Test
    void preservesIncomingIdsAndCorrelatesNewMessagesToCurrentMessage() {
        var lineage = new MessageLineage(true);
        var context = lineage.contextFromHeaders(Map.of(
                MessageLineageHeaders.MESSAGE_ID, "request-42",
                MessageLineageHeaders.CORRELATION_IDS, "upstream-1,upstream-2"));

        assertThat(context.messageId()).isEqualTo("request-42");
        assertThat(context.correlationIds()).containsExactly("upstream-1", "upstream-2");

        lineage.runWith(context, () -> {
            assertThat(lineage.currentMessageId()).contains("request-42");
            assertThat(lineage.currentCorrelationIds()).containsExactly("upstream-1", "upstream-2");
            assertThat(MDC.get(MessageLineage.MDC_MESSAGE_ID)).isEqualTo("request-42");
            assertThat(MDC.get(MessageLineage.MDC_CORRELATION_IDS)).isEqualTo("upstream-1,upstream-2");

            var outgoing = lineage.outgoingHeaders();
            assertThat(outgoing).containsKeys(MessageLineageHeaders.MESSAGE_ID, MessageLineageHeaders.CORRELATION_IDS);
            assertThat(outgoing.get(MessageLineageHeaders.MESSAGE_ID)).isNotEqualTo("request-42");
            assertThat(MessageLineageHeaders.decode(outgoing.get(MessageLineageHeaders.CORRELATION_IDS)))
                    .containsExactly("request-42");
        });

        assertThat(lineage.current()).isEmpty();
        assertThat(MDC.get(MessageLineage.MDC_MESSAGE_ID)).isNull();
        assertThat(MDC.get(MessageLineage.MDC_CORRELATION_IDS)).isNull();
    }

    @Test
    void generatesAnInternalIdWhenAnIncomingMessageHasNoId() {
        var lineage = new MessageLineage(true);
        var context = lineage.contextFromHeaders(Map.of());

        assertThat(context.messageId()).isNotBlank();
        assertThat(context.correlationIds()).isEmpty();
    }

    @Test
    void outgoingMessagesWithoutACauseHaveNoCorrelationHeader() {
        var lineage = new MessageLineage(true);
        var outgoing = lineage.outgoingHeaders();

        assertThat(outgoing)
                .containsOnlyKeys(MessageLineageHeaders.MESSAGE_ID)
                .containsEntry(MessageLineageHeaders.MESSAGE_ID, outgoing.get(MessageLineageHeaders.MESSAGE_ID));
        assertThat(outgoing.get(MessageLineageHeaders.MESSAGE_ID)).isNotBlank();
    }

    @Test
    void disabledLineageDoesNotCreateHeadersOrBindIncomingContext() {
        var lineage = new MessageLineage(false);

        lineage.runWithIncoming(Map.of(), () -> assertThat(lineage.current()).isEmpty());

        assertThat(lineage.outgoingHeaders()).isEmpty();
        assertThat(lineage.current()).isEmpty();
    }

    @Test
    void restoresThePreviousContextAfterNestedHandling() {
        var lineage = new MessageLineage(true);
        var outer = new MessageLineage.Context("outer", java.util.List.of());
        var inner = new MessageLineage.Context("inner", java.util.List.of());

        lineage.runWith(outer, () -> {
            lineage.runWith(inner, () -> assertThat(lineage.currentMessageId()).contains("inner"));
            assertThat(lineage.currentMessageId()).contains("outer");
        });

        assertThat(lineage.current()).isEmpty();
    }

    @Test
    void restoresContextAndExistingMdcOnFailure() {
        var lineage = new MessageLineage(true);
        MDC.put(MessageLineage.MDC_MESSAGE_ID, "existing");
        MDC.put(MessageLineage.MDC_CORRELATION_IDS, "existing-cause");
        try {
            assertThatThrownBy(() -> lineage.runWith(new MessageLineage.Context("request", List.of("origin")), () -> {
                throw new IllegalStateException("failure");
            })).isInstanceOf(IllegalStateException.class).hasMessage("failure");
            assertThat(lineage.current()).isEmpty();
            assertThat(MDC.get(MessageLineage.MDC_MESSAGE_ID)).isEqualTo("existing");
            assertThat(MDC.get(MessageLineage.MDC_CORRELATION_IDS)).isEqualTo("existing-cause");
        } finally {
            MDC.remove(MessageLineage.MDC_MESSAGE_ID);
            MDC.remove(MessageLineage.MDC_CORRELATION_IDS);
        }
    }

    @Test
    void propagatesCapturedContextWithoutLeakingItIntoTheWorker() throws Exception {
        var lineage = new MessageLineage(true);
        try (var executor = Executors.newSingleThreadExecutor()) {
            lineage.runWith(new MessageLineage.Context("request", List.of("origin")), () ->
                    executor.submit(lineage.propagate(() -> {
                        assertThat(lineage.currentMessageId()).contains("request");
                        assertThat(MDC.get(MessageLineage.MDC_MESSAGE_ID)).isEqualTo("request");
                    })).get());
            executor.submit(() -> {
                assertThat(lineage.current()).isEmpty();
                assertThat(MDC.get(MessageLineage.MDC_MESSAGE_ID)).isNull();
            }).get();
        }
    }
}
