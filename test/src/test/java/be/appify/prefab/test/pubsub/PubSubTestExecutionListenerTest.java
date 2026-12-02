package be.appify.prefab.test.pubsub;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.ApplicationContext;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.test.context.TestContext;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PubSubTestExecutionListenerTest {

    private final PubSubTestExecutionListener listener = new PubSubTestExecutionListener();

    @Test
    void containersMode_resetsPubSubSubscriptionsBeforeEachTest() {
        var cleaner = mock(PubSubTestCleaner.class);
        var context = context(cleaner, "true");

        listener.prepareTestInstance(context);

        verify(cleaner).resetSubscriptions();
    }

    @Test
    void inMemoryMode_doesNotResetAnything() {
        var cleaner = mock(PubSubTestCleaner.class);
        var context = context(cleaner, "false");

        listener.prepareTestInstance(context);

        verify(cleaner, never()).resetSubscriptions();
    }

    @SuppressWarnings("unchecked")
    private static TestContext context(PubSubTestCleaner cleaner, String containers) {
        var environment = new MockEnvironment().withProperty("prefab.test.containers", containers);
        var applicationContext = mock(ApplicationContext.class);
        when(applicationContext.getEnvironment()).thenReturn(environment);
        ObjectProvider<PubSubTestCleaner> provider = mock(ObjectProvider.class);
        doAnswer(invocation -> {
            var consumer = invocation.getArgument(0, java.util.function.Consumer.class);
            consumer.accept(cleaner);
            return null;
        }).when(provider).ifAvailable(any());
        when(applicationContext.getBeanProvider(eq(PubSubTestCleaner.class))).thenReturn(provider);
        var testContext = mock(TestContext.class);
        when(testContext.getApplicationContext()).thenReturn(applicationContext);
        return testContext;
    }
}
