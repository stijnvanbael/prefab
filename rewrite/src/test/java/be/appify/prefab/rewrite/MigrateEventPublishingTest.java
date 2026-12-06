package be.appify.prefab.rewrite;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.openrewrite.java.JavaParser;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.openrewrite.java.Assertions.java;

class MigrateEventPublishingTest implements RewriteTest {
    /** The publication API of the previous release; it is on the classpath when the recipe runs. */
    private static final String PUBLISHES_EVENTS = """
            package be.appify.prefab.core.domain;
            public interface PublishesEvents {
                default void publish(Object event) {}
                static void publishEvent(Object event) {}
            }
            """;
    private static final String DOMAIN_EVENT_PUBLISHER = """
            package be.appify.prefab.core.domain;
            public abstract class DomainEventPublisher {
                public static DomainEventPublisher getInstance() { return null; }
                public abstract void publish(Object event);
            }
            """;
    private static final String EVENT_PUBLISHER = """
            package be.appify.prefab.core.domain;
            public final class EventPublisher<E> {
                public static <E> EventPublisher<E> bind(Class<E> type) { return null; }
                public void publish(E event) {}
            }
            """;
    private static final String EVENTS = """
            package shop;
            public record OrderCreated(String customer) {}
            """;
    private static final String SHIPPED = """
            package shop;
            public record OrderShipped(String customer) {}
            """;
    private static final String FAMILY = """
            package shop;
            public sealed interface PaymentEvent {
                record Received(String payment) implements PaymentEvent {}
            }
            """;
    private static final String GENERIC = """
            package shop;
            public record Changed<T>(T value) {}
            """;

    @Override
    public void defaults(RecipeSpec spec) {
        spec.recipe(new MigrateEventPublishing())
                .parser(JavaParser.fromJavaVersion()
                        .dependsOn(PUBLISHES_EVENTS, DOMAIN_EVENT_PUBLISHER, EVENT_PUBLISHER, EVENTS, SHIPPED, FAMILY,
                                GENERIC));
    }

    @Test
    void bindsAPublisherInTheAggregateAndDropsPublishesEvents() {
        rewriteRun(java("""
                package shop;

                import be.appify.prefab.core.domain.PublishesEvents;

                public record Order(String customer) implements PublishesEvents {
                    public Order {
                        publish(new OrderCreated(customer));
                    }

                    public Order ship() {
                        publish(new OrderShipped(customer));
                        this.publish(new OrderCreated(customer));
                        return this;
                    }
                }
                """, """
                package shop;

                import be.appify.prefab.core.domain.EventPublisher;

                public record Order(String customer) {
                    private static final EventPublisher<OrderCreated> ORDER_CREATED = EventPublisher.bind(OrderCreated.class);
                    private static final EventPublisher<OrderShipped> ORDER_SHIPPED = EventPublisher.bind(OrderShipped.class);
                    public Order {
                        ORDER_CREATED.publish(new OrderCreated(customer));
                    }

                    public Order ship() {
                        ORDER_SHIPPED.publish(new OrderShipped(customer));
                        ORDER_CREATED.publish(new OrderCreated(customer));
                        return this;
                    }
                }
                """));
    }

    @Test
    void keepsOtherInterfaces() {
        rewriteRun(java("""
                package shop;

                import be.appify.prefab.core.domain.PublishesEvents;
                import java.io.Serializable;

                public class Order implements PublishesEvents, Serializable {
                    void create(String customer) {
                        publish(new OrderCreated(customer));
                    }
                }
                """, """
                package shop;

                import be.appify.prefab.core.domain.EventPublisher;
                import java.io.Serializable;

                public class Order implements Serializable {
                    private static final EventPublisher<OrderCreated> ORDER_CREATED = EventPublisher.bind(OrderCreated.class);
                    void create(String customer) {
                        ORDER_CREATED.publish(new OrderCreated(customer));
                    }
                }
                """));
    }

    @Test
    void migratesStaticPublicationOutsideAggregates() {
        rewriteRun(java("""
                package shop;

                import be.appify.prefab.core.domain.DomainEventPublisher;
                import be.appify.prefab.core.domain.PublishesEvents;

                class Checkout {
                    void complete(OrderCreated created, OrderShipped shipped) {
                        PublishesEvents.publishEvent(created);
                        DomainEventPublisher.getInstance().publish(shipped);
                    }
                }
                """, """
                package shop;

                import be.appify.prefab.core.domain.EventPublisher;

                class Checkout {
                    private static final EventPublisher<OrderCreated> ORDER_CREATED = EventPublisher.bind(OrderCreated.class);
                    private static final EventPublisher<OrderShipped> ORDER_SHIPPED = EventPublisher.bind(OrderShipped.class);
                    void complete(OrderCreated created, OrderShipped shipped) {
                        ORDER_CREATED.publish(created);
                        ORDER_SHIPPED.publish(shipped);
                    }
                }
                """));
    }

    @Test
    void reusesAnExistingPublisherField() {
        rewriteRun(java("""
                package shop;

                import be.appify.prefab.core.domain.EventPublisher;
                import be.appify.prefab.core.domain.PublishesEvents;

                public class Order implements PublishesEvents {
                    private static final EventPublisher<OrderCreated> CREATED = EventPublisher.bind(OrderCreated.class);

                    void create(String customer) {
                        publish(new OrderCreated(customer));
                    }
                }
                """, """
                package shop;

                import be.appify.prefab.core.domain.EventPublisher;

                public class Order {
                    private static final EventPublisher<OrderCreated> CREATED = EventPublisher.bind(OrderCreated.class);

                    void create(String customer) {
                        CREATED.publish(new OrderCreated(customer));
                    }
                }
                """));
    }

    @Test
    void bindsInlineInAnInterface() {
        rewriteRun(java("""
                package shop;

                import be.appify.prefab.core.domain.PublishesEvents;

                interface Orders {
                    default void created(OrderCreated event) {
                        PublishesEvents.publishEvent(event);
                    }
                }
                """, """
                package shop;

                import be.appify.prefab.core.domain.EventPublisher;

                interface Orders {
                    default void created(OrderCreated event) {
                        EventPublisher.bind(OrderCreated.class).publish(event);
                    }
                }
                """));
    }

    @Test
    void bindsANestedEventType() {
        rewriteRun(java("""
                package shop;

                import be.appify.prefab.core.domain.PublishesEvents;

                public record Payment(String id) implements PublishesEvents {
                    public Payment {
                        publish(new PaymentEvent.Received(id));
                    }
                }
                """, """
                package shop;

                import be.appify.prefab.core.domain.EventPublisher;

                public record Payment(String id) {
                    private static final EventPublisher<PaymentEvent.Received> RECEIVED = EventPublisher.bind(PaymentEvent.Received.class);
                    public Payment {
                        RECEIVED.publish(new PaymentEvent.Received(id));
                    }
                }
                """));
    }

    @Test
    void leavesAGenericEventAlone() {
        rewriteRun(java("""
                package shop;

                import be.appify.prefab.core.domain.PublishesEvents;

                class Settings implements PublishesEvents {
                    void change(String value) {
                        publish(new Changed<>(value));
                    }
                }
                """));
    }

    @Test
    void leavesAnEventOfUnknownTypeAlone() {
        rewriteRun(java("""
                package shop;

                import be.appify.prefab.core.domain.PublishesEvents;

                class Relay {
                    void relay(Object event) {
                        PublishesEvents.publishEvent(event);
                    }
                }
                """));
    }

    @Test
    void leavesOtherPublishersAlone() {
        rewriteRun(java("""
                package shop;

                import be.appify.prefab.core.domain.DomainEventPublisher;

                class Relay {
                    void relay(DomainEventPublisher publisher, OrderCreated event) {
                        publisher.publish(event);
                    }
                }
                """));
    }

    @ParameterizedTest
    @CsvSource({"OrderCreated,ORDER_CREATED", "Outer.HTTPRequestSent,HTTP_REQUEST_SENT", "V2Event,V2_EVENT"})
    void namesTheFieldAfterTheEvent(String className, String constant) {
        assertThat(MigrateEventPublishing.constantName(className)).isEqualTo(constant);
    }
}
