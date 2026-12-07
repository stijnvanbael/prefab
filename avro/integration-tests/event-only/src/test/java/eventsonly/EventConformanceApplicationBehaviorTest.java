package eventsonly;

import be.appify.prefab.test.inmemory.messaging.MessageCodec;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigUtils;
import org.springframework.context.support.GenericApplicationContext;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

class EventConformanceApplicationBehaviorTest {
    @Test
    void schemaFirstContractCanOptOutOfBothConformanceTests() {
        var loader = getClass().getClassLoader();

        assertThat(loader.getResource("eventsonly/contract/IgnoredShipmentEventConformanceTest.class")).isNull();
        assertThat(loader.getResource("eventsonly/contract/IgnoredShipmentEventFormatConformanceTest.class")).isNull();
    }

    @Test
    void reportsWhenTheApplicationHasNoCodec() {
        try (var context = new GenericApplicationContext()) {
            AnnotationConfigUtils.registerAnnotationConfigProcessors(context);
            context.refresh();
            var generated = new OrderCreatedEventConformanceTest();
            context.getAutowireCapableBeanFactory().autowireBean(generated);

            assertThatThrownBy(generated::roundTripsOrderCreatedOnTopic0)
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessage("No platform MessageCodec registered for event OrderCreated");
        }
    }

    @Test
    void reportsWhenNoRegisteredCodecSupportsTheEvent() {
        try (var context = new GenericApplicationContext()) {
            AnnotationConfigUtils.registerAnnotationConfigProcessors(context);
            context.registerBean(MessageCodec.class, () -> mock(MessageCodec.class));
            context.refresh();
            var generated = new OrderCreatedEventConformanceTest();
            context.getAutowireCapableBeanFactory().autowireBean(generated);

            assertThatThrownBy(generated::roundTripsOrderCreatedOnTopic0)
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessage("No platform MessageCodec registered for event OrderCreated");
        }
    }
}
