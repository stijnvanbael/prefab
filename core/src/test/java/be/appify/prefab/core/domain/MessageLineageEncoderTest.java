package be.appify.prefab.core.domain;

import be.appify.prefab.core.pubsub.PubSubMessageEncoder;
import be.appify.prefab.core.pubsub.PubSubSerializer;
import be.appify.prefab.core.format.SerializationFormat;
import be.appify.prefab.core.sns.SnsMessageEncoder;
import be.appify.prefab.core.sns.SnsSerializer;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class MessageLineageEncoderTest {
    @Test
    void pubSubAndSnsAttachLineageToTransportMetadata() {
        var lineage = new MessageLineage(true);
        var pubSubSerializer = mock(PubSubSerializer.class);
        var snsSerializer = mock(SnsSerializer.class);
        when(pubSubSerializer.encode("topic", "event"))
                .thenReturn(new SerializationFormat.Encoded(new byte[] {1}, Map.of("format", "json")));
        when(snsSerializer.encode("topic", "event"))
                .thenReturn(new SnsSerializer.Message("payload", Map.of("format", "json")));
        var pubSub = new PubSubMessageEncoder(pubSubSerializer, event -> Optional.empty(), lineage);
        var sns = new SnsMessageEncoder(snsSerializer, lineage);

        lineage.runWith(new MessageLineage.Context("cause", List.of()), () -> {
            var pubSubHeaders = pubSub.encode("topic", "event").getAttributesMap();
            var snsHeaders = sns.encode("topic", "event").headers();
            assertThat(pubSubHeaders).containsEntry(MessageLineageHeaders.CORRELATION_IDS, "cause");
            assertThat(snsHeaders).containsEntry(MessageLineageHeaders.CORRELATION_IDS, "cause");
            assertThat(pubSubHeaders).containsEntry("format", "json");
            assertThat(snsHeaders).containsEntry("format", "json");
            assertThat(pubSubHeaders.get(MessageLineageHeaders.MESSAGE_ID)).isNotBlank();
            assertThat(snsHeaders.get(MessageLineageHeaders.MESSAGE_ID)).isNotBlank()
                    .isNotEqualTo(pubSubHeaders.get(MessageLineageHeaders.MESSAGE_ID));
        });

        assertThat(pubSub.encode("topic", "event").getAttributesMap())
                .doesNotContainKey(MessageLineageHeaders.CORRELATION_IDS);
        assertThat(sns.encode("topic", "event").headers())
                .doesNotContainKey(MessageLineageHeaders.CORRELATION_IDS);
    }
}
