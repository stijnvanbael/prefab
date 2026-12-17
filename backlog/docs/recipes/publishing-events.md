# Publishing events

**Budget:** 750 tokens. **Verified example:** [Customer aggregate](../../../examples/showcase/src/main/java/be/appify/prefab/example/showcase/customer/Customer.java), [event contract](../../../examples/showcase/src/main/java/be/appify/prefab/example/showcase/customer/CustomerRegistered.java), and [event integration test](../../../examples/showcase/src/test/java/be/appify/prefab/example/showcase/customer/CustomerIntegrationTest.java).

Declare a record with `@Event(topic = "...")`. Bind one publisher handle as a `static final EventPublisher<E>` on the aggregate, then publish the event after the state transition in its create or update method.

**Rules**
- Include the aggregate reference in the event when consumers need to correlate it.
- Put `@PartitioningKey` on the stable key used to order related events.
- Choose another format with `format = AvroFormat.class` (JSON is the default).
  Avro requires `prefab-avro` as an application dependency and `prefab-avro-processor` with `provided` scope;
  `prefab-core` does not include the Avro runtime.
- Avro on Pub/Sub and SNS/SQS names its writer schema in the payload; to read a message written with an older version, register that schema with `AvroFormat.registerWriterSchema` from an `AvroFormatCustomizer` bean.
- For code-first Avro events, the schema namespace defaults to the Java package; use `@AvroSchema(namespace = "...")` to override it.
- Test the event payload and the state transition that caused publication. Collect events with `@TestEventConsumer EventConsumer<E>`; leave out `topic`, it is the one of the `@Event` of `E`.
- To carry message causes as transport metadata, set `prefab.lineage.enabled=true`; see [message lineage](../feature-guides.md#message-lineage).
- To keep one distributed trace across the broker, add a Micrometer tracing bridge; Prefab writes and reads the trace headers. Never copy them by hand; see [distributed tracing](../feature-guides.md#distributed-tracing-across-brokers).

**Common mistake:** implementing a publishing interface or publishing directly through infrastructure. Bind an `EventPublisher` with `EventPublisher.bind(Event.class)` and use its `publish` method.

Details: [event publishing](../feature-guides.md#72-event-publishing), [event reference](../annotation-reference.md#event).
