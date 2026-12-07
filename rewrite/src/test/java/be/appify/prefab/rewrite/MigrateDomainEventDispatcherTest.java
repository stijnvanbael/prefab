package be.appify.prefab.rewrite;

import org.junit.jupiter.api.Test;
import org.openrewrite.config.Environment;
import org.openrewrite.java.JavaParser;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.java.Assertions.java;

class MigrateDomainEventDispatcherTest implements RewriteTest {
    /** The API of the previous release: the three generic publishers inherit {@code publish} from the dispatcher. */
    private static final String[] CLASSPATH = {
            """
            package be.appify.prefab.core.domain;
            public interface DomainEventDispatcher {
                boolean canDispatch(Class<?> eventType);
                void dispatch(Object event, String... topicOverrides);
                default void publish(Object event, String... topicOverrides) {}
            }
            """,
            """
            package be.appify.prefab.core.kafka;
            public class GenericKafkaProducer implements be.appify.prefab.core.domain.DomainEventDispatcher {
                public boolean canDispatch(Class<?> eventType) { return true; }
                public void dispatch(Object event, String... topicOverrides) {}
            }
            """,
            """
            package be.appify.prefab.core.pubsub;
            public class GenericPubSubPublisher implements be.appify.prefab.core.domain.DomainEventDispatcher {
                public boolean canDispatch(Class<?> eventType) { return true; }
                public void dispatch(Object event, String... topicOverrides) {}
            }
            """,
            """
            package be.appify.prefab.core.sns;
            public class GenericSnsPublisher implements be.appify.prefab.core.domain.DomainEventDispatcher {
                public boolean canDispatch(Class<?> eventType) { return true; }
                public void dispatch(Object event, String... topicOverrides) {}
            }
            """,
            """
            package shop;
            public class Outbox {
                public void publish(Object event) {}
            }
            """
    };

    @Override
    public void defaults(RecipeSpec spec) {
        spec.recipe(Environment.builder().scanYamlResources().build()
                        .activateRecipes("be.appify.prefab.rewrite.MigrateDomainEventDispatcher"))
                .parser(JavaParser.fromJavaVersion().dependsOn(CLASSPATH));
    }

    @Test
    void renamesPublishOnTheKafkaProducer() {
        rewriteRun(java("""
                package shop;

                import be.appify.prefab.core.kafka.GenericKafkaProducer;

                class Relay {
                    void relay(GenericKafkaProducer producer, Object event) {
                        producer.publish(event);
                        producer.publish(event, "orders", "audit");
                    }
                }
                """, """
                package shop;

                import be.appify.prefab.core.kafka.GenericKafkaProducer;

                class Relay {
                    void relay(GenericKafkaProducer producer, Object event) {
                        producer.dispatch(event);
                        producer.dispatch(event, "orders", "audit");
                    }
                }
                """));
    }

    @Test
    void renamesPublishOnThePubSubPublisher() {
        rewriteRun(java("""
                package shop;

                import be.appify.prefab.core.pubsub.GenericPubSubPublisher;

                class Relay {
                    void relay(GenericPubSubPublisher publisher, Object event) {
                        publisher.publish(event);
                        publisher.publish(event, "orders");
                    }
                }
                """, """
                package shop;

                import be.appify.prefab.core.pubsub.GenericPubSubPublisher;

                class Relay {
                    void relay(GenericPubSubPublisher publisher, Object event) {
                        publisher.dispatch(event);
                        publisher.dispatch(event, "orders");
                    }
                }
                """));
    }

    @Test
    void renamesPublishOnTheSnsPublisher() {
        rewriteRun(java("""
                package shop;

                import be.appify.prefab.core.sns.GenericSnsPublisher;

                class Relay {
                    void relay(GenericSnsPublisher publisher, Object event) {
                        publisher.publish(event);
                        publisher.publish(event, "orders");
                    }
                }
                """, """
                package shop;

                import be.appify.prefab.core.sns.GenericSnsPublisher;

                class Relay {
                    void relay(GenericSnsPublisher publisher, Object event) {
                        publisher.dispatch(event);
                        publisher.dispatch(event, "orders");
                    }
                }
                """));
    }

    @Test
    void renamesPublishThroughTheDispatcherType() {
        rewriteRun(java("""
                package shop;

                import be.appify.prefab.core.domain.DomainEventDispatcher;
                import java.util.List;

                class Relay {
                    void relay(List<DomainEventDispatcher> dispatchers, Object event) {
                        dispatchers.forEach(dispatcher -> dispatcher.publish(event));
                    }
                }
                """, """
                package shop;

                import be.appify.prefab.core.domain.DomainEventDispatcher;
                import java.util.List;

                class Relay {
                    void relay(List<DomainEventDispatcher> dispatchers, Object event) {
                        dispatchers.forEach(dispatcher -> dispatcher.dispatch(event));
                    }
                }
                """));
    }

    @Test
    void leavesAnUnrelatedPublishAlone() {
        rewriteRun(java("""
                package shop;

                class Relay {
                    void relay(Outbox outbox, Object event) {
                        outbox.publish(event);
                    }
                }
                """));
    }

    @Test
    void worksTogetherWithThePackageMoveOfTheUpgrade() {
        rewriteRun(spec -> spec.recipe(Environment.builder().scanYamlResources().build()
                        .activateRecipes("be.appify.prefab.rewrite.MoveMessagingRuntimePackages",
                                "be.appify.prefab.rewrite.MigrateDomainEventDispatcher")),
                java("""
                package shop;

                import be.appify.prefab.core.kafka.GenericKafkaProducer;
                import be.appify.prefab.core.pubsub.GenericPubSubPublisher;
                import be.appify.prefab.core.sns.GenericSnsPublisher;

                class Relay {
                    void relay(GenericKafkaProducer kafka, GenericPubSubPublisher pubSub, GenericSnsPublisher sns,
                            Object event) {
                        kafka.publish(event);
                        pubSub.publish(event);
                        sns.publish(event);
                    }
                }
                """, """
                package shop;

                import be.appify.prefab.kafka.GenericKafkaProducer;
                import be.appify.prefab.pubsub.GenericPubSubPublisher;
                import be.appify.prefab.sns.GenericSnsPublisher;

                class Relay {
                    void relay(GenericKafkaProducer kafka, GenericPubSubPublisher pubSub, GenericSnsPublisher sns,
                            Object event) {
                        kafka.dispatch(event);
                        pubSub.dispatch(event);
                        sns.dispatch(event);
                    }
                }
                """));
    }
}
