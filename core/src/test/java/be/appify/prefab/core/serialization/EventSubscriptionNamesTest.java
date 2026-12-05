package be.appify.prefab.core.serialization;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class EventSubscriptionNamesTest {
    @Test
    void preservesFullIdentityWithinBrokerLimits() {
        var owner = "example." + "VeryLongHandlerOwner".repeat(12);
        var first = EventSubscriptionNames.name(owner, "example.Changed<java.lang.String>", "shared");

        assertThat(first).hasSizeLessThanOrEqualTo(80).matches("[a-zA-Z][a-zA-Z0-9_-]+");
        assertThat(EventSubscriptionNames.name(owner, "example.Changed<java.lang.String>", "shared")).isEqualTo(first);
        assertThat(EventSubscriptionNames.name(owner, "example.Changed<java.lang.Integer>", "shared")).isNotEqualTo(first);
        assertThat(EventSubscriptionNames.name(owner, "example.Changed<java.lang.String>", "other")).isNotEqualTo(first);
        assertThat(EventSubscriptionNames.name(owner + "Other", "example.Changed<java.lang.String>", "shared"))
                .isNotEqualTo(first);
    }

    @Test
    void qualifiesTopicBoundNameWithApplication() {
        assertThat(EventSubscriptionNames.qualify("shop", "order-projection-on-order-created-order-events"))
                .isEqualTo("shop-order-projection-on-order-created-order-events");
    }

    @Test
    void separatesApplicationsHandlingTheSameEvent() {
        assertThat(EventSubscriptionNames.qualify("shop", "order-projection-on-order-created"))
                .isNotEqualTo(EventSubscriptionNames.qualify("billing", "order-projection-on-order-created"));
    }

    @Test
    void qualifiesGenericEventNameDeterministicallyWithinLimit() {
        var generic = EventSubscriptionNames.name("example.Handler", "example.Changed<java.lang.String>", "shared");

        var qualified = EventSubscriptionNames.qualify("shop", generic);

        assertThat(qualified).hasSizeLessThanOrEqualTo(80).startsWith("shop-prefab-")
                .isEqualTo(EventSubscriptionNames.qualify("shop", generic))
                .isNotEqualTo(EventSubscriptionNames.qualify("billing", generic));
    }

    @Test
    void keepsNameThatAlreadyContainsApplication() {
        assertThat(EventSubscriptionNames.qualify("shop", "shop-streams-source-sales"))
                .isEqualTo("shop-streams-source-sales");
    }
}
