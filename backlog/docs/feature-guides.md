# Feature Guides

**Part of the [Prefab Developer Guide](developer-guide.md)**

---

## Table of Contents

- [7.1 REST CRUD Operations](#71-rest-crud-operations)
- [7.2 Event Publishing](#72-event-publishing)
- [7.3 Event Handling](#73-event-handling)
- [7.4 Avro / AVSC-first Events](#74-avro--avsc-first-events)
- [7.5 Audit Trail](#75-audit-trail)
- [7.6 Multi-tenancy](#76-multi-tenancy)
- [7.7 Binary / File Fields](#77-binary--file-fields)
- [7.8 Async Commit Pattern](#78-async-commit-pattern)
- [7.9 Nested Value Objects and Embedded Types](#79-nested-value-objects-and-embedded-types)
- [7.10 Repository Mixins](#710-repository-mixins)
- [7.11 SSE Streaming](#711-sse-streaming)
- [7.12 Unit Testing Domain Events](#712-unit-testing-domain-events)
- [7.13 Custom PostgreSQL Types with @DbColumn](#713-custom-postgresql-types-with-dbcolumn)
- [7.14 Event Consumer Ordering and Hot-Key Stability](#714-event-consumer-ordering-and-hot-key-stability)
- [7.15 Streams DSL Baseline (Kafka Source/Sink)](#715-streams-dsl-baseline-kafka-sourcesink)
- [7.16 Per-aggregate Plugin Overrides](#716-per-aggregate-plugin-overrides)
- [7.17 Autocomplete Endpoints](#717-autocomplete-endpoints)
- [7.18 Aggregate-bound frontend views](#718-aggregate-bound-frontend-views)
- [7.19 Security and API Documentation](#719-security-and-api-documentation)
- [7.20 Integration Tests: In-memory or Containers](#720-integration-tests-in-memory-or-containers)
- [7.21 Run an Application Locally without Infrastructure](#721-run-an-application-locally-without-infrastructure)

---

## 7.1 REST CRUD Operations

A complete CRUD aggregate with all operations:

```java

@Aggregate
@GetById
@GetList
public record Product(
        @Id Reference<Product> id,
        @Version long version,
        @NotNull @Size(max = 255) String name,
        @Filter double price,
        @Text String description
) {
    @Create
    public Product(@NotNull String name, double price, @Text String description) {
        this(Reference.create(), 0L, name, price, description);
    }

    @Update
    public Product updateDetails(@NotNull String name, double price) {
        return new Product(id, version, name, price, description);
    }

    @RestEndpoint(path = "/description")
    @Update
    public Product updateDescription(String description) {
        return new Product(id, version, name, price, description);
    }

    @Delete
    public void delete() {
    }
}
```

Generated endpoints:

- `POST   /products`             — create
- `GET    /products/{id}`        — get by ID
- `GET    /products?price=9.99`  — paginated list with price filter
- `PUT    /products/{id}`        — update details
- `PUT    /products/{id}/description` — update description
- `DELETE /products/{id}`        — delete

Return a new aggregate from every aggregate `@Update` instead of mutating the existing instance.
Void and non-aggregate return types are compile-time errors for aggregate updates; `ViewCommands`
methods are not subject to this requirement. For `@AsyncCommit`, publish the event and return `this`;
the service does not persist the return value.
See the [`@Update` reference](annotation-reference.md#update) for migration details.

To get a stable order (and stable paging), declare a default sort order on `@GetList`:
`@GetList(sorted = @SortOrder(property = "name"))`. It applies only when the request has no `sort` parameter;
an explicit `?sort=price,desc` replaces it entirely. It combines with filters, paging, tenant and parent.
The generated service applies the default sort itself, so it holds for every frontend and for code that calls the
service directly. The service also caps the page size at `prefab.list.max-page-size` and rejects a sort on a property
that is not a field of the response with `400`; see the [list rules](annotation-reference.md#getlist).

### Nullability annotations

Use JSpecify's `org.jspecify.annotations.Nullable` to mark an optional value:

```java
import org.jspecify.annotations.Nullable;

public record ProductDetails(String name, @Nullable String description) {}
```

Place `@Nullable` on the value itself. `@Nullable List<String>` makes the list optional; `List<@Nullable String>`
allows null elements but does not make the list optional. The same type-use placement is supported on record
components, fields, method return types and parameters, including array references and array components. Only a
nullable field/container affects persistence, REST requiredness, generated mothers and event compatibility; nullable
elements do not make the enclosing container nullable.

Prefab continues to recognize existing annotations whose simple name is `Nullable`, including
`jakarta.annotation.Nullable`, for source compatibility. Migrate imports to JSpecify; generated contracts emit only
JSpecify. A nullable marker keeps its existing optional semantics, including when a legacy and JSpecify marker both
appear; if both nullable and runtime validation annotations are present, nullable metadata still controls generated
optionality and the validation annotation retains its runtime behavior. No removal release for the legacy marker is
currently scheduled. Nullability annotations describe static contracts; they do not perform runtime validation. Keep Jakarta
Validation annotations such as `@NotNull`, `@Valid` and `@Size` for runtime validation, and keep Jakarta lifecycle
annotations such as `@PreDestroy`. No package-wide `@NullMarked` checking is enabled as part of this migration.

---

## 7.2 Event Publishing

Bind an `EventPublisher<E>` once in a `static final` aggregate field, then call its
`publish(event)` method from constructors or update methods. For non-generic events,
use `EventPublisher.bind(OrderCreated.class)`. A bound handle does not require the
aggregate to implement a publishing interface. The old `PublishesEvents` interface and direct
publication methods have been removed.

When an event subtype extends or implements a supertype annotated with `@Event`, Prefab generates a publisher for the
annotated supertype only. It does not generate one publisher class per concrete subtype.

```java

@Aggregate
public record Order(
        @Id Reference<Order> id,
        @Version long version,
        String customerName
) {
    private static final EventPublisher<OrderCreated> CREATED =
            EventPublisher.bind(OrderCreated.class);

    @Create
    public Order(String customerName) {
        this(Reference.create(), 0L, customerName);
        CREATED.publish(new OrderCreated(id, customerName));
    }
}

@Event(topic = "orders", platform = Event.Platform.KAFKA)
public record OrderCreated(
        @PartitioningKey Reference<Order> id,
        String customerName
) {
}
```

To assert that the correct events are published in a **unit test** (without a Spring context), see
[7.12 Unit Testing Domain Events](#712-unit-testing-domain-events).

### Logging context

A log line written inside a generated service operation or event consumer says which aggregate, operation or event it
belongs to, without any code in the handler. For the duration of the call Prefab puts these keys in the SLF4J MDC:

| MDC key | Value | Set for |
|---|---|---|
| `prefab.aggregate` | Aggregate name, as the `aggregate` tag of the observation | Operations and consumers |
| `prefab.operation` | Generated service method, such as `create` or `cancel` | Operations |
| `prefab.event` | Fully qualified event type | Consumers |
| `prefab.topic` | Topic the event was delivered on | Consumers |
| `prefab.aggregateId` | ID of the aggregate the operation targets (`getById`, `update`, `delete`, custom actions) | Opt-in, operations with an ID |
| `prefab.tenant` | Tenant from the `TenantContextProvider` | Opt-in |

Add the keys to the log pattern (`%X{prefab.aggregate}`) or use a JSON encoder, which prints the whole MDC. The values
that were in the MDC before the call are restored when it ends, also when it throws, so a nested call (a consumer that
calls a service operation) shows its own aggregate and operation inside and the outer ones again afterwards.

The names are not personal data, so the logging context is on by default; `prefab.logging.context.enabled=false` turns
it off. An aggregate ID or a tenant ID can be personal data in some applications (a customer ID, a user ID), so
`prefab.logging.context.aggregate-id=true` and `prefab.logging.context.tenant=true` add them only when you opt in.
The ID is never an observation tag, so it does not reach metrics or traces.

The keys share the values of the observation tags (`aggregate`, `operation`, `event.type`, `topic`), because a
`LoggingContextObservationHandler` bean mirrors them while the observation runs. They therefore need the generated
observations: with `-Aprefab.observations.enabled=false` nothing is added ([configuration](configuration.md#annotation-processor-options)).
Message lineage keys (`prefab.messageId`, `prefab.correlationIds`) are independent and follow `prefab.lineage.enabled`.

### Distributed tracing across brokers

An HTTP request that publishes an event and the handler that consumes it are one trace, on Kafka, Pub/Sub and SNS/SQS
and on the in-memory bus of `prefab-test`. Prefab writes nothing itself: add a Micrometer tracing bridge and Prefab
carries its trace context over the broker.

```xml
<dependency>
    <groupId>io.micrometer</groupId>
    <artifactId>micrometer-tracing-bridge-otel</artifactId> <!-- or micrometer-tracing-bridge-brave -->
</dependency>
```

With Spring Boot's tracing auto-configuration (and a `management.tracing.sampling.probability` that samples), the trace
of a request now reads `HTTP request` -> `prefab.service.operation` -> `prefab.event.publish` ->
`prefab.event.consume`, and goes on through every event the consumer publishes.

| Side | What happens |
|---|---|
| Publisher | The event is encoded and sent inside a `prefab.event.publish` observation (a producer span; tags `platform`, `topic`, `event.type`, `outcome`). The bridge writes the trace context of that span, with its configured propagator (W3C `traceparent`, B3, ...), into the Kafka record headers, Pub/Sub attributes or SNS message attributes, next to the lineage headers. |
| Consumer | The generated `prefab.event.consume` observation reads the trace context from the headers of the message and becomes a child of the publisher span. What the handler does (service operations, events it publishes) nests inside it. |

A message without trace context (a producer that does not trace, a message that was published before tracing was
enabled) is consumed as before and starts a new trace. Without a tracing bridge nothing is written to the messages and
nothing is read; the observations cost next to nothing. A publisher outside Prefab can take part by writing the same
headers (for example `traceparent`).

**Retries and dead-lettering stay visible.** Every delivery attempt runs the generated consumer again, so each retry is
its own `prefab.event.consume` span (`outcome=error` for the failed ones) under the same publisher span. Kafka's
dead-letter recoverer, a Pub/Sub dead-letter policy and an SQS redrive policy keep the original headers, so the
consumer of the dead-letter topic joins the trace of the publisher too.

**Tracing versus lineage.** They answer different questions and are enabled separately. [Message lineage](#message-lineage)
(`prefab.lineage.enabled`) is the *business* correlation: stable message IDs and the IDs of the messages that caused
a message, which survive without a tracing backend, sampling and retention limits, and which you can log, store and
query. Tracing is the *technical* one: which call took how long and what ran inside what, kept only for the sampled
requests. Enable both for the best debugging: lineage tells you *which* messages belong together, the trace shows *where
the time went*. Neither generates the other's headers.

To keep the spans out of your traces (or metrics), register a Micrometer `ObservationPredicate` for
`prefab.event.publish`; `-Aprefab.observations.enabled=false` turns the generated consumer and service observations
off, and with them the consumer side of the propagation.

Constraints: SNS allows ten message attributes per message, and Prefab already writes version, type and lineage
attributes, so a propagator that adds many fields (a large `baggage`) can exceed it; keep the propagated fields to
`traceparent` and `tracestate`. Prefab Streams (`prefab-streams-*`) does not propagate trace context yet.

### Message lineage

Set `prefab.lineage.enabled=true` to attach message lineage to HTTP requests and published events. It is
disabled by default and independent of `prefab.streams.tracing.enabled`; both use the same metadata format:
`prefab-message-id` identifies a message, and `prefab-correlation-ids` is a comma-separated list of its
direct causes. These are headers or broker attributes, not event payload fields.

An incoming HTTP request or consumed event keeps its supplied message ID, or receives a new internal UUID.
Each event or outgoing HTTP request gets a fresh ID and correlates to the current incoming message ID. Work
without an incoming cause has no correlation header. HTTP responses echo the incoming context. Kafka headers,
Pub/Sub attributes and SNS notification attributes carry these values; aggregate state does not.

Inject `be.appify.prefab.core.domain.MessageLineage` to read `currentMessageId()`,
`currentCorrelationIds()` or `current()`. During a scope, SLF4J MDC contains `prefab.messageId` and,
when present, `prefab.correlationIds`. Use `lineage.propagate(runnable)` before submitting work to an
application-managed executor; arbitrary asynchronous work does not inherit context automatically.
Generated consumers restore context on their worker threads. For Kafka records without an ID, a deterministic
UUID derived from the topic, partition and offset stays stable across retries and replay; identical coordinates
on different Kafka clusters can collide. Dead-letter records carry that ID without changing the source record.
For Pub/Sub and SQS, a missing ID is derived from the broker message ID when available, remaining stable
on redelivery; if the broker ID is absent, a random ID is used for that delivery. Broker-managed dead-letter
forwarding may assign a different broker ID and cannot attach the internal ID, so replay can receive a different
identity. The source message is not modified; existing source metadata is retained by broker redelivery and
dead-letter handling.

Spring-managed `RestTemplate` beans and `RestClient.Builder` beans receive an interceptor. Clients created
outside Spring, already-built `RestClient` beans, JDK clients and other HTTP libraries are not intercepted.
Lineage does not generate or modify W3C `traceparent`; it is independent of the trace context that
[distributed tracing](#distributed-tracing-across-brokers) carries in separate headers.

For JSON events with a sealed interface or other polymorphic supertype, add Jackson's name-based type metadata
to the contract:

```java
@Event(topic = "accounts")
@JsonTypeInfo(use = JsonTypeInfo.Id.NAME)
public sealed interface AccountEvent permits AccountOpened, AccountClosed {
}
```

Consumers declared against `AccountEvent` (including `@TestEventConsumer EventConsumer<AccountEvent>`) need this
metadata to select the concrete subtype during deserialization. Prefab does not add `@JsonTypeInfo` automatically;
without it, publish-side serialization may succeed while consumer deserialization fails.

Binding captures only immutable type information, not a Spring bean or broker connection.
Every publication resolves the currently registered infrastructure publisher, including a
test replacement. Binding before application startup is safe; publishing without a
registered publisher throws `IllegalStateException` instead of dropping the event.
Non-generic payloads are passed through unchanged, preserving their topics and wire format.

The `EventPublisher.bind(EventType<E>)` overload captures concrete generic arguments once:

```java
private static final EventPublisher<Changed<Customer>> CHANGES =
        EventPublisher.bind(new EventType<Changed<Customer>>() {});

// Inside an aggregate method:
CHANGES.publish(new Changed<>(id, updated));
```

`bind(Changed.class)` rejects the raw generic class. Wildcards and unresolved type variables
are rejected by `EventType`; the publisher cannot infer concrete arguments from a payload.
For JSON on Kafka, Pub/Sub and SNS/SQS, repeat `@Event` on the generic declaration to bind each concrete argument
set to its own topics:

```java
@Event(topic = "customer-changes", typeArguments = Customer.class,
        platform = Event.Platform.KAFKA)
@Event(topic = "product-changes", typeArguments = Product.class,
        platform = Event.Platform.KAFKA)
public record Changed<T>(@PartitioningKey String id, T payload) {}
```

Each binding generates a separate typed registry registration, object mother and AsyncAPI
component. Kafka listeners for `Changed<Customer>` and `Changed<Product>` subscribe to
their binding's topics and check the `prefab-event-type` header before invoking a handler,
including when both bindings share a topic. JSON contains the original event, not the
publication envelope; the header supplies the registered concrete Jackson target type.
Unknown identities and identities registered only on another topic are rejected without
loading classes named by message metadata. `PublishTo.ALL` applies only within one binding.

Pub/Sub and SNS/SQS carry the same `prefab-event-type` identity in transport attributes.
Their generated subscribers use `EventType`-based subscription requests and independent,
deterministic subscription/queue names per handler owner, concrete binding and resolved
topic. Generic names use `prefab-` plus a full SHA-256 digest (71 characters, within SQS's
80-character limit); existing non-generic names are unchanged. Messages for another
registered binding on a shared topic are acknowledged/deleted without calling the handler.
Missing or unregistered identities fail explicitly. Pub/Sub's existing `type` attribute
and SNS's subject retain the original payload class, never the `TypedEvent` wrapper.

When configuring subscriptions manually, use
`new SubscriptionRequest<>(topic, subscription, new EventType<Changed<Customer>>() {}, consumer)`
for Pub/Sub or the corresponding `SqsSubscriptionRequest` constructor for SNS/SQS.
Class-based constructors remain available for non-generic events. Bound publication selects
the concrete annotation's platform, even if another parameterisation uses a different broker.

`typeArguments` are positional, concrete non-generic class literals. Incorrect counts,
duplicate bindings, violated bounds, raw arguments and handlers without a declared concrete
binding are compiler errors. Wildcard handlers are not supported in this initial integration.

Code-first generic Avro records have independent schema factories, converters and reader
registrations. Their schema names append a full SHA-256 digest of the canonical binding;
ordinary schema names are unchanged. Converter selection uses the binding registry, not
Spring's erased class lookup. Generic Avro interfaces and `@Avsc` contracts are rejected.
Every transport resolves the writer schema against the binding's reader schema: Kafka through the schema
registry, Pub/Sub and SNS/SQS through the fingerprint in the payload (see
[Avro on Pub/Sub and SNS/SQS](#avro-on-pubsub-and-snssqs)).

Version baselines and migration chains are independent per binding. Declare migrations as
`Migration<ChangedV1<Customer>, Changed<Customer>>`; another parameterisation needs its
own chain. JSON transports and Kafka Avro apply event/component migrations using the
resolved arguments, and reject unsupported versions explicitly. Baseline filenames append
the same binding digest so specialisations cannot overwrite each other's released contract.
For streams, pass the same captured type to `streams.from(type)`, `.to(type)` and
`topology.input(type)` / `topology.output(type)`. Type-preserving operators keep the
binding; after `map`, `join` or a custom processor, call `.as(resultType)` before a
stateful operation that serializes the new value. Use
`.keyBy(Key.class, resultType, mapper)` when mapping and repartitioning together, and
`.aggregate(resultType, initializer, aggregator)` for a generic aggregate result.

```java
var changes = new EventType<Changed<Customer>>() {};
var results = new EventType<Changed<Product>>() {};
streams.from(changes)
        .map(change -> new Changed<>(change.id(), new Product(change.payload().name())))
        .as(results)
        .repartition()
        .to(results);
```

Generic joins, repartition topics, local stores and aggregation state retain the full
payload type rather than inferring arguments from values. `streams.createStore(type)`
and `streams.globalStore(type)` accept concrete bindings. Sources and global-store
updaters skip other registered bindings on shared topics; typed topology outputs reject
a different binding rather than delivering an incorrectly typed value. Kafka permits
only one global store per source topic, and that topic cannot also be a regular source.
Tracing metadata continues through generic map, repartition and join operations.

Configured Kafka, Pub/Sub and SNS/SQS brokers provision all resolved generic topics at
startup, including bindings with no handlers and every fan-out target. This requires
the broker permissions needed to inspect/create those resources. Kafka uses broker
defaults for partition count and replication factor. Existing ordinary topic provisioning
is unchanged. On Kafka, the source topics of the registered events used by a streams topology are created right
before Kafka Streams starts, so a cold start on an empty broker does not log `MissingSourceTopicException` and
rebalance. Internal repartition and changelog topics stay with Kafka Streams. This runtime broker setup is independent of infrastructure-as-code generation:
Prefab no longer emits Terraform files. The legacy compile-time GCP generator was removed
in TASK-444, and no replacement provider is included.

---

## 7.3 Event Handling

Three patterns for handling domain events:

### Pattern 1 — Static Handler (Create from event)

```java

@Aggregate
public record ChannelSummary(
        @Id Reference<ChannelSummary> id,
        @Version long version,
        Reference<Channel> channel,
        String name
) {
    @EventHandler
    public static ChannelSummary onChannelCreated(ChannelCreated event) {
        return new ChannelSummary(Reference.create(), 0L, event.reference(), event.name());
    }
}
```

### Pattern 2 — By-Reference Handler (Update via event)

```java

@Aggregate
public record Channel(
        @Id Reference<Channel> id,
        @Version long version,
        String name,
        List<Reference<User>> subscribers
) {
    @EventHandler
    @ByReference(property = "channel")   // event.channel() holds the Reference<Channel>
    public void onUserSubscribed(UserEvent.SubscribedToChannel event) {
        subscribers.add(event.reference());
    }
}
```

### Pattern 3 — Multicast Handler (Broadcast to many)

```java

@Aggregate
public record ChannelSummary(...) {
    @EventHandler
    @Multicast(queryMethod = "findByChannel", parameters = "channel")
    public ChannelSummary onMessageSent(MessageSent event) {
        return new ChannelSummary(id, version, channel, name, totalMessages + 1, totalSubscribers);
    }
}

// Repository mixin required for the query method:
@RepositoryMixin(ChannelSummary.class)
public interface ChannelSummaryRepositoryMixin {
    List<ChannelSummary> findByChannel(Reference<Channel> channel);
}
```

By default, an empty query throws to trigger retry and eventually dead-letter handling, unless a matching static
`@EventHandler` exists to create the aggregate. For a multicast where no targets is a normal outcome, set
`@Multicast(failWhenEmpty = false)`; the generated handler returns without saving. A static companion continues to
take precedence and creates the aggregate for an empty query.

### Create-or-Update Pattern

Combine a static `@EventHandler` with a `@ByReference` or `@Multicast` handler for the same event type.
The shared event type may be a concrete event record or an interface / sealed supertype contract that
declares the accessors the handlers need:

```java

public sealed interface MessageEvent permits MessageSent {
    Reference<ChannelSummary> summary();
}

@EventHandler
public static ChannelSummary onCreate(MessageEvent event) {
    return new ChannelSummary(event.summary(), 1);
}

@EventHandler
@ByReference(property = "summary")
public void onUpdate(MessageEvent event) {
    // updates existing order
}
```

When the `@ByReference` handler finds no aggregate, the static handler creates it.

### Untrusted payloads

A consumer decodes payloads that other parties wrote. Prefab bounds what a payload can do: it rejects a message larger than
`prefab.kafka.max-payload-size` (1 MB), `prefab.pubsub.max-payload-size` (10 MB) or `prefab.sns-sqs.max-payload-size`
(1 MB) before it parses a byte, instantiates only the declared event types, and dead-letters a rejected message without
retries and without logging its content. Nothing has to be written for this; set the property of your platform to the largest
event you expect. The rules, defaults and dead-letter behaviour per platform are in the
[configuration reference](configuration.md#event-payload-limits).

---

## 7.4 Avro / AVSC-first Events

### Inline Avro (Java-first)

Define event records with `@Event(format = AvroFormat.class)` (`be.appify.prefab.avro.format.AvroFormat`). The processor generates Avro schema and
converters automatically.
Add `prefab-avro` to the application's dependencies for runtime serialization and `prefab-avro-processor` to the
annotation-processor path for generated schemas and converters. `prefab-core` does not bundle Avro; using Avro without
the runtime module is a compile-time error.
For code-first records, the Avro namespace defaults to the Java package; use `@AvroSchema(namespace = "...")`
to override it. An unrelated AVSC file in the same module does not change that default.

**Time precision.** An `Instant` is written as Avro `timestamp-millis`, so everything below one millisecond is dropped
on the wire: `decode(encode(x))` returns `x.truncatedTo(ChronoUnit.MILLIS)`. Production serialization does not round
or fail, it truncates. Compare decoded events at millisecond precision, or truncate the value before you publish it,
if your code needs the two to be equal. `AvroFormat.TEMPORAL_PRECISION` and `SerializationFormat#temporalPrecision()`
declare the precision. The generated Object Mothers only create values that survive it and the generated conformance
tests compare at exactly that precision (see [generated conformance tests](generated-artefacts.md#614-generated-conformance-tests)),
so an Avro event with an `Instant` needs no hand-written Mother. `LocalDate` is written as Avro `date` (whole days) and
loses nothing.

When multiple AVRO events share an `@Event`-annotated supertype, Prefab also generates a
`GenericRecord -> Supertype` converter. It dispatches by Avro schema name to the concrete subtype
converter so handlers typed to the supertype can deserialize all subtype payloads.

```java

@Aggregate
public record Customer(
        @Id Reference<Customer> id,
        @Version long version,
        String name
) {
    private static final EventPublisher<Created> CREATED = EventPublisher.bind(Created.class);

    @Create
    public Customer(String name) {
        this(Reference.create(), 0L, name);
        CREATED.publish(new Created(id, name));
    }

    @Event(topic = "customer", format = AvroFormat.class)
    public sealed interface Events permits Created {
        @PartitioningKey
        Reference<Customer> id();
    }

    public record Created(Reference<Customer> id, String name) implements Events {
    }
}
```

The shop showcase shows both styles on Kafka with a schema registry, on Pub/Sub and on SNS/SQS: `PaymentEvent` is
code-first, `ShipmentEvent` is AVSC-first (`examples/showcase/src/avro/java`, tests in
`examples/showcase/src/avro-test/java`; the schema registry tests are in `src/avro-kafka-test/java`).

### Avro on Pub/Sub and SNS/SQS

Binary Avro cannot be decoded without the schema it was written with, so a payload on Pub/Sub and SNS/SQS is an Avro
[single-object](https://avro.apache.org/docs/current/specification/#single-object-encoding) message: the marker `C3 01`,
the 8-byte CRC-64-AVRO fingerprint of the writer schema (little-endian) and the binary datum. Prefab also stamps the
attribute `prefab-avro-encoding: single-object` on the message (a Pub/Sub attribute, an SNS message attribute); a
consumer that has no attribute (raw SQS delivery drops the SNS attributes) still recognises the marker followed by a
fingerprint it knows, and reports a marker with an unknown fingerprint instead of decoding it as bare data. SNS bodies are
base64-encoded, as for every binary format. Nothing needs configuring: there is no registry on these transports.
Kafka keeps the Confluent framing and its schema registry.

The consumer recovers the writer schema from the fingerprint and resolves it against the generated reader schema of the
event, so field defaults, aliases and type promotion behave as they do on Kafka. It knows the writer schemas of:

- the current version of every Avro event of the application (registered automatically), and
- every older version that you register. A consumer cannot guess the schema of a version it has never seen, so keep the
  schema of each version that can still be in flight (the AVSC file, or the schema printed by `Schema.toString()`) and
  register it at startup:

```java
@Component
class PreviousSchemas implements AvroFormatCustomizer {
    @Override
    public void customize(AvroFormat format) {
        try (var schema = getClass().getResourceAsStream("/avro/previous/order-created-v1.avsc")) {
            format.registerWriterSchema(new Schema.Parser().parse(schema));
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read the previous order schema", e);
        }
    }
}
```

The fingerprint ignores defaults, aliases and documentation, so a version that only changed those needs no
registration. It also ignores logical types: registering a version that differs from a known one only in a logical type
(a `@Decimal` with another scale) fails with an `ambiguous` error, because the two cannot be told apart on the wire.
Publish such a change as a new event type. A message whose fingerprint is unknown fails with an error that names the fingerprint and
`AvroFormat.registerWriterSchema`; it is retried, dead-lettered or redriven like any other failing message.

**Migrating a deployment that already publishes the old format.** Earlier versions wrote the bare binary datum, with no
marker and no attribute. A consumer reads both: a message without the attribute is decoded as a bare datum against the
reader schema of the event, which is exact as long as the publisher and the consumer run the same version. Upgrade the
consumers first, then the publishers; upgrading a publisher before its consumers makes the old consumers fail on the new
messages. Messages already in a topic or queue keep working. (A bare datum whose first field is the integer `-98` followed by bytes that equal the fingerprint of a registered schema would be mistaken for a single-object message; this is practically impossible.) State stores of Prefab Streams keep the bare encoding,
because a stored row carries no attribute.

### AVSC-first

Place `.avsc` files on the classpath and use `@Avsc` + `@Event`:

```java
// src/main/resources/avro/sale-created.avsc
// { "type": "record", "name": "SaleCreated", "namespace": "be.example.sale", "fields": [...] }

@Event(topic = "sale", format = AvroFormat.class)
@Avsc({"avro/sale-created.avsc", "avro/sale-paid.avsc"})
public sealed interface SaleEvent permits SaleCreated, SalePaid {
    @PartitioningKey
    String saleId();
}
```

An `@Avsc` event contract must be a `sealed interface` and must list every generated event type in its
`permits` clause. This is required for runtime schema registration and dispatch; a non-sealed contract may compile
but fails during startup with `Only sealed interfaces are supported for event types`.

The processor generates `SaleCreated` and `SalePaid` records in the same Java package as `SaleEvent`.
Generated Java type names are always capitalised. When the original Avro name starts with a lowercase
letter (e.g. `saleCreated`), the generated record is capitalised (`SaleCreated`) and annotated with
`@AvroSchema(name = "saleCreated")` so schema factories can recover the original Avro name during
serialisation.

When individual generated AVSC records or enums should implement extra Java interfaces, declare
repeatable `@AvscInterface` mappings on the top-level `@Avsc` contract and identify targets by the
original Avro `name`. The `namespace` is optional and only needed to choose between types that share a name:

```java
@Event(topic = "sale", format = AvroFormat.class)
@Avsc({"avro/sale-created.avsc", "avro/sale-paid.avsc"})
@AvscInterface(type = LifecycleEvent.class, name = "saleCreated")
@AvscInterface(type = LifecycleEvent.class, name = "salePaid")
@AvscInterface(type = SaleStatus.class, name = "saleStatus")
public sealed interface SaleEvent permits SaleCreated, SalePaid {}

interface LifecycleEvent {
    String saleId();
}

interface SaleStatus {}
```

This keeps the mapping stable even when Prefab capitalises Java type names or when the AVSC namespace
differs from the Java package. Multiple generated records or enums can share the same interface by
repeating `@AvscInterface` with different Avro type names.

Without a `namespace`, a mapping uses the type that has no namespace, or else the only record, enum or nested type
of the contract's schemas with that name. If several types share the name, compilation fails with the candidate full
names; add `namespace = "be.example.sale"` to choose. A mapping that matches nothing (for example a typo in `name`)
is reported as a compiler warning with the closest name, so check the build output.

At runtime, generated schema factories validate their in-memory schema against the referenced AVSC
files. If a generated schema is not compatible with the AVSC contract, schema factory initialization
fails fast with an explicit exception.

When all referenced AVSC events share the same partitioning key, prefer `@Avsc({...})` and declare a
shared `@PartitioningKey` method on the contract. That method can either match a physical schema field
or be a derived default method:

```java
@Event(topic = "sale", format = AvroFormat.class)
@Avsc({"avro/sale-created.avsc", "avro/sale-paid.avsc"})
public sealed interface SaleEvent permits SaleCreated, SalePaid {
    String tenantId();
    String saleId();

    @PartitioningKey
    default String tenantSaleKey() {
        return tenantId() + ":" + saleId();
    }
}
```

For synthetic keys, every referenced schema must still expose the shared accessor methods used by the
default implementation (for example `tenantId` and `saleId` above). Prefab uses the shared method for
all generated event registrars.

Use `files = @AvscFile(...)` when different AVSC files need different partitioning-key properties, or
when only some of the generated events should register a partitioning-key extractor. In that case,
`keyProperty` must match a top-level field name in the referenced schema.

For nullable Avro fields, Prefab treats JSpecify `@Nullable` and legacy annotations named `Nullable` as optional
markers and generates Avro unions as `["null", T]` with a `null` default.

### Avro union fields

When an AVSC field declares a multi-branch union — for example `["double","string"]`,
`["RecordA","RecordB"]`, or `["null","RecordA","RecordB"]` — Prefab generates a **type-safe sealed
interface** instead of an untyped field.

**Scalar union** — `["double","string"]` on field `exactValue`:

- `ExactValue` — sealed interface
- `ExactValueDouble(double value)` — implements `ExactValue`
- `ExactValueString(String value)` — implements `ExactValue`

**Record union** — `["TextPayload","NumericPayload"]` on field `payload`:

- `Payload` — sealed interface
- `PayloadTextPayload(TextPayload value)` — implements `Payload`
- `PayloadNumericPayload(NumericPayload value)` — implements `Payload`
- `TextPayload` and `NumericPayload` records are generated separately with their own converters and schema factories.

**Enum union** — `["AlertLevel","string"]` on field `status`:

- `Status` — sealed interface
- `StatusAlertLevel(AlertLevel value)` — implements `Status`
- `StatusString(String value)` — implements `Status`

**Array branch union** — `["string",{"type":"array","items":"string"}]` on field `tags`:

- `Tags` — sealed interface
- `TagsString(String value)` — implements `Tags`
- `TagsStringList(List<String> value)` — implements `Tags`

**Branch naming**: `{CapitalizedFieldName}{Suffix}` where suffix is `Double`, `String`, `Int`, `Long`,
`Float`, `Boolean`, the record or enum simple name, or `{ElementType}List` for array branches.

**Nullable multi-branch unions**: For `["null","RecordA","RecordB"]`, the field is annotated `@Nullable`
and the sealed interface is generated for the non-null branches only.

**Generated artefacts per union**:

- One sealed interface (schema factory only — no standalone converter bean)
- One wrapper record per branch
- For record branches: full converters and schema factory are generated for each branch record type

**Converter behaviour**: serialisation and deserialisation logic is inlined into the parent record's
converter via a `switch` expression over the sealed interface's permitted subtypes.

---

## 7.5 Audit Trail

Add the four audit fields individually or use `AuditInfo` as a convenience wrapper:

```java

@Aggregate
@GetById
public record Contract(
        @Id Reference<Contract> id,
        @Version long version,
        String title,
        AuditInfo audit
) {
    @Create
    public Contract(String title) {
        this(Reference.create(), 0L, title, new AuditInfo());
    }

    @Update
    public Contract update(String title) {
        return new Contract(id, version, title, audit);
    }
}
```

The generated service:

- On create: sets `createdAt`, `createdBy`, `lastModifiedAt`, `lastModifiedBy`
- On update: sets only `lastModifiedAt` and `lastModifiedBy`

Override `AuditContextProvider` to provide the current user from your security context.

---

## 7.6 Multi-tenancy

```java

@Aggregate
@GetList
@GetById
public record Project(
        @Id Reference<Project> id,
        @Version long version,
        @TenantId String organisationId,
        String name
) {
    @Create
    public Project(String name) {
        this(Reference.create(), 0L, null, name);  // null: filled by generated service
    }
}
```

Implement `TenantContextProvider` as a Spring bean to supply the tenant ID. Return `Optional.empty()` to disable tenant filtering:

```java

@Component
public class JwtTenantContextProvider implements TenantContextProvider {
    @Override
    public Optional<String> currentTenantId() {
        return Optional.ofNullable(extractOrgIdFromJwt());
    }
}
```

### Owner-scoped records

`@TenantId` isolates organisations; `@Owner` isolates the records of one user inside an organisation, or in an
application without tenants. Mark the field that holds the owner:

```java

@Aggregate
@GetList
@GetById
@Delete
public record Note(
        @Id Reference<Note> id,
        @Version long version,
        @Owner(bypassAuthorities = "ROLE_ADMIN") String createdBy,
        @Autocomplete String title
) {
    @Create
    public Note(String title) {
        this(Reference.create(), 0L, null, title);  // null: the generated service sets the owner
    }
}
```

With `prefab-security` the owner is the authenticated principal's name. To take it from another source, register an
`OwnerContextProvider` bean. To let a role reach every record, use `bypassAuthorities` on the annotation or set the
property `prefab.security.owner.bypass-authorities=ROLE_ADMIN` for the whole application.

What the generated service does:

- The owner is set on create and cannot be sent or changed through a request record. An anonymous request is rejected.
- Get, list, update and delete (over REST and in the Thymeleaf screens), views, downloads and live streams only see the
  owner's records. The restriction is part of the query, so pages, sort order, filters and the total count are computed
  over the owner's records only.
- `@Autocomplete` suggests only values of the owner's records.
- A record of someone else answers `404`, exactly as a record that does not exist, so its existence is not revealed.
  A role check from `@Security` still answers `403` first.
- It composes with `@TenantId`: both predicates apply, and an administrator bypass never leaves the tenant.
- It fails closed: when no owner can be resolved, nothing is visible.

Limits: event handlers and scheduled work have no principal and use the repository directly, so an aggregate created
by an event handler must get its owner from the event. An `@Update` method that receives another `@Aggregate` by id
loads it through its repository, without that aggregate's owner scope. Scoping is applied by the application, not by
database row-level security.

---

## 7.7 Binary / File Fields

```java

@Aggregate
@GetById
public record Document(
        @Id Reference<Document> id,
        @Version long version,
        String title,
        @Download Binary file
) {
    @Create
    public Document(
            String title,
            @ContentType({"application/pdf", "application/msword"})
            @FileSize(max = 10 * 1024 * 1024) Binary file
    ) {
        this(Reference.create(), 0L, title, file);
    }
}
```

Generated endpoints:

- `POST /documents` — `multipart/form-data` with a JSON part `body` holding the non-binary fields and a file part
  named after the `Binary` parameter (`file`)
- `GET  /documents/{id}/file` — download the binary

Example request:

```bash
curl -X POST http://localhost:8080/documents \
  -F 'body={"title": "Contract"};type=application/json' \
  -F 'file=@contract.pdf;type=application/pdf'
```

Put `@ContentType` and `@FileSize` on the `@Create` constructor or `@Update` method parameter that receives the
file. An upload that violates them, a missing part, or a malformed multipart request is rejected with
`400 Bad Request`, and nothing is stored. See [Generated Artefacts, 6.1](generated-artefacts.md#61-controller).

The generated service reads the upload into a `Binary` that holds its content in memory (`StorageService`,
generated-code support in `prefab-core`); no temporary file is written, and a read failure is thrown as
`UncheckedIOException`. The content is stored in the aggregate's own row or document. Read it with `binary.size()`,
`binary.openStream()` or `binary.data().bytes()`; build one in your own code with `Binary.of(name, contentType, bytes)`
or `Binary.of(name, contentType, path)`. In a JSON response a `Binary` is only its name, content type and size: clients
fetch the content from the `@Download` endpoint.

The generated request record holds a transport-neutral `BinaryUpload` rather than a Spring `MultipartFile`, so the
service layer does not depend on Spring MVC. Call the service from your own code with
`BinaryUpload.of("contract.pdf", "application/pdf", bytes)`.

---

## 7.8 Async Commit Pattern

Use when you need at-least-once delivery semantics for aggregate creation via an event broker.

The `@Create @AsyncCommit` static factory method must have a **`void` return type** and publish
the event through a bound `EventPublisher`. If a non-void return type is used,
the annotation processor emits a compile-time error — the generated service discards any return value,
so the event would never be published.

```java

@Aggregate
@AsyncCommit
@GetById
public record Order(
        @Id Reference<Order> id,
        String customerId,
        String status
) {
    private static final EventPublisher<OrderPlaced> PLACED = EventPublisher.bind(OrderPlaced.class);

    // REST call publishes event and returns 202 Accepted
    @Create
    public static void create(@NotNull String customerId) {
        PLACED.publish(new OrderPlaced(Reference.create(), customerId));
    }

    // Aggregate is persisted when event arrives
    @EventHandler
    public static Order onOrderPlaced(OrderPlaced event) {
        return new Order(event.id(), event.customerId(), "PLACED");
    }
}

@Event(topic = "orders")
public record OrderPlaced(
        @PartitioningKey Reference<Order> id,
        String customerId
) {
}
```

---

## 7.9 Nested Value Objects and Embedded Types

Prefab supports nested Java records as value objects embedded in the aggregate:

```java
public record ProductDetails(
        String brand,
        String model,
        String colour
) {
}

@Aggregate
public record Product(
        @Id Reference<Product> id,
        @Version long version,
        String name,
        ProductDetails details    // embedded value object
) {
    @Create
    public Product(String name, ProductDetails details) {
        this(Reference.create(), 0L, name, details);
    }
}
```

**Database mapping (PostgreSQL):** Flattened into the same table with prefixed columns:
`details_brand`, `details_model`, `details_colour`.

**REST mapping:** The `CreateProductRequest` includes a nested `ProductDetailsRequest` (or inline fields,
depending on the nesting level).

---

## 7.10 Repository Mixins

Add custom query methods to the generated repository:

```java

@RepositoryMixin(ChannelSummary.class)
public interface ChannelSummaryRepositoryMixin {
    List<ChannelSummary> findByChannel(Reference<Channel> channel);
}
```

Prefab adds `ChannelSummaryRepositoryMixin` as a super-interface of the generated
`ChannelSummaryRepository`. Spring Data derives the query from the method name, or you can use
`@Query` for complex SQL:

```java

@RepositoryMixin(UserStatus.class)
public interface UserStatusRepositoryMixin {
    @Query("""
            SELECT *
            FROM user_status
            WHERE "user" IN (
                SELECT id FROM "user"
                WHERE EXISTS (
                    SELECT 1 FROM UNNEST(channel_subscriptions) AS cs
                    WHERE cs = :channel
                )
            )
            """)
    List<UserStatus> findUserStatusesInChannel(Reference<Channel> channel);
}
```

---

## 7.11 SSE Streaming

Prefab generates Server-Sent Events (SSE) endpoints for aggregate methods annotated with `@Streaming`.
Two delivery models are supported.

### Pull model — blocking `Stream<T>` or reactive `Flux<T>`

Use this when data comes from an in-process source such as a blocking iterator, subprocess stdout, or
a reactive stream.

```java

@Aggregate
@GetById
public record Session(
        @Id String id,
        @Version long version,
        String title) {

    @RestEndpoint(path = "/stream")
    @Streaming(event = "token", heartbeatSeconds = 15)
    public java.util.stream.Stream<String> streamTokens() {
        return TokenRegistry.streamFor(id);  // blocking source
    }
}
```

Prefab generates:

- `GET /sessions/{id}/stream` → `text/event-stream` response using `SseEmitter`
- A virtual thread (`Thread.ofVirtual()`) consumes the `Stream<T>` and sends each element as an SSE
  frame with the configured `event` name.
- A heartbeat virtual thread sends `event: ping\ndata: {}\n\n` every `heartbeatSeconds` seconds.
- On disconnect (emitter completion / timeout) the stream is closed.

For `Flux<T>` return types, `Flux.subscribe()` is used instead of a virtual thread.

### Push model — `@EventHandler @ByReference @Streaming`

Use this when data arrives via a Kafka (or other messaging) event and should be forwarded to a
connected SSE client.

```java

@Event(topic = "${topics.tokens.name}")
public record TokenEmitted(
        @PartitioningKey Reference<Session> sessionId,
        String token,
        boolean done) {
}

@Aggregate
@GetById
public record Session(
        @Id String id,
        @Version long version,
        String title) {

    @EventHandler
    @ByReference(property = "sessionId")
    @RestEndpoint(path = "/stream")
    @Streaming(event = "token", terminal = "done")
    public Session onTokenEmitted(TokenEmitted event) {
        return this;
    }
}
```

Prefab generates:

- `GET /sessions/{id}/stream` SSE connect endpoint — subscribes an `SseEmitter` to `SessionStreamPublisher`
  (it unsubscribes on completion, timeout or error) and starts the heartbeat.
- `SessionStreamPublisher` — a `@Component` in the `application` package that extends `StreamPublisher`
  (`be.appify.prefab.core.stream`). It is transport-neutral: any frontend subscribes with
  `subscribe(id, message -> ...)` and receives a `StreamMessage(event, data, terminal)`; the service never touches an
  SSE type.
- An augmented `onTokenEmitted` service method that:
    1. Applies the `@ByReference` update and saves the aggregate (standard event-handler logic).
    2. Publishes `event.token()` (field matching `event = "token"`) as the message data.
    3. Marks the message terminal when `event.done() == true` (field matching `terminal = "done"`), which closes
       every subscription of that aggregate (the SSE connection completes).

Another frontend or an in-process consumer subscribes the same way:

```java
var subscription = sessionStreamPublisher.subscribe(sessionId, message -> render(message.event(), message.data()));
subscription.cancel();
```

Subscriptions are in memory and see only messages published after they were made. A subscriber that throws is
cancelled without affecting the others.

### Choosing the right model

| Scenario                                                      | Recommended model                                  |
|---------------------------------------------------------------|----------------------------------------------------|
| Data from a Kafka event already in the Prefab event flow      | **Push** (`@EventHandler @ByReference @Streaming`) |
| Data from a blocking in-process source (iterator, subprocess) | **Pull** (method returning `Stream<T>`)            |
| Data from a reactive source (Project Reactor)                 | **Pull** (method returning `Flux<T>`)              |

---

## 7.12 Unit Testing Domain Events

Aggregate roots publish through bound `EventPublisher` handles inside constructors or update
methods. In a plain JUnit 5 unit test there is no Spring context: install the
`PublishedEventsExtension` below to provide a capturing publisher. A bound handle throws
when no publisher is registered. `prefab-test` provides two classes to make unit-testing event
publishing easy and safe.

### `CapturingDomainEventPublisher`

**Package:** `be.appify.prefab.test.domain`

An event capture handle that records published events in an in-memory list instead of forwarding
them to a message broker.

| Method                        | Description                                                                       |
|-------------------------------|-----------------------------------------------------------------------------------|
| `publishedEvents()`           | Returns an unmodifiable list of all captured events.                              |
| `publishedEventsOf(Class<T>)` | Returns a filtered list of events of the given type.                              |
| `clear()`                     | Clears the captured list (useful when arranging multiple sub-phases in one test). |

### `PublishedEventsExtension`

**Package:** `be.appify.prefab.test.domain`

A JUnit 5 extension that installs a fresh `CapturingDomainEventPublisher` before each test and
resets the static publisher to `null` after each test. This guarantees that no state bleeds
between tests.

Annotate your test class with `@ExtendWith(PublishedEventsExtension.class)` and declare a
`CapturingDomainEventPublisher` parameter on any test method to receive the publisher directly.

```java

@ExtendWith(PublishedEventsExtension.class)
class OrderTest {

    @Test
    void createOrder_publishesOrderCreatedEvent(CapturingDomainEventPublisher publisher) {
        // Arrange & Act
        new Order("Alice");

        // Assert
        assertThat(publisher.publishedEventsOf(OrderCreated.class))
                .singleElement()
                .extracting(OrderCreated::customerName)
                .isEqualTo("Alice");
    }

    @Test
    void noCreation_noEventsPublished(CapturingDomainEventPublisher publisher) {
        assertThat(publisher.publishedEvents()).isEmpty();
    }
}
```

### How it works internally

`DomainEventPublisher` exposes two static methods used exclusively by framework and test infrastructure:

| Method                                        | Usage                                                                                                                 |
|-----------------------------------------------|-----------------------------------------------------------------------------------------------------------------------|
| `DomainEventPublisher.setInstance(publisher)` | Called by `SpringDomainEventPublisher` on startup and by `PublishedEventsExtension` before each test.                 |
| `DomainEventPublisher.reset()`                | Called by `SpringDomainEventPublisher` on shutdown (`@PreDestroy`) and by `PublishedEventsExtension` after each test. |

> **Dependency:** `prefab-test` is already on the test classpath for any project generated by
> Prefab. No additional dependency is needed.

---

## 7.13 Custom PostgreSQL Types with @DbColumn

Use `@DbColumn` when an aggregate field's Java type is not in Prefab's built-in set — for example,
`float[]` for pgvector embeddings, PostGIS geometry, or `hstore`.

### Cookbook: pgvector `vector(N)` Field

**1. Add `pgvector` dependency:**

```xml

<dependency>
    <groupId>com.pgvector</groupId>
    <artifactId>pgvector</artifactId>
    <version>0.1.6</version>
</dependency>
```

**2. Write the converter:**

```java
import org.springframework.core.convert.converter.Converter;
import org.springframework.data.convert.WritingConverter;
import org.postgresql.util.PGobject;

@WritingConverter
public class FloatArrayToVectorConverter implements Converter<float[], PGobject> {
    @Override
    public PGobject convert(float[] source) {
        try {
            var sb = new StringBuilder("[");
            for (int i = 0; i < source.length; i++) {
                if (i > 0)
                    sb.append(',');
                sb.append(source[i]);
            }
            sb.append(']');
            var pgObject = new PGobject();
            pgObject.setType("vector");
            pgObject.setValue(sb.toString());
            return pgObject;
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }
}
```

**3. Declare the aggregate field:**

```java

@Aggregate
@GetById
@GetList
public record MemoryEntry(
        @Id Reference<MemoryEntry> id,
        @Version long version,
        @Text String content,
        @DbColumn(type = "vector(1536)", converter = FloatArrayToVectorConverter.class)
        float[] embedding
) {
    @Create
    public MemoryEntry(String content, float[] embedding) {
        this(Reference.create(), 0L, content, embedding);
    }
}
```

**What Prefab generates:**

- The generated migration includes `"embedding" vector(1536) NOT NULL`.
- `FloatArrayToVectorConverter` is auto-registered with `JdbcCustomConversions` — no `@Component` needed.
- The REST API serialises `float[]` as a JSON array.

**4. Flyway migration (auto-generated):**

```sql
CREATE TABLE "memory_entry"
(
    "id"        VARCHAR(255) NOT NULL,
    "version"   BIGINT       NOT NULL,
    "content"   TEXT         NOT NULL,
    "embedding" vector(1536) NOT NULL,
    PRIMARY KEY ("id")
);
```

### Supported array types

`@DbColumn` works on any Java field type that `TypeManifest` can represent, including:

| Java type     | Suggested `@DbColumn(type = ...)` |
|---------------|-----------------------------------|
| `float[]`     | `vector(N)`, `real[]`             |
| `Float[]`     | `vector(N)`, `real[]`             |
| `byte[]`      | `bytea`                           |
| Custom record | Any PostgreSQL type/extension     |

### Notes

- `@DbColumn.type()` must not be blank — a compile-time error is reported if it is.
- When `converter()` is `void.class` (the default), no converter is registered; handle JDBC mapping via a `@Component`
  -annotated converter or a `PrefabPlugin`.
- The annotation targets both `ElementType.FIELD` and `ElementType.RECORD_COMPONENT`.

---

## 7.14 Event Consumer Ordering and Hot-Key Stability

When multiple events can update the same aggregate row (a "hot key"), parallel event handlers can produce
`OptimisticLockingFailureException` retry noise and, under load, retry exhaustion.

Ordering can reduce races, but it does not replace idempotent handlers: every broker here can redeliver, and ordering is
scoped to one key/partition/group rather than global. Prefer deterministic IDs in create-or-update projections, and
design handlers so retries and duplicate deliveries do not cause incorrect state or side effects.

### Platform guidance

- **Kafka**: `@PartitioningKey` is the record key, so records with the same key go to the same partition and are read in
  partition order. Kafka does not serialize independent handlers or consumers that update the same database row; use
  `@EventHandlerConfig(concurrency = "1")` when those updates must not race.
- **Pub/Sub**: `@PartitioningKey` is the ordering key, and Prefab enables message ordering on generated subscriptions.
  Ordering is per key and is subject to Pub/Sub's ordering-key requirements and at-least-once redelivery behavior.
- **SNS/SQS**: events with a registered `@PartitioningKey` automatically use SNS FIFO topics and SQS FIFO queues
  (both provisioned with the required `.fifo` suffix). SNS receives the key as `MessageGroupId`; the SQS listener
  processes messages sequentially, preserving delivery order for that group. Naming a topic with `.fifo` explicitly
  also provisions FIFO resources; without a key, those messages share the `prefab-default` group. Events without a key
  or `.fifo` topic keep using standard resources. A declared partitioning key must be non-blank and at most 128
  characters. FIFO ordering is not global and has AWS throughput limits; Prefab's current single polling worker per
  queue also serializes different groups. Retries preserve order while a message remains queued, but moving a failed
  message to a dead-letter queue can let later messages proceed.

### Example

```java

@Aggregate
@EventHandlerConfig(concurrency = "1")
public record ChannelSummary(
        @Id Reference<ChannelSummary> id,
        @Version long version,
        Reference<Channel> channel,
        String name,
        int totalMessages,
        int totalSubscribers
) {
    private static Reference<ChannelSummary> summaryId(Reference<Channel> channel) {
        return Reference.fromId("channel-summary-" + channel.id());
    }

    @EventHandler
    public static ChannelSummary onMessageSent(MessageSent event) {
        return new ChannelSummary(summaryId(event.channel()), 0L, event.channel(), "<pending>", 1, 0);
    }

    @EventHandler
    @Multicast(queryMethod = "findByChannel", parameters = "channel")
    public ChannelSummary applyMessageSent(MessageSent event) {
        return new ChannelSummary(id, version, channel, name, totalMessages + 1, totalSubscribers);
    }
}
```

---

## 7.15 Streams DSL Baseline (Kafka Source/Sink)

Prefab provides a backend-neutral Streams DSL (`prefab-streams`) with Kafka and Pub/Sub backends:

| Artifact               | Contains                                                                                                   | Depends on Kafka? |
|------------------------|------------------------------------------------------------------------------------------------------------|-------------------|
| `prefab-streams`       | The DSL (`PrefabStreams`, `PrefabStream`, `StreamDefinition`, `Store`, ...) and the backend-neutral test API (`be.appify.prefab.streams.testing`) | No                |
| `prefab-streams-engine` | In-process operator engine, source/sink/state SPIs and in-memory topology test harness                     | No                |
| `prefab-streams-postgres` | Postgres `StreamStateRepository` (state, inbox, outbox, relay lease) for the in-process engine | No                |
| `prefab-streams-mongodb` | MongoDB `StreamStateRepository` (state, inbox, outbox, relay lease) for the in-process engine; needs a replica set | No                |
| `prefab-streams-pubsub` | Pub/Sub adapter and topology-test factory for the in-process engine | No |
| `prefab-streams-sns-sqs` | SNS/SQS source and sink, `StreamBackend` `sns-sqs` and auto-configuration for the in-process engine | No                |
| `prefab-streams-kafka` | `KafkaPrefabStreams`, serdes, `KafkaStreamBreakoutAdapter`, the Kafka test harness and the `StreamsConfiguration` auto-configuration | Yes               |

Applications that only test in memory get `prefab-streams-engine` from `prefab-test` instead of needing a broker backend, see
[Prefab Streams in memory](#prefab-streams-in-memory). Add `prefab-streams-kafka` to run the DSL on Kafka Streams; it brings `prefab-streams` along. Application code that
only declares topologies compiles against `prefab-streams` and does not import any Kafka type. Broker backends are
separate artifacts that implement the same DSL.

```xml
<dependency>
    <groupId>be.appify.prefab</groupId>
    <artifactId>prefab-streams-kafka</artifactId>
</dependency>
```

**Migrating from earlier versions.** Existing applications that depend on `prefab-streams` must add
`prefab-streams-kafka`; without it the DSL has no backend, no `StreamsConfiguration` is activated and
`TopologyTestHarness.create(...)` fails with `No TopologyTestHarness.Factory found on the classpath`. The Kafka
classes (`be.appify.prefab.streams.kafka.*`, `...kafka.testing.*`) keep their package and name, so no source changes
are needed apart from one: `StreamBackend` is no longer an enum. Use `KafkaStreamBackend.KAFKA` instead of
`StreamBackend.KAFKA`, and `StreamBackend.named("my-backend")` instead of `StreamBackend.CUSTOM` in a custom
`StreamBreakoutAdapter`. State store names, topics and serialised bytes are unchanged.

Supported operations:

- `from(Class<?>)`
- `filter(Predicate<?>)`
- `map(Function<?, ?>)`
- `flatMap(Function<?, Iterable<?>>)`
- `branch(Predicate<?>)`
- `branch(Class<S>)`
- `join(PrefabStream<VO>, JoinWindow, BiFunction<V, VO, VR>)`
- `merge(PrefabStream<? extends V>)`
- `PrefabStreams.merge(PrefabStream<? extends M>, PrefabStream<? extends M>)`
- `deduplicate(Function<?, String>, Duration)`
- `breakout(StreamBreakoutAdapter<?, ?, ?, ?>)`
- `globalStore(Class<?>)`, `globalStore(String, Class<?>)`, `globalStore(Class<S>, Class<V>, Function<S, V>)`, `globalStoreFrom(Class<S>).updatedBy(...).as(Class<V>)`
- `to(Class<?>)`
- `to(String)`
- `end()`

The shop showcase demonstrates the operators together on its order events: category revenue aggregation and hourly
windows are in `examples/showcase/src/streams/java`, with backend-neutral topology tests in
`examples/showcase/src/streams-test/java`. Its Kafka-native breakout example is kept in a separate optional source
root (`src/streams-kafka/java`) and guarded by the `KAFKA_STREAMS_BREAKOUT` capability; variants that provide another
Streams backend can compile and run the common topology slice without the Kafka adapter.

Serialization and deserialization reuse the existing Kafka dynamic serde infrastructure:

- `DynamicDeserializer` for source records
- `DynamicSerializer` for sink records

Default key serialization in the Streams DSL is now shape-based:

- **Single-field record keys** (for example `record OrderId(String value)`) are encoded as plain UTF-8 strings.
- **Composite record keys** (records with 2+ components) are encoded as JSON.
- Non-record keys also use JSON by default.

These are the keys of source and sink topics. Keys of state stores follow the format of the store's topic, see
[keys, values and state](#keys-values-and-state-serialization-formats).

This is a **breaking change** for persisted Kafka state/changelog key bytes for topologies that previously relied on
`Key.toString()`/`Key.parse(...)` semantics. Existing state stores and changelog topics may need reset or migration when
moving to this version.

When Prefab assigns Kafka Streams processor names for DSL-owned steps, it uses deterministic,
representative names that encode the operation type and the simple class names of the value
types involved, converted to kebab-case.  This keeps identical DSL topologies stable across
runs while avoiding name collisions inside one topology.

| DSL operator          | Processor name pattern                                | Example                                  |
|-----------------------|-------------------------------------------------------|------------------------------------------|
| `filter`              | `filter-{input-type}`                                 | `filter-incoming-order`                  |
| `map`                 | `map-{input-type}`                                    | `map-incoming-order`                     |
| `flatMap`             | `flat-map-{input-type}`                               | `flat-map-word-batch`                    |
| `branch(Predicate)`   | `branch-{input-type}` / `branch-{input-type}-matched` | `branch-incoming-order-matched`          |
| `branch(Class<S>)`    | `branch-subtype-{type}` / `branch-subtype-{type}-cast`| `branch-subtype-order-created-cast`      |
| `merge`               | `merge-{left-type}` or `merge-{left-type}-{right-type}`| `merge-incoming-order`                  |
| `join`                | `join-{left-type}-{right-type}`                       | `join-incoming-order-shipping-update`    |
| `process`             | `process-{input-type}`                                | `process-incoming-order`                 |

When the same operator+type combination appears more than once in the same topology a numeric
suffix is appended starting at `-2` (e.g. `filter-incoming-order-2`).  When the value type is
not statically known — typically after `map`, `flatMap`, or `breakout` — the type segment is
omitted and only the operator prefix is used (e.g. `map`).

`breakout` delegates to user-supplied native Kafka code and keeps whatever name the caller assigns.

`from(Class<?>)` and `to(Class<?>)` resolve topic names via registered Kafka event types and fail fast:

- Throws `IllegalArgumentException` when no topic is registered for a class
- Throws `IllegalStateException` when multiple topics are registered for a class

Use instance `merge(...)` when the current stream type already represents the target type. Use
`PrefabStreams.merge(...)` when sibling streams should be widened into a declared common supertype.

Use `join(...)` for KStream-KStream **inner join** composition with explicit windowing via `JoinWindow`.

### Pub/Sub streams (`prefab-streams-pubsub`)

Add `prefab-streams-pubsub` and `prefab-streams-postgres` alongside the application's Pub/Sub and JDBC
configuration. The backend activates when `PubSubUtil` and a `StreamStateRepository` are available, unless a
`PrefabStreams` bean already exists. The Postgres schema and initialization property are described below.
Use `PubSubStreamBackend.PUBSUB` and `TopologyTestExtension.withBackend("pubsub")` to run backend-neutral topology
tests with the in-memory engine; those tests do not exercise the broker or Postgres.

Each `from` declaration has its own ordered subscription named
`{spring.application.name}.streams.{source-name}`. Branches of the same declaration share it. Source identities
are deterministic for a fixed topology; all instances must declare identical sources in the same order. Changing
source declarations can create a new subscription and inbox namespace, so plan such changes as a topology migration.
Global stores have one shared subscription per store and **do not contain history published before that subscription
was created**. A tombstone has an empty body, a key, and the attribute `prefab-tombstone=true`.

The engine commits state, inbox and outbox together before acknowledging input; input redelivery is skipped while
its inbox identity is retained. The outbox may publish again after a crash between broker acceptance and outbox
completion, so downstream consumers need message-ID deduplication. External side effects are not covered. The
backend writes `prefab-message-id`, `prefab-event-time`, and bounded `prefab-correlation-ids` attributes; the
oldest correlation IDs are removed until the encoded value fits 1024 UTF-8 bytes. Missing event time falls back to
Pub/Sub publish time. Window stream time is tracked per key, unlike Kafka's per-partition stream time.

Outputs use record keys as Pub/Sub ordering keys, and the supplied Spring publisher customizer enables ordering.
Custom `PublisherFactory` implementations must also enable ordering. Ordering is per key, and order-dependent
operators require ordered input. Logical repartitioning does not create broker topics. `breakout` is unsupported.
`StreamProcessorContext.schedule` runs once per registration across the live application members, not once per key
partition: the callback has shared-store access, no input-record metadata, and its forwards run through downstream
operators and the transactional outbox. Membership uses the application name, database heartbeats and rendezvous
assignment; callback leases fence state/outbox commits. The first run is after one interval, missed intervals are
skipped, and a failed callback may be retried. Keep instance clocks within one second. The engine rejects a changed
topology fingerprint while an older member or callback lease is active; drain old instances and leases before changing
scheduled declarations. A `to(String)` output registers its topic as a serialization alias without changing the
event's default publication topics.

### Streams on SNS/SQS (`prefab-streams-sns-sqs`)

`prefab-streams-sns-sqs` runs the Streams DSL on AWS SNS/SQS (backend `sns-sqs`, `SnsSqsStreamBackend.SNS_SQS`). It is
a thin adapter on the in-process engine (decision-008): sources and sinks for SNS/SQS, with state, inbox and outbox
in your database. Add it together with `prefab-sns-sqs` and a state repository such as `prefab-streams-postgres` or
`prefab-streams-mongodb`:

```xml
<dependency>
    <groupId>be.appify.prefab</groupId>
    <artifactId>prefab-streams-sns-sqs</artifactId>
</dependency>
<dependency>
    <groupId>be.appify.prefab</groupId>
    <artifactId>prefab-streams-postgres</artifactId>
</dependency>
```

Auto-configuration activates when an `SqsUtil` and a `StreamStateRepository` bean exist. It provides `PrefabStreams`
(an `InProcessPrefabStreams`), starts the topology after all `StreamDefinition` beans were created and stops it when
the context closes. Topologies are declared exactly as for Kafka, so a `@Bean StreamDefinition` written against
`prefab-streams` runs unchanged.

**What happens per message.** One database transaction per message: inbox check, operators, state writes, and outputs
to the outbox. Then the transaction commits, the message is deleted from the SQS queue and the relay publishes the
outbox rows to SNS. A message that fails is not deleted. SQS delivers it again after the visibility timeout and, after
`prefab.dlt.retries.limit` receives, moves it to the dead-letter queue, as for event handlers. A redelivered message
(same `prefab-message-id`, or the same SQS message ID) is recognised by the inbox and changes neither state nor
output.

| Source / sink | Behaviour |
|---------------|-----------|
| `from(..)` | One SQS queue per `from` declaration, `{spring.application.name}-streams-{source-name}` (sanitized to the characters SQS allows, shortened with a hash beyond 75 characters), subscribed to the source topic with the existing dead-letter redrive policy. All instances share the queue. Source names are deterministic for a fixed topology, so all instances must declare the same sources in the same order; changing the declarations creates new queues and a new inbox namespace. |
| Global store | One queue for the store, shared by all instances, feeding the shared table. A tombstone is a message with the attributes `prefab-tombstone=true` and `prefab-key`, and the placeholder body `null` because SNS refuses an empty message. |
| `to(Class)`, `to(EventType)`, `to(String)` | Published to SNS by the outbox relay. `to(String)` creates the topic. |
| FIFO | A source is FIFO when its topic ends in `.fifo` or its event declares a `@PartitioningKey`. Topic, queue and dead-letter queue are then FIFO. On a FIFO topic the sink sets `MessageGroupId` to the record key (hashed beyond 128 characters) and `MessageDeduplicationId` to `prefab-message-id`. |
| Event time | The attribute `prefab-event-time` (ISO-8601), otherwise the SQS `SentTimestamp`. |
| Attributes | The sink writes three of its own, `prefab-message-id`, `prefab-event-time` and `prefab-correlation-ids`, plus the event type and version attributes of the event. SQS delivers at most ten attributes. Tombstones add `prefab-tombstone` and `prefab-key`. |

| Property | Default | Description |
|----------|---------|-------------|
| `prefab.streams.sns-sqs.visibility-timeout` | `2m` | Visibility timeout of the source queues. It must exceed the time to process one message, including the engine's conflict retries and the retries of the dead-letter policy; otherwise SQS delivers a message again while it is still being processed. |
| `prefab.streams.inbox-retention` | `7d` | How long processed message IDs are remembered for deduplication. |
| `prefab.streams.tracing.enabled`, `prefab.streams.tracing.max-correlation-ids` | `false`, `100` | Message and correlation IDs, as on Kafka. |
| `prefab.dlt.*` | | Dead-letter queue name and retry policy, shared with event handlers. |

**Operator support.** Everything in the engine matrix of decision-008 runs: `from`, `to`, `as`, `end`, `filter`,
`map`, `flatMap`, `branch`, `merge`, `process` (also with stores), `aggregate`, `keyBy`/`repartition` (logical, no
topics), `groupBy` with `aggregate` and `windowedAggregate` (with grace), inner `join` with `JoinWindow`,
`deduplicate`, global stores and wall-clock `StreamProcessorContext.schedule`. A scheduled registration is assigned
to one live application member and fenced in the same database transaction as state and outbox writes. It runs once
over shared state, not once per Kafka-style key partition. Intervals must be at least one millisecond. Punctuation is
best effort: first run after one interval, skip missed intervals, retry failed work after lease expiry, and assume
clocks differ by no more than one second.
`breakout` remains unsupported; keep a Kafka-native breakout topology in a configuration that only loads with Kafka.

**Differences from Kafka that you must know about.**

- *Ordering needs FIFO.* Per-key order comes from FIFO message groups. Without FIFO, state stays correct thanks to the
  optimistic versions in the database, but an order-dependent aggregator can give a different result, and the engine
  logs a startup warning naming the source and the operator. Declare `@PartitioningKey` on the events of such sources.
- *FIFO limits.* FIFO topics and queues have throughput quotas per message group and per queue. A failing message
  blocks its message group until it moves to the dead-letter queue.
- *Stream time per key.* Windows and joins close per key, not per partition, so a record that Kafka drops because
  another key advanced stream time is accepted here.
- *Global stores start empty.* SNS/SQS cannot replay a topic, so a global store only holds the events published after
  its queue was created.
- *Punctuation is application-wide.* One scheduled callback runs across all live instances, sees shared stores, and
  has no Kafka partition-scoped key ownership. It cannot safely scan a subset of keys unless the application models
  that subset explicitly.

**Testing.** `TopologyTestHarness` finds the backend by name: `TopologyTestExtension.withBackend("sns-sqs")`, or
`-Dprefab.streams.test.backend=sns-sqs` for a whole run. It runs the engine synchronously with in-memory state, so
topology tests need neither LocalStack nor a database. The module's integration test runs the backend on LocalStack
and Postgres.

### Postgres state for the in-process engine (`prefab-streams-postgres`)

`prefab-streams-postgres` implements the engine's `StreamStateRepository` (decision-008) with `JdbcTemplate`. When
the application has a `JdbcTemplate` and a `PlatformTransactionManager`, auto-configuration registers a
`PostgresStreamStateRepository`; define your own `StreamStateRepository` bean to replace it.

The transaction manager must manage the same `DataSource` object as the `JdbcTemplate`. Otherwise each statement
would autocommit on its own, and a version conflict halfway through a commit would keep the message's inbox entry and
part of its state while losing the rest of the state and its outputs. The repository rejects a
`DataSourceTransactionManager` for another `DataSource` at construction, and fails a commit, before writing anything,
when the transaction does not hold a connection for the template's `DataSource`.

| Table | Purpose |
|-------|---------|
| `prefab_stream_store` | Keyed state, windows, join buffers and deduplication identities. Every row has a `version` for optimistic concurrency. Windows, join buffers and identities carry an `expiry_key` and `expires_at` (event time). |
| `prefab_stream_inbox` | Processed input messages (`subscription`, `message_id`), so redelivered messages are skipped. |
| `prefab_stream_outbox` | Output records written in the message transaction, published by the relay in `seq` order. |
| `prefab_stream_lease` | One relay lease per sink topic, with expiry. Another instance takes over after it expires. |
| `prefab_stream_member_group` | Application group topology fingerprint, serialized with member heartbeats to reject incompatible rolling declarations. |
| `prefab_stream_member` | Live engine members per application group, with topology identity and lease expiry, used for schedule assignment. |
| `prefab_stream_schedule` | Stable schedule registrations, next due time, current owner lease and fencing token. |

Values are `bytea` (JSON with concrete class names, including nested polymorphic values, by default; state types with
`@StreamState(format = ...)` are written by that format, see [state formats](#state-formats-streamstate); provide a
`StreamStateCodec` bean to change it). State rows are trusted application data: the default codec resolves classes
from stored metadata. Restrict write access to the state tables and use a stricter codec if database contents can be
controlled by untrusted parties. Rows written by the previous JSON envelope remain readable.
Keys use the same key shape as the Kafka backend (a single-component record key is its component as UTF-8, any other key is JSON). Commit validates every state version observed while
processing a message, including read-only observations and keys observed as absent; a changed version, claimed inbox
identity or deadlock throws `StreamStateRepository.OptimisticConflictException`, which the engine retries.

| Property | Default | Description |
|----------|---------|-------------|
| `prefab.streams.state.initialize-schema` | `always` | `always` runs the idempotent DDL below on start; `never` leaves the tables to you. The application's Flyway `V{n}` sequence is not used. |
| `prefab.streams.inbox-retention` | `7d` | Wall-clock retention of inbox rows (decision-008), bound by the Pub/Sub backend. |

Closed windows, join buffers and deduplication identities are removed by the engine through `deleteExpired` with the
operator's stream time; expired relay leases are removed together with old inbox rows.

Limitation: a row deleted and recreated between one transaction's read and write is not detected, because deleted rows
leave no version behind.

DDL for teams that manage their own schema (`initialize-schema=never`):

```sql
-- Prefab Streams state schema for PostgreSQL. Idempotent; safe to run on every start.

-- Keyed state, windows, join buffers and deduplication identities.
-- Windows and join buffers are rows with an expiry (expiry_key + expires_at).
CREATE TABLE IF NOT EXISTS prefab_stream_store (
    namespace  TEXT        NOT NULL,
    state_key  BYTEA       NOT NULL,
    state_value BYTEA     NOT NULL,
    version    BIGINT      NOT NULL,
    expiry_key BYTEA,
    expires_at TIMESTAMPTZ,
    PRIMARY KEY (namespace, state_key)
);
CREATE INDEX IF NOT EXISTS prefab_stream_store_expiry
    ON prefab_stream_store (namespace, expiry_key, expires_at) WHERE expiry_key IS NOT NULL;

-- Processed input messages, for deduplication of redelivered messages.
CREATE TABLE IF NOT EXISTS prefab_stream_inbox (
    subscription TEXT        NOT NULL,
    message_id   TEXT        NOT NULL,
    recorded_at  TIMESTAMPTZ NOT NULL,
    PRIMARY KEY (subscription, message_id)
);
CREATE INDEX IF NOT EXISTS prefab_stream_inbox_recorded_at ON prefab_stream_inbox (recorded_at);

-- Output records waiting to be published. seq gives the publish order.
CREATE TABLE IF NOT EXISTS prefab_stream_outbox (
    seq     BIGSERIAL PRIMARY KEY,
    id      TEXT  NOT NULL UNIQUE,
    topic   TEXT  NOT NULL,
    message BYTEA NOT NULL
);
CREATE INDEX IF NOT EXISTS prefab_stream_outbox_topic ON prefab_stream_outbox (topic, seq);

-- One relay per sink topic, with expiry so another instance can take over.
CREATE TABLE IF NOT EXISTS prefab_stream_lease (
    topic      TEXT        PRIMARY KEY,
    owner      TEXT        NOT NULL,
    expires_at TIMESTAMPTZ NOT NULL
);

-- Live in-process engine members, used to assign scheduled processor registrations.
CREATE TABLE IF NOT EXISTS prefab_stream_member_group (
    group_id    TEXT PRIMARY KEY,
    topology_id TEXT NOT NULL
);
CREATE TABLE IF NOT EXISTS prefab_stream_member (
    group_id   TEXT        NOT NULL,
    member_id  TEXT        NOT NULL,
    topology_id TEXT       NOT NULL,
    expires_at TIMESTAMPTZ NOT NULL,
    PRIMARY KEY (group_id, member_id)
);
CREATE INDEX IF NOT EXISTS prefab_stream_member_expiry
    ON prefab_stream_member (group_id, expires_at);

-- One durable wall-clock schedule per processor registration, fenced at commit.
CREATE TABLE IF NOT EXISTS prefab_stream_schedule (
    schedule_id       TEXT        PRIMARY KEY,
    group_id          TEXT        NOT NULL,
    interval_millis   BIGINT      NOT NULL,
    next_due          TIMESTAMPTZ NOT NULL,
    lease_owner       TEXT,
    lease_expires_at  TIMESTAMPTZ,
    fencing_token     BIGINT      NOT NULL DEFAULT 0
);
CREATE INDEX IF NOT EXISTS prefab_stream_schedule_due
    ON prefab_stream_schedule (group_id, next_due);
```

### MongoDB state for the in-process engine (`prefab-streams-mongodb`)

`prefab-streams-mongodb` is the MongoDB counterpart of `prefab-streams-postgres`: it implements the engine's
`StreamStateRepository` (decision-008) with `MongoTemplate`. When the application has a `MongoTemplate`,
auto-configuration registers a `MongoStreamStateRepository`; define your own `StreamStateRepository` bean to replace
it. Use it with `prefab-streams-pubsub` or `prefab-streams-sns-sqs` instead of `prefab-streams-postgres`.

```xml
<dependency>
    <groupId>be.appify.prefab</groupId>
    <artifactId>prefab-streams-mongodb</artifactId>
</dependency>
```

**Transactions are required.** Every input message is processed in one multi-document transaction (inbox, state and
outbox together), so the deployment must be a replica set or a sharded cluster. A standalone `mongod` is rejected at
startup with `MongoTransactionsUnavailableException`, reported by a Spring Boot failure analyzer that explains how to
run a replica set. A single-node replica set is enough for development; the Testcontainers `MongoDBContainer` is
started as one with `withReplicaSet()`.

The repository uses a private `MongoTransactionManager`; it does not register one, so your application's transaction
management is unaffected.

| Collection | Purpose |
|------------|---------|
| `prefab_stream_store` | Keyed state, windows, join buffers and deduplication identities, with `_id` `{namespace, key}`. Every document has a `version` for optimistic concurrency. Windows, join buffers and identities carry `expiryKey` and `expiresAt` (event time). |
| `prefab_stream_inbox` | Processed input messages, with `_id` `{subscription, messageId}` and `recordedAt`, so redelivered messages are skipped. |
| `prefab_stream_outbox` | Output records written in the message transaction, published by the relay in `seq` order per topic. |
| `prefab_stream_lease` | One relay lease per sink topic (`_id`), with `owner` and `expiresAt`. Another instance takes over after it expires. |
| `prefab_stream_member_group` | Application group topology fingerprint, serialized with member heartbeats to reject incompatible rolling declarations. |
| `prefab_stream_member` | Live engine members per application group, with topology identity and lease expiry, used for schedule assignment. |
| `prefab_stream_schedule` | Stable schedule registrations, next due time, current owner lease and fencing token. |

Values, keys, the `StreamStateCodec` and the retention of expired data work as described for Postgres. Commit validates
every state version observed while processing a message, including read-only observations and keys observed as absent;
a changed version, claimed inbox identity or transient transaction error throws
`StreamStateRepository.OptimisticConflictException`, which the engine retries.

| Property | Default | Description |
|----------|---------|-------------|
| `prefab.streams.state.initialize-schema` | `always` | `always` creates the collections and indexes on start (idempotent); `never` leaves them to you. |

Indexes created by `initialize-schema=always`:

| Collection | Index | Purpose |
|------------|-------|---------|
| `prefab_stream_store` | `expiry`: `_id.namespace`, `expiryKey`, `expiresAt`, partial on `expiryKey` existing | Expiry scans of windows, join buffers and identities |
| `prefab_stream_inbox` | `recordedAt` | Retention cleanup |
| `prefab_stream_outbox` | `topicSeq`: `topic`, `seq` | Relay ordering |
| `prefab_stream_member` | `groupExpiry`: `groupId`, `expiresAt` | Live-member lookup and expiry cleanup |
| `prefab_stream_schedule` | `groupDue`: `groupId`, `nextDue` | Due schedule lookup |

The collections themselves are created up front because a transaction cannot implicitly create a collection on every
MongoDB version.

### Exactly-once processing and event deduplication

**Exactly-once processing.** Set `prefab.streams.processing-guarantee=exactly_once_v2` to run Kafka Streams with
transactional processing (default: `at_least_once`; hyphenated values such as `exactly-once-v2` are accepted, any other
value fails at startup). Prerequisites and limitations:

- Brokers must be Kafka 2.5+; transaction state topic replication should be 3 in production.
- The guarantee covers read-process-write cycles between Kafka topics and Kafka Streams state stores. Side effects
  outside Kafka (HTTP calls, database writes in a `process(...)` step) are not covered and can run more than once.
- Throughput and end-to-end latency are affected by the commit interval (transactions are committed on every commit).

**Deduplication.** `deduplicate(...)` suppresses records whose event identity was already seen:

```java
streams.from(OrderPlaced.class)
        .deduplicate(order -> order.eventId(), Duration.ofHours(1))
        .to(OrderAccepted.class);
```

- `deduplicate(Function<V, String> idExtractor, Duration retention)` uses a custom identity;
  `deduplicate(Duration retention)` uses the string form of `Keyed.key()`.
- The first record per identity is forwarded unchanged; later records with the same identity within `retention` (event
  time, from the record timestamp) are dropped. After the retention period the identity is forgotten and a repeated
  event is emitted again. Records without an identity (extractor returns `null`) are always forwarded.
- State lives in a persistent, changelog-backed window store named `deduplicate-{input-type}`; retention bounds its size.
- Identities are tracked per partition: records sharing an identity must share a record key, otherwise re-key first
  with `keyBy(...)`.
- Deduplication only guarantees idempotent output when upstream duplicates fall within the retention window. Combine it
  with exactly-once processing to avoid duplicates introduced by the application itself.
### Global state stores

`globalStore(Class<V>)` declares a Kafka Streams **global store**: a read-only store that is fed from the topic
registered for `V` and fully replicated to every application instance. Processors can look up any key regardless of
the partition of the record being processed, which makes it suited for reference data such as customer profiles.

Use a global store when many processors or branches need to read the same, relatively small reference data set. Use a
local per-processor store (`StatefulStreamProcessor` with `createStore(...)`) when state is private to one processor and
partitioned by the input key; local stores are **not** shared between instances.

```java
@Configuration
class StreamTopologyConfiguration {

    @Bean
    StreamDefinition orderEnrichment(PrefabStreams streams) {
        var customerProfiles = streams.globalStore(CustomerProfile.class);

        return streams.from(OrderPlaced.class)
                .process(new EnrichOrderProcessor(customerProfiles))
                .to(OrderEnriched.class);
    }
}
```

```java
class EnrichOrderProcessor extends ContextualStreamProcessor<OrderId, OrderPlaced, OrderId, OrderEnriched> {
    private final GlobalStore<CustomerId, CustomerProfile> customerProfiles;

    EnrichOrderProcessor(GlobalStore<CustomerId, CustomerProfile> customerProfiles) {
        this.customerProfiles = customerProfiles;
    }

    @Override
    public Collection<GlobalStore<?, ?>> globalStores() {
        return List.of(customerProfiles);
    }

    @Override
    public void process(StreamRecord<OrderId, OrderPlaced> record) {
        var profile = customerProfiles.get(record.value().customerId());
        // ...
    }
}
```
Behaviour and constraints:

- The store is keyed by `Keyed.key()` and populated only from the source topic of the value type; processors can read
  (`GlobalStore.get`) but not write. Publish changes to the topic instead.
- A record with a `null` value removes the key.
- The state store is named `global-{name}`; the name defaults to the simple name of the store type and can be overridden
  with `globalStore(String name, Class<V>)`. Declaring the same name again with the same types returns the same store.
- Kafka allows **one global store per source topic**, so each source type can back at most one global store; a second
  declaration on the same source type fails fast. To keep several stores of the same store type, or a store whose type
  differs from the topic's records, use a distinct source type and a mapper:
  `globalStore(String name, Class<S> sourceType, Class<V> storeType, Function<S, V> mapper)`. A mapper result of
  `null` removes the key. Stores whose type differs from the source type are serialised as JSON.
- The store has no changelog topic; on restart it is restored from the source topic. Use a compacted topic. On Kafka,
  Prefab creates the source topic (broker defaults) before Kafka Streams starts, like every other registered source
  topic; provide a `NewTopic` bean only when the topic needs a specific partition count, replication factor or
  compaction.
- A processor reads a global store by returning it from `StreamProcessor.globalStores()`; the framework binds it to the
  processor context. Returning a store
  that was not declared via `globalStore(...)` or `globalStoreFrom(...)` fails fast with an `IllegalArgumentException`.
- A global store is read from the processing thread, so a lookup may not yet see a record that was just published to the
  source topic.

#### Stores computed from the source records

A processor cannot write to a global store, because Kafka allows exactly one writer: the processor attached to the
store's source topic. When the store content is computed (counters, aggregates) rather than mapped one-to-one, declare it
with a `GlobalStoreUpdater`:

```java
@Bean
GlobalStore<String, SnapshotCounter> snapshotCounters(PrefabStreams streams, ApplicationEventPublisher publisher) {
    return streams.globalStoreFrom(OrderLifecycleEvent.class)
            .updatedBy(new SnapshotCounterUpdater(publisher))
            .as(SnapshotCounter.class); // or .as("snapshot-counters", SnapshotCounter.class)
}
```

```java
class SnapshotCounterUpdater
        implements GlobalStoreUpdater<String, OrderLifecycleEvent, String, SnapshotCounter> {
    @Override
    public void update(StreamRecord<String, OrderLifecycleEvent> record, Store<String, SnapshotCounter> store) {
        var counter = store.get(record.key()).orElseGet(() -> SnapshotCounter.init(record.key()));
        store.put(record.key(), counter.apply(record.value()));
    }
}
```

- The updater only consumes: it cannot forward records, has no processor context and cannot bind other stores.
- Tombstones (`null` values) are not passed to the updater.
- The returned `GlobalStore` is read-only; return it from `StreamProcessor.globalStores()` to read it. It is registered on
  the shared `StreamsBuilder`, so no `StreamDefinition` is involved.
- The same constraints apply as for other global stores: one global store per source type, unique names (a name can
  only be declared once). The stored type is serialised as JSON when it differs from the source type.
- The updater runs on every application instance, and Kafka replays the source topic through it when the store is
  restored, so side effects in an updater (for example publishing application events) can repeat. Keep them idempotent.
### Testing global stores

All stream definitions and global stores declared on one `PrefabStreams` share a single topology, so the session of a test runs all of them. Pipe records into the source topic with `topology.input(...)` and assert on the store with `topology.lookup(customerProfiles, key)`.

### Ending a topology without a sink

`to(...)` returns the `StreamDefinition`. When a branch ends in a `process(...)` step that has no output topic, call
`end()` to obtain the `StreamDefinition`:

```java
return streams.from(OrderPlaced.class)
        .process(new AuditProcessor(customerProfiles))
        .end();
```
### Keys, values and state: serialization formats

Prefab Streams has no format-specific code. Every key, value and state encoding goes through the
`SerializationFormat` of the type or topic ([extension points §8.10](extension-points.md#810-serialization-formats)),
so JSON, Avro and a format of your own work the same way, on the Kafka backend and on the in-process engine
(Pub/Sub, SNS/SQS). A new format needs no Streams-specific code.

| What | Format | Encoding |
|---|---|---|
| Values on source and sink topics (`from`, `to`) | The format of the topic, `@Event(format = ...)` (JSON by default) | `SerializationFormat.encode` / `read`, with the same `prefab-content-type` and format metadata headers as every other transport |
| Keys on source and sink topics | None: the shared key shape | A single-component record key is its component as UTF-8, any other key is JSON. These are the bytes the event publishers write as Kafka key, whatever the format of the value, so producers and streams agree |
| Keys of state stores and global stores (Kafka) | The format of the store's topic | `SerializationFormat.encodeKey` / `decodeKey`. JSON topics write JSON, Avro topics write Avro (Confluent serde stack, converters or reflection-based record mapping) |
| Values of state stores and changelog topics | JSON, or `@StreamState(format = ...)` on the state type | See below |
| Keys of the engine's Postgres and MongoDB stores | None: the shared key shape | The same bytes as the Kafka source and sink keys |
| Outbox messages of the engine | JSON | Internal buffer, published by the sink in the format of the topic |
| Internal repartition and join topics | The format of the value type's topic, JSON otherwise | As before |

Key types need no `parse(String)` / `toString()` plumbing: record keys are mapped by Jackson (or Avro) automatically.
Keep key types as records and let the framework-managed key serdes do the work.

```java
public record OrderKey(Reference<Order> orderId, Instant timestamp) implements Key<OrderKey> {
    // No parse(String) or toString() required
}
```

The in-memory test bus and the topology test harnesses round-trip events in any registered format: the in-memory bus
encodes and decodes with the same transport encoders as production, so a format that is a bean of the test application
is used for its events. `KafkaTopologyTestHarness` writes the events in the format they declare with
`@Event(format = ...)`, and knows every format that is listed in
`META-INF/services/be.appify.prefab.core.format.SerializationFormat` (a public class with a no-argument constructor), next
to JSON and Avro. The in-process harness keeps values as objects and never serializes them.

#### State formats (`@StreamState`)

State is JSON unless the state type selects another format:

```java
@StreamState(format = AvroFormat.class)
public record RunningTotal(Reference<Customer> customer, BigDecimal total) implements Keyed<Reference<Customer>> {
    @Override
    public Reference<Customer> key() {
        return customer;
    }
}
```

- **What it selects.** The values and, on Kafka, the keys of the stores that `createStore` makes for the state type
  (RocksDB and changelog topic), and the rows that the Postgres and MongoDB `StreamStateRepository` writes for it. The
  engine stores a small JSON envelope with the type, the format and the payload (base64), so a row is always read with
  the format it was written with.
- **Without the annotation state stays JSON**, also when the state type is an `@Event` in another format, so existing
  stores keep their encoding. `@StreamState` without a format, or with `JsonFormat`, is JSON.
- **Stores rebuilt from a topic use the topic's format.** A global store whose stored type is its source type is
  rebuilt by Kafka Streams straight from the topic, so it always uses the format of that topic. A `@StreamState` with
  another format on that type fails when the topology is built. A global store of another type is a mapped copy and
  follows `@StreamState` of its own type.
- **The format must decode without transport metadata.** A store carries no headers, only the bytes and the known
  state type. The annotation processor rejects `@StreamState` with a format whose `SerializationFormatPlugin`
  returns `requiresMetadata()`; the format module must be on the annotation processor path, as for events. Avro
  generates its converters for `@StreamState` types like it does for events. Avro state on the in-process engine is
  written as bare binary and read with the reader schema of the state type, so it needs the same version of the type
  that wrote it (unlike Avro events on Pub/Sub and SNS/SQS, state is not self-describing).
- **Changing the format of an existing store needs a store reset.** Prefab does not convert stored values. On Kafka,
  delete the changelog topic and the local state directory (or use a new application id); on the engine, delete the
  rows of the store (`DELETE FROM prefab_stream_store` for Postgres, the collection for MongoDB).
- **Limits.** Generic state types and `Aggregation` stores stay JSON, and `@StreamState` on a generic type is an
  error. The in-memory repository keeps objects and does not encode state.
- **Tracing.** With message tracing enabled, join and aggregation stores wrap their values in an envelope that starts
  with a marker. A writer wraps plain values that happen to start with the marker too, so the envelope is unambiguous for
  every format.

Example topology with subtype branching and factory merge:

```java

@Configuration
class StreamTopologyConfiguration {

    @Bean
    StreamDefinition streamEventRoutingTopology(PrefabStreams streams) {
        var classified = streams.from(StreamEvent.class)
                .flatMap(event -> List.of(event.payload().split(",")))
                .map(word -> word.length() <= 4
                        ? (ClassifiedWord) new ShortWord(word)
                        : new LongWord(word));

        var shortWords = classified.branch(ShortWord.class);
        var longWords = classified.branch(LongWord.class);

        shortWords.to("streams.words.short");
        longWords.to("streams.words.long");

        return streams.merge(shortWords, longWords)
                .map(word -> word.value())
                .to("streams.words.all");
    }
}

sealed interface ClassifiedWord permits ShortWord, LongWord {
    String value();
}

record ShortWord(String value) implements ClassifiedWord {
}

record LongWord(String value) implements ClassifiedWord {
}
```

Example join with deterministic keys and explicit window:

```java
var joined = streams.from(OrderPlaced.class)
        .join(
                streams.from(ShipmentUpdated.class),
                JoinWindow.of(Duration.ofSeconds(10), Duration.ofSeconds(1)),
                (order, shipment) -> new FulfillmentJoined(order.orderId(), order.customer(), shipment.status())
        )
        .to(FulfillmentJoined.class);
```

In this setup, `OrderPlaced.orderId` and `ShipmentUpdated.orderId` are emitted as deterministic Kafka keys
(for example by annotating those fields with `@PartitioningKey`).

Example breakout that injects a native Kafka Streams fragment via adapter SPI:

```java

@Configuration
class StreamTopologyConfiguration {

    @Bean
    StreamDefinition streamEventRoutingTopology(PrefabStreams streams) {
        return streams.from(StreamEvent.class)
                .breakout(new KafkaStreamBreakoutAdapter<>(
                        nativeStream -> nativeStream.selectKey((key, value) -> value.id())
                ))
                .to("streams.words.all");
    }
}
```

Portability note:

- `breakout(...)` accepts a backend adapter abstraction in core DSL API.
- `KafkaStreamBreakoutAdapter` (in `prefab-streams-kafka`) is Kafka-specific and should be treated as an escape hatch.
- `StreamBreakoutAdapter.backend()` returns a `StreamBackend`, an open identifier rather than an enum, so a backend
  module can add its own adapter without a change to `prefab-streams`.
- Pipelines using breakout are no longer backend-portable unless equivalent adapters exist for other backends.

`StreamDefinition` beans are auto-discovered by Prefab Streams at startup. Their DSL wiring is bootstrapped into one
Kafka Streams topology automatically, so no extra manual topology startup code is required.

Topology tests use the backend-neutral `TopologyTestExtension` (package `be.appify.prefab.streams.testing`). It injects
a fresh `PrefabStreams` to declare the topology on and a `TopologySession` to run it. The session starts on first use
and is closed after the test, so no set-up code and no try-with-resources are needed.

```java
@ExtendWith(TopologyTestExtension.class)
class OrderTopologyTest {
    @TestStreams PrefabStreams streams;
    @TestStreams TopologySession topology;

    @Test
    void shouldForwardOrder() {
        streams.from(IncomingOrder.class)
                .map(order -> new ProcessedOrder(order.orderId(), order.customer()))
                .to(ProcessedOrder.class);

        topology.input(IncomingOrder.class).send(new IncomingOrder("o-1", "Alice"));

        assertThat(topology.output(ProcessedOrder.class).values())
                .containsExactly(new ProcessedOrder("o-1", "Alice"));
    }
}
```

- `input(...).send(value[, timestamp])` takes the key from `Keyed.key()`; use `send(key, value)` for another key and
  `sendTombstone(key)` for a record without a value.
- `output(...)` reads typed records, `output(topic)` reads the serialised values of a named topic.
- `topology.inspect()` describes the structure (step names, stores, global stores) without exposing the backend.
- `topology.unwrap(...)` gives access to the backend facility, for example Kafka's `TopologyTestDriver`.
- `TopologyTestExtension.withAppId("...")` (with `@RegisterExtension`) changes the application id used for topic names.
- `@TestStreams` also works on test method parameters.
- The extension picks a backend from the classpath by default. Use `TopologyTestExtension.withBackend("in-process")` or
  run tests with `-Dprefab.streams.test.backend=in-process` to use the in-memory engine when multiple factories are
  present. The same tests can run against every backend that registers a `TopologyTestHarness.Factory`; Kafka tests
  need `kafka-streams-test-utils` on the test classpath. Tests that inspect serialized Kafka key bytes or unwrap
  Kafka-specific facilities remain Kafka-backend tests.

### Message and correlation IDs (opt-in)

Prefab streams can trace which consumed messages contributed to every published message. Tracing is off by default;
when off, the topology, state store names and the bytes written to state stores and internal topics are unchanged.

```yaml
prefab:
  streams:
    tracing:
      enabled: true            # default: false, applies to all streams of the application
      max-correlation-ids: 100 # default: 100
```

Semantics:

- Every message published by `to(...)` gets a fresh **message ID** in the `prefab-message-id` header.
- A message consumed by `from(...)` without a message ID is assigned a random one.
- The **correlation IDs** of a published message are the message IDs of all consumed messages it derives from, in the
  `prefab-correlation-ids` header (comma-separated, so it also works for systems that only support one value per
  header). The header is absent when a message does not originate from another message, for example one emitted by a
  scheduled punctuator.
- IDs are minted when publishing, not on every operator. Chains of `map`, `filter`, `flatMap`, `repartition`,
  `process` and so on therefore keep the lineage of the consumed message, also without an intermediary topic.
- `join` correlates to both contributing messages. `aggregate` and `windowedAggregate` keep the union of the folded
  messages in the state store (per window for windowed aggregates).
- Custom processors inherit the correlation IDs of the record being processed. Records forwarded outside `process`
  have none, unless set explicitly.

Limitations:

- A union is capped at `max-correlation-ids`; when exceeded, the oldest IDs are dropped first.
- `breakout` hides records from Prefab, so lineage is lost across a native fragment.
- The processor based `aggregate(groupBy, aggregation, egressCondition)` only correlates to the message that triggered
  the output (TASK-304).

Test with `@RegisterExtension static final TopologyTestExtension EXTENSION = TopologyTestExtension.withTracing();`,
send with `input(...).sendWithMessageId(value, "m-1")` and assert on `output(...).messages()`, which expose
`messageId()` and `correlationIds()`.

#### Enabling tracing on a running application

Joins and aggregations keep correlation IDs inside their state stores and repartition topics, wrapped in a small
envelope that starts with the bytes `0xFF 'P' 'T'`. Every version that contains this feature can **read** both the
old and the new format, whether or not tracing is enabled; only the writer depends on the setting. Information that
was never recorded cannot be recovered: state written before enabling reads as "no correlation IDs" until it is
updated. To roll out without breaking running instances:

1. Deploy the new version with `prefab.streams.tracing.enabled=false`. All instances can now read the envelope.
2. Once no old instance is running, set `prefab.streams.tracing.enabled=true` and deploy again.

To turn tracing off again, first disable it and finish the rollout; stored envelopes are still read and are rewritten
in the plain format as state is updated. Do not roll back to a version without this feature after enabling tracing, as
it cannot read the envelope. Tracing steps have fixed names (`trace-*`) and never change the names of existing steps,
stores or topics.
---

## 7.16 Per-aggregate Plugin Overrides

Use `@Generate` on a specific aggregate when plugin behavior must differ from project defaults.

```java

@Aggregate
@Generate(plugin = AsyncApiDocumentationPlugin.class, enabled = false)
@Generate(plugin = CreatePlugin.class, target = OutputTarget.TEST)
public record Order(
        @Id Reference<Order> id,
        @Version long version,
        String customerName
) {
    @Create
    public Order(String customerName) {
        this(Reference.create(), 0L, customerName);
    }
}
```

What this does:

- Disables AsyncAPI generation only for `Order`
- Routes `CreatePlugin` artefacts for `Order` to test output when supported
- Leaves all other aggregates on their normal project-wide/default behavior

Precedence order:

1. `@Generate` on the aggregate
2. compiler option `-Aprefab.plugin.<id>.enabled=...`
3. plugin default (enabled)

Project-wide option example (Maven):

```xml

<compilerArg>-Aprefab.plugin.create.enabled=false</compilerArg>
```

Then re-enable for one aggregate:

```java

@Generate(plugin = CreatePlugin.class, enabled = true)
@Aggregate
public record CriticalOrder(...) {
}
```

Tips:

- Use repeatable `@Generate` to configure multiple plugins on one type
- Prefer `OutputTarget.DEFAULT` unless you explicitly need generated test artefacts
- If a plugin class is invalid or missing from processor classpath, compilation fails fast with a clear message

---

## 7.17 Autocomplete Endpoints

`@Autocomplete` generates a `GET` endpoint that returns distinct field values matching a query term. A query longer than
`prefab.input.max-search-length` characters (default 256) is rejected with `400` ([request limits](configuration.md#request-limits)).
Two orthogonal attributes control the matching behaviour:

| Attribute       | Controls                 | Default                     |
|-----------------|--------------------------|-----------------------------|
| `scanMode`      | Where the term appears   | `ScanMode.PREFIX`           |
| `matchStrategy` | How the term is compared | `MatchStrategy.IGNORE_CASE` |

### Basic usage

```java

@Aggregate
public record Product(
        @Id String id,
        @Version long version,
        @Autocomplete String name          // PREFIX + IGNORE_CASE
) {
}
```

**Generated endpoint:** `GET /products/name/autocomplete?query=ap&page=0&limit=20` → `["Apple", "Apricot"]`

Pass a different `limit` to control page size and increment `page` to fetch the next slice of
results, for example `GET /products/name/autocomplete?query=ap&page=1&limit=20`.

---

### Scan mode

```java
// PREFIX — generated SQL: LOWER("name") LIKE LOWER(CONCAT(:query, '%'))
@Autocomplete(scanMode = ScanMode.PREFIX)
String name;

// CONTAINS — generated SQL: LOWER("name") LIKE LOWER(CONCAT('%', :query, '%'))
@Autocomplete(scanMode = ScanMode.CONTAINS)
String name;
```

MongoDB uses an anchored regex (`^term`) for `PREFIX` and an unanchored regex (`term`) for `CONTAINS`.

---

### Match strategy

```java
// EXACT (case-sensitive)
@Autocomplete(matchStrategy = MatchStrategy.EXACT)
String sku;

// IGNORE_CASE (default)
@Autocomplete(matchStrategy = MatchStrategy.IGNORE_CASE)
String name;

// FUZZY — requires pg_trgm on PostgreSQL
@Autocomplete(matchStrategy = MatchStrategy.FUZZY)
String description;

// FULL_TEXT — type-ahead over the words and initials of the value
@Autocomplete(matchStrategy = MatchStrategy.FULL_TEXT)
String title;

// FULL_TEXT_FUZZY — the same, tolerating typos (requires pg_trgm on PostgreSQL)
@Autocomplete(matchStrategy = MatchStrategy.FULL_TEXT_FUZZY)
String summary;
```

> **FULL_TEXT** matches values in which every word of the query is the start of a word, in any order: `spr bo g`
> finds `Spring Boot guide`. A single word of two or more letters also matches the initials of the words: `sbg` finds
> `Spring Boot guide`. `scanMode` has no effect. On PostgreSQL the query is reduced to letters and digits before it is
> turned into a `to_tsquery`, so no input can break it, and a GIN index on the same `to_tsvector('simple', ...)`
> expression plus a btree index on the initials of the value are generated. On MongoDB `$text` cannot match prefixes,
> so the service turns the query into a case-insensitive regular expression with the same semantics.
>
> **FULL_TEXT_FUZZY** is `FULL_TEXT` that also accepts typos: every word must be similar to a word of the value (or be
> the start of one), so `sprint boo` finds `Spring Boot` but `spring post` does not. It requires `pg_trgm` and
> generates a trigram index; MongoDB behaves like `FULL_TEXT`.

> **FUZZY on PostgreSQL** requires the `pg_trgm` extension:
> ```
> CREATE EXTENSION IF NOT EXISTS pg_trgm;
> SET pg_trgm.word_similarity_threshold = 0.3;
> ```
> The similarity threshold is fixed at `0.3`.
>
> **FUZZY on MongoDB** falls back to a case-insensitive regex — there is no native server-side
> fuzzy matching in MongoDB.

---

### Full query matrix

| `scanMode` | `matchStrategy` | JDBC WHERE clause                                                                                          |
|------------|-----------------|------------------------------------------------------------------------------------------------------------|
| `PREFIX`   | `EXACT`         | `"col" LIKE CONCAT(:query, '%')`                                                                           |
| `PREFIX`   | `IGNORE_CASE`   | `LOWER("col") LIKE LOWER(CONCAT(:query, '%'))`                                                             |
| `PREFIX`   | `FUZZY`         | `LOWER(:query) <% LOWER("col")` — pg_trgm word-similarity operator; matches when query is similar to a prefix/word of the value (`"foo"` matches `"foebar"`, not `"barfoo"`) |
| `CONTAINS` | `EXACT`         | `"col" LIKE CONCAT('%', :query, '%')`                                                                      |
| `CONTAINS` | `IGNORE_CASE`   | `LOWER("col") LIKE LOWER(CONCAT('%', :query, '%'))`                                                        |
| `CONTAINS` | `FUZZY`         | `similarity(LOWER("col"), LOWER(:query)) > 0.3` — whole-string similarity match                            |

---

### Custom path and security

```java

@Autocomplete(
        path = "/brands/search",
        scanMode = ScanMode.CONTAINS,
        matchStrategy = MatchStrategy.IGNORE_CASE,
        security = @Security(role = "USER")
)
String brand;
```

---

To make selected endpoints public without replacing Prefab's default
`SecurityFilterChain`, register an `HttpSecurityCustomizer` bean. Its matchers run
before the default authenticated fallback:

```java
@Bean
HttpSecurityCustomizer publicArticleReads() {
    return http -> http.authorizeHttpRequests(auth -> auth
            .requestMatchers(HttpMethod.GET, "/articles", "/articles/*").permitAll());
}
```

Import `org.springframework.http.HttpMethod` for the method-specific matcher.
`@Security(publicAccess = true)` declares the endpoint public and removes generated method-level authorization only;
an anonymous request must also match a `permitAll()` rule in the filter chain. `@Security(enabled = false)` alone does
not declare it public (see [Security and API Documentation](#719-security-and-api-documentation)).

See [Security and API Documentation](#719-security-and-api-documentation) to add
a separate filter chain or replace the default.

---

### Migrating from `ignoreCase`

The old `boolean ignoreCase` attribute has been removed. Migrate as follows:

```java
// Before
@Autocomplete(ignoreCase = true)
String name;
@Autocomplete(ignoreCase = false)
String sku;
@Autocomplete
String code;

// After
@Autocomplete(scanMode = ScanMode.CONTAINS, matchStrategy = MatchStrategy.IGNORE_CASE)
String name;
@Autocomplete(matchStrategy = MatchStrategy.EXACT)
String sku;
@Autocomplete
String code; // PREFIX + IGNORE_CASE
```

---

## 7.18 Aggregate-bound frontend views

Use `@ViewOf` on a record when an HTTP contract should be smaller or more screen-oriented than its aggregate
response. Add `@GetById` and/or `@GetList`; the aggregate must declare the matching operation so Prefab can
reuse its generated service. Multiple view records can target one aggregate without changing that aggregate.

```java
@Aggregate(exposure = Exposure.INTERNAL)
@GetById
@GetList
public record ChannelSummary(...) {
}

@ViewOf(ChannelSummary.class)
@GetList(security = @Security(role = "USER"))
public record ChannelDashboardItem(
        Reference<Channel> channel,
        String name,
        int totalMessages,
        int totalSubscribers,
        int unreadMessages,
        boolean unreadStatusAvailable
) {
}
```

Prefab generates the view controller, a read-only service, an HTTP test client and a test mother. A view's
`@GetById`/`@GetList` attributes configure its own path, HTTP method, sorting and security. For lists, aggregate
filters are available on the view endpoint too. The generated view service calls the aggregate service first,
so tenant filtering, paging, filter predicates and total counts are applied before mapping.

Mapping shortcuts are tried in this order:

1. Matching component names and types use a generated mapper.
2. A public constructor taking the aggregate, or a public static `from(Aggregate)` factory, maps one row.
3. A Spring bean implementing `ViewAssembler<Aggregate, View>` maps the complete, already-scoped page.

Use an assembler for enrichment, joins or aggregation. It receives one batch and a `ViewContext` with the
authenticated principal and optional tenant ID. It must return exactly one view per source row; a mismatch
fails explicitly, and generated paging retains the aggregate page's total count.

```java
@Component
class ChannelDashboardAssembler implements ViewAssembler<ChannelSummary, ChannelDashboardItem> {
    private final UserStatusRepository userStatusRepository;

    ChannelDashboardAssembler(UserStatusRepository userStatusRepository) {
        this.userStatusRepository = userStatusRepository;
    }

    @Override
    public List<ChannelDashboardItem> assemble(List<ChannelSummary> page, ViewContext context) {
        var statuses = context.currentUser()
                .map(user -> userStatusRepository.findByUser(Reference.<User>fromId(user.getName())))
                .orElseGet(List::of);
        var unreadByChannel = statuses.stream()
                .flatMap(status -> status.unreadMessages().stream())
                .collect(Collectors.groupingBy(UnreadMessage::channel, Collectors.summingInt(message -> 1)));
        var statusAvailable = !statuses.isEmpty();
        return page.stream()
                .map(channel -> new ChannelDashboardItem(
                        channel.channel(),
                        channel.name(),
                        channel.totalMessages(),
                        channel.totalSubscribers(),
                        unreadByChannel.getOrDefault(channel.channel(), 0),
                        statusAvailable))
                .toList();
    }
}
```

An internal aggregate (`@Aggregate(exposure = Exposure.INTERNAL)`) still gets its services and records but
does not expose aggregate REST operations or their OpenAPI/test-client methods. A view over it is an independent
HTTP surface: its endpoint must use its own security configuration; aggregate controller security is not inherited.
Tenant filtering remains in the aggregate service and also applies to page counts. Keep row-level authorization in
the view endpoint or in a service-side query when tenant scoping alone is insufficient.

For simple create forms, annotate a form record with both `@ViewOf(Aggregate.class)` and type-level `@Create`;
provide `toRequest()` returning the aggregate's generated `CreateAggregateRequest`. Prefab generates a
transactional adapter and secured POST endpoint, so no `ViewCommands` class is needed for a one-to-one create.
Use `ViewCommands<Aggregate>` when commands need custom mapping or orchestration. Only its methods annotated with
`@Create`, `@Update` or `@Delete` become HTTP operations; they run behind a generated transactional service.

The Kafka example demonstrates this pattern with `ChannelDashboardItem` and `ChannelDashboardAssembler`. List
views of child aggregates that need a parent path are not currently supported; expose a parent-scoped query through
a custom service instead.

---

## 7.19 Security and API Documentation

Add `prefab-security` to enable Spring Security and method security on generated endpoints. By default, generated
endpoints require an authenticated principal. Use `@Security` to require an authority or role, or to omit the
generated method-level check for one endpoint:

```java
@Aggregate
@GetById
@GetList
@Delete(security = @Security(authority = "ROLE_ADMIN"))
public record Product(...) {
    @Create(security = @Security(role = "ADMIN"))
    public Product(...) { ... }
}

@Aggregate
@GetList(security = @Security(publicAccess = true))
public record Category(...) { ... }
```

`authority = "ROLE_ADMIN"` checks the exact authority; `role = "ADMIN"` uses Spring Security's `hasRole` semantics.
They are mutually exclusive. `publicAccess = true` declares the endpoint public on purpose and removes the generated
method-level authorization only; the web security filter chain may still require authentication. To make an endpoint
anonymously reachable, configure the filter chain with a suitable `HttpSecurityCustomizer` matcher as well. Customizer
request matchers are applied before Prefab's default `anyRequest().authenticated()` fallback. `publicAccess` cannot be
combined with `role` or `authority`.

**Anonymous endpoints are explicit and listed.** Every compilation writes `target/prefab/security-report.md`: a
deterministic table of every aggregate operation with its HTTP method, path, access rule and frontends, which marks each
operation anyone can call without authenticating as `ANONYMOUS (declared public)` or `ANONYMOUS (not declared public)`.
Review it (and its diff) before shipping. The generated `{Aggregate}SecurityConformanceTest` (with `prefab-rest` and
`prefab-test`) fails for an endpoint that is reachable anonymously without `publicAccess = true`, with a message that
names the endpoint and the fix, so an endpoint cannot become public unnoticed by adding a permit rule to make a test
pass. `@Security(enabled = false)` alone still compiles, but warns and does not declare the endpoint public: if a permit
rule opens it, the conformance test fails until you declare `publicAccess = true` or remove the rule. Disable the report
with `-Aprefab.plugin.securityreport.enabled=false`.

**Missing security.** Without `prefab-security` every generated endpoint is anonymously reachable. At startup,
`prefab-rest` checks whether the application has REST controllers and a Spring Security `SecurityFilterChain` (from
`prefab-security`, from Spring Boot's auto-configuration or from the application). If there are endpoints and no chain,
it logs one warning that names the fix. Set `prefab.security.require-authentication=true` to fail the startup with a
`FailureAnalyzer` report instead; this strict mode becomes the default in 2.0. An application that is public on purpose,
or secured outside Spring Security (a gateway, for example), declares that with `prefab.security.public-api=true`,
which silences both. The check does not inspect which paths a chain matches.

```yaml
prefab:
  security:
    require-authentication: true   # fail the startup when endpoints have no security filter chain
```

**Token audience.** The default API chain validates the signature, the expiry and, with `issuer-uri`, the issuer of a JWT,
but not its audience: a token that the same identity provider issued for another application would be accepted. Set
`spring.security.oauth2.resourceserver.jwt.audiences` to the audience of your application (the `aud` claim of its tokens), and Spring
Boot's decoder rejects every other token with 401. Without it, `prefab-security` logs one startup warning that names the
property. Set `prefab.security.require-audience=true` to fail the startup with a `FailureAnalyzer` report instead; this
strict mode becomes the default in 2.0. The check is silent when the application defines its own `JwtDecoder` bean (which
then has to validate the audience itself) or when a customizer disables the resource server.

```yaml
spring:
  security:
    oauth2:
      resourceserver:
        jwt:
          issuer-uri: https://login.example.com/realms/shop
          audiences: shop-api          # reject tokens issued for other applications
prefab:
  security:
    require-audience: true             # fail the startup when no audience is configured
```

**Browser hardening (headers, CORS, session cookie).** Both default chains (the stateless API chain and the `/ui/**`
chain of `prefab-thymeleaf`) send a baseline of response headers, so that an application does not depend on Spring's
implicit defaults:

| Header | Value |
|---|---|
| `Content-Security-Policy` | `default-src 'self'; frame-ancestors 'none'` |
| `Referrer-Policy` | `strict-origin-when-cross-origin` |
| `Permissions-Policy` | camera, microphone, geolocation, payment, USB and other powerful features disabled |
| `Strict-Transport-Security` | `max-age=31536000 ; includeSubDomains`, only on secure requests |

Spring Security writes `Strict-Transport-Security` only when the server sees the request as secure. Behind a
TLS-terminating reverse proxy or load balancer, set `server.forward-headers-strategy=framework` (or `native`) and let the
proxy send `X-Forwarded-Proto: https`; without it the header is missing, redirects point to `http` and a same-origin
request can be mistaken for a cross-origin one.

**Cross-origin requests are rejected by default.** A browser application on another origin gets `403` for its preflight
and its requests until you allow the origin. Allow only what it needs:

```yaml
prefab:
  security:
    cors:
      allowed-origins: https://app.example.com
      allowed-methods: GET,POST
      allowed-headers: Authorization,Content-Type
      max-age: 10m
```

Never allow `*` for an API that browsers call with a token or cookie, and list exact origins when you set
`allow-credentials: true` (a wildcard origin with credentials fails the startup). When the properties are not enough,
define a `CorsConfigurationSource` bean, which replaces them, or configure `http.cors(...)` in an
`HttpSecurityCustomizer`. A CORS mapping of Spring MVC (`@CrossOrigin`, `WebMvcConfigurer.addCorsMappings`) is not
consulted by the default chains. Same-origin requests are never affected.

**Session cookie.** With `prefab-thymeleaf`, the session cookie of the `/ui/**` chain is `Secure`, `HttpOnly` and
`SameSite=Lax` unless `server.servlet.session.cookie.secure`, `.http-only` or `.same-site` says otherwise. A browser
drops a `Secure` cookie over plain HTTP (except on `localhost`): for a local setup on another host name without TLS, set
`server.servlet.session.cookie.secure=false` in `application-local.yml` only. The API chain is stateless and issues no
session cookie.

**Security events.** Automated attacks show up as patterns: a burst of `401`s, `403`s or `404`s on identifiers, `429`s or
validation failures from one client. Prefab records each rejected request to a generated (or hand-written) REST endpoint as
a structured security event and counts it, so an application can detect and alert on them. It is on by default and needs no
code; `prefab.security.events.enabled=false` turns it off.

| Event type | Recorded when | Log level |
|---|---|---|
| `authentication-failure` | the request carries no valid credentials (`401`, from the security filter chain or from a controller) | `WARN` |
| `access-denied` | the principal is known but may not do this (`403`) | `WARN` |
| `rate-limited` | the client exceeded its request budget (`429`) | `WARN` |
| `not-found` | the record does not exist or is out of reach (`404`) | `INFO` |
| `validation-failed` | the request was rejected as invalid (`400`) | `INFO` |
| `tool-call` | an MCP tool was called (`prefab-mcp`; see below) | `INFO` for a change, `DEBUG` for a read |

A record of another owner or tenant answers exactly like an absent one (`404`, [owner-scoped records](#owner-scoped-records)),
so an owner or tenant miss is recorded as `not-found`. Requests to a path without an endpoint, and to Actuator, OpenAPI and
error endpoints, are not recorded.

Every event is written to the logger `prefab.security.events` with the key-value pairs `type`, `aggregate`, `operation` and
`principal` (the message repeats them, so a plain-text log shows them too; a JSON encoder emits them as fields). `aggregate`
and `operation` come from the endpoint: the generated `OrderController.getById` is `Order` and `getById`; a request that the
security filter chain rejects is attributed to its endpoint the same way, and to `unknown` when no endpoint matches. The
`principal` is a pseudonym, a keyed hash (12 hexadecimal characters) of the authenticated name or, for an anonymous request,
of the remote address. It identifies the same client in every event without naming it. The events never hold a token, a
password, a request body, a header, a parameter or the request URI, because none of them is passed to the recorder.

```
WARN  prefab.security.events - Security event access-denied on Order.cancel by principal 3f9a1c2d7b40
```

When Micrometer's `MeterRegistry` is available (Actuator brings it), the counter `prefab.security.events` counts the events.
Its tags are always `type`, `aggregate`, `operation` and `outcome` (`rejected` for a request, the outcome of a tool call);
the principal is never a tag, so the number of series stays bounded by the model. An example alert, as a Prometheus rule: a
client that probes identifiers is the pattern of an enumeration attack.

```yaml
- alert: IdentifierProbing
  expr: sum by (aggregate, operation) (increase(prefab_security_events_total{type="not-found"}[5m])) > 50
  for: 5m
```

To find the client behind it, search the log for the events of that operation and count by `principal`
(`type=not-found aggregate=Order`). Alert on any `authentication-failure` or `rate-limited` burst the same way.

The pseudonym key is `prefab.security.events.pseudonym-key`. Without it Prefab generates a random key at startup, so the
pseudonym of one person changes when the application restarts and differs between instances; set the key (from a secret,
never in the repository) to follow a principal across restarts and instances. A key change gives everybody new pseudonyms. A
`SecurityEvents` bean of the application replaces the recorder, for example to send events to a SIEM.

*Tool calls.* The MCP frontend (decision-031) records one `tool-call` event per call through `SecurityEvents.toolCall`: the
tool, aggregate, operation, kind (`read`, `create`, `update`, `delete`), outcome (`ok`, `not-found`, `denied`, `invalid`,
`rate-limited`, `error`), the pseudonymous principal, the OAuth client id of the token (`azp` or `client_id`, so an agent call
can be told from a person's) and the JSON-RPC request id. Arguments, results and the client name that a client declares in
`initialize` never appear. Text values are stripped of control characters and cut to 64 characters, so a hostile client id
cannot forge a log line. An agent that was steered by injected text shows as one principal with many `not-found` or `denied`
outcomes, or any `rate-limited` outcome on the write budget.

**Request rates and input sizes.** Prefab limits what one client can ask of a generated application, so that a script
cannot enumerate records, guess credentials or make the database work much harder than a person would. The properties are in
the [configuration reference](configuration.md#request-limits).

- *Rate limit* (`prefab-rest`, opt-in in 1.x): with `prefab.rate-limit.enabled=true` each client gets
  `prefab.rate-limit.capacity` requests (default 100) per `prefab.rate-limit.refill-period` (default one minute). A client is
  the authenticated principal or, when anonymous, the remote address. A request over the limit answers
  `429 Too Many Requests` with a `Retry-After` header and the body `{"code":"TOO_MANY_REQUESTS",...}`. The in-memory limiter
  counts per instance; register a `RateLimiter` bean to share the count between instances.
- *Text length* (every frontend): the generated services reject a search, filter or autocomplete text of more than
  `prefab.input.max-search-length` characters (default 256) with `400 Bad Request`. A type-ahead search builds a regular
  expression that grows with its text, so the limit bounds the cost of one search. It covers full-text, type-ahead and
  filter parameters of `@GetList` and the `query` of `@Autocomplete`, in the REST controllers and in the services that other
  frontends and your code call.
- *Body size* (`prefab-rest`): a request body larger than `prefab.request.max-body-size` (default 10 MB) answers
  `413 Content Too Large`; multipart requests follow `spring.servlet.multipart.*`.

```yaml
prefab:
  rate-limit:
    enabled: true
    capacity: 60
    refill-period: 1m
  input:
    max-search-length: 100
```

The catch-all API chain is named `rootSecurityFilterChain`, whether Prefab or the
application supplies it. To replace Prefab's default, declare your own
`SecurityFilterChain` bean with that name. Existing replacements named
`securityFilterChain` still work.
For a supplemental path-scoped chain, use a distinct name (for example,
`publicArticlesFilterChain`) and order it before the catch-all.

`@Security` enforces endpoint-level authorities or roles, not ownership of individual records. For row-level access,
scope the data query to the principal or explicitly check ownership. The showcase keeps raw order and overview reads
admin-only and serves a customer's history at `/customers/{customerId}/order-history`, where a method-security rule
requires the authenticated principal name to match the customer ID. It removes the generic generated history list so
callers cannot select another customer's ID as a filter.

Implement `AuditContextProvider` to populate `@CreatedBy` and `@LastModifiedBy` from the active principal:

```java
@Component
class PrincipalAuditContextProvider implements AuditContextProvider {
    @Override
    public String currentUserId() {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        return authentication != null && authentication.isAuthenticated()
                && !(authentication instanceof AnonymousAuthenticationToken)
                ? authentication.getName()
                : "system";
    }
}
```

Add `prefab-openapi` for the generated OpenAPI document at `/v3/api-docs` and Swagger UI at
`/swagger-ui/index.html`. Add `prefab-async-api` for the compile-time event contract at
`/async-api/asyncapi.json` and its browser viewer at `/async-api`. REST-generated controllers and responses carry
OpenAPI annotations; shared request fields retain `@Doc` and `@Example`, which the REST frontend supplies to SpringDoc.

The OpenAPI document also carries `x-prefab-*` vendor extensions with what Prefab knows about each aggregate and view:
which operations belong together, the searchable and sortable fields, the default sort, the title field, labels and
the link from a view to its aggregate. They need no configuration; see
[OpenAPI vendor extensions](generated-artefacts.md#openapi-vendor-extensions).

**What an anonymous caller can learn.** The first step of an automated attack is reading what the application reveals.
With `prefab-security`, the default API chain therefore serves almost nothing anonymously:

- *API documentation.* `/v3/api-docs/**`, Swagger UI (`/swagger-ui.html`, `/swagger-ui/**`) and the AsyncAPI document
  (`/async-api/**`) are a complete map of the API, including the `x-prefab-*` extensions, and require authentication.
  They follow `springdoc.api-docs.path` and `springdoc.swagger-ui.path` when you change them. Set
  `prefab.security.public-docs=true` to serve them anonymously, in a profile file for local development only
  (`application-local.yml`), never in `application.yml`; `prefab-security` logs a warning when it is on.
- *Actuator.* Only `health` and its probe groups (`/actuator/health/**`, under `management.endpoints.web.base-path`)
  are anonymous, so that a load balancer or orchestrator can probe the application. Every other endpoint (`info`, `env`,
  `metrics`, `prometheus`, ...) requires authentication. Leave `management.endpoint.health.show-details` at `never` or
  `when-authorized`; with `always` anyone can read the details, and `prefab-security` logs a warning. A scraper for
  `prometheus` needs credentials, or its own chain on a management port (`management.server.port`), which this chain does not cover.
- *Error bodies.* Error responses (with `prefab-rest`) carry the messages of Prefab and the domain only. The message of
  a database, framework or library exception is logged and never returned: the client gets the status, a standard
  reason phrase and, for a `5xx`, the code `INTERNAL_ERROR`. A constraint violation reports the property and the
  violation message, not the path of the validated method. An application exception annotated with `@ResponseStatus`
  keeps its own message; so does a message configured in `error.handling.messages`. See
  [error bodies](configuration.md#error-bodies).

Rules that an `HttpSecurityCustomizer` adds take precedence over these defaults, so a customizer that permits `/**`
opens the documentation and Actuator again; the compile-time security report and the generated security conformance
tests only cover aggregate endpoints. An application that replaces `rootSecurityFilterChain` owns these rules.

```yaml
# application-local.yml, activated with --spring.profiles.active=local
prefab:
  security:
    public-docs: true   # OpenAPI document, Swagger UI and AsyncAPI document without a token
```

The showcase defaults to the `local` profile, where it disables JWT resource-server authentication and enables HTTP
Basic for local use. Spring Boot generates a development password at startup; no OAuth credentials or static
passwords are stored in the repository. Its `test` profile uses the same mechanism with Spring Security's MockMvc
test principals. Its `production` profile retains Prefab's JWT configuration with an issuer and an audience. For applications embedding Swagger UI,
review the default Content Security Policy before permitting inline styles or scripts.

---

## 7.20 Integration Tests: In-memory or Containers

`@IntegrationTest` (from `prefab-test`) runs the full Spring context with MockMvc. **By default it runs on an
in-memory backend and needs no Docker**; a test class or a whole module opts into real infrastructure
(Testcontainers) when it needs it.

When `prefab-test` is on the test classpath, Prefab also generates conformance tests for each aggregate's public REST
endpoint security and each event's serialization round-trip. With a discoverable Spring Boot application they run as
regular integration tests and inherit `prefab.test.containers`. Event round-trips use the active platform codec, and
in-memory mode supplies the in-process Streams engine for applications using Prefab Streams. Without an application,
standalone JSON and Avro checks run without a Spring context; they check formats and generated converters, not platform
wiring.
Opt out per type with `@Aggregate(conformanceTest = false)` or `@Event(conformanceTest = false)`. See
[generated conformance tests](generated-artefacts.md#614-generated-conformance-tests) for unsupported formats and
module-wide options.

| Mode | How to select | What runs |
|---|---|---|
| In memory (default) | nothing, or `prefab.test.containers=false` | Prefab's own `ConcurrentHashMap` repositories instead of Postgres/MongoDB, a synchronous in-process event bus instead of Kafka, Pub/Sub and SNS/SQS |
| Containers | `@IntegrationTest(containers = true)` for one class, `prefab.test.containers: true` in `application-test.yml` for the module | Postgres, MongoDB, Kafka, Pub/Sub, LocalStack and the schema registry as Testcontainers |

The code generated by the annotation processor is the same in both modes (it depends on the compile classpath, see
decision-007), so main dependencies such as `prefab-postgres` and `prefab-kafka` stay in place. At test runtime, the
store and broker auto-configurations are dropped in memory mode, and the generated repositories, listeners and
subscribers are bound to the in-memory backend. Tests written with generated test clients,
`@TestEventConsumer` and `EventConsumerAssert` run unchanged in both modes, so one test class can be run either way.

`@TestEventConsumer` takes the topic from the `@Event` of the field's event type, so the topic is declared once:

```java
@TestEventConsumer
EventConsumer<OrderPlaced> orders;      // consumes the topic of @Event on OrderPlaced
```

The topic is also found through a sealed parent's `@Event` and, for a generic event, through the declaration whose
`typeArguments` match the field (`EventConsumer<Changed<Customer>>`). Set `topic = "..."` to read another topic. A
type that declares no topic, or several, fails the test context with a message naming the field and the type.

```java
@IntegrationTest                      // in memory
class OrderIntegrationTest { ... }

@IntegrationTest(containers = true)   // Testcontainers, own cached application context
class UserStatusIntegrationTest { ... }
```

### Persistence in memory

- Every generated repository, including polymorphic (sealed) aggregates, is backed by one map per aggregate root.
  Derived queries, Query by Example (`@GetList` filters), range and full-text filters, `@Autocomplete` and
  `@RepositoryMixin` derived queries work. Full-text relevance and fuzzy matching are approximations of the
  Postgres and MongoDB ranking.
- `@Version` is checked: saving a stale copy throws `OptimisticLockingFailureException` (HTTP 409).
- State is cleared before each test, as with containers.
- On MongoDB applications the generated `MongoIndexConfiguration` creates no indexes in memory mode: it only runs
  when a `MongoTemplate` bean exists, and the Mongo auto-configurations are dropped in memory mode. Index and
  full-text index behaviour is therefore verified with `containers = true`.

### Events in memory

- Events are **serialized and deserialized** with the platform's own serializers (JSON and Avro, version headers,
  `@EventMigration`), so schema and serialization problems surface in the publishing call as with a real broker.
  Avro uses Confluent's mock schema registry; a configured `schema.registry.url` is ignored.
- Delivery is **synchronous and in-process**, after the publishing transaction commits. When a MockMvc call returns,
  every cascaded handler has run, so assertions on `EventConsumerAssert` pass on the first poll. Events published by a
  handler are delivered after that handler returns, in publish order.
- Every `@KafkaListener` method, Pub/Sub subscriber and SQS subscriber of the application receives the events of its
  topics; `@TestEventConsumer` fields are filled the same way.
- An event handler that throws does **not** fail the request that published the event; the failure is recorded and
  **fails the test** that triggered it, with the handler as the cause. A test that expects a handler to fail clears
  the recorded failures with `InMemoryEventBus.drainFailures()`. Retries and dead-letter topics are not emulated.

### Prefab Streams in memory

With `prefab-test` on the test classpath, the topologies of the application run in memory on the included in-process
engine, so applications with streams get container-free integration tests.
Do not add `prefab-streams-kafka` for this: in memory mode its `StreamsConfiguration` is dropped, because Kafka Streams
needs a broker, and the engine runs instead. The auto-configuration (`InMemoryStreamsAutoConfiguration`) wires:

- **Sources** subscribe to the topic of their event type on the in-memory bus (`InMemoryBusStreamSource`). The topic is
  the one of the `@Event`, exactly as it is for the generated listeners, so a topology sees the events that
  aggregates publish. The bus delivers synchronously and in publication order, so every source is ordered. An event has
  no broker timestamp: its event time (for windows and joins) is the moment of delivery, unless a stream published it.
- **Sinks** publish on the bus (`InMemoryBusStreamSink`) with the serializer of the event's platform, so the output
  has the bytes a real broker would carry. A topic named with `to("topic")` becomes an alias of the output type in the
  `EventRegistry`; other topologies and `@KafkaListener` methods can read it.
- **State** (aggregations, stores, global stores, join buffers, the inbox and outbox of the engine) lives in an
  `InMemoryStreamStateRepository` and is cleared before every test, like the aggregates. Provide your own
  `StreamStateRepository` bean to replace it.
- The topology starts once all `StreamDefinition` beans exist, and stops with the application context. A handler
  failure is recorded on the bus and fails the test, like any other event handler.
- Repartition topics and changelog topics do not exist: the engine keeps state in the repository and `repartition()`
  is a no-op.
- `breakout(...)` hands over the Kafka Streams API, which the engine does not have, so a topology that uses it fails to
  start ("The in-process streams backend does not support breakout; use a backend-native topology"). Keep such
  operators in a separate configuration and run the tests of that topology with `@IntegrationTest(containers = true)`
  on `prefab-streams-kafka`, as the showcase does (`KAFKA_STREAMS_BREAKOUT`).
- The bus carries events, so a record without a value (a tombstone) cannot be published; the sources never receive one.

Test a topology without Spring, in milliseconds, with `TopologyTestExtension` (see the Streams DSL guide); use an
`@IntegrationTest` when the test must go through the REST API and the generated listeners.

### Known differences

| Area | In memory | With containers |
|---|---|---|
| Native queries (`@Query`, `@Aggregation` in a `@RepositoryMixin`) | Fail when called, naming the method and `@IntegrationTest(containers = true)`; a warning is logged at startup | Run |
| Database constraints (unique indexes, foreign keys, column sizes), Flyway and Mongo migrations | Not enforced or validated | Enforced |
| Rollback | Writes of a rolled-back transaction are **not** undone | Rolled back |
| Retries, dead-letter topics, `@EventHandlerConfig` retry settings, `@AsyncCommit` | Not emulated | Real broker behaviour |
| Partitions, offsets, consumer groups, concurrency | None: one delivery per listener method | Real |
| Prefab Streams topologies | Run on the in-process engine over the in-memory bus, with state in memory; `breakout` and tombstones are not available | Run on the configured backend |
| Schema registry HTTP API | None (mock registry), TASK-375 | Real registry |
| Code injecting `DataSource`, `JdbcTemplate`, `MongoTemplate` or `KafkaTemplate` | No such beans | Available |

Tests that rely on one of these use `@IntegrationTest(containers = true)`. Keep most tests in memory and run the few
that exercise infrastructure on containers: a test class with `containers = true` gets its own cached context.
Do not add `containers = true` in a module whose `application-test.yml` already sets `prefab.test.containers: true`:
it changes nothing but starts a second containers context.

### Upgrading

In earlier Prefab releases `@IntegrationTest` always ran on containers. To keep the old behaviour for a whole module, set
`prefab.test.containers: true` in `src/test/resources/application-test.yml`. This repository does that for all
examples except `examples/showcase-inmemory`, which proves the in-memory backend on the showcase (see
[examples/README.md](../../examples/README.md#technology-coverage)).

## 7.21 Run an Application Locally without Infrastructure

`prefab-test` can run an application, not only its integration tests, on the same in-memory backend. Add it with test
scope and run this command from the application directory:

```shell
mvn test-compile spring-boot:test-run
```

The Spring Boot Maven plugin starts the main application using the test runtime classpath. The default
`prefab.test.containers=false` mode supplies in-memory repositories and the synchronous event bus; events still pass
through the platform serializers and reach the application's own `@EventHandler`s. Nothing is persisted between
process runs. The startup log reports the bound base URL, docs URLs available on the classpath, and which in-memory
backends are active.

OpenAPI and AsyncAPI routes are served when their modules are present. They remain subject to the application's normal
security rules. The showcase's `local` profile uses HTTP Basic with Spring Boot's generated development password; its
production profile keeps JWT resource-server security. Do not copy local authentication settings to production.

Seeding is application-specific and optional: add a test-source `ApplicationRunner` guarded by a local-only profile and
write sample records through Prefab's generated repositories. The `showcase-inmemory` variant includes a
`local-demo`-profile runner that seeds one category; the smoke test starts the real web application without Docker,
checks the docs endpoints and verifies a serialized customer event creates its order-history projection.
Start the seed profile with
`mvn test-compile spring-boot:test-run -Dspring-boot.run.profiles=local,local-demo`.

For AI-assisted work, compile first, start the app with this command, then use the printed URL to inspect an endpoint
and available documentation. The generated `target/prefab/agent-context.md` and the
[agent cheat sheet](agent-cheat-sheet.md) carry the same verification guidance.

---

## 7.22 Thymeleaf screens

`prefab-thymeleaf` is a frontend (decision-016, decision-017): it turns the operations of an aggregate or `@ViewOf` view
into server-rendered pages. Add the dependency; nothing else needs configuring.

> **Incubating.** `prefab-thymeleaf`, its processor plugin, and the generated screens, templates and theme contract
> are in the *incubating* tier (decision-020): you may use them, but their shape is still settling and they may change
> in any minor release. Each such change has a changelog entry. See
> [Compatibility tiers](extension-points.md#813-compatibility-tiers).

```xml
<dependency>
    <groupId>be.appify.prefab</groupId>
    <artifactId>prefab-thymeleaf</artifactId>
</dependency>
```

For every aggregate and view that exposes `@GetList` or `@GetById` to the `thymeleaf` frontend, the annotation processor
writes one thin `{Name}ScreenController` in `{package}.infrastructure.thymeleaf`. It binds the request, calls the
generated `{Name}Service` (never a REST controller) and fills a frontend-owned screen model. The pages themselves are
shared templates in the `prefab-thymeleaf` jar that render whatever fields they are given, so adding a field to a
record adds it to its screens without touching a template.

| Screen | Route | From |
|---|---|---|
| List | `GET /ui/{plural}` | `@GetList` |
| Detail | `GET /ui/{plural}/{id}` | `@GetById` |
| Download | `GET /ui/{plural}/{id}/{field}` | `@Download` |
| Child list / detail | `GET /ui/{parents}/{parentId}/{plural}[/{id}]` | `@Parent` child with `@GetList` / `@GetById` |

`{plural}` is the kebab-case plural of the aggregate (`products`, `product-variants`) or view (`order-overviews`).
Every public operation is exposed unless `frontends` selects frontends (decision-016); `Exposure.INTERNAL` always wins.

**List screens** show the scalar fields of `ClassManifest.responseFields()` as columns. `id`, `@Version`, the `@Parent`
field, binary and structured values are left out of the table (the detail screen shows them). `@ScreenField(order = n)`
puts explicitly ordered fields first; unspecified fields follow in record order. `@ScreenField(hidden = true)` omits a
field from both generated list and detail screens without changing its REST response. Use `@Omit` only when the field
must also leave the response contract. Sorting, paging and every
`@Filter` live in the URL query string, so a screen can be bookmarked and works without JavaScript:

| Query parameter | Meaning |
|---|---|
| `page`, `size` | Zero-based page and page size (default 20, at most 100) |
| `sort=property,asc\|desc` | Only properties of a column the list can sort by; anything else is ignored |
| the filter's own parameter | One input per `@Filter` operator: `EQUAL`, `CONTAINS`, `STARTS_WITH`, `ENDS_WITH`, `MATCHES_REGEX`, `GREATER_THAN[_OR_EQUAL]`, `LESS_THAN[_OR_EQUAL]` and `FULL_TEXT` (a search box). Enums and booleans become drop-downs, dates date inputs. Empty inputs mean "not set" |

**Detail screens** show every response field except those marked `@ScreenField(hidden = true)`. `@Omit` fields never
appear (they are not in `responseFields()`). A `Reference<T>` links to the detail screen of the referenced aggregate
when that aggregate has one and the current user may read it, otherwise it shows the id. A `Binary` field links to its
`@Download` only when both the download and detail operations are allowed, and shows the file name. The detail screen of a parent also lists the first
children of every child aggregate (`@Parent`) with a "view all" link; a child's screens keep the parent in their path and
link back to it only when the parent detail operation is allowed. A child whose list the user may not read is left out of
the parent's page.

**Empty, not-found and error states** are rendered by the server with the right status: an empty list says so (and offers
to clear active filters), an unknown id or a child under the wrong parent is `404`, invalid input `400`, a conflict `409`
and anything unexpected `500` with a message that never reveals the cause. With method security enabled, generated
screen handlers enforce operation `@Security` using `@PreAuthorize`. Generated services apply tenant scoping but do not
enforce operation authorization; handwritten adapters must authorize their own callers.

**Operation visibility.** Generated links, buttons, create controls, reference links and breadcrumbs are shown only
when the current user satisfies the corresponding operation's `@Security` rule. Prefilled update forms also require the
detail operation's read access. Navigation entries and child sections follow the same rules. Hiding a control is only a
usability measure: direct requests are protected by method security on the generated handlers.

**Browser security.** When both `prefab-security` and `prefab-thymeleaf` are present, `/ui/**` uses a separate
session-based security chain with CSRF enabled and Spring Security's form login. OAuth2 login is enabled when the
application has a `ClientRegistrationRepository`; configure the usual OAuth2 client registrations to use it. Every
built-in unsafe form uses `th:action`, so Spring Security adds its CSRF token. The REST chain remains stateless and
JWT-based with CSRF disabled; the browser chain does not weaken it.

**Tenant scope and output escaping.** Screens, child sections, reference choices and displayed page totals use the
generated application service methods, so the tenant provider's service-level scoping applies; screen adapters do not
perform repository lookups. Built-in templates use escaped Thymeleaf output (`th:text` and `th:field`) and contain no
`th:utext`. Keep custom widgets escaped too; only render unescaped content after an explicit sanitization/trust review.

**Templates.** A screen has a stable logical name `prefab/screens/{type}/{kind}` (`{type}` is the fully qualified name of
the aggregate or view, `{kind}` is `list` or `detail`). An application replaces one screen by providing
`src/main/resources/templates/prefab/screens/{type}/list.html`; otherwise the shared `prefab/screens/list` renders it.
Resolution is explicit, not classpath order: application `templates/prefab/**` first, then Prefab's defaults under
`META-INF/prefab/thymeleaf/templates/prefab/**`. Only names under `prefab/` are claimed by Prefab's resolvers.

### Create and update forms

The same module turns the operations that change something into forms, with no HTML to write and no JavaScript needed.
Each form is built from the **request record** of the operation (`Create{Name}Request`, `{Name}{Command}Request`, or the
form record of a `@ViewOf` create form), so a new parameter appears as a new input.

| Screen | Route | From |
|---|---|---|
| Create form | `GET`, `POST /ui/{plural}/new` | `@Create` constructor (a second one gets `/new/{name}`) |
| Update form | `GET`, `POST /ui/{plural}/{id}/{command}` | `@Update` method with parameters (`/ui/products/p-1/reprice`) |
| Action | `POST /ui/{plural}/{id}/{command}` | `@Update` method without parameters; the detail screen shows a button |
| Delete | `GET /ui/{plural}/{id}/delete` (confirmation), `POST` (delete) | `@Delete` |
| View forms | `GET`, `POST /ui/{view-plural}/new` | `@ViewOf` record with `@Create` |
| View commands | same shapes at `/ui/{commands-plural}/...` | `ViewCommands<A>` methods whose body is one record |

`{command}` is the kebab-case method name. The list screen links to the create form and the detail screen to the update
forms, actions and the delete confirmation. A child aggregate keeps its parent in the path. Operations that are keyed by a
REST path variable (a `KEY` service parameter), take scalar body parameters (`ViewCommands`), or belong to a polymorphic
aggregate get no form yet.

**Labels and locale.** Labels use `prefab.<fully.qualified.Type>.<field>.label`, help uses
`prefab.<fully.qualified.Type>.<field>.help`, and enum constants use
`prefab.enum.<fully.qualified.Enum>.<CONSTANT>.label`. Screen titles use `prefab.<fully.qualified.Type>.title`; boolean
values use `prefab.boolean.true` and `prefab.boolean.false`. Form help falls back to `@Doc`; labels, titles and enum
values fall back to readable names. Generated templates resolve messages with the request locale, and displayed dates
and numbers are formatted with it. With Spring Boot's default message source, include `messages.properties` even if
translations are only in locale-specific bundles such as `messages_de.properties`. `ScreenTemplateManifest.messageKeys()`
and `ScreenMessages.missingTranslations(...)` let an application test translation coverage, including help keys from `@Doc`.

**Inputs** follow the record components: text, number, checkbox, date, time and date-time inputs (`<input type=...>`),
a select for an enum, a nested record as a group, a `List` as one row per element, and a file input for a `Binary`.
Bean Validation constraints become HTML attributes so the browser already helps (`required`, `maxlength`, `minlength`,
`min`, `max`, `step`, `pattern`, `type="email"`, `accept`); `@Doc` is shown as help text and `@Example` as placeholder.
A text without a `@Size` bound that the record does not cap at 255 (`@Text`) gets a text area.

Lists work without JavaScript: the form shows the rows it has plus one empty row, **Add another** submits the form to show
one more row (nothing is saved or validated), and rows that stay empty are dropped when the form is saved. Dates and
times use the ISO form of their input (`yyyy-mm-dd`, `hh:mm`, `yyyy-mm-ddThh:mm`); a date-time without an offset is read
as UTC.

**Validation and feedback.** The submitted text is bound to the request record (a value that cannot be converted is
reported against its input), validated with Bean Validation, and then handed to the generated service. Anything wrong
shows the form again with status `422`: an error summary with links to the inputs, the message under each input
(`aria-invalid`, `aria-describedby`), and everything the user typed still filled in, including text that could not be
converted. A `ConstraintViolationException` of the service is mapped to the same inputs (`create.request.name` and
`name` reach the same input); a `BadRequestException` or `ConflictException` message is shown as a problem of the form
(`422`, `409`). The constraints of a file (`@NotNull`, `@FileSize`, `@ContentType` on the operation parameter) are checked
by the form itself, because they are not on the request record. An unknown aggregate answers `404`.

**Post/redirect/get.** A successful operation redirects (`302`) to the item's detail screen (after a delete, to the list)
and that screen shows a one-time message ("Product created.", "Product updated.", "Product deleted.") from the flash
scope. Forms use `th:action`, so Spring Security adds its CSRF token to every unsafe form. With `prefab-security`, the
browser uses session-based form login (and OAuth2 login when client registrations are configured); the API remains
stateless.

**References.** A `Reference<T>` input is a select of the instances of `T`, labelled with its `@DisplayField` or its
unique conventional text field (`name`, `title` or `label`), loaded through `T`'s own screen controller. Missing or
ambiguous display fields produce a compiler diagnostic; no picker silently substitutes an opaque ID. That controller
carries the access rule of `T`'s list and calls `T`'s generated service, so a picker offers what the current user may list,
in the current tenant, and nothing else. When `T` has no list screen or the user may not list it, the input asks for the
id as text. The select shows at most 200
instances. `@Autocomplete` suggests values of a field, not ids, so it cannot identify a referenced aggregate and is not
used by the pickers.

**Update forms start with the stored values**: the screen reads the item through `getById` and copies the fields the
detail screen shows, so the user needs the read access of the item as well as the access of the update. A field that the
screens never show (`@Omit`) is never prefilled. A form that only has a file input is not prefilled.

**Templates.** Whole pages can be replaced at `templates/prefab/screens/{type}/{kind}.html`; page kinds are
`list`, `detail`, `form` and `confirm`. Resolution is application > selected theme >
`META-INF/prefab/thymeleaf/templates/prefab/**`. For smaller changes, replace a named slot at
`prefab/fragments/screens/{type}/{kind}/{slot}.html`: list (`heading`, `filters`, `table`, `pagination`), detail
(`heading`, `actions`, `fields`, `children`), form (`heading`, `errors`, `fields`, `actions`), or confirm
(`heading`, `message`, `actions`). The slot keeps the built-in fragment name and arguments.

Display widgets define `value(field)` under `prefab/widgets/fields/{type}/{field-path}.html` or
`prefab/widgets/types/{fully.qualified.JavaType}.html`; form inputs use `input(field)` under the matching
`prefab/inputs/fields/` or `prefab/inputs/types/` path. Nested paths use dots and collection elements use `[]`.
Application wins over theme, which wins over Prefab defaults; within a layer a field widget wins over a type widget.
New fields keep the shared default. Generated screen manifests validate application and theme paths at startup and
report removed fields, fragments, screen kinds and Java types. See the [Thymeleaf override recipe](recipes/thymeleaf-overrides.md)
and [extension point guide §8.12](extension-points.md#812-thymeleaf-page-fragment-and-widget-overrides).

### Application shell and navigation

Every shared page is rendered inside one layout, `prefab/fragments/layout :: page(title, content)`: a skip link, a header
with the application title, the main navigation and the signed-in user, the breadcrumbs, the one-time flash message and
the page. The layout is shared, not generated per aggregate, and adds no JavaScript and no static resource: its small
stylesheet is inline, made of CSS custom properties (`--prefab-*`) with light and dark values from `prefers-color-scheme`.

| Part | What it shows |
|---|---|
| Landing page `GET /ui` | A link to every screen the current user may open, grouped like the navigation |
| Navigation | One link per top-level aggregate and `@ViewOf` view with a list, plus the links of the application's own pages |
| Breadcrumbs | `Home / Products / Product / Product variants / Product variant`: every step of the URL, so a child's trail follows its `@Parent` path |
| User | The name of the authenticated principal; nothing for an anonymous visitor |

**Navigation.** The generated controller of each top-level aggregate or view with a list contributes one entry under the
key of its path segment (`products`, `order-overviews`); a child aggregate has none, because its list needs a parent. The entry is subject to the access rule
of the list, so a user who may not list the items does not see the link; the link only hides, the service still enforces.
Arrange the entries with properties (see [configuration](configuration.md#application-properties)):

```yaml
prefab:
  thymeleaf:
    title: Library
    navigation:
      groups: [Catalog, Lending]        # headings in this order; others follow alphabetically
      items:
        books:     { group: Catalog, order: 1 }
        authors:   { group: Catalog, order: 2, label: Writers }
        loan-notes: { hidden: true }
```

Entries without a group come first, without a heading. Within a group they are sorted by `order` (default 100) and then by
label. The link of the current section carries `aria-current="page"`.

**Your own pages.** Render a hand-written page in the same layout and list it in the navigation:

```html
<html xmlns:th="http://www.thymeleaf.org"
      th:replace="~{prefab/fragments/layout :: page(~{::title}, ~{::main})}">
<head><title>Opening hours</title></head>
<body><main id="main"><h1>Opening hours</h1></main></body>
</html>
```

and a bean that contributes the link (annotate `entries()` with `@PreAuthorize` to show it only to those who may open the page):

```java
@Component
class OpeningHoursNavigation implements NavigationContributor {
    public List<NavigationEntry> entries() {
        return List.of(NavigationEntry.of("opening-hours", "Opening hours", "/ui/opening-hours").inGroup("Info"));
    }
}
```

The shell reaches every page through the Thymeleaf expression object `#prefab` (`PrefabShellDialect`, added to Spring
Boot's template engine), so the page needs nothing in its model. Breadcrumbs of such a page are `Home` and the page
itself, named by its navigation entry, or by its path when it has none. A page under a generated route (for example
`/ui/products/{id}/history`) gets the generated steps before it.

**Landing page and home path.** `prefab.thymeleaf.home-path` (default `/ui`) is where the header title and the first
breadcrumb lead. Prefab serves the landing page there; set `prefab.thymeleaf.landing=false` to map your own page at that
path (or replace `prefab/screens/landing.html`). Override `prefab/fragments/{layout,header,breadcrumbs,styles}` to
change the shell; to change colors or fonts use a [theme](#themes) instead. Hrefs are paths without the context path; the
shell adds the context path with `@{...}`.

The shell is responsive without JavaScript: the navigation wraps and stacks on narrow screens, every link is a normal
focusable link with a visible focus outline, the skip link jumps to `<main id="main">`, and the breadcrumbs are an ordered
list in a labelled `<nav>`.

### Themes

Every color, font, spacing, radius and focus style of the screens is a CSS custom property (a *token*) in
`META-INF/prefab/thymeleaf/static/tokens.css`; `components.css` styles the components from those tokens and contains no
literal color. No template has a `<style>` element, a `style` attribute or a color, so the pages work under a
Content-Security-Policy that forbids inline styles, and nothing needs npm or Sass.

| Token group | Custom properties |
|---|---|
| Colors | `--prefab-color-{bg,fg,muted,surface,highlight,divider,border,accent,accent-contrast,focus,danger,danger-contrast}` |
| Typography | `--prefab-font-{family,size,size-small,weight-strong}`, `--prefab-line-height` |
| Spacing and shape | `--prefab-gap`, `--prefab-gap-small`, `--prefab-radius`, `--prefab-border-width`, `--prefab-content-width`, `--prefab-target-size` |
| Focus | `--prefab-focus-width`, `--prefab-focus-offset` |

**Light and dark.** The tokens carry a light set and, inside `@media (prefers-color-scheme: dark)`, a dark set, so the
screens follow the user's browser or operating system preference with no JavaScript and no setting. Configuration selects
the theme, not the appearance. A theme supplies both sets, or only the light one if it wants no dark appearance.

**Changing a few colors.** Add a stylesheet to the application and list it; it is linked after the theme's, so it only
needs the tokens it changes:

```css
/* src/main/resources/static/css/brand.css */
:root { --prefab-color-accent: #7a1f5c; --prefab-color-focus: #7a1f5c; }
@media (prefers-color-scheme: dark) { :root { --prefab-color-accent: #e8a6d0; --prefab-color-focus: #e8a6d0; } }
```

```yaml
prefab:
  thymeleaf:
    stylesheets: [/css/brand.css]
```

**What the pages link.** Every page links `/prefab/theme/tokens.css`, `/prefab/theme/components.css`, the extra
stylesheets of the selected theme and then `prefab.thymeleaf.stylesheets`. A resource handler serves
`/prefab/theme/**` from exactly three places, the first that has the file wins: the application's
`src/main/resources/static/prefab/theme/`, the selected theme's `static/` directory and Prefab's own stylesheets. It
exposes nothing else of the classpath. An application can therefore replace `tokens.css` or `components.css`, or one image
of a theme, with a file of the same name. If the application uses Spring Security, permit `/prefab/theme/**` for
anonymous users, or the login page loses its styles.

**A theme is a jar.** Select it with `prefab.thymeleaf.theme` (default `default`) and add the jar as a dependency:

```yaml
prefab:
  thymeleaf:
    theme: high-contrast
```

A theme lives under `META-INF/prefab/themes/<id>/` (`<id>`: lowercase letters, digits and hyphens):

```
META-INF/prefab/themes/high-contrast/
├── theme.properties        # required: name, description, stylesheets=high-contrast.css (extra files under static/)
├── static/                 # served at /prefab/theme/**: tokens.css, stylesheets, images, fonts
│   ├── tokens.css          # replaces Prefab's tokens.css
│   ├── high-contrast.css   # extra stylesheet, linked after components.css
│   └── images/mark.svg
└── templates/prefab/       # same logical names as Prefab's templates, for example fragments/flash.html
```

Templates resolve in this order: the application's `templates/prefab/**`, the selected theme's, Prefab's defaults, so an
application override always wins over the theme. The startup fails with a message naming the id when the selected theme is
not on the classpath, when its id is invalid, or when two jars define the same id. Only the selected theme's files are
served. `theme.properties` needs no dependency on Prefab; a theme module only needs resources. Create one with a plain
jar module whose `src/main/resources` holds the tree above; publish it like any library.

[`examples/theme-high-contrast`](../../examples/theme-high-contrast) is a complete second theme (black and white, 7:1
text contrast, a thicker focus ring, an image and a template override), verified by `HighContrastThemeTest`.

**Accessibility.** The default theme meets WCAG 2.2 AA for contrast, focus visibility and form labelling, and
`ThemeAccessibilityTest` checks it: every text pair of tokens has at least 4.5:1 and borders and focus at least 3:1 in the
light and dark set, every focus outline is visible, no template or component style hard-codes a color, and every input
of the forms and filters has a label. A theme keeps these properties by keeping the contrast of the token pairs it
redefines; its own test can run `ThemeAccessibility.contrastViolations(...)` from the `prefab-thymeleaf` test-jar on its
token files, as the example does.

Further work: showcase integration (TASK-422), polymorphic (sealed) aggregates (TASK-435), and links from an aggregate's
detail screen to forms of its `ViewCommands`.
