package be.appify.prefab.pubsub;

import be.appify.prefab.core.domain.MessageLineage;
import be.appify.prefab.core.format.SerializationFormat;
import be.appify.prefab.core.messaging.MessageTracing;
import be.appify.prefab.core.messaging.TestTracing;
import com.google.cloud.spring.pubsub.core.PubSubTemplate;
import com.google.pubsub.v1.PubsubMessage;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class GenericPubSubPublisherTracingTest {
    private static final String CONSUME = TestTracing.CONSUME_OBSERVATION;

    private record TestEvent(String id) {
    }

    @Mock
    private PubSubTemplate pubSubTemplate;
    @Mock
    private PubSubUtil pubSubUtil;
    @Mock
    private PubSubSerializer serializer;

    private final TestTracing tracing = new TestTracing();
    private final TestEvent event = new TestEvent("1");

    @BeforeEach
    void setUp() {
        when(pubSubUtil.ensureTopicExists(anyString())).thenAnswer(inv -> "projects/test/" + inv.getArgument(0));
        when(serializer.encode(anyString(), any())).thenReturn(SerializationFormat.Encoded.of(new byte[]{1}));
        when(pubSubUtil.keyFor(any())).thenReturn(Optional.empty());
        when(pubSubUtil.topicsForDispatch(event)).thenReturn(List.of("orders"));
        when(pubSubTemplate.publish(anyString(), any(PubsubMessage.class)))
                .thenReturn(CompletableFuture.completedFuture("message-id"));
    }

    @Test
    void consumerSpanSharesTheTraceOfTheProducerSpan() {
        var publisher = new GenericPubSubPublisher(pubSubTemplate, pubSubUtil, serializer,
                new MessageLineage(false), tracing.messageTracing());

        publisher.dispatch(event);
        tracing.consume(publishedMessage().getAttributesMap());

        var published = tracing.onlySpan(MessageTracing.PUBLISH_OBSERVATION);
        var consumed = tracing.onlySpan(CONSUME);
        assertThat(consumed.getTraceId()).isEqualTo(published.getTraceId());
        assertThat(consumed.getParentSpanId()).isEqualTo(published.getSpanId());
    }

    @Test
    void messageWithoutTraceContextIsConsumedInANewTrace() {
        var publisher = new GenericPubSubPublisher(pubSubTemplate, pubSubUtil, serializer);

        publisher.dispatch(event);
        tracing.consume(publishedMessage().getAttributesMap());

        assertThat(publishedMessage().getAttributesMap()).doesNotContainKey(TestTracing.TRACE_HEADER);
        assertThat(tracing.onlySpan(CONSUME).getParentSpanContext().isValid()).isFalse();
    }

    private PubsubMessage publishedMessage() {
        var message = ArgumentCaptor.forClass(PubsubMessage.class);
        verify(pubSubTemplate).publish(anyString(), message.capture());
        return message.getValue();
    }
}
