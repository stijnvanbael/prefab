package assertion;

import be.appify.prefab.core.annotations.Event;

@Event(topic = "product-created")
public record ProductCreated(String productId, String name) {
}
