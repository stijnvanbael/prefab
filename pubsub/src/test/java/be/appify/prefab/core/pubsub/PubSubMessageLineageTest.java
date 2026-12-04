package be.appify.prefab.core.pubsub;

import be.appify.prefab.core.domain.MessageLineage;
import be.appify.prefab.core.domain.MessageLineageHeaders;
import be.appify.prefab.core.format.SerializationFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class PubSubMessageLineageTest {
    @Test
    void attachesLineageToTransportMetadata() {
        var lineage = new MessageLineage(true);
        var serializer = mock(PubSubSerializer.class);
        when(serializer.encode("topic", "event"))
                .thenReturn(new SerializationFormat.Encoded(new byte[] {1}, Map.of("format", "json")));
        var encoder = new PubSubMessageEncoder(serializer, event -> Optional.empty(), lineage);

        lineage.runWith(new MessageLineage.Context("cause", List.of()), () -> {
            var headers = encoder.encode("topic", "event").getAttributesMap();
            assertThat(headers).containsEntry(MessageLineageHeaders.CORRELATION_IDS, "cause");
            assertThat(headers).containsEntry("format", "json");
            assertThat(headers.get(MessageLineageHeaders.MESSAGE_ID)).isNotBlank();
        });

        assertThat(encoder.encode("topic", "event").getAttributesMap())
                .doesNotContainKey(MessageLineageHeaders.CORRELATION_IDS);
    }
}
