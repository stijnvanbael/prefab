This shop was written against an older Prefab release and the build now warns about a deprecated setting. Orders
(`com.example.ordering.Order`) publish `com.example.ordering.OrderPlaced` to the Kafka topic `orders` as JSON when
they are created through `POST /orders`.

Update the code to the current Prefab API so no deprecated Prefab API is used, without changing behaviour: the event
stays on the same topic, partitioned by the order, and is still serialized as JSON.
