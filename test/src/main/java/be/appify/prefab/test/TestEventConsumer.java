package be.appify.prefab.test;

import be.appify.prefab.core.api.PrefabApi;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Annotation to mark a field as a unified test event consumer for a specific topic.
 * <p>
 * The field should be of type {@link EventConsumer}. This annotation works with Kafka, Pub/Sub, and SNS/SQS,
 * making it easy to pivot between messaging platforms without changing the test code.
 * </p>
 * <p>Example usage:</p>
 * <pre>
 * {@code
 * @TestEventConsumer
 * EventConsumer<UserEvent> userConsumer;
 * }
 * </pre>
 * <p>The topic comes from the {@code @Event} of {@code UserEvent}; set {@code topic} to override it.</p>
 */
@Documented
@Target(ElementType.FIELD)
@Retention(RetentionPolicy.RUNTIME)
@PrefabApi
public @interface TestEventConsumer {
    /**
     * The topic to consume from. Supports both plain text topic names and Spring property placeholders.
     * When empty, the topic is the one declared by the {@code @Event} of the field's event type, including the
     * declaration of a sealed parent and the binding of a generic event. The test context fails when that type
     * declares no topic or several.
     *
     * @return the topic name, empty to infer it from the event type
     */
    String topic() default "";
}
