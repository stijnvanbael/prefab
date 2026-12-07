package be.appify.prefab.rewrite;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.openrewrite.java.JavaParser;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;
import org.openrewrite.test.TypeValidation;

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
    /** An event generated from an AVSC file lives in the package of its contract, not in the aggregate's. */
    private static final String DISPATCHED = """
            package shipping;
            public record ShipmentDispatched(String trackingNumber) implements ShipmentEvent {}
            """;
    private static final String SHIPMENT_EVENT = """
            package shipping;
            public sealed interface ShipmentEvent permits ShipmentDispatched {
                record Delayed(String reason) {}
            }
            """;
    private static final String SHIPMENTS = """
            package shipping;
            public final class Shipments {
                public static ShipmentDispatched dispatched(String id) { return null; }
                public static ShipmentEvent.Delayed delayed(String id) { return null; }
            }
            """;

    @Override
    public void defaults(RecipeSpec spec) {
        spec.recipe(new MigrateEventPublishing())
                .parser(JavaParser.fromJavaVersion()
                        .dependsOn(PUBLISHES_EVENTS, DOMAIN_EVENT_PUBLISHER, EVENT_PUBLISHER, EVENTS, SHIPPED, FAMILY,
                                GENERIC, DISPATCHED, SHIPMENT_EVENT, SHIPMENTS));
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
    void importsAnEventOfAnotherPackageThatTheFileDoesNotName() {
        rewriteRun(java("""
                package shop;

                import be.appify.prefab.core.domain.PublishesEvents;
                import shipping.Shipments;

                public record Sale(String id) implements PublishesEvents {
                    public Sale pay() {
                        publish(Shipments.dispatched(id));
                        return this;
                    }
                }
                """, """
                package shop;

                import be.appify.prefab.core.domain.EventPublisher;
                import shipping.ShipmentDispatched;
                import shipping.Shipments;

                public record Sale(String id) {
                    private static final EventPublisher<ShipmentDispatched> SHIPMENT_DISPATCHED = EventPublisher.bind(ShipmentDispatched.class);
                    public Sale pay() {
                        SHIPMENT_DISPATCHED.publish(Shipments.dispatched(id));
                        return this;
                    }
                }
                """));
    }

    @Test
    void importsTheOuterTypeOfANestedEventOfAnotherPackage() {
        rewriteRun(java("""
                package shop;

                import be.appify.prefab.core.domain.PublishesEvents;
                import shipping.Shipments;

                public record Sale(String id) implements PublishesEvents {
                    public Sale delay() {
                        publish(Shipments.delayed(id));
                        return this;
                    }
                }
                """, """
                package shop;

                import be.appify.prefab.core.domain.EventPublisher;
                import shipping.ShipmentEvent;
                import shipping.Shipments;

                public record Sale(String id) {
                    private static final EventPublisher<ShipmentEvent.Delayed> DELAYED = EventPublisher.bind(ShipmentEvent.Delayed.class);
                    public Sale delay() {
                        DELAYED.publish(Shipments.delayed(id));
                        return this;
                    }
                }
                """));
    }

    @Test
    void importsAnEventOfAnotherPackageWhenBindingInline() {
        rewriteRun(java("""
                package shop;

                import be.appify.prefab.core.domain.PublishesEvents;
                import shipping.Shipments;

                interface Sales {
                    default void pay(String id) {
                        PublishesEvents.publishEvent(Shipments.dispatched(id));
                    }
                }
                """, """
                package shop;

                import be.appify.prefab.core.domain.EventPublisher;
                import shipping.ShipmentDispatched;
                import shipping.Shipments;

                interface Sales {
                    default void pay(String id) {
                        EventPublisher.bind(ShipmentDispatched.class).publish(Shipments.dispatched(id));
                    }
                }
                """));
    }

    @Test
    void doesNotImportAnEventTheFileAlreadyImports() {
        rewriteRun(java("""
                package shop;

                import be.appify.prefab.core.domain.PublishesEvents;
                import shipping.ShipmentDispatched;

                public record Sale(String id) implements PublishesEvents {
                    public Sale pay() {
                        publish(new ShipmentDispatched(id));
                        return this;
                    }
                }
                """, """
                package shop;

                import be.appify.prefab.core.domain.EventPublisher;
                import shipping.ShipmentDispatched;

                public record Sale(String id) {
                    private static final EventPublisher<ShipmentDispatched> SHIPMENT_DISPATCHED = EventPublisher.bind(ShipmentDispatched.class);
                    public Sale pay() {
                        SHIPMENT_DISPATCHED.publish(new ShipmentDispatched(id));
                        return this;
                    }
                }
                """));
    }

    /** The version in the pom is already the new one, so the removed publication API is not on the classpath. */
    private void withoutThePreviousPublicationApi(RecipeSpec spec) {
        spec.parser(JavaParser.fromJavaVersion().dependsOn(EVENT_PUBLISHER, EVENTS, SHIPPED))
                .typeValidationOptions(TypeValidation.none());
    }

    @Test
    void migratesAnAggregateWhenPublishesEventsIsNoLongerOnTheClasspath() {
        rewriteRun(this::withoutThePreviousPublicationApi, java("""
                package shop;

                import be.appify.prefab.core.domain.PublishesEvents;

                public record Order(String customer) implements PublishesEvents {
                    public Order {
                        publish(new OrderCreated(customer));
                    }

                    public Order ship() {
                        this.publish(new OrderShipped(customer));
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
                        return this;
                    }
                }
                """));
    }

    @Test
    void migratesStaticPublicationWhenThePreviousApiIsNoLongerOnTheClasspath() {
        rewriteRun(this::withoutThePreviousPublicationApi, java("""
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
    void keepsPublishesEventsOfAnAggregateWithAnEventItCannotBind() {
        rewriteRun(this::withoutThePreviousPublicationApi, java("""
                package shop;

                import be.appify.prefab.core.domain.PublishesEvents;

                class Relay implements PublishesEvents {
                    void relay(Object event) {
                        publish(event);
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
