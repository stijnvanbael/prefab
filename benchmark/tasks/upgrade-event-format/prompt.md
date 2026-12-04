Orders (`com.example.ordering.Order`) publish `com.example.ordering.OrderPlaced` to the Kafka topic `orders` as JSON
when they are created through `POST /orders`. The event currently relies on Prefab's default format.

Make the JSON format explicit using the current Prefab API, without changing behaviour: the event stays on the same
topic, partitioned by the order, and is still serialized as JSON.
