Enable message lineage for this application. When a client creates an order with a `prefab-message-id`
HTTP header, the order event published to `orders` must have its own message ID and identify that request
as its cause. Keep message metadata out of the event payload.
