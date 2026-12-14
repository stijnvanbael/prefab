package be.appify.prefab.test;

import be.appify.prefab.core.annotations.Event;
import java.lang.reflect.Field;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class EventConsumerTopicsTest {

    private final MockEnvironment environment = new MockEnvironment().withProperty("topics.orders", "orders-from-env");

    @Event(topic = "orders")
    record OrderPlaced(String id) {
    }

    @Event(topic = "${topics.orders}")
    record OrderShipped(String id) {
    }

    sealed interface AccountEvent permits Opened, Closed {
    }

    @Event(topic = "accounts")
    sealed interface AccountEvents permits Credited, Debited {
    }

    record Credited() implements AccountEvents {
    }

    record Debited() implements AccountEvents {
    }

    record Opened() implements AccountEvent {
    }

    record Closed() implements AccountEvent {
    }

    @Event(topic = "customers", typeArguments = String.class)
    @Event(topic = "products", typeArguments = Integer.class)
    record Changed<T>(T payload) {
    }

    @Event(topic = "first")
    @Event(topic = "second")
    record Ambiguous(String id) {
    }

    @Event(topic = {"left", "right"})
    record Fanout(String id) {
    }

    @Event(topic = "same", platform = Event.Platform.KAFKA)
    @Event(topic = "same", platform = Event.Platform.PUB_SUB)
    record SameTopicTwice(String id) {
    }

    record Undeclared(String id) {
    }

    static class Fixture {
        @TestEventConsumer
        EventConsumer<OrderPlaced> inferred;
        @TestEventConsumer(topic = "explicit")
        EventConsumer<OrderPlaced> explicit;
        @TestEventConsumer(topic = "${topics.orders}")
        EventConsumer<OrderPlaced> explicitPlaceholder;
        @TestEventConsumer
        EventConsumer<OrderShipped> inferredPlaceholder;
        @TestEventConsumer
        EventConsumer<AccountEvents> sealedParent;
        @TestEventConsumer
        EventConsumer<Credited> sealedChild;
        @TestEventConsumer
        EventConsumer<Changed<String>> genericCustomers;
        @TestEventConsumer
        EventConsumer<Changed<Integer>> genericProducts;
        @TestEventConsumer
        EventConsumer<Changed<Long>> genericUnbound;
        @TestEventConsumer
        EventConsumer<Ambiguous> ambiguous;
        @TestEventConsumer
        EventConsumer<Fanout> fanout;
        @TestEventConsumer
        EventConsumer<SameTopicTwice> sameTopicTwice;
        @TestEventConsumer
        EventConsumer<Undeclared> undeclared;
        @TestEventConsumer
        EventConsumer<Opened> unannotatedSealedParent;
        @TestEventConsumer
        @SuppressWarnings("rawtypes")
        EventConsumer raw;
        @SuppressWarnings("unused")
        EventConsumer<OrderPlaced> notAnnotated;
    }

    private String topicOf(String fieldName) throws NoSuchFieldException {
        return EventConsumerTopics.topicOf(field(fieldName), environment);
    }

    private static Field field(String name) throws NoSuchFieldException {
        return Fixture.class.getDeclaredField(name);
    }

    @Test
    void infersTheTopicFromTheEventOfTheFieldType() throws Exception {
        assertThat(topicOf("inferred")).isEqualTo("orders");
    }

    @Test
    void anExplicitTopicWins() throws Exception {
        assertThat(topicOf("explicit")).isEqualTo("explicit");
    }

    @Test
    void resolvesPlaceholdersOfExplicitAndInferredTopics() throws Exception {
        assertThat(topicOf("explicitPlaceholder")).isEqualTo("orders-from-env");
        assertThat(topicOf("inferredPlaceholder")).isEqualTo("orders-from-env");
    }

    @Test
    void usesTheDeclarationOfASealedParent() throws Exception {
        assertThat(topicOf("sealedParent")).isEqualTo("accounts");
        assertThat(topicOf("sealedChild")).isEqualTo("accounts");
    }

    @Test
    void usesTheDeclarationThatMatchesTheBindingOfAGenericEvent() throws Exception {
        assertThat(topicOf("genericCustomers")).isEqualTo("customers");
        assertThat(topicOf("genericProducts")).isEqualTo("products");
    }

    @Test
    void acceptsRepeatedDeclarationsOfTheSameTopic() throws Exception {
        assertThat(topicOf("sameTopicTwice")).isEqualTo("same");
    }

    @Test
    void failsWithTheFieldAndTypeWhenTheTypeDeclaresNoTopic() {
        assertThatThrownBy(() -> topicOf("undeclared"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Fixture.undeclared")
                .hasMessageContaining(Undeclared.class.getTypeName())
                .hasMessageContaining("declares no @Event topic");
    }

    @Test
    void failsWhenAGenericBindingIsNotDeclared() {
        assertThatThrownBy(() -> topicOf("genericUnbound"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Fixture.genericUnbound")
                .hasMessageContaining("Changed<java.lang.Long>");
    }

    @Test
    void failsWhenAnUnannotatedSealedParentIsTheOnlyParent() {
        assertThatThrownBy(() -> topicOf("unannotatedSealedParent"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Fixture.unannotatedSealedParent");
    }

    @Test
    void failsWithAllTopicsWhenTheTypeDeclaresSeveral() {
        assertThatThrownBy(() -> topicOf("ambiguous"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Fixture.ambiguous")
                .hasMessageContaining(Ambiguous.class.getTypeName())
                .hasMessageContaining("several topics")
                .hasMessageContaining(List.of("first", "second").toString());
        assertThatThrownBy(() -> topicOf("fanout"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("[left, right]");
    }

    @Test
    void failsWhenTheFieldDoesNotNameItsEventType() {
        assertThatThrownBy(() -> topicOf("raw"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Fixture.raw")
                .hasMessageContaining("EventConsumer<EventType>");
    }

    @Test
    void rejectsAFieldWithoutTheAnnotation() {
        assertThatThrownBy(() -> topicOf("notAnnotated"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Fixture.notAnnotated");
    }
}
