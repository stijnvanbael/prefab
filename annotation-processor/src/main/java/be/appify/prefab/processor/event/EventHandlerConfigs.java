package be.appify.prefab.processor.event;

import be.appify.prefab.core.annotations.EventHandlerConfig;

import static be.appify.prefab.core.annotations.EventHandlerConfig.DEFAULT_BACKOFF_MULTIPLIER;
import static be.appify.prefab.core.annotations.EventHandlerConfig.DEFAULT_DEAD_LETTER_TOPIC;
import static be.appify.prefab.core.annotations.EventHandlerConfig.DEFAULT_MAXIMUM_BACKOFF_MS;
import static be.appify.prefab.core.annotations.EventHandlerConfig.DEFAULT_MINIMUM_BACKOFF_MS;
import static be.appify.prefab.core.annotations.EventHandlerConfig.DEFAULT_RETRY_LIMIT;

/** Helpers for the messaging processor plugins to evaluate an {@link EventHandlerConfig}. */
public final class EventHandlerConfigs {

    private EventHandlerConfigs() {
    }

    /**
     * Determines whether the configuration is custom: dead lettering is disabled or the dead letter topic differs
     * from the default topic.
     *
     * @param config the configuration to evaluate, may be {@code null}
     * @return {@code true} if the configuration is custom
     */
    public static boolean hasCustomConfig(EventHandlerConfig config) {
        return config != null
                && (!config.deadLetteringEnabled() || !DEFAULT_DEAD_LETTER_TOPIC.equals(config.deadLetterTopic()));
    }

    /**
     * Determines whether dead lettering is enabled and uses a dead letter topic other than the default.
     *
     * @param config the configuration to evaluate, may be {@code null}
     * @return {@code true} if the dead letter topic is custom
     */
    public static boolean hasCustomDeadLetterTopic(EventHandlerConfig config) {
        return config != null && config.deadLetteringEnabled() && !DEFAULT_DEAD_LETTER_TOPIC.equals(config.deadLetterTopic());
    }

    /**
     * Determines whether any retry-related property differs from its default.
     *
     * @param config the configuration to evaluate, may be {@code null}
     * @return {@code true} if custom retry settings are present
     */
    public static boolean hasCustomRetries(EventHandlerConfig config) {
        return config != null && (
                !DEFAULT_RETRY_LIMIT.equals(config.retryLimit())
                || !DEFAULT_MINIMUM_BACKOFF_MS.equals(config.minimumBackoffMs())
                || !DEFAULT_MAXIMUM_BACKOFF_MS.equals(config.maximumBackoffMs())
                || !DEFAULT_BACKOFF_MULTIPLIER.equals(config.backoffMultiplier()));
    }

    /**
     * Determines whether the configuration explicitly overrides the Kafka {@code auto.offset.reset}.
     *
     * @param config the configuration to evaluate, may be {@code null}
     * @return {@code true} if a non-blank override is provided
     */
    public static boolean hasCustomAutoOffsetReset(EventHandlerConfig config) {
        return config != null && !config.autoOffsetReset().isBlank();
    }

    /**
     * Determines whether the configuration restricts which topics are consumed.
     *
     * @param config the configuration to evaluate, may be {@code null}
     * @return {@code true} if {@code consumeFromTopics} is non-empty
     */
    public static boolean hasConsumeFromTopicsFilter(EventHandlerConfig config) {
        return config != null && config.consumeFromTopics().length > 0;
    }
}
