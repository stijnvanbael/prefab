# Publishing events

**Budget:** 750 tokens. **Verified example:** [Customer aggregate](../../../examples/showcase/src/main/java/be/appify/prefab/example/showcase/customer/Customer.java), [event contract](../../../examples/showcase/src/main/java/be/appify/prefab/example/showcase/customer/CustomerRegistered.java), and [event integration test](../../../examples/showcase/src/test/java/be/appify/prefab/example/showcase/customer/CustomerIntegrationTest.java).

Declare a record with `@Event(topic = "...")`. Bind one publisher handle as a `static final EventPublisher<E>` on the aggregate, then publish the event after the state transition in its create or update method.

**Rules**
- Include the aggregate reference in the event when consumers need to correlate it.
- Put `@PartitioningKey` on the stable key used to order related events.
- Choose another format with `format = AvroFormat.class` (JSON is the default; `serialization = ...` is deprecated).
  Avro requires `prefab-avro` as an application dependency and `prefab-avro-processor` on the annotation-processor path;
  `prefab-core` does not include the Avro runtime.
- For code-first Avro events, the schema namespace defaults to the Java package; use `@AvroSchema(namespace = "...")` to override it.
- Test the event payload and the state transition that caused publication.
- To carry message causes as transport metadata, set `prefab.lineage.enabled=true`; see [message lineage](../feature-guides.md#message-lineage).

**Common mistake:** using deprecated `PublishesEvents` or publishing directly through `DomainEventPublisher`. Use `EventPublisher.bind(Event.class)` and its `publish` method.

Details: [event publishing](../feature-guides.md#72-event-publishing), [event reference](../annotation-reference.md#event).
