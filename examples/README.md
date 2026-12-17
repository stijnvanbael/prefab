# Prefab examples

`showcase` is a shop application (catalog, customers, orders, invoices, sales analytics) that shows Prefab on the
reference stack: **Postgres + Kafka (JSON)**. The `showcase-<technology>` modules are variants: they contain only a
pom, configuration and a capabilities file, and run the *same* sources and tests on another technology.
See [decision-007](../backlog/decisions/decision-007%20-%20One-showcase-recompiled-per-technology-variant.md) for how
that works and why.

## What the showcase shows

Most feature integration tests use generated test clients as usage examples. Security and documentation tests use
MockMvc directly to exercise authentication and the served documents. Tests that prove a technology run on every
variant; tests that do not depend on one run once, in `showcase` (see
[Which tests run where](#which-tests-run-where)).

### Catalog: REST

Sources in [`catalog`](showcase/src/main/java/be/appify/prefab/example/showcase/catalog), tests in
[`catalog`](showcase/src/test/java/be/appify/prefab/example/showcase/catalog).

| Feature | Where | Test |
|---|---|---|
| `@Create`, `@GetById`, `@Update`, `@Delete` | `Product` | `ProductIntegrationTest` |
| Default authenticated reads and `@Security` role/authority checks on catalog writes | `Product`, `Category` | `ShowcaseSecurityAndDocumentationIntegrationTest` |
| Customer-owned order history; direct order reads are admin-only | `CustomerOrderHistoryAccessController`, `Order`, `OrderOverview` | `CustomerOrderHistoryIntegrationTest` |
| Jakarta Validation, `@ContentType`, `@FileSize` | `Product`, `Category`, `Promotion` | `ProductValidationIntegrationTest` |
| `@Decimal` precision and scale of a `BigDecimal` | `Product.price` | `ProductValidationIntegrationTest` (rejected), `ProductIntegrationTest` (stored exactly) |
| `@GetList` with `@Filter` (equality, range, full text), paging, `@SortOrder` | `Product`, `Category` | `ProductListIntegrationTest`, `CategoryIntegrationTest` |
| `@Text` (unbounded column) | `Product.description` | `ProductIntegrationTest` |
| `@Autocomplete` | `Product.brand`, `Category.name` | `AutocompleteIntegrationTest` |
| `@Parent` (nested resource) | `ProductVariant` | `ProductVariantIntegrationTest` |
| Polymorphic aggregate (sealed interface) | `Promotion` | `PromotionIntegrationTest` |
| `Binary` upload and `@Download` | `Product.image` | `ProductImageIntegrationTest` |
| Audit fields (`AuditInfo`: `@CreatedAt`, `@CreatedBy`, `@LastModifiedAt`, `@LastModifiedBy`) | `Product.audit` | `ProductAuditIntegrationTest` |
| Optimistic locking (`@Version`) | `Product.version` | `ProductOptimisticLockingIntegrationTest` |
| `@RepositoryMixin` | `ProductRepositoryMixin` | `ProductRepositoryMixinIntegrationTest` |

### Security and API documentation

The showcase adds `prefab-security`, `prefab-openapi` and `prefab-async-api` to both the reference application and
the shared variant build. Product creation and updates require the `ADMIN` role, deletion requires the
`ROLE_ADMIN` authority, and normal product reads use Prefab's default authenticated access. Category listing is declared
public with `@Security(publicAccess = true)` and is still subject to the filter-chain authentication
policy unless a matching `HttpSecurityCustomizer` rule permits anonymous access. The showcase permits anonymous
`GET /categories` requests while other category operations remain authenticated. The integration test checks the
generated rules with both admin and customer principals.
Order records and overviews are admin-only; customer history is available only at
`/customers/{customerId}/order-history` when the authenticated principal name matches the customer ID. There is no
generic customer-history list endpoint.

The `local` and `test` profiles use HTTP Basic and Spring Boot's generated development user, so the app starts without
real OAuth credentials or checked-in passwords. Outside those profiles Prefab's JWT resource-server configuration
remains active. The showcase's `AuditContextProvider` records the authenticated principal in the audit fields.

| Document | Route |
|---|---|
| OpenAPI JSON | `/v3/api-docs` |
| Swagger UI | `/swagger-ui/index.html` |
| AsyncAPI JSON | `/async-api/asyncapi.json` |
| AsyncAPI viewer | `/async-api` |

The showcase requires a login for these documents, like for its API; set `prefab.security.public-docs=true` in a local profile file to read them anonymously.

### Customers, ordering and invoicing: events

Sources in [`customer`](showcase/src/main/java/be/appify/prefab/example/showcase/customer),
[`ordering`](showcase/src/main/java/be/appify/prefab/example/showcase/ordering),
[`inventory`](showcase/src/main/java/be/appify/prefab/example/showcase/inventory) and
[`invoicing`](showcase/src/main/java/be/appify/prefab/example/showcase/invoicing). Placing an order publishes
`OrderEvent.Placed`; stock is reserved, an invoice is created and the order history of the customer is updated, each by
its own event handler. No event names a messaging platform, so the same sources publish to Kafka, Pub/Sub or SNS/SQS.

| Feature | Where | Test |
|---|---|---|
| `@Event` with the platform derived from the classpath (`Platform.DERIVED`) | all events | `EventPlatformTest` |
| `@PartitioningKey` | `OrderEvent.order()`, `CustomerRegistered.customer` | `CustomerOrderHistoryIntegrationTest` (ordered delivery, needs `ORDERED_DELIVERY`) |
| Sealed event hierarchy | `OrderEvent` (`Placed`, `Cancelled`) | `StockLevelIntegrationTest`, `InvoiceIntegrationTest` |
| `@EventHandler` updating another aggregate | `StockLevel` (order placed: stock reserved) | `StockLevelIntegrationTest` |
| `@EventHandler` on a static method creates an aggregate | `Invoice` (order placed: invoice created) | `InvoiceIntegrationTest` |
| `@ByReference` | `Invoice.onInvoicePaid` | `InvoiceIntegrationTest` |
| Projection with repository mixin | `CustomerOrderHistory`, `CustomerOrderHistoryRepositoryMixin` | `CustomerOrderHistoryIntegrationTest` |
| `@Multicast` | `Order.onCustomerDeactivated`, `StockLevel`, `Invoice`, `CustomerOrderHistory` | `OrderCancellationOnDeactivationIntegrationTest` |
| `@AsyncCommit` | `Invoice.pay` (`202 Accepted`, applied when the invoice handles its own event) | `InvoiceIntegrationTest` |
| `@EventHandlerConfig` (concurrency, retries) | `StockLevel` | `StockLevelIntegrationTest` |
| Event versioning: `@Event(version)`, `@EventMigration` and a snapshot record | `CustomerRegistered`, `CustomerRegisteredV1`, `CustomerRegisteredMigration` | `CustomerRegisteredMigrationTest` |
| `@ViewOf` aggregate-bound view model | `OrderOverview` | `OrderOverviewIntegrationTest` |
| `@Owner` records only their owner can see, administrator bypass | `WishlistItem` | `WishlistOwnerIntegrationTest` |

Not shown: `@TenantId` (`@Owner` is shown above). Tenant isolation needs a `TenantContextProvider` and a tenant on every request, which would
touch every other showcase test; the technique is covered by the annotation processor tests.
A `@Multicast` fails (and dead-letters) when its query finds no aggregates, so the showcase only targets aggregates
that exist, see TASK-365.

### Streams: order sales analytics

The optional sources in [`streams`](showcase/src/streams/java/be/appify/prefab/example/showcase/streams) and their
backend-neutral tests in [`streams-test`](showcase/src/streams-test/java/be/appify/prefab/example/showcase/streams)
demonstrate:

| Operator or feature | Showcase topology |
|---|---|
| `filter`, `flatMap`, `process`, `globalStore` | Enrich placed order lines with category data from a replicated catalog |
| `groupBy`, `aggregate` | Running revenue and unit count per category |
| `windowedAggregate` | Hourly category revenue with a five-minute grace period |
| KStream-KStream `join` | Match order events and payment confirmations within a `JoinWindow` |
| `branch`, `merge` | Route placed and cancelled orders, then combine the typed branches |
| Opt-in tracing | Verify source order IDs on aggregate messages |

The catalog is replicated asynchronously, so an order can arrive before its product: such sales are counted in the
`uncategorized` category instead of failing, because a failing message is redelivered forever on brokers without
dead-lettering (the Pub/Sub emulator).

Kafka-native breakout is isolated in [`streams-kafka`](showcase/src/streams-kafka/java/be/appify/prefab/example/showcase/streams/kafka)
and guarded by the `KAFKA_STREAMS_BREAKOUT` capability. The shared variant build leaves the optional source roots out
unless a variant enables the corresponding streams backend. Variants without Streams list `STREAMS` in
`showcase-capabilities.yml`. `showcase-pubsub` and `showcase-sns-sqs` run the common slice on the in-process engine
(`prefab-streams-pubsub` or `prefab-streams-sns-sqs`, both with Postgres state, decision-008), and `showcase-inmemory`
runs it on the in-process engine over the in-memory bus (state in memory, TASK-374). They list only
`KAFKA_STREAMS_BREAKOUT` as unsupported, because `breakout` hands over the Kafka Streams API. The showcase uses no
wall-clock punctuation (`StreamProcessorContext.schedule`, TASK-363).

### Avro: payments and shipments

The optional sources in [`avro`](showcase/src/avro/java/be/appify/prefab/example/showcase) (with the schema in
[`avro/resources`](showcase/src/avro/resources/avro)) and their tests in
[`avro-test`](showcase/src/avro-test/java/be/appify/prefab/example/showcase) serialize two events as Avro. Serialization
is chosen per event in source (`@Event(format = AvroFormat.class)`), so Avro cannot be a configuration-only variant; the
slice sits next to the JSON events and is compiled only by variants that include it.

| Feature | Where | Test |
|---|---|---|
| Code-first Avro: schema, converters and registry subject generated from records | `PaymentEvent` (`Received`, `Refunded`) | `PaymentIntegrationTest` |
| `@Decimal` (Avro decimal logical type for `BigDecimal`) | `PaymentEvent.Received.amount` | `PaymentIntegrationTest` |
| Avro events consumed by `@EventHandler` (static creation and `@Multicast`) | `Receipt` | `PaymentIntegrationTest` |
| Schema-first Avro: `@Avsc` + `@AvscFile(keyProperty)` generate the event record from a schema file | `ShipmentEvent`, `shipment-dispatched.avsc` | `ShipmentIntegrationTest` |
| Schema registry in tests (started by `prefab-test` when Avro and Kafka are on the classpath) | none: no configuration needed | both |

The tests produce and consume the events on a real Kafka and schema registry (Testcontainers) and check that the
schemas are registered (in memory, Confluent's mock registry is used and the registry check is skipped). Running the application locally needs a schema registry at `http://localhost:8081` next to
Kafka. The registry tests live in `avro-kafka-test` and only run on the variants with Kafka. `showcase-pubsub` and
`showcase-sns-sqs` run the rest of the slice too: Avro payloads there are single-object messages that name their writer
schema, and `OlderPaymentVersionPubSubIntegrationTest` and `OlderPaymentVersionSnsSqsIntegrationTest` publish a refund
written with an older schema on the Pub/Sub emulator and on LocalStack. A variant that cannot decode Avro lists `AVRO` as
unsupported and leaves the slice out.

## Theme example

[`theme-high-contrast`](theme-high-contrast) is not an application but a Thymeleaf theme packaged as a jar: it replaces the
design tokens, adds a stylesheet and an image and overrides one template. `HighContrastThemeTest` selects it by id, fetches
its files over HTTP and checks its token contrast. See
[Feature Guides 7.22](../backlog/docs/feature-guides.md#themes).

## Technology coverage

Not every feature works on every stack. A variant lists what it lacks in
`src/test/resources/showcase-capabilities.yml`; every gap carries a reason and the backlog task that closes it:

```yaml
variant: showcase-pubsub
unsupported:
  KAFKA_STREAMS_BREAKOUT:
    reason: breakout hands over the Kafka Streams API, which the Pub/Sub backend does not have
    task: TASK-341
```

- A test that needs a capability declares `@RequiresCapability(Capability.STREAMS)`. On a variant without it, the test
  is skipped with a message like
  `showcase-pubsub: KAFKA_STREAMS_BREAKOUT not supported — breakout hands over the Kafka Streams API, which the Pub/Sub backend does not have (TASK-341)`.
- Kafka-only native breakout tests declare `@RequiresCapability(Capability.KAFKA_STREAMS_BREAKOUT)` independently of
  the broader `STREAMS` capability.
- Capabilities whose code lives in optional source folders (streams, Avro) have no compiled tests on variants that lack
  them. `CapabilityGapsTest` reports one skipped test per unsupported capability instead, so gaps show up in every build.
- An unknown capability, or a gap without a reason or backlog task, fails the build.

| Symbol | Meaning |
|:---:|---|
| ✅ | supported, proven by the tests that run on that technology (`SECURITY` and `OPENAPI` have no technology-specific code and are proven once, in `showcase`) |
| ❌ | gap, linked to the backlog task that tracks it |

`CoverageMatrixTest` fails when this table differs from the capability files. On a mismatch it prints the expected
table, so after changing a capability file, paste that between the markers.

<!-- coverage-matrix:begin -->
| Capability | showcase | showcase-inmemory | showcase-mongodb | showcase-pubsub | showcase-sns-sqs |
| --- | :---: | :---: | :---: | :---: | :---: |
| FULL_TEXT_SEARCH | ✅ | ✅ | ✅ | ✅ | ✅ |
| RANGE_FILTER | ✅ | ✅ | ✅ | ✅ | ✅ |
| POLYMORPHIC_AGGREGATES | ✅ | ✅ | ✅ | ✅ | ✅ |
| BINARY_DOWNLOAD | ✅ | ✅ | ✅ | ✅ | ✅ |
| ORDERED_DELIVERY | ✅ | ✅ | ✅ | ✅ | ✅ |
| STREAMS | ✅ | ✅ | ✅ | ✅ | ✅ |
| KAFKA_STREAMS_BREAKOUT | ✅ | ❌ [TASK-374](../backlog/completed/task-374%20-%20Prefab-Streams-on-the-in-memory-test-bus.md) | ✅ | ❌ [TASK-341](../backlog/completed/task-341%20-%20Prefab-Streams-backend-for-Google-Pub-Sub.md) | ❌ [TASK-342](../backlog/completed/task-342%20-%20Prefab-Streams-backend-for-AWS-SNS-SQS.md) |
| AVRO | ✅ | ✅ | ✅ | ✅ | ✅ |
| SECURITY | ✅ | ✅ | ✅ | ✅ | ✅ |
| OPENAPI | ✅ | ✅ | ✅ | ✅ | ✅ |
| ASYNCAPI | ✅ | ✅ | ✅ | ✅ | ✅ |
<!-- coverage-matrix:end -->

### Which tests run where

A variant exists to prove that persistence, messaging and streams work on its technology, so it does not repeat tests
whose outcome is the same on every technology. Every showcase test is classified:

- **Technology-dependent** (the default): it stores or queries aggregates, publishes or handles events, runs a
  topology, reads generated infrastructure, declares `@RequiresCapability` or checks something that differs per
  platform (the AsyncAPI document, the `@Decimal` round trip). It runs in `showcase` and on every variant.
- **Technology-independent**: its assertions cannot differ between technologies, because the request is rejected before
  it reaches a repository or a broker, the code under test is a pure function, or the code sits on the web layer. It
  runs once, in `showcase`.

| Technology-independent class | Why |
|---|---|
| `ProductValidationIntegrationTest` | Jakarta Validation, `@ContentType`, `@FileSize` and `@Decimal` limits reject requests before storage |
| `ShowcaseSecurityAndDocumentationIntegrationTest` | Security rules and the OpenAPI document are web-layer behaviour (`SECURITY`, `OPENAPI`) |
| `InvoiceTest`, `CustomerRegisteredMigrationTest` | Plain unit tests of domain logic and an event migration |
| `CapabilityConditionTest`, `VariantCapabilitiesTest`, `CoverageMatrixTest` | Unit tests of the capability mechanism; the matrix test reads every variant's file |

The list lives in the `technology-dependent-tests-only` profile of `showcase-variant-parent/pom.xml` as Surefire
`excludes`. A test that is not listed runs on every variant, so a new test proves its feature on every technology until
someone decides it need not. Classify at class level and keep a class dependent when one of its tests reads back stored
data, queries, publishes or handles an event (split the test out instead, as `ShowcaseAsyncApiIntegrationTest` is split
from the security test). Showcase tests that ship as examples to application projects carry no marker for this reason.

To run the complete suite on a variant, for example before changing the classification:

```bash
mvn -f examples/showcase-pubsub verify -Dshowcase.all-tests=true
```

### Test infrastructure

`@IntegrationTest` runs on an in-memory backend by default (see
[Feature Guides, 7.20](../backlog/docs/feature-guides.md#720-integration-tests-in-memory-or-containers)). To keep
real-infrastructure coverage in CI, the reference `showcase`, `showcase-pubsub` and `showcase-sns-sqs` set
`prefab.test.containers: true` in their `application-test.yml`, so they run on Testcontainers. A test that needs real
infrastructure in a module that already sets the property says so in a comment rather than with
`@IntegrationTest(containers = true)`: the annotation would only start a second Spring context.

`showcase-inmemory` is the exception and proves the in-memory backend: the same sources and tests as the reference
showcase, generated for Postgres + Kafka (with the Avro slice), but without `prefab.test.containers`. Its tests pass
**without Docker**. It runs the common Streams slice on the in-process engine, wired to the in-memory event bus
(`prefab-streams` and `prefab-streams-engine`, no broker), and lists the gaps in its capabilities file:
`KAFKA_STREAMS_BREAKOUT` (TASK-374, `breakout` hands over the Kafka Streams API, which the engine does not have). Its own
`LocalApplicationSmokeTest` starts the showcase as a real web application on a random port, verifies the docs and
checks that customer registration reaches the order-history handler through the in-memory serialized event bus. It is
part of the normal CI build and needs no Docker. For a live demo with sample data, run
`mvn test-compile spring-boot:test-run -Dspring-boot.run.profiles=local,local-demo` from the variant; the test-scoped
seed runner adds a sample category without packaging demo data into production.
`InMemoryOrderSalesAnalyticsIntegrationTest` places orders through the REST API and checks the revenue that the
topology publishes on the bus.
`showcase-mongodb` also runs in memory (`prefab.test.containers: false`): the generated MongoDB index configuration
creates no indexes without a `MongoTemplate` (TASK-381), and the Kafka-native breakout topology is left out of the
application context because the engine does not support `breakout`.
The reference showcase and `showcase-inmemory` cover the same sources on real and in-memory infrastructure.

## Adding a variant

1. Create `examples/showcase-<technology>` with a pom (parent `showcase-variant-parent`, only the technology
   dependencies), `application.yml`, `application-test.yml` and `showcase-capabilities.yml`. If the variant provides
   Prefab Streams, add its backend dependency and set `showcase.streams.skip` to `false`; set
   `showcase.kafka.streams.skip` to `false` only when it also provides `prefab-streams-kafka`. If it can decode Avro
   events, add `prefab-avro` and `prefab-avro-processor` (provided), set `showcase.avro.skip` to `false`;
   on Kafka also set `showcase.avro.kafka.skip` to `false` and configure `schema.registry.url` (`prefab-test` starts the
   schema registry for tests when Avro and Kafka are present).
2. Leave those source-copy properties at their default `true` for variants without Streams or Avro, and list
   `STREAMS` or `AVRO` as an unsupported capability with the relevant backlog task ID.
3. Register the module in the root `pom.xml` and add a `Showcase tests (<technology>)` run configuration in `.run/`.
4. Run `CoverageMatrixTest` and paste the expected table into this file.
