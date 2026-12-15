# Generated Artefacts

**Part of the [Prefab Developer Guide](developer-guide.md)**

For an aggregate `Order` in package `com.example.order`, Prefab generates the following classes in
`com.example.order` (unless otherwise noted):

---

## 6.1 REST Controller (`prefab-rest`)

**Class:** `OrderController`
**Annotations:** `@RestController`, `@RequestMapping("/orders")`, `@Tag` (OpenAPI)

With the optional `prefab-rest` frontend on the application and annotation processor classpaths, generated methods for each REST annotation:

| Annotation  | Method                                                  | Endpoint                   | Request                           | Response                          |
|-------------|---------------------------------------------------------|----------------------------|-----------------------------------|-----------------------------------|
| `@Create`   | `create(CreateOrderRequest)`                            | `POST /orders`             | `CreateOrderRequest` body         | `201 Created` + `Location` header |
| `@Update`   | `update{Method}(String id, Update{Method}OrderRequest)` | `PUT /orders/{id}`         | `Update{Method}OrderRequest` body | `200 OK` + `OrderResponse`        |
| `@Delete`   | `delete(String id)`                                     | `DELETE /orders/{id}`      | —                                 | `204 No Content`                  |
| `@GetById`  | `getById(String id)`                                    | `GET /orders/{id}`         | —                                 | `200 OK` + `OrderResponse`        |
| `@GetList`  | `list(Pageable, filter params)`                         | `GET /orders`              | Query params                      | `200 OK` + `Page<OrderResponse>`  |
| `@Download` | `download{Field}(String id)`                            | `GET /orders/{id}/{field}` | —                                 | Binary stream                     |

**Security:** Each method is annotated with `@PreAuthorize` if `security.enabled = true`.

With `prefab.lineage.enabled=true`, the HTTP filter scopes incoming message lineage around generated
controller invocation; see [message lineage](feature-guides.md#message-lineage).

### Multipart requests (`Binary` parameters)

When a `@Create` constructor or `@Update` method has a `Binary` parameter, the endpoint takes
`multipart/form-data` instead of a JSON body. The request has one part per input:

| Part                | Content type                   | Holds                                                              |
|---------------------|--------------------------------|--------------------------------------------------------------------|
| `body`              | `application/json`             | A JSON object with all non-binary parameters (`{"title": "..."}`). |
| one per `Binary`    | the file's own type            | The file, named after the parameter (`file`).                      |

```bash
curl -X POST http://localhost:8080/documents \
  -F 'body={"title": "Contract"};type=application/json' \
  -F 'file=@contract.pdf;type=application/pdf'
```

A plain form field (`-F title=Contract`) is **not** read: the other parameters must be in the `body` JSON part.

For a grouped polymorphic create or update, the `body` part includes the usual subtype discriminator. Variants with files
require multipart; submitting one as JSON returns `415 Unsupported Media Type`. Variants without files can still
use JSON. If multiple variants use the same file-part name, they must declare identical file constraints; otherwise
generation fails rather than applying one variant's rules to another.

`@ContentType` and `@FileSize` on the parameter are copied onto the generated controller parameter, so an upload that
violates them is rejected with `400 Bad Request` before it is stored. A missing part, or a request that is not valid
multipart, also results in `400 Bad Request` (error code `INVALID_MULTIPART_REQUEST` for the latter), not `500`.

The controller receives the file as a Spring `MultipartFile`, but the request record and the service do not: the record
holds a `BinaryUpload` (`be.appify.prefab.core.domain`: `name()`, `contentType()`, `size()`, `content()`), which the
controller creates with `BinaryControllerUtil.toUpload(file)`. The service reads it into a `Binary` (content in
memory, no temporary file) through `StorageService.store(BinaryUpload)`. A response record that holds a `Binary` field
serializes it as `{"name", "contentType", "size"}`, never with its content. Generated request records and services therefore compile without Spring MVC on
the classpath, and any other frontend (or a test) can call the service with `BinaryUpload.of(name, contentType, bytes)`.

---

## 6.2 Service

**Class:** `OrderService`
**Annotations:** `@Service`

The service contains all business logic:
- Delegates to `OrderRepository` for persistence
- Calls audit/tenant population helpers
- For an `@Owner` aggregate: injects `OwnerContextProvider`, adds a private `ownerScope()` method, filters every lookup, list query (including its count) and autocomplete by the current owner, and sets the owner on create
- Executes `@EventHandler` logic
- Invokes aggregate methods, which can publish domain events through bound `EventPublisher` handles
- Throws `NotFoundException` for missing aggregates
- Throws `ConflictException` on optimistic lock failures (`@Version` mismatch)
- For a child aggregate (`@Parent`): offers `belongsToParent(parentId, id)` and, next to `getById`, each `@Update`
  method and `delete`, an overload with the parent id as first parameter that treats an aggregate of another parent as
  not found (`Optional.empty()`, or `NotFoundException` for `delete`). Controllers of every frontend call these

---

## 6.3 Repository

**Class:** `OrderRepository` (interface)
**Extends:** `CrudRepository<Order, String>`, `PagingAndSortingRepository<Order, String>`, plus any `@RepositoryMixin` interfaces

The repository is a Spring Data interface. Prefab generates custom query methods for `@Filter` fields
and `@Multicast` event handlers.

---

## 6.4 Request/Response Records

Shared request records and application services are generated independently of REST. REST-specific adapter request
records, when needed, and response records are generated when `prefab-rest` is present.

For each `@Create` constructor and `@Update` method, one request record is generated:

- `CreateOrderRequest` — fields from the `@Create` constructor parameters
- `UpdateOrderRequest` / `AddOrderLineRequest` — fields from each `@Update` method parameters

The shared request fields retain `@Doc` and `@Example` rather than a Swagger `@Schema`. The REST frontend interprets
them when SpringDoc builds the OpenAPI schema; the shared source does not change with the Swagger classpath.

One response record:

- `OrderResponse` — all fields of the aggregate, including `@Transient` fields but without fields annotated with
  [`@Omit`](annotation-reference.md#omit), with `Reference<T>` serialized as `String`

Nested value objects (inner records) are also represented as nested response records.

### OpenAPI vendor extensions

With `prefab-rest` and SpringDoc on the classpath, the annotation processor also writes `{Entity}OpenApiMetadata`
(package `….infrastructure.http`) for every exposed aggregate and every `@ViewOf` view that exposes a read operation.
It is a `@Configuration` that registers an `EntityOpenApiCustomizer` bean, which adds optional `x-prefab-*` extensions to
the document SpringDoc produces. The annotations that hold this information have source retention, which is why the
processor hands it to the runtime as generated code. A document without the extensions stays valid and consumers that
ignore vendor extensions see what they saw before.

| Extension | On | Value |
|---|---|---|
| `x-prefab-aggregate` | the schema and every operation tagged with the entity | the entity name (`Product`), which is not the schema key `ProductResponse` |
| `x-prefab-kind` | the schema | `aggregate`, `view`, or `internal` (an `Exposure.INTERNAL` aggregate that exposes an operation explicitly) |
| `x-prefab-view-of` | the schema of a view | the aggregate name from `@ViewOf` |
| `x-prefab-searchable` | a property | `true` for the fields of the aggregate's `FULL_TEXT` filter |
| `x-prefab-sortable` | a property | `true` for a stored string, number, boolean, date/time, UUID or enum field of an aggregate with `@GetList` |
| `x-prefab-default-sort` | the schema | `@GetList(sorted = …)` in Spring `sort` syntax, such as `name,asc`; a list when several orders are declared |
| `x-prefab-title-field` | the schema | the `@DisplayField`, otherwise the only text field named `name`, `title` or `label` |
| `title` (standard) | a property | the property name as a label, such as `Unit price`; an explicit Swagger `title` is kept |

Polymorphic aggregates receive the entity-level extensions only. Operations are matched through the controller tag,
which is the entity name, so a hand-written controller with another tag is not touched.


### Copying generated records

Generated records, including REST request and response records, AVSC-generated events and nested
records, union branches, and event snapshots, expose `builder()` and `toBuilder()`. The latter
starts a new builder with the record's current component values:

```java
var updated = request.toBuilder().name("Alice").build();
```

Builder setter names use the `prefab.builder.setterPrefix` annotation-processor option; the default
is empty, so the setter above is `name`. For example, the `with` prefix produces `withName`.
Calling `build()` invokes the record's canonical constructor and its validation. Each call to
`toBuilder()` is independent: list components are copied into new lists so list adders cannot
mutate the original. Other reference components are copied shallowly; nested objects and their
mutable contents are not cloned.

Prefab cannot add methods to handwritten records, including code-first `@Event` records. Their
generated test fixtures may provide standalone builders, but those records do not gain `toBuilder()`.
Sealed interfaces do not have a builder; their generated record implementations do.

`@ByReference` resolves only the named event field or public zero-argument accessor. Unrelated
methods, including `toBuilder()`, are not inspected as reference properties. Processor type
manifests preserve unbounded, upper-bounded and lower-bounded wildcard arguments rather than
erasing them to `Object`.

---

## 6.5 Event Consumer

When an aggregate has `@EventHandler` methods, one consumer class is generated per messaging platform:

| Platform | Generated Class               | Type              |
|----------|-------------------------------|-------------------|
| Kafka    | `{Aggregate}EventConsumer`    | `@KafkaListener`  |
| Pub/Sub  | `{Aggregate}PubSubSubscriber` | `MessageReceiver` |
| SNS/SQS  | `{Aggregate}SqsConsumer`      | `@SqsListener`    |

The consumer:
- Deserializes the event from the topic
- Routes to the correct `@EventHandler` method in the service
- Handles retries and dead-lettering according to `@EventHandlerConfig`
- Generates per-topic executor fields to prevent cross-topic deadlocks
- Ignores messages whose event type is not registered locally and continues processing subsequent known events

For repeatable generic `@Event` declarations, registrars and fixture builders are
generated separately for every concrete binding, including publisher-only events.
Their names append the full SHA-256 digest of the canonical type identity, and member
types are substituted before generation. AsyncAPI components and Avro schemas/converters
also retain independent binding identities; ordinary names remain unchanged.
Generated handlers use concrete parameter types and guard the binding metadata before
dispatch. Pub/Sub subscriptions and SQS queues are named from the complete owner,
canonical type and resolved topic, so different bindings sharing a topic stay isolated.

At startup, configured brokers provision every resolved generic topic and fan-out target.
This runtime behavior is independent of infrastructure-as-code generation: Prefab does not
currently emit Terraform artifacts. The legacy compile-time GCP generator was removed in
TASK-444, and no replacement provider is included.

---

## 6.6 Database Migration Scripts

Prefab generates database migration files at compile time; the database-specific lifecycle, ownership rules,
manual migration examples, and deployment/recovery limitations are documented in the
[Database Migration Lifecycle guide](database-migrations.md).

### PostgreSQL (Flyway)

**Generated location:** `db/migration/V{n}__generated.sql` in compiler output (normally
`target/classes/db/migration/`). Copy reviewed migrations to `src/main/resources/db/migration/` to version them in
the application source. Flyway executes pending SQL migrations at application startup.

```sql
CREATE TABLE "order" (
  "id" VARCHAR (255) NOT NULL,
  "version" BIGINT NOT NULL,
  "customer_name" VARCHAR (255),
  PRIMARY KEY("id")
);
```

This is representative output; exact columns, types, indexes, and constraints follow the aggregate model. See
[PostgreSQL lifecycle and SQL evolution examples](database-migrations.md#postgresql-generated-sql-and-flyway).

PostgreSQL column type mapping:

| Java Type                 | SQL Type           | Notes             |
|---------------------------|--------------------|-------------------|
| `String`                  | `VARCHAR(255)`     | Default           |
| `String` + `@Text`        | `TEXT`             | Unbounded         |
| `String` + `@Size(max=N)` | `VARCHAR(N)`       |                   |
| `int` / `Integer`         | `INT`              |                   |
| `long` / `Long`           | `BIGINT`           |                   |
| `double` / `Double`       | `DOUBLE PRECISION` |                   |
| `float` / `Float`         | `REAL`             |                   |
| `BigDecimal`              | `DECIMAL(19, 4)`   | `@Decimal(precision, scale)` overrides it; the request also gets `@Digits` |
| `BigInteger`              | `DECIMAL(38, 0)`   | `@Decimal(precision, 0)` overrides it |
| `boolean` / `Boolean`     | `BOOLEAN`          |                   |
| `Instant`                 | `TIMESTAMP`        |                   |
| `LocalDate`               | `DATE`             |                   |
| `Reference<T>`            | `VARCHAR(36)`      | Foreign key       |
| `List<X>` (value type)    | Array column       | PostgreSQL array  |
| `List<X>` + `@DbDocument` | `JSONB`            |                   |
| `enum`                    | `VARCHAR(255)`     | Enum name         |
| `Binary`                  | Omitted            | Stored externally |

### MongoDB

**Generated location:** `mongo/migration/V{n}__generated.js` in compiler output. Prefab generates collection and
field rename scripts when `@DbRename` is used; it does not execute them or manage MongoDB migration history.
See the [MongoDB lifecycle](database-migrations.md#mongodb-generated-rename-scripts) for the script format and
operational responsibilities.

Fields annotated with `@Transient` are omitted from generated persistence metadata and migration columns but remain in
REST and event contracts.

---

## 6.7 Event Consumer Assertions

The `EventConsumerWhereStep<V>` interface (returned by `EventConsumerAssert.assertThat(consumer)...within(...)`)
supports two overloads of `where()` for asserting received events:

### Standard `where(Consumer<ListAssert<V>>)`

```java
EventConsumerAssert.assertThat(userConsumer)
    .hasReceivedMessages(1)
    .within(5, TimeUnit.SECONDS)
    .where(events -> events.extracting(UserEvent::name).containsExactly("Alice"));
```

### Custom assertion class `where(Class<A> assertClass, Consumer<A> assertion)`

Instantiates a custom AssertJ assertion class over the received event list. The class must have a
constructor that accepts `List<V>`.

```java
// Custom assertion class
public class UserEventAssert extends AbstractAssert<UserEventAssert, List<UserEvent>> {
    public UserEventAssert(List<UserEvent> events) {
        super(events, UserEventAssert.class);
    }

    public UserEventAssert hasCreatedUserWithName(String name) {
        assertThat(actual)
            .filteredOn(UserEvent.Created.class::isInstance)
            .extracting(e -> ((UserEvent.Created) e).name())
            .contains(name);
        return this;
    }
}

// In test
EventConsumerAssert.assertThat(userConsumer)
    .hasReceivedMessages(1)
    .within(5, TimeUnit.SECONDS)
    .where(UserEventAssert.class, assert_ -> assert_.hasCreatedUserWithName("Alice"));
```

---

## 6.8 Generated Assertion Classes

For each response record, each `@Event`-annotated type in the current compilation, and each nested record,
Prefab generates an AssertJ assertion class in the same package as the type (written to
`target/prefab-test-sources/`, see [where test sources go](#test-source-directory)).

Prefab does not regenerate event assertion classes for dependency-provided events discovered on the classpath.
This includes events generated upstream from `@Avsc` contracts and consumed from another module's main or test
artifacts.

### `{Type}ResponseAssert`

Generated for every aggregate. Extends `AbstractAssert<SELF, {Type}Response>` with a self-referential
`SELF` type parameter that enables subclassing. Exposes one assertion method per record component,
plus a static `assertThat()` factory method.

- Non-list fields generate `has{FieldName}(FieldType expected)` returning `SELF`.
- List fields generate `has{FieldName}Satisfying(Consumer<ListAssert<ElementType>> requirements)` returning `SELF`.
- The constructor is `protected` to allow subclasses to call `super(actual, MyAssert.class)`.

```java
// Generated: assertion.infrastructure.http.ProductResponseAssert
public class ProductResponseAssert<SELF extends ProductResponseAssert<SELF>>
        extends AbstractAssert<SELF, ProductResponse> {

    public static ProductResponseAssert assertThat(ProductResponse actual) { ... }

    protected ProductResponseAssert(ProductResponse actual) { super(actual, ProductResponseAssert.class); }

    public SELF hasId(String expected) { ... }
    public SELF hasName(String expected) { ... }
    public SELF hasPrice(Double expected) { ... }
    public SELF hasTagsSatisfying(Consumer<ListAssert<String>> requirements) { ... }
}
```

#### Extending a generated assert class

Because every generated assert class is parameterised with `SELF`, you can add domain-specific
assertion methods that return the correct subtype without casting:

```java
public class MyProductResponseAssert
        extends ProductResponseAssert<MyProductResponseAssert> {

    public MyProductResponseAssert(ProductResponse actual) {
        super(actual, MyProductResponseAssert.class);
    }

    /** Custom domain assertion — returns MyProductResponseAssert for fluent chaining. */
    public MyProductResponseAssert isPremium() {
        isNotNull();
        if (actual.price() < 100.0) {
            failWithMessage("Expected product to be premium (price ≥ 100) but price was <%s>", actual.price());
        }
        return myself;
    }
}

// Usage in a test
new MyProductResponseAssert(product)
    .hasName("Luxury Widget")
    .isPremium(); // returns MyProductResponseAssert, no cast needed
```
```

### `{EventName}Assert`

Generated for every `@Event`-annotated record in the current module. Follows the same `SELF`-parameterised
pattern as response assert classes, supporting subclassing and custom assertion methods.

```java
// Generated: com.example.event.OrderCreatedAssert
public class OrderCreatedAssert<SELF extends OrderCreatedAssert<SELF>>
        extends AbstractAssert<SELF, OrderCreated> {

    public static OrderCreatedAssert assertThat(OrderCreated actual) { ... }

    protected OrderCreatedAssert(OrderCreated actual) { ... }

    public SELF hasOrderId(String expected) { ... }
    public SELF hasCustomerName(String expected) { ... }
    public SELF hasItemsSatisfying(Consumer<ListAssert<String>> requirements) { ... }
}
```

### `{NestedType}Assert`

If a response record or event has fields of a record type (multi-field, not a single-value wrapper), an assertion
class is generated recursively for that nested record type as well.

### `Assertions` factory class

One `Assertions` class is generated per package that contains assertion classes:

```java
// Generated: assertion.infrastructure.http.Assertions
public class Assertions {
    private Assertions() {}

    public static ProductResponseAssert assertThat(ProductResponse actual) {
        return ProductResponseAssert.assertThat(actual);
    }
}
```

Use it in tests:

```java
import static assertion.infrastructure.http.Assertions.assertThat;

assertThat(client.getProductById(id))
    .hasName("Widget")
    .hasPrice(9.99)
    .hasTagsSatisfying(list -> list.contains("featured"));
```

---

## 6.9 Generated Test Client

For each aggregate, Prefab generates a `{Aggregate}Client` helper class written to
`target/prefab-test-sources/` in the same package as the aggregate.

```java
// Generated: be.appify.example.ProductClient
public class ProductClient {

    public ProductClient(String baseUrl) { ... }

    public ProductResponse createProduct(CreateProductRequest request) { ... }
    public ProductResponse getProductById(String id) { ... }
    public Page<ProductResponse> listProducts(String nameFilter) { ... }
    public ProductResponse updateProductDetails(String id, UpdateProductDetailsRequest request) { ... }
    public void deleteProduct(String id) { ... }
}
```

### Manual Override (Skip Mechanism)

If you place a hand-crafted version of `{Aggregate}Client.java` under
`src/test/java/<package>/`, Prefab will **not** overwrite it. On every build the processor
checks whether the file already exists under `src/test/java` and, if so, skips generation
and emits an `INFO` note:

```
Prefab: Skipping generation of be.appify.example.ProductClient — manual override found at
        src/test/java/be/appify/example/ProductClient.java
```

When an override appears, Prefab also deletes any copy it generated earlier in `target/prefab-test-sources/`,
so the two never compile side by side.

> **Note:** The manual override file is never auto-updated by Prefab. If the aggregate's API
> changes (new `@Create`, `@Update`, etc.) you must update the manual file yourself.

Files in `target/prefab-test-sources/` belong to Prefab: a changed helper is rewritten (an unchanged one keeps its
timestamp), and a helper whose source was deleted is removed on the next successful compilation. Place hand-written
helpers under `src/test/java/`, never in `target/`.

#### Test source directory

The generated test sources are written to `prefab-test-sources` in the build directory of the module, and the
`configure` goal of `prefab-maven-plugin` adds that directory as a test source root
([Getting Started](getting-started.md#maven-build-configuration)). The processor finds the build directory itself:
it is the parent of the class output when that is named `classes` or `test-classes` (where Maven puts it, also with
another `project.build.directory`), otherwise `target` in the module directory (an IDE with output folders of its own).
The incremental metadata of §6.15 lives next to it, in `prefab/` of the same directory.

`-Aprefab.testSources.dir=<dir>` sets the directory yourself, absolute or relative to the module directory, for a build
that does not follow Maven's layout. Then add the directory as a test source root yourself too: the `configure` goal
adds `${project.build.directory}/prefab-test-sources`.

---

## 6.11 Overriding a Generated Class (Escape Hatch)

Every class Prefab writes through the annotation-processing `Filer` (controller, service, repository,
request/response records, event consumers, etc.) is **skippable**: place a hand-crafted source file
with the same qualified name under `src/main/java/` and the processor will detect it, emit a compiler
`NOTE`, and leave your file untouched.

### How it works

1. Copy the generated file from `target/generated-sources/annotations/` to the matching path under
   `src/main/java/` — keeping the original package declaration.
2. Modify it as needed (add business logic, change return types, wire extra beans, etc.).
3. Rebuild. The annotation processor now emits:

```
Note: Skipping generation of com.example.order.OrderService: a source file with this name already
      exists and will be used as-is. Remove it to let the annotation processor regenerate it.
```

The manually maintained file is compiled instead of the generated one.

### What to keep in mind

| Concern                 | Guidance                                                                                            |
|-------------------------|-----------------------------------------------------------------------------------------------------|
| **Staying in sync**     | Your file is **never** auto-updated. If the aggregate gains a new `@Create` or `@Update` method you must update the override yourself. |
| **Reverting**           | Delete the override from `src/main/java/` and the processor regenerates the class on the next build. |
| **Partial customisation** | Prefer lighter-weight extension points first: `@RepositoryMixin` for extra queries, `PrefabPlugin` for structural generation changes. Reserve the escape hatch for one-off tweaks the framework does not yet model. |
| **Applies to all Filer-written files** | Controller, `*Service`, `*Repository`, `*Request`, `*Response`, `*EventConsumer`, and any other class generated via `JavaFileWriter`. |

> **Leaving code generation altogether?** Use [`prefab:eject`](#619-ejecting-from-code-generation) instead of copying
> files one by one.

> **Tip:** The source-file override works for both `src/main/java/` files and — for test-support classes written
> to `target/prefab-test-sources/` — overrides placed under `src/test/java/`. See [§6.9](#69-generated-test-client)
> for the test-client variant.

---

## 6.10 Generated Object Mothers (Test Sources)

Prefab generates `*Mother` classes in `target/prefab-test-sources/` for generated request records,
event records, and nested reachable record types.

For AVSC union fields generated as sealed interfaces, Prefab generates mothers only for the
**permitted branch wrapper records**, not for the sealed interface itself.

- Example: union field `ExactValue` with permitted wrappers `ExactValueDouble` and
  `ExactValueString` produces `ExactValueDoubleMother` and `ExactValueStringMother`.
- For `@Example` values on union-typed fields, mother defaults select the matching permitted branch
  wrapper value type.

### Mother API

Each generated `XxxMother` class exposes:

| Method                              | Description                                              |
|-------------------------------------|----------------------------------------------------------|
| `static MotherBuilder builder()`    | Returns a pre-populated builder with sensible defaults.  |
| `static Xxx createXxx()`            | Shorthand for `builder().build()`.                       |
| `static Xxx createXxx(Consumer<MotherBuilder> customiser)` | Creates an instance after applying the customiser. |

### MotherBuilder inner class

`MotherBuilder` extends the record's own `Builder` (or the standalone generated `XxxBuilder` for
hand-written event records) and adds higher-level convenience methods for nested types.

#### Nested record fields

For every field whose type is itself a record, `MotherBuilder` generates a `Consumer` overload so
callers can customise the nested object inline:

```java
// Instead of:
OrderMother.builder().address(AddressMother.createAddress(b -> b.city("Brussels"))).build();

// You can write:
OrderMother.builder().address(b -> b.city("Brussels")).build();
```

#### Nullable record fields — `withoutX()`

When a record field is annotated with JSpecify `@Nullable` (or a legacy annotation named `Nullable`), calling the
raw setter with `null` would be ambiguous with the `Consumer` overload above. A dedicated `withoutX()` method is
generated to avoid this:

```java
// Unambiguously set a nullable nested record to null:
OrderMother.builder().withoutAddress().build();
```

The method casts `null` to the concrete field type before delegating to the setter, eliminating the
compiler ambiguity.

#### List-of-record fields — varargs `Consumer` overload

When a field is typed `List<SomeRecord>` and `SomeRecord` is itself a record, a varargs overload is
generated so multiple entries can be built inline with individual customisers:

```java
// Build a list with two customised items:
CartMother.builder()
    .items(b -> b.name("Widget").quantity(2),
           b -> b.name("Gadget").quantity(1))
    .build();
```

Each varargs element is streamed through `SomeRecordMother::createSomeRecord` and collected into a
`List`.

#### List-of-record fields — `emptyX()`

To set a list field to an empty list without triggering the varargs overload, use `emptyX()`:

```java
CartMother.builder().emptyItems().build();
```

#### Nullable list-of-record fields — `withoutX()`

When a `List<SomeRecord>` field is additionally annotated `@Nullable`, a `withoutX()` method is
also generated to set the list to `null` unambiguously:

```java
ShipmentMother.builder().withoutOptionalItems().build();
```

### Default value strategy

| Field type          | Generated default                                        |
|---------------------|----------------------------------------------------------|
| `String`            | Field name as string literal                             |
| `int` / `Integer`   | `1`                                                      |
| `long` / `Long`     | `1L`                                                     |
| `double` / `Double` | `1.0`                                                    |
| `boolean`           | `false`                                                  |
| `Instant`           | `Instant.now()`, truncated to the module's format precision (see below) |
| `LocalDate`         | `LocalDate.now()`                                        |
| `LocalDateTime`     | `LocalDateTime.now()`, truncated like `Instant`          |
| `Duration`          | `Duration.ofSeconds(1)`                                  |
| `BigDecimal`        | `BigDecimal.ONE`                                         |
| `List<T>`           | `List.of(defaultT)` (one element for plain types); varargs overload for record elements |
| `Map<K,V>`          | `Map.of()`                                               |
| Nested record       | `NestedMother.createNested()`                            |
| Enum                | `EnumType.values()[0]`                                   |
| `@Nullable` field   | Same as non-nullable default (use `withoutX()` for null) |
| `BinaryUpload`      | `BinaryUpload.of(name, "application/octet-stream", new byte[0])` |

`@Example` annotations on constructor parameters override these defaults.

A temporal default is truncated to the coarsest `temporalPrecision()` of the serialization formats of the events and
`@StreamState` types in the module, so the generated value survives the wire. In a module that only uses JSON (or any
other lossless format) it keeps the precision of the clock; in a module with an Avro event it becomes
`Instant.now().truncatedTo(ChronoUnit.MILLIS)`. See [generated conformance tests](#614-generated-conformance-tests).

### Output target

By default, all mother classes are written to `TARGET/prefab-test-sources` (test scope; see
[where test sources go](#test-source-directory)).
Use `@Generate(plugin = MotherPlugin.class, target = OutputTarget.MAIN)` on an event type to write
the mother to main sources instead.

---

## 6.12 Agent Context File

At the end of every compilation that contains aggregates, Prefab writes a compact Markdown summary meant for AI
coding agents. It describes only what applies to *this* project, so an agent does not have to read generic
documentation or browse `target/generated-sources` (and is not tempted to edit generated files).

| Compilation       | Location                          |
|-------------------|-----------------------------------|
| Main sources      | `target/prefab/agent-context.md`  |
| Test sources      | `target/prefab/agent-context-test.md` |

The location is stable and lives outside `target/classes`, so the file is never packaged in the jar.

### Contents

- **Active capabilities**: derived from the compile classpath (Postgres, MongoDB, Kafka, Pub/Sub, SNS/SQS,
  Spring Security, OpenAPI, AsyncAPI, Kafka Streams). Capabilities that are not on the classpath are omitted.
- **Aggregates**: per aggregate its operations once (name, access rule, and the frontends that expose each; an
  operation no frontend exposes reads `service only`), the events it handles with their topics, the table or
  collection it is stored in, and the generated test helpers (`{Name}Client`, Mothers, assertions).
- **One section per frontend** that exposes something, written by that frontend (`FrontendPlugin.agentContextSection`):
  "REST endpoints" lists method and path per operation, including downloads, streams and autocompletes; other
  frontends contribute "MCP tools", "GraphQL fields" or "Screens". Operations that only select another frontend, or
  are `Exposure.INTERNAL`, do not appear in the REST section.
- **Security report**: a pointer to `target/prefab/security-report.md` (see [Security report](#security-report))
  and the rule for making an endpoint public (`@Security(publicAccess = true)`).
- **Generated conformance tests**: when `prefab-test` is on the test classpath, the endpoint security and event
  serialization tests generated for the model, including the distinction between application wiring and standalone
  format checks, with the per-type opt-out.
- **Events**: every `@Event` type of the compilation with its topics and, for Avro, the serialization.
- **Required configuration**: the application properties the active capabilities need at runtime.

Events *published* by an aggregate are not attributed to it (publishing happens in method bodies); look them up
in the **Events** section instead.

### Determinism and size

All lists are sorted and the file contains no timestamps or absolute paths, so compiling the same model twice
gives identical output. Size budget: roughly 2.5 KB fixed plus 0.7 KB per aggregate; a test in
`AgentContextPluginTest` enforces it on a representative project.

### Turning it off

```
-Aprefab.plugin.agentcontext.enabled=false
```

See [Plugin selection](annotation-reference.md#generate) for the other ways to select plugins.

### How agents should use it

Read `target/prefab/agent-context.md` first, before opening generated sources. Treat it as the index of what
exists: change behaviour by editing the annotated domain types and recompiling, never by editing generated code.
When `prefab-test` is a test dependency, use `mvn test-compile spring-boot:test-run` to run the application against
the in-memory repositories and event bus; use the printed URL and docs links to verify behaviour over HTTP.

The guidance that tells agents to read this file is installed by `prefab-maven-plugin` (see
[Getting Started](getting-started.md#guidance-for-ai-coding-agents)): the cheat sheet in `.claude/rules/prefab.md` and
the `AGENTS.md` block both name `target/prefab/agent-context.md`. The plugin never writes this file; the compile does.

---

## 6.13 Hand-Written Code Checks

A common mistake, by AI assistants and new users alike, is to write by hand what Prefab already generates for an
aggregate: a `@RestController`, a JPA `@Entity`, a Spring Data repository or a Flyway script. The code often compiles
and may pass simple tests, but the application ends up with two implementations, clashing endpoints or a drifting
schema. At the end of every compilation that contains aggregates, Prefab inspects the project's own sources (and
migrations) for these patterns and reports them in the same `Suggested fix:` style as its other diagnostics.

| What is reported | Severity | Example finding |
|------------------|----------|-----------------|
| A `@RestController`/`@Controller` handler that maps a method and path Prefab already exposes for an aggregate. A path variable of any name matches; a handler without an HTTP method matches every method | error | `[Prefab] get: this hand-written handler maps GET /orders/{id}, which Prefab already exposes for aggregate Order (get by id)` |
| An `@Entity` (Jakarta or javax), or a Spring Data `@Table`/`@Document`, that has the name of an aggregate or maps its table or collection | error | `[Prefab] OrderRow: this hand-written entity duplicates aggregate Order, which Prefab already persists (table order)` |
| A Spring Data repository (any interface or class extending `Repository<T, ID>`) whose domain type is an aggregate | error | `[Prefab] LegacyOrderRepository: this hand-written repository duplicates the OrderRepository that Prefab generates for aggregate Order` |
| A versioned Flyway migration in `db/migration` that creates, alters or drops a table Prefab manages for an aggregate, or creates an index on it | warning | `[Prefab] db/migration/V6__add_priority.sql is a hand-written migration that changes tables Prefab already manages: ALTER TABLE order (aggregate Order)` |

Every finding names what Prefab already provides and the recommended alternative or extension point.

### What is not reported

- **Additional endpoints.** A controller that maps paths Prefab does not expose, for example
  `GET /orders/{id}/summary`, is fine.
- **Documented extension points.** `@RepositoryMixin` interfaces, `PrefabPlugin` and provider overrides never trigger
  a finding.
- **The source-file override ([§6.11](#611-overriding-a-generated-class-escape-hatch)).** A controller or repository
  named like the generated class (`OrderController`, `OrderRepository`) in the aggregate's package or below it
  replaces the generated one on purpose.
- **Migrations that opt out.** A migration is skipped when its name ends in `generated`, `manual` or `baseline`
  (`V3__generated.sql`, `V4__add_status_manual.sql`, `V1__baseline.sql`) or when it contains the comment
  `-- prefab:manual`. Statements that only change data (`INSERT`, `UPDATE`, `DELETE`) and migrations of tables that
  Prefab does not manage never trigger a finding. See
  [Database Migration Lifecycle](database-migrations.md#hand-written-migrations-for-managed-tables).
- **Types that opt out.** Add `@SuppressWarnings("prefab.handwritten")` to a class, or to a single handler method, to
  keep a legacy implementation while an application moves to Prefab.

### Scope and limitations

Only sources handed to the compiler are inspected; code generated by other annotation processors is not. Aggregates
from other modules are not known, so a controller that clashes with an aggregate in a dependency is not reported.
The controller check runs only when `prefab-rest` is on the annotation processor path. Endpoints of polymorphic
aggregates are not compared (their entities and repositories are). Migrations are warnings because Prefab cannot tell
a hand-written script from a renamed copy of a generated one.

### Options

| Option | Effect |
|--------|--------|
| `-Aprefab.plugin.handwrittencode.enabled=false` | Turns all of these checks off for the project (the standard [plugin switch](annotation-reference.md#generate)) |
| `-Aprefab.handwritten.severity=warning` or `=error` | Reports every finding with that severity instead of the defaults above, for example `warning` while an existing application is migrated to Prefab |

The checks run as part of every normal build; they need no extra goal.

### How agents should use it

A finding means Prefab already covers the code: delete it and change the annotated domain types instead. Only add
`@SuppressWarnings("prefab.handwritten")` or `-- prefab:manual` when a human has decided the duplicate is intentional.

---

## 6.14 Generated Conformance Tests

### Security report

Every compilation that contains aggregates also writes `target/prefab/security-report.md` (`security-report-test.md`
for test sources), next to the agent context. It lists every aggregate operation: aggregate, operation, HTTP method and
path (from the REST frontend; `-` when no frontend reports a route), access rule (`authenticated`, `role X`,
`authority X`, `public`, or `anonymous, not declared public`), whether it is reachable anonymously, and the frontends
that expose it, followed by a count of the operations reachable without authentication. The file is sorted and has no
timestamps, so a diff shows exactly which endpoints became public. It covers aggregate operations, not view
operations. Disable it with `-Aprefab.plugin.securityreport.enabled=false`.

When `prefab-test` is on the test classpath, the annotation processor generates test-source checks in
`target/prefab-test-sources/`:

- With `prefab-rest` on the annotation processor path, `{Aggregate}SecurityConformanceTest` checks anonymous and
  authenticated access for every public REST endpoint. An endpoint declared with `@Security(publicAccess = true)` must
  be reachable anonymously; every other endpoint, including one with only `@Security(enabled = false)`, must reject an
  anonymous request with 401 or 403. A failure names the endpoint and the fix (declare `publicAccess = true`, or remove
  the permit rule that opens the route).
For each event binding, Prefab generates only one of the following tests. It looks for a Spring Boot configuration
visible to the Java compiler, starting in the event's package and walking up to its parent packages. It does not
look for applications that are present only on the test runtime classpath. Run a clean build after adding, removing,
or moving the application configuration so that all event tests are regenerated.

- `{Event}EventConformanceTest` is generated when the compiler can see an application. It round-trips each concrete
  event record through the active platform's codec without publishing to a broker. A missing or non-matching codec
  fails the test instead of falling back to a synthetic codec.
- `{Event}EventFormatConformanceTest` is generated when no application is visible. It round-trips the built-in JSON or
  Avro format with generated converters and schemas without starting a Spring application. For Avro sealed events it
  decodes each concrete record; it cannot check
  polymorphic transport dispatch, broker framing, application beans or other platform wiring. A format without a
  standalone fixture, or one requiring transport metadata, is reported as a disabled test with a reason.

Temporal values are compared at the precision the event's serialization format declares
(`SerializationFormat#temporalPrecision()`, [extension points §8.10](extension-points.md#810-serialization-formats)).
A lossless format (JSON, the default) is compared exactly. Avro writes an `Instant` as `timestamp-millis`, so for an
Avro event both tests compare `Instant`, `LocalDateTime`, `LocalTime`, `OffsetDateTime`, `OffsetTime` and
`ZonedDateTime` after truncating both sides to milliseconds (`TemporalComparators` in `prefab-test`); a difference of
one millisecond still fails. The Mother of the same module creates only values that survive that precision, so the
generated tests pass on a machine whose clock is finer than a millisecond, and no hand-written Mother override is
needed. When a module has events in more than one format, the Mother uses the coarsest precision of all of them, so
that a type shared by events gets the same value whatever order they are processed in.

The application tests are ordinary JUnit integration tests and inherit [`prefab.test.containers`](configuration.md#test-infrastructure-mode)
without overriding it: absent or `false` runs in memory, and `true` uses containers. Standalone tests are unaffected.
All tests run with `mvn verify` and check serialization or framework
wiring, not business behavior. Set `@Aggregate(conformanceTest = false)` or `@Event(conformanceTest = false)` to opt
out for one aggregate or event; the event option disables both kinds of event test, including for an `@Avsc` contract.
To disable generated conformance tests module-wide, pass `-Aprefab.plugin.conformancetest.enabled=false` to the
annotation processor (for example, through the Maven compiler plugin's `compilerArgs`); an aggregate can still
explicitly re-enable the plugin with `@Generate`. Javac can warn that this plugin option is unrecognized, which matters
when using `-Werror`. Migration replay validation is independent of these test opt-outs.

---

## 6.15 Incremental Build Metadata

IDE builds such as IntelliJ IDEA's (JPS) pass javac only the changed sources of a module, and delete the outputs
those sources own first. Several Prefab outputs combine inputs from many sources: the Flyway migration and its
aggregate manifest, `META-INF/async-api/asyncapi.json`, the `Assertions` factories, repository mixin bindings and
the files in `target/prefab-test-sources/`. To rebuild them completely from a partial compilation, Prefab records
each source's contribution in the build directory of the module (`target/` unless the build directory differs, see
[where test sources go](#test-source-directory)):

| File                                              | Contents                                                 |
|---------------------------------------------------|----------------------------------------------------------|
| `target/prefab/incremental-v1/{main,test}/*.json` | Per-source inputs of each aggregated output              |
| `target/prefab/test-sources-{main,test}.json`     | Which sources own each file in `target/prefab-test-sources/` |

On each compilation Prefab replaces the entries of the sources javac received, drops entries whose source file no
longer exists, and keeps the rest. The files are written only after a compilation without errors, so a failed build
never records partial inputs. `mvn clean` removes them along with the rest of `target/`; the next full build
recreates them. They are build metadata, not artefacts: do not edit or commit them.

Metadata is only kept for sources under a standard `src/<set>/java/` directory. Outside that layout (for example
in-memory compilation in tests) Prefab generates from the sources of the current compilation alone.

---

## 6.16 Thymeleaf Screen Controller

With `prefab-thymeleaf` on the classpath, every aggregate and `@ViewOf` view whose `@GetList`, `@GetById`, `@Create`, `@Update` or `@Delete` the
`thymeleaf` frontend exposes (and every `ViewCommands` type with such methods) gets a screen controller (see [Feature Guides 7.22](feature-guides.md#722-thymeleaf-screens)):

| Type | Package | Contents |
|---|---|---|
| `{Name}ScreenController` | `{package}.infrastructure.thymeleaf` | `@PrefabScreens` (a Spring MVC `@Controller`) with the list, detail and download routes, the form, action and confirmation routes of `@Create`, `@Update` and `@Delete` (`/new`, `/{id}/{command}`, `/{id}/delete`), `@PreAuthorize` per operation from `@Security`, runtime access checks that hide unavailable links and actions, access-aware route metadata for breadcrumbs, the column, sort and filter declarations, the `FormDefinition` of every form, the mapping from response fields to `ScreenField`s, and a `ScreenTemplateManifest` of supported page kinds, field paths and raw Java types |

It calls `{Name}Service` directly, uses no REST type (`{Name}Response`, `ResponseEntity<{Name}Response>`) and generates no
HTML. A child aggregate's controller also implements `ChildSectionProvider`, so its parent's detail screen can list it, and
an aggregate with a list implements `ReferenceChoiceProvider`, so forms of other aggregates can offer its instances for a
`Reference` input (with the access rule of its list). These generated service calls remain responsible for tenant and owner scoping.
Every controller implements `ScreenRouteProvider` (its route, singular and plural name, and list/detail access expressions
so breadcrumbs can hide unavailable links, a child's parent path included), and a top-level aggregate or view with a list
implements `NavigationContributor` (one `NavigationEntry`, with the access rule of its list), which puts it in the
navigation and on the landing page (feature guide, "Application shell and navigation"). The forms bind the operation's generated request record, so their
inputs follow the record; see [Feature Guides 7.22](feature-guides.md#722-thymeleaf-screens).
`target/prefab/agent-context.md` gets a "Screens" section listing the routes and forms, plus guidance on operation security,
tenant- and owner-scoped service calls and browser CSRF. Disable the frontend for one aggregate with
`@Generate(plugin = ThymeleafFrontendPlugin.class, enabled = false)`, or for all with
`-Aprefab.plugin.thymeleaf.enabled=false`.

The controller implements `ScreenTemplateProvider`; the runtime uses its manifest to reject stale application/theme
page, fragment and field/type widget overrides at startup. See [Thymeleaf template overrides](extension-points.md#812-thymeleaf-page-fragment-and-widget-overrides).

---

## 6.17 Generated-Code Version Marker

Every compilation the annotation processor takes part in writes `META-INF/prefab/generated-code.properties` to its
class output (`target/classes`, or `target/test-classes` for test sources):

```properties
# Written by the Prefab annotation processor. ...
version=1.0.0
```

`version` is the version of `prefab-annotation-processor` itself, not of the `prefab-core` on the compile classpath. At
startup `prefab-core` reads every copy on the classpath (one per module, test classes and library jar) and refuses to
start when one names another version than its own, with a report that lists each location
([Troubleshooting](troubleshooting.md#startup-failure-code-generated-by-another-prefab-version)). Generated code only
works with the runtime of the version that generated it (the generated-code support tier,
[extension points §8.13](extension-points.md#813-compatibility-tiers)).

The marker carries no timestamp, so builds stay reproducible. Do not edit it or copy it into `src/main/resources`.

---

## 6.18 Full-Text Language Marker

A compilation with at least one `FULL_TEXT` filter writes `META-INF/prefab/full-text.properties` to its class output:

```properties
# Written by the Prefab annotation processor from the option -Aprefab.fullText.language. ...
language=english
```

`language` is the default language of the generated indexes (`-Aprefab.fullText.language`, `simple` without it). At
startup the full-text query executor of `prefab-postgres` and `prefab-mongodb` reads it and queries with the same
language, so the compiler option is the only setting. The property `prefab.full-text.language` still overrides the
queries; on PostgreSQL a value that differs from the marker logs a warning, because the queries then do not use the
generated indexes. When several modules on the classpath record different languages there is no common default and the
queries use the property, or `simple`. Do not edit the file or copy it into `src/main/resources`.

---

## 6.19 Ejecting from Code Generation

`mvn prefab:eject` ends the dependency on code generation for good: everything the annotation processor generated
becomes ordinary source code in your project, and the processor leaves the build. Use it when you want to maintain the
generated classes by hand, or want to be sure you can always leave Prefab's generator. The runtime libraries stay,
because the ejected code calls them (`prefab-core`, `prefab-rest`, the starter, ...).

**Ejecting is one-way.** After it a change to an aggregate no longer changes the controller, service, repository,
requests, responses or migration; you change them yourself. There is no command to undo it. Commit first, so that
`git` is your undo.

### Step by step

1. Commit your work and make sure `mvn verify` passes. Upgrade `prefab-maven-plugin` to the Prefab version you use, and
   check that the build section declares it ([Getting Started](getting-started.md#maven-build-configuration)).
2. Preview: `mvn prefab:eject -Dprefab.eject.dryRun=true` compiles the project and lists every file it would copy,
   strip or edit. Nothing changes.
3. Eject: `mvn prefab:eject`. The goal compiles the project first (up to `test-compile`, no tests), so what moves is
   what the current domain model generates.
4. Review `git status`, then run `mvn clean verify`. The tests that passed before pass now, with no change on your
   side.
5. Commit. From now on you maintain the code.

### What it does

| Step | Result |
|---|---|
| Generated sources | `target/generated-sources/annotations` moves into the matching package under `src/main/java`; generated test sources (test clients, assertions, object mothers, conformance tests) move into `src/test/java`. The copies in `target` are deleted, so a build never sees a class twice |
| Migrations and resources | `db/migration/V{n}__generated.sql`, `mongo/migration/V{n}__generated.js`, `META-INF/async-api/asyncapi.json` and `META-INF/prefab/full-text.properties` are copied from `target/classes` into `src/main/resources`. The runtime reads the last two. Build bookkeeping (`prefab-aggregates.txt`, the generated-code marker, agent reports) stays behind |
| Annotations | Annotations that only the processor reads (`@Create`, `@GetById`, `@GetList`, `@Filter`, `@Security`, ...) are removed from your sources, with the imports they needed. Annotations with run-time retention stay as inert markers because the Prefab runtime reads them: `@Aggregate`, `@Event`, `@Versioned`, `@PreviousName`, `@Default`, `@StreamState`. Jakarta validation and Spring annotations are never touched |
| `pom.xml` | The `prefab-annotation-processor` and `prefab-avro-processor` dependencies, and the same artifacts in `annotationProcessorPaths`, are removed from the module's pom. `dependencyManagement` entries and the rest of the file stay as written. A processor that a parent pom declares gets a warning: remove it there |

### Guarantees

- **Nothing is overwritten.** A file that already exists in `src` with other content, such as a [source-file
  override](#611-overriding-a-generated-class-escape-hatch), is kept and reported with a warning; a file with the same
  content counts as done.
- **It is idempotent.** A second run changes nothing and says so.
- **`-Dprefab.eject.dryRun=true`** reports every change and makes none.
- A module with `pom` packaging is skipped. In a multi-module build run the goal per module, or from the root for all
  of them.

After ejecting, the `prefab-maven-plugin` `configure` goal is no longer needed unless another annotation processor
relies on it; remove it with the rest of the plugin declaration when nothing else uses the plugin.
