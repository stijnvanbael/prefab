package be.appify.prefab.sns;

import be.appify.prefab.core.domain.MessageLineage;
import be.appify.prefab.core.messaging.MessageTracing;
import be.appify.prefab.core.messaging.TestTracing;
import io.awspring.cloud.sns.core.SnsNotification;
import io.awspring.cloud.sns.core.SnsTemplate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class GenericSnsPublisherTracingTest {
    private static final String TOPIC_ARN = "arn:aws:sns:us-east-1:000000000000:orders";
    private static final String CONSUME = TestTracing.CONSUME_OBSERVATION;

    private record TestEvent(String id) {
    }

    @Mock
    private SnsTemplate snsTemplate;
    @Mock
    private SqsUtil sqsUtil;
    @Mock
    private SnsSerializer serializer;

    private final TestTracing tracing = new TestTracing();
    private final TestEvent event = new TestEvent("1");

    @BeforeEach
    void setUp() {
        when(sqsUtil.ensureTopicExists(anyString())).thenReturn(TOPIC_ARN);
        when(sqsUtil.topicsForDispatch(event)).thenReturn(List.of("orders"));
        when(serializer.encode(anyString(), any())).thenReturn(new SnsSerializer.Message("{}", Map.of()));
    }

    @Test
    void consumerSpanSharesTheTraceOfTheProducerSpan() {
        var publisher = new GenericSnsPublisher(snsTemplate, sqsUtil, serializer,
                new MessageLineage(false), tracing.messageTracing());

        publisher.dispatch(event);
        tracing.consume(publishedHeaders());

        var published = tracing.onlySpan(MessageTracing.PUBLISH_OBSERVATION);
        var consumed = tracing.onlySpan(CONSUME);
        assertThat(consumed.getTraceId()).isEqualTo(published.getTraceId());
        assertThat(consumed.getParentSpanId()).isEqualTo(published.getSpanId());
    }

    @Test
    void messageWithoutTraceContextIsPublishedAsBeforeAndConsumedInANewTrace() {
        var publisher = new GenericSnsPublisher(snsTemplate, sqsUtil, serializer);

        publisher.dispatch(event);
        tracing.consume(Map.of());

        verify(snsTemplate).sendNotification(TOPIC_ARN, "{}", TestEvent.class.getName());
        assertThat(tracing.onlySpan(CONSUME).getParentSpanContext().isValid()).isFalse();
    }

    private Map<String, Object> publishedHeaders() {
        var notification = ArgumentCaptor.forClass(SnsNotification.class);
        verify(snsTemplate).sendNotification(eq(TOPIC_ARN), notification.capture());
        return notification.getValue().getHeaders();
    }
}
