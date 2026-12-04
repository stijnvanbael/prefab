package be.appify.prefab.core.sns;

import be.appify.prefab.core.domain.MessageLineage;
import be.appify.prefab.core.domain.MessageLineageHeaders;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class SnsMessageLineageTest {
    @Test
    void attachesLineageToTransportMetadata() {
        var lineage = new MessageLineage(true);
        var serializer = mock(SnsSerializer.class);
        when(serializer.encode("topic", "event"))
                .thenReturn(new SnsSerializer.Message("payload", Map.of("format", "json")));
        var encoder = new SnsMessageEncoder(serializer, lineage);

        lineage.runWith(new MessageLineage.Context("cause", List.of()), () -> {
            var headers = encoder.encode("topic", "event").headers();
            assertThat(headers).containsEntry(MessageLineageHeaders.CORRELATION_IDS, "cause");
            assertThat(headers).containsEntry("format", "json");
            assertThat(headers.get(MessageLineageHeaders.MESSAGE_ID)).isNotBlank();
        });

        assertThat(encoder.encode("topic", "event").headers())
                .doesNotContainKey(MessageLineageHeaders.CORRELATION_IDS);
    }
}
