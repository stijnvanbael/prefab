package be.appify.prefab.test.sns;

import be.appify.prefab.test.inmemory.TestInfrastructureMode;
import org.springframework.core.Ordered;
import org.springframework.test.context.TestContext;
import org.springframework.test.context.support.AbstractTestExecutionListener;
import org.springframework.util.ClassUtils;

/**
 * Gives every test a clean messaging slate on real SNS/SQS infrastructure.
 * <p>
 * {@link be.appify.prefab.test.persistence.PersistenceTestExecutionListener} removes all rows before each test, while
 * SQS queues keep unprocessed messages. Events published by an earlier test can therefore arrive once a later test has
 * emptied its tables; handlers then fail on a missing target and are retried inline on the queue's single polling
 * thread, starving subsequent valid events. This listener runs first: it interrupts handlers that are retrying a
 * message and purges every subscribed queue before persistence is cleaned.
 * <p>
 * Only active in containers mode; the in-memory bus needs no isolation. Production processing semantics
 * (retry, dead-letter) are untouched. Registered by default via {@code META-INF/spring.factories}.
 */
public class SnsTestExecutionListener extends AbstractTestExecutionListener {

    /** Constructs a new SnsTestExecutionListener. */
    public SnsTestExecutionListener() {
    }

    @Override
    public int getOrder() {
        return Ordered.LOWEST_PRECEDENCE - 300;
    }

    @Override
    public void prepareTestInstance(TestContext testContext) {
        if (!ClassUtils.isPresent("be.appify.prefab.core.sns.SqsUtil",
                SnsTestExecutionListener.class.getClassLoader())
                || !TestInfrastructureMode.containersEnabled(testContext.getApplicationContext())) {
            return;
        }
        testContext.getApplicationContext().getBeanProvider(SnsTestCleaner.class).ifAvailable(SnsTestCleaner::resetSubscriptions);
    }
}
