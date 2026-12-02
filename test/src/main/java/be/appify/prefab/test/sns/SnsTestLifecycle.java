package be.appify.prefab.test.sns;

import be.appify.prefab.core.sns.SqsUtil;
import javax.annotation.PreDestroy;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.stereotype.Component;

/**
 * Lifecycle management for SNS/SQS tests.
 */
@Component
@ConditionalOnBean(SqsUtil.class)
public class SnsTestLifecycle {
    private final SnsTestCleaner cleaner;

    /**
     * Constructs a new SnsTestLifecycle.
     *
     * @param cleaner the SNS/SQS test cleaner
     */
    public SnsTestLifecycle(SnsTestCleaner cleaner) {
        this.cleaner = cleaner;
    }

    /**
     * Cleans up all SNS topics and SQS queues when the context is destroyed.
     */
    @PreDestroy
    public void cleanUp() {
        cleaner.deleteAllQueues();
        cleaner.deleteAllTopics();
    }
}
