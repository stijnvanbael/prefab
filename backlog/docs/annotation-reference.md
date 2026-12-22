# Annotation Reference

**Part of the [Prefab Developer Guide](developer-guide.md)**

---

## Table of Contents

- [4.1 Aggregate Annotations](#41-aggregate-annotations)
- [4.2 Operation Annotations](#42-operation-annotations)
- [4.3 Event Annotations](#43-event-annotations)
- [4.4 Event Handler Annotations](#44-event-handler-annotations)
- [4.5 Database Annotations](#45-database-annotations)
- [4.6 Audit Annotations](#46-audit-annotations)
- [4.7 Multi-tenancy Annotations](#47-multi-tenancy-annotations)
- [4.8 Validation Annotations](#48-validation-annotations)
- [4.9 Extension Annotations](#49-extension-annotations)
- [4.10 Test Annotations](#410-test-annotations)
- [Quick Reference Table](#quick-reference-table)

---

## 4.1 Aggregate Annotations

### `@Aggregate`

**Package:** `be.appify.prefab.core.annotations`
**Target:** `TYPE` (class or record)
**Retention:** `RUNTIME`

Marks a class as an aggregate root — the primary domain entity managed by Prefab.

| Attribute | Type | Default | Description |
|-----------|------|---------|-------------|
| `exposure` | `Exposure` | `Exposure.PUBLIC` | Default exposure for aggregate operations; operation annotations may override it. |
| `plural` | `String` | `""` | Custom plural for generated paths and names. |
| `conformanceTest` | `boolean` | `true` | Generate an endpoint security conformance test; set to `false` to opt out for this aggregate. |
| `frontends` | `String[]` | `{}` | Ids of the frontends that expose this aggregate's operations, such as `Frontend.REST` or `Frontend.MCP`. An operation's own `frontends` replaces this selection. See [Frontend selection](#frontend-selection). |

`Exposure.INTERNAL` keeps generated service, repository and request/response artefacts while suppressing aggregate
controller endpoints and their OpenAPI/test-client methods. A view may still expose a separately secured endpoint
over an internal aggregate; see [Aggregate-bound frontend views](feature-guides.md#718-aggregate-bound-frontend-views).

**Generated artefacts:**

- `{Type}Controller` – Spring MVC REST controller
- `{Type}Service` – Spring `@Service` with CRUD logic
- `{Type}Repository` – Spring Data `CrudRepository` + `PagingAndSortingRepository`
- `{Type}Request` records (one per `@Create`/`@Update` method)
- `{Type}Response` record
- Flyway migration script (e.g. `V001__order.sql`) or MongoDB script

**Rules:**

- Must be a Java `record`
- Must have an `@Id Reference<Self>` field
- Must have a `@Version long` field

**Example:**

```java

@Aggregate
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

---

### `@AsyncCommit`

**Package:** `be.appify.prefab.core.annotations`
**Target:** `TYPE`, `CONSTRUCTOR`, `METHOD`
**Retention:** `SOURCE`

Marks an aggregate or individual method to use the **async-commit (listen-to-self)** pattern. Instead
of persisting synchronously, the create/update method publishes an event and returns `202 Accepted`.
An `@EventHandler` on the same aggregate then persists it when the event arrives.

**Attributes:** None

**Placement and scope:**

| Placement                               | Scope                                                                                                                      |
|-----------------------------------------|----------------------------------------------------------------------------------------------------------------------------|
| On the aggregate **type**               | All `@Create` **and** all `@Update` methods are async — they return `202 Accepted` and do **not** call `repository.save()` |
| On a specific **`@Create` method**      | Only that method is async                                                                                                  |
| On a specific **`@Update` method**      | Only that method is async                                                                                                  |

> **ℹ Note**: Placing `@AsyncCommit` at the type level means the entire aggregate follows the
> listen-to-self pattern. Every `@Create` and `@Update` method must publish an event, and state is
> persisted exclusively via `@EventHandler` consumers. An update returns the current aggregate;
> its return value is not persisted.
> If only selected methods should be asynchronous, place `@AsyncCommit` on those methods individually
> rather than on the type.

**Behaviour:**

- On `@Create` static factory method: must have `void` return type and publish the event through a bound
  `EventPublisher`; the generated endpoint returns `202 Accepted`. The event is routed through the Spring application event
  bus to the generated Kafka (or Pub/Sub, SNS) producer.
- On `@Update` method: publish the event and return the current aggregate; the endpoint returns `202 Accepted` and
  `repository.save()` is **not** called. The method must return the aggregate; a `void` return type is a compile-time error.
- `@EventHandler` methods on an `@AsyncCommit` aggregate receive a deduplication guard in the generated consumer.

> **⚠ Warning**: A `@Create @AsyncCommit` method with a non-void return type will cause a **compile-time error**.
> The generated service discards any return value, so a non-void factory would silently never publish its event.

**Example — type-level `@AsyncCommit` (all mutations are async):**

```java

@Aggregate
@AsyncCommit
public record Order(
        @Id Reference<Order> id,
        String customerId,
        String status
) {
    private static final EventPublisher<OrderPlaced> PLACED = EventPublisher.bind(OrderPlaced.class);
    private static final EventPublisher<OrderCancelled> CANCELLED = EventPublisher.bind(OrderCancelled.class);

    @Create
    public static void create(@NotNull String customerId) {
        PLACED.publish(new OrderPlaced(Reference.create(), customerId));
    }

    @Update
    public Order cancel() {
        CANCELLED.publish(new OrderCancelled(id));
        return this;
    }

    @EventHandler
    public static Order onOrderPlaced(OrderPlaced event) {
        return new Order(event.id(), event.customerId(), "PLACED");
    }

    @EventHandler
    @ByReference
    public Order onOrderCancelled(OrderCancelled event) {
        return new Order(id, customerId, "CANCELLED");
    }
}
```

**Example — method-level `@AsyncCommit` (only `@Create` is async, `@Update` is synchronous):**

```java

@Aggregate
public record Order(
        @Id Reference<Order> id,
        @Version long version,
        String customerId,
        String status
) {
    private static final EventPublisher<OrderPlaced> PLACED = EventPublisher.bind(OrderPlaced.class);

    @Create
    @AsyncCommit
    public static void create(@NotNull String customerId) {
        PLACED.publish(new OrderPlaced(Reference.create(), customerId));
    }

    @Update
    public Order complete() {          // synchronous — returns 200 OK and calls repository.save()
        return new Order(id, version, customerId, "COMPLETED");
    }

    @EventHandler
    public static Order onOrderPlaced(OrderPlaced event) {
        return new Order(event.id(), 0L, event.customerId(), "PLACED");
    }
}
```

---

### `@CustomType`

**Package:** `be.appify.prefab.core.annotations`
**Target:** `TYPE`
**Retention:** `RUNTIME`

Opts a type out of Prefab's automatic field-mapping. Fields of this type are skipped during:

- Database migration script generation (no column generated)
- Avro schema generation (field omitted)

REST responses still include the field; Jackson handles serialization normally. For a single field that should stay in
REST/event contracts but not be stored in the database, prefer [`@Transient`](#transient).

**Attributes:** None

To include a `@CustomType` field in migrations or Avro schemas, implement a `PrefabPlugin` and override
`dataTypeOf()` and, per format, `SerializationFormatPlugin.customType()`.

---

### `@Transient`

**Package:** `be.appify.prefab.core.annotations`
**Target:** `FIELD`, `RECORD_COMPONENT`
**Retention:** `RUNTIME`

Keeps a field in the domain model while excluding it from database persistence.

- Generated Flyway migrations do not create a column for the field.
- Spring Data JDBC treats the field as non-persistent.
- `@DbDocument` JSONB serialization omits the field.
- REST request/response DTOs and event payloads still include the field.

Use this when only a specific aggregate or value-object field should be non-persistent. Use `@CustomType` only when
an entire type needs custom persistence/Avro handling.

---

### `@Generate`

**Package:** `be.appify.prefab.core.annotations`
**Target:** `TYPE`
**Retention:** `SOURCE`
**Repeatable:** Yes (container: `@GenerateOverrides`)

Per-aggregate plugin override for Prefab code generation.

| Attribute | Type           | Default                | Description                                                                         |
|-----------|----------------|------------------------|-------------------------------------------------------------------------------------|
| `plugin`  | `Class<?>`     | — **(required)**       | Plugin class to configure. Must implement `PrefabPlugin`.                           |
| `enabled` | `boolean`      | `true`                 | Enables/disables that plugin for this aggregate only.                               |
| `target`  | `OutputTarget` | `OutputTarget.DEFAULT` | Output location for generated artefacts of that plugin (`DEFAULT`, `MAIN`, `TEST`). |

**Precedence:**

1. `@Generate` override on the aggregate (highest)
2. project-wide compiler option `-Aprefab.plugin.<id>.enabled=...`
3. plugin default behavior (enabled)

**Examples:**

```java

@Generate(plugin = AsyncApiDocumentationPlugin.class, enabled = false)
@Generate(plugin = CreatePlugin.class, target = OutputTarget.TEST)
@Aggregate
public record Order(
        @Id Reference<Order> id,
        @Version long version,
        String customerName
) {
}
```

**Validation:**

- Compile error if `plugin` is not a `PrefabPlugin` subtype
- Compile error if plugin type is not resolvable on the annotation-processor classpath
- Warning if `@Generate` is placed on a non-`@Aggregate` type

---

## 4.2 Operation Annotations

Frontend-neutral operation annotations are in `be.appify.prefab.core.annotations.operation` and use
`@Retention(SOURCE)`. Add `prefab-rest` to generate their HTTP adapters. REST-specific route overrides use the
repeatable `be.appify.prefab.core.annotations.rest.RestEndpoint` annotation; without an override, the REST frontend
uses the default method and path for each operation kind.

```java
@Update
@RestEndpoint(method = "POST", path = "/approve")
public Order approve() { ... }
```

### `@RestEndpoint`

Use this REST-only, repeatable annotation on an aggregate, constructor, method or field to override the route of an
operation. `operation`, `method` and `path` are all optional:

| Attribute   | Default                                              | Description |
|-------------|------------------------------------------------------|-------------|
| `operation` | the only operation annotation on the same element    | The operation annotation class to configure, for example `Update.class`. Name it on an aggregate type that declares several operations, or to configure an operation of a method or constructor from the aggregate type. |
| `method`    | derived from the operation                           | The HTTP method: `POST` for `@Create`, `PUT` for `@Update`, `DELETE` for `@Delete`, `GET` for `@GetById`, `@GetList`, `@Streaming`, `@Autocomplete` and `@Download`. |
| `path`      | the default of the operation                         | The path or path suffix. |

Write `@Update @RestEndpoint(path = "/approve")` and leave the operation out whenever the element declares exactly one
operation. It is a compile error to leave it out on an element that declares none or several, and to configure the
same operation twice on one element; the message names the element and the fix
(`[@RestEndpoint] 'Order' declares several operations (@GetById, @GetList), so Prefab cannot tell which one the
endpoint configures`). This is how to customize a route without making the shared operation annotation depend on HTTP.
For method-level delete and streaming operations, put the override on the annotated method; an aggregate-level
override is used when the method has none. For delete, the configured path is the complete operation path relative
to the aggregate base, so include `/{id}` explicitly when the endpoint needs the aggregate ID. Download paths are
also complete relative paths and must include `/{id}`. Streaming paths are suffixes after `/{id}`; their HTTP
method defaults to `GET`. Autocomplete paths are relative to the aggregate base.

### `@Create`

**Target:** `TYPE` (view create form), `CONSTRUCTOR`, `METHOD`

Declares a create operation on a constructor (synchronous) or static factory method (`@AsyncCommit`). With
`prefab-rest`, it generates an HTTP create endpoint.

| Attribute  | Type        | Default                             | Description                                        |
|------------|-------------|-------------------------------------|----------------------------------------------------|
| `exposure` | `Exposure`  | `Exposure.INHERIT`                  | Aggregate-operation exposure override.             |
| `security` | `@Security` | `@Security` (enabled, no authority) | Security settings.                                 |
| `frontends` | `String[]` | `{}` | Ids of the frontends that expose this operation, such as `Frontend.REST` or `Frontend.MCP`; replaces the aggregate's selection. See [Frontend selection](#frontend-selection). |

**Generated endpoint:** `POST /orders` → creates the aggregate, returns `201 Created` with location header.

```java

@Create
public Order(String customerName) {
    this(Reference.create(), 0L, customerName);
}
```

On a record annotated with `@ViewOf`, type-level `@Create` declares a create form. Add a public, no-argument
`toRequest()` returning the generated `Create{Aggregate}Request`; Prefab generates a transactional adapter and
POST endpoint. This shorthand currently supports aggregates with one request-based `@Create` constructor and no
parent or custom create path.

Type-level `@Create` is valid only on `@ViewOf` records. On an `@Aggregate` type it is a compile error
(`[@Create] Book: @Create cannot be placed on an @Aggregate type`), because no create endpoint would be generated:
move the annotation to the constructor (for `@AsyncCommit` aggregates, a public static factory method).

---

### `@Update`

**Target:** `METHOD`

Declares an instance update operation. With `prefab-rest`, it generates an HTTP update endpoint.

| Attribute  | Type        | Default     | Description                                                                     |
|------------|-------------|-------------|---------------------------------------------------------------------------------|
| `exposure` | `Exposure`  | `Exposure.INHERIT` | Aggregate-operation exposure override.                                      |
| `security` | `@Security` | `@Security` | Security settings.                                                              |
| `frontends` | `String[]` | `{}` | Ids of the frontends that expose this operation, such as `Frontend.REST` or `Frontend.MCP`; replaces the aggregate's selection. See [Frontend selection](#frontend-selection). |

Return a new aggregate instance without mutating the original. Parameters become the request body fields.
The generated service persists the returned instance for synchronous updates.

```java

@Update
public Order update(String customerName) {
    return new Order(id, version, customerName);
}
```

An aggregate update must return the updated aggregate instance. Void-returning and other non-aggregate return
types are compile-time errors for aggregate methods. This requirement does not apply to methods on
`ViewCommands`. Use an immutable aggregate update method that returns a new aggregate instance:

```java
@Update
@RestEndpoint(path = "/lines", method = "POST")
public Order addLine(Line line) {
    var updatedLines = new ArrayList<>(lines);
    updatedLines.add(line);
    return new Order(id, version, updatedLines);
}
```

For `@AsyncCommit` updates, continue publishing the event and return `this`; the generated service does
not save the return value. A void async update is also a compile-time error.

---

### Create-or-Update (Upsert) Pattern

Declare `@CreateOrUpdate` on a `@Create` constructor to pair it with an `@Update` method. The shared service
performs the upsert regardless of which frontend is installed. Matching HTTP routes alone do not pair operations.

`update` must resolve to exactly one public `@Update` method on the aggregate, and an aggregate may declare only
one paired constructor. `lookupKey` names a constructor parameter used to find the aggregate; both requirements are
validated even when no frontend is installed.
For REST, configure matching routes on both operations with `@RestEndpoint` and use the same method (`@Update` defaults to `PUT`). If the create
path contains the lookup key (e.g. `/{id}`), it must be first and the remainder must equal the update path.
Otherwise the paths must match and the lookup key is supplied in the request body.
Both operations must resolve to the same `@Security` rule because the combined endpoint can execute either branch;
otherwise REST generation reports a compile error. Both must also be exposed to REST for the endpoint to be generated.

The generated service:

1. Calls `repository.findById(lookupVariable)` using the path variable from the URL.
2. If found → delegates to the `@Update` method and saves.
3. If not found → calls the `@Create` constructor with the path variable + request body and saves.
4. Always returns `201 Created` with the resource location.

```java

@Aggregate
public record Product(
        @Id String id,
        @Version long version,
        String name,
        String price
) {
    @Create
    @CreateOrUpdate(update = "update", lookupKey = "id")
    @RestEndpoint(method = HttpMethod.PUT, path = "/{id}")
    public Product(String id, String name, String price) {
        this(id, 0L, name, price);
    }

    @Update
    @RestEndpoint(method = HttpMethod.PUT)
    public Product update(String name, String price) {
        return new Product(id, version, name, price);
    }
}
```

This generates a single `PUT /products/{id}` endpoint. The `@Create` constructor must accept the path
variable (`id` here) as one of its parameters.

---

### `@Delete`

**Target:** `TYPE`, `METHOD`

Exposes a delete endpoint. On a type, performs a plain delete. On a method, the method runs first
(e.g. to publish an event) before the aggregate is deleted.

| Attribute  | Type        | Default     | Description                 |
|------------|-------------|-------------|-----------------------------|
| `exposure` | `Exposure`  | `Exposure.INHERIT` | Aggregate-operation exposure override. |
| `security` | `@Security` | `@Security` | Security settings.          |
| `frontends` | `String[]` | `{}` | Ids of the frontends that expose this operation, such as `Frontend.REST` or `Frontend.MCP`; replaces the aggregate's selection. See [Frontend selection](#frontend-selection). |

```java

@Delete
public void delete() {
    publish(new OrderDeleted(id));
}
```

---

### `@GetById`

**Target:** `TYPE`

Exposes a get-by-ID endpoint.

| Attribute  | Type        | Default     | Description        |
|------------|-------------|-------------|--------------------|
| `exposure` | `Exposure`  | `Exposure.INHERIT` | Aggregate-operation exposure override. |
| `security` | `@Security` | `@Security` | Security settings. |
| `frontends` | `String[]` | `{}` | Ids of the frontends that expose this operation, such as `Frontend.REST` or `Frontend.MCP`; replaces the aggregate's selection. See [Frontend selection](#frontend-selection). |

```java

@Aggregate
@GetById
public record Order(...) {
}
```

**Generated endpoint:** `GET /orders/{id}` → returns `OrderResponse` or `404 Not Found`.

---

### `@GetList`

**Target:** `TYPE`

Exposes a paginated list endpoint. Combine with `@Filter` on fields to enable filtering. `@SortOrder` (like `@Security`) is only valid as a value of an operation annotation attribute; placing it on a class, field or method is a compile error.

| Attribute     | Type          | Default     | Description                                                                                          |
|---------------|---------------|-------------|------------------------------------------------------------------------------------------------------|
| `exposure` | `Exposure`  | `Exposure.INHERIT` | Aggregate-operation exposure override. |
| `security`    | `@Security`   | `@Security` | Security settings.                                                                                   |
| `sorted` | `SortOrder[]` | `{}`        | Sort applied when the request has no sort, by the generated service for every frontend. An explicit `sort` parameter replaces it entirely. Unknown properties are a compile error. |
| `frontends` | `String[]` | `{}` | Ids of the frontends that expose this operation, such as `Frontend.REST` or `Frontend.MCP`; replaces the aggregate's selection. See [Frontend selection](#frontend-selection). |

```java

@Aggregate
@GetList(sorted = {
        @SortOrder(property = "customerName"),
        @SortOrder(property = "id", direction = SortOrder.Direction.DESCENDING)})
public record Order(
        @Id Reference<Order> id,
        @Version long version,
        @Filter String customerName
) {
}
```

**Generated endpoint:** `GET /orders?page=0&size=20&customerName=foo` → returns `Page<OrderResponse>`.
Without `sort`, results are ordered by `customerName` ascending, then `id` descending. `?sort=version,desc` ignores the default.

### `@ViewOf`

**Target:** `TYPE` (record)

Binds a frontend view record to the aggregate service that supplies source rows. Add `@GetById` and/or `@GetList`
to the view; the aggregate must provide the corresponding operation. Prefab generates a view service, controller,
test client and mother. List views reuse aggregate filters, tenant scoping, paging and total counts.

| Attribute   | Type       | Default | Description                                                                                                  |
|-------------|------------|---------|--------------------------------------------------------------------------------------------------------------|
| `value`     | `Class<?>` | -       | The aggregate that supplies the view's source rows.                                                          |
| `frontends` | `String[]` | `{}`    | Ids of the frontends that expose the view's operations; `@GetById`/`@GetList`/`@Create` on the view may replace it per operation. See [Frontend selection](#frontend-selection). |

```java
@ViewOf(Product.class)
@GetList(security = @Security(role = "USER"))
public record ProductListItem(String name) {
    public ProductListItem(Product product) {
        this(product.name());
    }
}
```

Mapping order is matching component name/type, public constructor or static `from(Product)`, then a Spring
`ViewAssembler<Product, ProductListItem>`. An assembler receives the entire scoped page and `ViewContext` and must
return one result per source row. For computed or enriched views, see
[Aggregate-bound frontend views](feature-guides.md#718-aggregate-bound-frontend-views).

### `Exposure`

`be.appify.prefab.core.annotations.Exposure` controls whether aggregate operations are reachable through a frontend
(REST today; MCP, GraphQL and Thymeleaf as they arrive) at all:

| Value | Meaning |
|-------|---------|
| `PUBLIC` | Frontends may expose the operation (the default aggregate behavior). |
| `INTERNAL` | Generate in-process service operations and records, but no frontend adapter (no HTTP endpoint, MCP tool, GraphQL field or screen) and no test-client method. Always wins over a `frontends` selection. |
| `INHERIT` | On an operation annotation, use the aggregate's exposure setting. |

`Exposure` decides *whether* an operation is reachable; the `frontends` attribute decides *where*. Views
and `ViewCommands` define separate HTTP surfaces and must set their own endpoint security.

### Frontend selection

`be.appify.prefab.core.annotations.Frontend` holds the ids of the frontends: `Frontend.REST` (`"rest"`),
`Frontend.MCP` (`"mcp"`), `Frontend.GRAPHQL` (`"graphql"`) and `Frontend.THYMELEAF` (`"thymeleaf"`). A third-party
frontend declares its own id, which applications pass as a plain string. The `frontends` attribute (`String[]`,
default `{}`) of `@Aggregate`, `@Create`, `@Update`, `@Delete`, `@GetById`, `@GetList`, `@Download`, `@Streaming`,
`@Autocomplete` and `@ViewOf` selects the frontends that expose an aggregate or one operation.

A frontend exposes an operation when:

1. the operation resolves to `Exposure.PUBLIC` (`INTERNAL` always wins);
2. the frontends declared on the operation, or else on the aggregate, contain the frontend's id; or
3. nothing is declared and the frontend's default policy is `ALL_PUBLIC`.

| Frontend | Default policy | Why |
|----------|----------------|-----|
| REST, GraphQL, Thymeleaf | `ALL_PUBLIC`: every public operation | The surface mirrors the domain model. |
| MCP | `EXPLICIT`: only what selects `Frontend.MCP` | Every tool is offered to an agent that acts on its own; long tool lists lower the quality of tool selection. |

Override a frontend's default policy with the compiler option `-Aprefab.frontend.<id>.default=all|explicit`, for
example `-Aprefab.frontend.rest.default=explicit` to expose over REST only the operations that select
`Frontend.REST`. An application with only the REST frontend (every application today) is unchanged: with no
`frontends` attribute, when `prefab-rest` is present, REST exposes every public operation. Adding another frontend module mirrors the REST API for
`ALL_PUBLIC` frontends and exposes nothing for `EXPLICIT` ones until operations select them.

```java
@Aggregate(frontends = Frontend.REST)                              // the aggregate is a REST API ...
public record Todo(@Id String id, String title) {

    @Create(frontends = {Frontend.REST, Frontend.MCP})              // ... whose create is also an MCP tool
    public Todo(String title) { ... }

    @Update(frontends = Frontend.MCP)                               // replaces the aggregate's selection: MCP only
    public Todo rename(String title) { ... }
}
```

An id that no frontend on the annotation processor path declares is a compile error that names the module to add
(for example `prefab-mcp` for `"mcp"`), so a typo or a missing dependency never silently hides an operation. An
invalid value of a `prefab.frontend.<id>.default` option is a compile error too. `@Generate(plugin = ..., enabled =
false)` keeps working as the coarse per-aggregate switch.

**List rules in the service:** the generated `getList(Pageable, ...)` of an aggregate, of a `@ViewOf` view and of a
polymorphic aggregate applies these rules itself, so every frontend and every caller of the service gets them, not only
REST: (1) a request without a sort gets the `@GetList(sorted = …)` order of the aggregate (of the view for a view);
(2) a sort on a property that is not a field of the response (an `@Omit` field, a `@Computed` value, an unknown name,
or a view property the aggregate does not have) is rejected with `400 Bad Request` (`BadRequestException`), except
`relevance` on a list with a full-text `@Filter`; a nested property such as `address.city` is allowed when `address` is a
response field; (3) the page size is capped at
`prefab.list.max-page-size` (default: `spring.data.web.pageable.max-page-size`, which is `2000` unless you changed it,
so REST clients see no difference). A larger request is cut back to the cap, as Spring Data web does, and an unpaged
request gets the first page of the cap. `getList(<Aggregate>Query)` goes through the same method.

**Text limits in the service:** the same method rejects a text parameter longer than `prefab.input.max-search-length`
characters (default 256) with `400 Bad Request`: the full-text parameter, type-ahead included, and every other
`@Filter` that takes text, including the id of a reference. Range filters are not text and are not checked. See the
[request limits](configuration.md#request-limits).

**Programmatic queries:** for every `@GetList` aggregate Prefab also generates an `<Aggregate>Query` class (in the
`application` package) and a `getList(<Aggregate>Query)` overload on the service. The builder has `page` (zero-based,
default `0`), `pageSize` (default `20`) and `sort` (default: the `@GetList(sorted = …)` order), plus one method per
`@Filter`, named like the REST parameter (`amountGreaterThanOrEqual`, …) and typed with the field type. Filters that
are not set are ignored. For aggregates with a `@Parent`, set the parent with `<parent>Id(String)` (required).

```java
orderService.getList(OrderQuery.newQuery()
        .pageSize(50)
        .sort(Sort.by(Sort.Direction.DESC, "id"))
        .customerName("foo"));
```

---

### `@Filter`

**Target:** `FIELD`, `RECORD_COMPONENT`
**Repeatable:** Yes (container: `@Filters`)

Enables filtering on a field in the `@GetList` endpoint. The field can be a primitive such as `boolean` or `int`;
the query parameter is then optional and uses the boxed type (`Boolean`, `Integer`).

| Attribute    | Type              | Default    | Description                                    |
|--------------|-------------------|------------|------------------------------------------------|
| `operator`   | `Filter.Operator` | `CONTAINS` | Filter comparison operator.                    |
| `ignoreCase` | `boolean`         | `true`     | Whether to ignore case for string comparisons. |
| `parameter`  | `String`          | `"`       | Request parameter name; only used by `FULL_TEXT`, where several fields share one parameter. |
| `fuzzy`      | `boolean`         | `false`    | Only `FULL_TEXT`: also match words similar to the search text, tolerating typos (PostgreSQL only). |
| `similarityThreshold` | `double` | `0.3`      | Only `FULL_TEXT` with `fuzzy`: minimum word similarity, above 0 and at most 1. Lower tolerates more typos. |
| `typeahead`  | `boolean`         | `true`     | Only `FULL_TEXT`: also match every word of the search text as a prefix and a single word as initials; `false` matches whole words only. |
| `weight`     | `Filter.Weight`   | `D`        | Only `FULL_TEXT`: relevance weight of the field, from `A` (most important) to `D` (default). |
| `language`   | `String`          | `""`       | Only `FULL_TEXT`: text search language such as `english` or `dutch`; empty uses the application-wide default. |

**Operators:**

| Operator        | SQL equivalent     | Description            |
|-----------------|--------------------|------------------------|
| `EQUAL`         | `= :value`         | Exact match            |
| `CONTAINS`      | `ILIKE '%:value%'` | Contains substring     |
| `STARTS_WITH`   | `ILIKE ':value%'`  | Starts with            |
| `ENDS_WITH`     | `ILIKE '%:value'`  | Ends with              |
| `MATCHES_REGEX` | `~ :value`         | PostgreSQL regex match |

**Range operators:**

| Operator                | SQL equivalent | Request parameter            |
|-------------------------|----------------|------------------------------|
| `GREATER_THAN`          | `> :value`     | `<field>GreaterThan`         |
| `GREATER_THAN_OR_EQUAL` | `>= :value`    | `<field>GreaterThanOrEqual`  |
| `LESS_THAN`             | `< :value`     | `<field>LessThan`            |
| `LESS_THAN_OR_EQUAL`    | `<= :value`    | `<field>LessThanOrEqual`     |

Range operators are supported on numeric (`int`, `long`, `BigDecimal`, ...) and `java.time` fields
(`Instant`, `LocalDate`, `LocalDateTime`, `OffsetDateTime`, ...); other field types are a compile error.
`ignoreCase` has no effect. The request parameter is typed as the field type, and all conditions (including
the text filters, tenant and parent) are combined with AND. Combine two operators for a between-style filter:

```java
@Filter(operator = Filter.Operator.GREATER_THAN_OR_EQUAL)
@Filter(operator = Filter.Operator.LESS_THAN_OR_EQUAL)
BigDecimal amount;
```

`GET /invoices?amountGreaterThanOrEqual=10&amountLessThanOrEqual=50`

Range filters are executed through a `RangeQueryExecutor` bean provided by `prefab-postgres` and
`prefab-mongodb`, because Spring Data Query by Example cannot express ranges. Filters without range operators
keep using Query by Example unchanged.

**Full-text operator:**

`FULL_TEXT` searches several `String` fields with one request parameter, using the database's own full-text
capability (PostgreSQL `to_tsvector` / `websearch_to_tsquery` backed by a generated GIN index, MongoDB `$text`
backed by a generated text index). A match on any of the fields counts as a match.

```java
@Filter(operator = Filter.Operator.FULL_TEXT, parameter = "query") String title;
@Filter(operator = Filter.Operator.FULL_TEXT, parameter = "query") String body;
```

`GET /articles?query=spring -boot`

- Fields sharing the same `parameter` form one search; the parameter defaults to the field name.
- Only one full-text parameter per aggregate is supported (MongoDB allows a single text index per collection),
  and the fields must be `String`. Violations are a compile error.
- The search text uses web-search syntax: words are ANDed, `"quoted phrases"`, `or` and `-excluded` words.
- **Language:** by default text is matched with the language-neutral `simple` configuration (no stemming or stop words).
  Set `@Filter(language = "english")` per filter, or an application-wide default with the annotation processor option
  `-Aprefab.fullText.language=english` (Maven `compilerArgs`). The language is the name of a built-in PostgreSQL text search configuration (`english`,
  `dutch`, `german`, ...); an unknown name is a compile error, and fields sharing a parameter must use the same language.
  On PostgreSQL the language is used in the
  query and in the generated GIN index (`to_tsvector('english', ...)`; the index is named `<table>_<columns>_fts_english`).
  On MongoDB it is the `default_language` of the text index and the `$language` of the `$text` query (`simple` maps to
  `none`). The processor records the default in `META-INF/prefab/full-text.properties`, and the queries use it, so the
  compiler option is the only setting; filters with an explicit `language` need none. The Spring property
  `prefab.full-text.language` is an optional override of the query language: when its value differs from the language
  of the generated PostgreSQL indexes, the application logs a warning at startup, because the queries then do not use
  the indexes and match differently. An unknown default fails the application at startup on PostgreSQL. Changing the language generates a migration that drops the old index
  and creates the new one; on MongoDB the text index is dropped and recreated at startup. Autocomplete keeps using `simple`.
- **Type-ahead (default):** every word of a plain search text (no quotes, `-word` or `OR`) matches as a prefix, in any
  order, so `query=spr bo g` finds "Spring Boot guide" while the user is still typing. A single word of two or more
  letters also matches the initials of the words of a field: `query=SBG` finds "Spring Boot guide". Set
  `typeahead = false` to match whole words only. A text with web-search operators keeps web-search semantics and only
  its last word is a prefix, and only when the text does not end in whitespace or punctuation, the word is not excluded
  (`-word`), not inside an unclosed quote and not `OR`. Prefixes consist of letters and digits only and are bound as
  parameters: PostgreSQL uses `to_tsquery('spr:* & bo:* & g:*')` (combined with `websearch_to_tsquery(<rest>)` for
  operator texts), so no user input can break or alter the tsquery. Initials match a btree index on
  `regexp_replace(lower(col), ...)` that the migration generates per searched field. Fields sharing a parameter must
  declare the same `typeahead`; a mismatch is a compile error. The ranking, example, range, tenant and parent filters
  apply as usual. Typeahead and `fuzzy` combine.
  Every word must match some searched field, not necessarily the same one: `spring post` also finds an article whose
  title starts with "Postgres" and whose body mentions "Spring". Rank such rows lower with `weight` and the `relevance`
  sort.
- **MongoDB typeahead:** `$text` only matches whole words, so each prefix is a case-insensitive word-start regular
  expression (`\b`) on each searched field, and initials are matched with a regular expression too; neither can use
  the text index. `$text` is only used for the web-search part, so a plain text has no relevance score.
- Full-text filters combine with all other filters (equality, range, tenant, parent) using AND. The generated
  query uses a `FullTextQueryExecutor` bean provided by `prefab-postgres` and `prefab-mongodb`.
- Full-text fields get no plain index; a single GIN (PostgreSQL) or text (MongoDB) index covers them together.
- **Fuzzy matching:** `fuzzy = true` makes a row match when the exact full-text match succeeds *or* when any searched
  field contains a word similar to the search text (`pg_trgm` `word_similarity(query, field) >= similarityThreshold`).
  Exact matching stays the default. Fuzzy matching is per word: every plain word of the search text (not an `OR`
  operator or an `-excluded` word) must be similar to a word in some searched field, and with typeahead the last word may
  alternatively be a prefix. So `sprint boo` finds "Spring Boot", while `spring post` does not. The web-search operators
  only apply to the exact part.
  Fuzziness applies to the whole search, so all fields sharing the parameter must declare the same `fuzzy` and
  `similarityThreshold`; a mismatch is a compile error. The migration enables the `pg_trgm`
  extension and adds a trigram GIN index per searched field. The similarity check is evaluated as a function call,
  so the trigram indexes are provided for the operators but not used by this predicate; the exact part stays indexed.
- **MongoDB:** `$text` has no fuzziness, so `fuzzy` and `similarityThreshold` are ignored and the search stays exact
  (degraded, not a compile error, so one model works on both databases). Use Atlas Search if you need typo tolerance.
- **Relevance ranking:** results are ordered by relevance (PostgreSQL `ts_rank_cd` over the same tsvector expression as
  the index, MongoDB `{$meta: "textScore"}`) when the `Pageable` sort contains the reserved property `relevance`
  (`GET /articles?query=spring&sort=relevance`), always from most to least relevant. When a search text is given and
  no sort was requested, relevance is the default order; any explicit sort wins. Other sort properties can follow
  `relevance` as tie-breakers. Without a search text `relevance` is ignored. The score itself is not part of the response.
- **Weights:** `@Filter(weight = Filter.Weight.A)` makes a field count more in the relevance score, for example a title
  over a body. PostgreSQL labels the field with `setweight` (A-D) in both the generated GIN index and the query, so
  the index stays usable; MongoDB uses text index weights (A=10, B=4, C=2, D=1). Without weights the index expression
  is unchanged.
```java
@Filter(operator = Filter.Operator.EQUAL)
@Filter(operator = Filter.Operator.CONTAINS)
String name;
```

---

### `@Autocomplete`

**Target:** `FIELD`
**Package:** `be.appify.prefab.core.annotations.operation`
**Retention:** `SOURCE`

Exposes a dedicated `GET` endpoint that returns distinct matching values for the annotated field,
suitable for powering autocomplete widgets.

**Generated endpoint:** `GET /{aggregate}/{field}/autocomplete?query=term&page=0&limit=20` → `List<String>`

| Attribute       | Type            | Default                     | Description                                               |
|-----------------|-----------------|-----------------------------|-----------------------------------------------------------|
| `scanMode`      | `ScanMode`      | `ScanMode.PREFIX`           | Where the term must appear in the value (see below).      |
| `matchStrategy` | `MatchStrategy` | `MatchStrategy.IGNORE_CASE` | How the term is compared to field values (see below).     |
| `limit`         | `int`           | `20`                        | Default page size when the endpoint is called without an explicit `limit` query parameter. |
| `security`      | `@Security`     | `@Security`                 | Security settings for this endpoint.                      |
| `frontends` | `String[]` | `{}` | Ids of the frontends that expose this operation, such as `Frontend.REST` or `Frontend.MCP`; replaces the aggregate's selection. See [Frontend selection](#frontend-selection). |

#### `ScanMode`

| Value      | SQL shape       | Mongo regex | Description                         |
|------------|-----------------|-------------|-------------------------------------|
| `PREFIX`   | `LIKE 'term%'`  | `^term`     | Value must **start with** the term. |
| `CONTAINS` | `LIKE '%term%'` | `term`      | Value must **contain** the term.    |

#### `MatchStrategy`

| Value         | JDBC effect                                                                            | MongoDB effect                                                         |
|---------------|----------------------------------------------------------------------------------------|------------------------------------------------------------------------|
| `EXACT`       | No wrapping — byte-for-byte comparison.                                                | Regex without options.                                                 |
| `IGNORE_CASE` | Wraps column in `LOWER()`.                                                             | Adds `'$options': 'i'` to regex.                                       |
| `FUZZY`       | `PREFIX` → `LOWER(:query) <% LOWER(col)` — pg_trgm `<%` operator; true only when the query is similar to a prefix/word of the value (e.g. `"foo"` matches `"foebar"` but not `"barfoo"`). Requires `pg_trgm`. `CONTAINS` → `similarity(LOWER(col), LOWER(:query)) > 0.3` — whole-string similarity. | Falls back to `IGNORE_CASE` regex — Mongo has no native fuzzy support. |
| `FULL_TEXT`   | Type-ahead full-text match; `scanMode` has no effect. Every word of the query must be the start of a word of the value, in any order (`"spr bo g"` finds `"Spring Boot guide"`); a single word of two or more letters also matches the initials of the words (`"sbg"`). Uses `to_tsvector('simple', col) @@ to_tsquery(...)`; the query is reduced to letters and digits, so it can never break the tsquery. A blank query matches all values. A GIN index on the same tsvector expression and a btree index on the initials are generated. | `$text` cannot match prefixes, so the service turns the query into a case-insensitive regex with the same semantics. |
| `FULL_TEXT_FUZZY` | `FULL_TEXT` that also accepts typos: every word must be similar to a word of the value (`word_similarity >= 0.3`) or the start of one, so `"sprint boo"` finds `"Spring Boot"` but `"spring post"` does not. Requires `pg_trgm`; a trigram index is generated. | Behaves like `FULL_TEXT`. |

> **Note:** `FUZZY` on PostgreSQL requires the `pg_trgm` extension to be enabled
> (`CREATE EXTENSION IF NOT EXISTS pg_trgm`). The similarity threshold is fixed at `0.3`.

```java
// Prefix, case-insensitive (default)
@Autocomplete
String name;

// Contains, exact case
@Autocomplete(scanMode = ScanMode.CONTAINS, matchStrategy = MatchStrategy.EXACT)
String sku;

// Custom path, fuzzy (PostgreSQL only)
@Autocomplete(matchStrategy = MatchStrategy.FUZZY)
@RestEndpoint(path = "/brands/search")
String brand;
```

Generated controllers also accept `page` and `limit` request parameters. `page` defaults to `0`;
`limit` defaults to the annotation's `limit()` value.

#### Runtime metadata

`@Autocomplete` has source retention, so it is not visible at runtime. The processor therefore repeats its settings on
every generated `autocompleteBy<Field>` repository method with the runtime-retained
`be.appify.prefab.core.annotations.operation.AutocompleteQuery(property, scanMode, matchStrategy)`, whichever persistence
variant is generated (JDBC, MongoDB or neither). Backends that cannot run the generated native query read it instead:
the in-memory test backend uses it to return the distinct, sorted values of `property` that match the query term
according to the scan mode and match strategy. The annotation is generated; do not add it by hand.

#### Migration from `ignoreCase`

The old `boolean ignoreCase` attribute has been removed. Replace it as follows:

| Old                                 | New equivalent                                                                           |
|-------------------------------------|------------------------------------------------------------------------------------------|
| `@Autocomplete`                     | `@Autocomplete` *(default is now `PREFIX` + `IGNORE_CASE`)*                              |
| `@Autocomplete(ignoreCase = true)`  | `@Autocomplete(scanMode = ScanMode.CONTAINS, matchStrategy = MatchStrategy.IGNORE_CASE)` |
| `@Autocomplete(ignoreCase = false)` | `@Autocomplete(matchStrategy = MatchStrategy.EXACT)`                                     |

---

### `@Download`

**Target:** `FIELD` (must be of type `Binary`)

Exposes a download endpoint for a `Binary` field.

| Attribute  | Type        | Default     | Description        |
|------------|-------------|-------------|--------------------|
| `security` | `@Security` | `@Security` | Security settings. |
| `frontends` | `String[]` | `{}` | Ids of the frontends that expose this operation, such as `Frontend.REST` or `Frontend.MCP`; replaces the aggregate's selection. See [Frontend selection](#frontend-selection). |

```java

@Download
Binary attachment;
```

**Generated endpoint:** `GET /orders/{id}/attachment` → streams the file with content-type header.

The download looks the aggregate up through the service, so the aggregate must also be annotated with `@GetById`.
Without it, compilation fails with `[@Download] field '...' on ... requires the aggregate to be annotated with @GetById`.

---

### `@Streaming`

**Target:** `METHOD`
**Package:** `be.appify.prefab.core.annotations.operation`
**Retention:** `SOURCE`

Generates a Server-Sent Events (SSE) streaming endpoint for an aggregate method. Two usage models
are supported:

- **Pull model**: annotate an instance method returning `Stream<T>` or `Flux<T>`. The processor
  generates a controller endpoint that consumes the stream on a virtual thread (for `Stream<T>`) or
  via reactive subscribe (for `Flux<T>`) and forwards each element as an SSE frame.
- **Push model**: annotate an `@EventHandler @ByReference` method. Each time the event fires for a
  given aggregate instance, the event payload is pushed to any SSE client currently connected for
  that instance (the service publishes to a generated, transport-neutral `{Aggregate}StreamPublisher`
  (`be.appify.prefab.core.stream.StreamPublisher`) that the REST controller subscribes an SSE emitter to; other
  frontends can subscribe to it too).

| Attribute          | Type        | Default     | Description                                                                                                                                                    |
|--------------------|-------------|-------------|----------------------------------------------------------------------------------------------------------------------------------------------------------------|
| `event`            | `String`    | `"message"` | SSE event name sent in the `event:` field of each SSE frame.                                                                                                   |
| `heartbeatSeconds` | `int`       | `15`        | Interval between keepalive `event: ping` frames. `0` disables heartbeat.                                                                                       |
| `terminal`         | `String`    | `""`        | Push model only: name of a `boolean` field on the event record. When `true`, the SSE stream is closed after the final frame. Empty string disables auto-close. |
| `security`         | `@Security` | `@Security` | Security settings for the generated SSE connect endpoint.                                                                                                      |
| `frontends` | `String[]` | `{}` | Ids of the frontends that expose this operation, such as `Frontend.REST` or `Frontend.MCP`; replaces the aggregate's selection. See [Frontend selection](#frontend-selection). |

See [Feature Guides — SSE Streaming](feature-guides.md#711-sse-streaming) for full examples.

---

### `@Computed`

**Target:** `METHOD`
**Package:** `be.appify.prefab.core.annotations`
**Retention:** `RUNTIME`

Exposes a public no-argument method of an aggregate root or value object as a synthetic, read-only
field in REST responses. The field name matches the method name.

- On an **aggregate root** (or polymorphic subtype), the generated response record gains a component
  with the method's name and return type, populated from the method.
- On a **value object**, the method result is serialized as a read-only Jackson property wherever the
  value object appears in a response.

The synthetic field is never part of request records, is ignored when deserializing request bodies,
and is not mapped to a database column or stored in `@DbDocument` JSONB documents.

**Attributes:** None

```java
@Aggregate
public record Order(
        @Id Reference<Order> id,
        @Version long version,
        List<OrderLine> lines
) {
    @Computed
    public BigDecimal total() {
        return lines.stream().map(OrderLine::price).reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
```

The `OrderResponse` record then contains a `total` field alongside the regular fields.

---

### `@Omit`

**Target:** `FIELD`, `RECORD_COMPONENT`
**Package:** `be.appify.prefab.core.annotations`
**Retention:** `RUNTIME`

Keeps a field of an aggregate on the server: it is stored and available to domain logic, but it is never
part of what Prefab sends to a client. Use it for password hashes, internal scores and embeddings instead of
a `@ViewOf` view that merely leaves the field out.

The omission is a property of the aggregate, not of REST. Every frontend leaves the field out of its
responses. For the REST frontend that is the response record, its OpenAPI schema, the generated test clients
and the response assertions. Persistence and events that declare the field are unchanged. A frontend decides
what to expose with `ClassManifest.responseFields()`, never with `fields()`.

A client must not be able to read the value indirectly, so these are compile errors on an omitted field:

- `@Filter` or `@Autocomplete` on it (clients could infer the value from the results)
- `@Id` on it
- a default `@GetList(sorted = ...)` property that names it
- a `@ViewOf` view with a component of that name

A request that sorts by an omitted field is answered with `400 Bad Request` by the generated service, for
every frontend.

A `@Create` or `@Update` parameter with the same name as an omitted field is a compile error as well, so a
client cannot set the field by accident. A parameter with another name, such as a raw `password` that the
aggregate hashes, is always allowed. Only fields of an aggregate root or of a subtype of a sealed aggregate
can be omitted. A component of a value object or an event is a compile error: those records are shared with
persistence and messaging.

| Attribute   | Type      | Default | Description                                                                                          |
|-------------|-----------|---------|------------------------------------------------------------------------------------------------------|
| `writeOnly` | `boolean` | `false` | `true` lets clients supply the field in `@Create`/`@Update` parameters of the same name; it is still never returned |

```java
@Aggregate
@GetById
public record User(
        @Id Reference<User> id,
        @Version long version,
        String email,
        @Omit String passwordHash
) {
    @Create
    public User(String email, String password) {
        this(Reference.create(), 0L, email, PasswordHasher.hash(password));
    }
}
```

`UserResponse` contains `email` but not `passwordHash`. Principal-dependent visibility is a separate topic
(TASK-322).

---

### `@DisplayField`

**Target:** `TYPE`
**Package:** `be.appify.prefab.core.annotations`
**Retention:** `RUNTIME`

Names the text component used to identify an aggregate in generated reference pickers. Without it, Prefab infers the
display component only when exactly one text component is named `name`, `title` or `label`; a missing or ambiguous
convention is reported during compilation, and Prefab does not generate a picker that silently shows opaque IDs.

**Attributes:** `value` — the name of a text component included in the aggregate's response.

```java
@Aggregate
@DisplayField("sku")
public record Product(/* ... */) {}
```

### `@ScreenField`

**Target:** `FIELD`, `RECORD_COMPONENT`
**Package:** `be.appify.prefab.core.annotations`
**Retention:** `RUNTIME`
**Tier:** incubating, like the Thymeleaf frontend whose screens it configures: it may change in any minor release

Changes only the generated list/detail presentation of an aggregate or view; it does not change response records,
OpenAPI or persistence. Explicitly ordered fields appear first in ascending order, followed by unspecified fields in
record order. `hidden = true` omits the field from generated list and detail screens. It is not a substitute for
`@Omit`, which changes the response contract.

| Attribute | Type | Default | Description |
|---|---|---|---|
| `order` | `int` | `Integer.MAX_VALUE` | Position among explicitly ordered screen fields |
| `hidden` | `boolean` | `false` | Omit from generated list and detail screens |

---

### `@Parent`

**Target:** `FIELD`, `METHOD`

Marks a `Reference` field as the parent aggregate. The parent ID is included in every REST path for
this aggregate. Use when modelling nested sub-resources.

**Attributes:** None

```java

@Aggregate
@GetList
@GetById
public record OrderLine(
        @Id Reference<OrderLine> id,
        @Version long version,
        @Parent Reference<Order> order,
        String product,
        int quantity
) {
}
```

**Generated base path:** `/orders/{orderId}/order-lines`

The path variable is the parent field name plus `Id`; a field that already ends in `Id` (such as `orderId`) keeps its
name. Child endpoints are scoped to their parent: `GET`, `@Update`, `@Delete`, `@Download` and `@Streaming` answer
`404 Not Found` when the aggregate belongs to another parent than the one in the path. The scoping lives in the
generated service, so every frontend and every in-process caller gets it: for `getById`, each `@Update` method and
`delete`, the service has an overload that takes the parent id first (`getById(orderId, id)`,
`addLine(orderId, id, request)`, `delete(orderId, id)`). The overloads of a lookup and an update return
`Optional.empty()` and `delete` throws `NotFoundException` when the aggregate belongs to another parent. Downloads and
streams look the aggregate up with the scoped `getById`. The unscoped methods keep working and accept any id, and
`belongsToParent(parentId, id)` stays available. A created child responds with `Location: /orders/{orderId}/order-lines/{id}`.

---

### `@Security`

**Target:** (annotation attribute only — not placed directly on types)

Used as the value of the `security` attribute on `@Create`, `@Update`, `@Delete`, `@GetById`,
`@GetList`, `@Download`, `@Streaming`.

| Attribute   | Type      | Default | Description                                                                 |
|-------------|-----------|---------|-----------------------------------------------------------------------------|
| `enabled`   | `boolean` | `true`  | Whether the operation's own authorization rule is enforced. `enabled = false` alone does **not** declare the endpoint public: the processor warns, and the generated security conformance test fails when the endpoint is reachable anonymously. Use `publicAccess`. |
| `publicAccess` | `boolean` | `false` | Declares the endpoint public on purpose (no authorization rule, marked `ANONYMOUS (declared public)` in the [security report](generated-artefacts.md#614-generated-conformance-tests)); cannot be combined with `authority` or `role`. The filter chain must still permit the route. |
| `authority` | `String`  | `""`    | Required Spring Security authority such as `ROLE_ADMIN`; mutually exclusive with `role`. |
| `role`      | `String`  | `""`    | Required Spring Security role such as `ADMIN`; generated as `hasRole(...)` and mutually exclusive with `authority`. |

For a polymorphic aggregate, exposed create or update variants sharing one REST endpoint must have equivalent
security rules. Compilation fails if their rules differ; align the rules or give the variants separate REST routes.
If multiple exposed variants have no request body, they also need separate routes: the shared endpoint has no
discriminator with which to select a variant. Exposed polymorphic updates with different operation names also need
separate routes.
Unexposed variants do not participate in this check.

```java

@Create(security = @Security(authority = "ROLE_ADMIN"))
public Order(String customerName) { ...}
```

```java
@Delete(security = @Security(role = "ADMIN"))
void delete() { ... }
```

To make selected endpoints public without replacing Prefab's default
`SecurityFilterChain`, register an `HttpSecurityCustomizer` bean. Customizers run
before the default `anyRequest().authenticated()` fallback:

```java
@Bean
HttpSecurityCustomizer publicArticleReads() {
    return http -> http.authorizeHttpRequests(auth -> auth
            .requestMatchers(HttpMethod.GET, "/articles", "/articles/*").permitAll());
}
```

Import `org.springframework.http.HttpMethod` for the method-specific matcher. The
generated `@Security(publicAccess = true)` option declares the endpoint public and disables only method-level
authorization; anonymous access also requires a matching `permitAll()` rule in the filter chain. Declare both, so the
endpoint appears in the security report as declared public and the generated conformance test expects anonymous access.
`@Security(enabled = false)` alone compiles with a warning and does not declare an endpoint public.
To replace Prefab's default API chain, name the application bean `rootSecurityFilterChain`.
Give supplemental path-scoped `SecurityFilterChain` beans distinct names and order them
before the catch-all. See the [security guide](feature-guides.md#719-security-and-api-documentation)
for compatibility with older names.

---

### `@RequestGroup`

**Target:** `CONSTRUCTOR`, `METHOD`
**Package:** `be.appify.prefab.core.annotations.operation`
**Retention:** `SOURCE`

On a polymorphic aggregate, annotate the participating `@Create` constructors or same-named `@Update` methods with
the same nonblank `@RequestGroup("name")` to generate a shared request union. An unannotated operation has its own
request. HTTP routes do not decide group membership; a union may be exposed on separate routes, which each reject
variants not exposed there. Exposed operations that share a route must share a group and an equivalent security rule.
Bodyless variants need separate routes. REST supplies route placeholders from the URL, even when they are shared
request fields rather than service keys; the generated client substitutes placeholders in route order. There can be at most one create union
per root and one update union per update method name, because their generated type names are fixed.

See the [promotion example](../../examples/showcase/src/main/java/be/appify/prefab/example/showcase/catalog/Promotion.java).

### `@ServiceKey`

**Target:** `PARAMETER`
**Package:** `be.appify.prefab.core.annotations.operation`
**Retention:** `SOURCE`

Annotate an `@Create` or `@Update` parameter to pass it separately to the shared application service rather than
include it in the shared request. Standalone service keys are `String`; paired `@CreateOrUpdate` also supports
single-String value types. Its lookup key is already declared by `lookupKey` and needs no annotation.
Names `request` and `aggregate` (also for the upsert lookup), the implicit update `id`, and the generated parent
identifier are reserved.

**The annotation is optional for a route key.** A `String` parameter of a standalone `@Create` or `@Update` whose name
matches a `{placeholder}` of the operation's `@RestEndpoint` path (method level, else type level) is a service key
without it:

```java
@Create
@RestEndpoint(path = "/{tenant}")
public Product(String tenant, String name) { ... }   // service: create(String tenant, CreateProductRequest request)
```

The annotation is still required where the route cannot say: a key the client sends in the JSON body (no
placeholder), and every operation where a placeholder is a shared request field instead (`@RequestGroup`, variants of a
polymorphic root, `@CreateOrUpdate` pairs). It is harmless on an inferable parameter. Changing the path of a standalone
operation can change its service signature; keep `@ServiceKey` on a key whose signature must not follow the route.

REST takes a service key from a matching route placeholder, or from the JSON body when the placeholder is absent.

---

## 4.3 Event Annotations

### `@Event`

**Package:** `be.appify.prefab.core.annotations`
**Target:** `TYPE`
**Retention:** `CLASS`

Marks a record or interface as a domain event.

`@Event` metadata is retained in bytecode so consuming modules can generate subscribers for handlers whose
event types are declared in dependency modules.

| Attribute       | Type                  | Default          | Description                                                                                                                                              |
|-----------------|-----------------------|------------------|----------------------------------------------------------------------------------------------------------------------------------------------------------|
| `topic`         | `String[]`            | — **(required)** | One or more messaging topic names. Supports Spring property placeholders. When multiple topics are listed, handlers subscribe to all of them by default. |
| `publishTo`     | `PublishTo`           | `FIRST`          | Controls which topics the producer publishes to. `FIRST` = primary topic only (backward-compatible). `ALL` = every listed topic.                         |
| `platform`      | `Event.Platform`      | `DERIVED`        | Messaging platform. Auto-detected when only one is configured.                                                                                           |
| `format`        | `Class<? extends SerializationFormat>` | `SerializationFormat.Unspecified` | Serialization format, a class literal such as `JsonFormat.class` or `AvroFormat.class`. Resolved as described below. |
| `typeArguments` | `Class<?>[]` | `{}` | Ordered concrete arguments for this binding of a generic event declaration. Repeat `@Event` for each parameterisation; each owns its topics, platform, format, versions and fan-out. |
| `conformanceTest` | `boolean` | `true` | Generate an event serialization round-trip test; set to `false` to opt out for this event binding. |

```java
@Event(topic = {"customer-changed", "customer-audit"}, typeArguments = Customer.class,
        publishTo = PublishTo.ALL)
@Event(topic = "product-changed", typeArguments = Product.class)
record Changed<T>(@PartitioningKey String id, T payload) {}
```

Publish through a once-bound `EventPublisher.bind(new EventType<Changed<Customer>>() {})`;
ordinary events can use `EventPublisher.bind(CustomerCreated.class)`. Publishing through
the removed legacy direct-publication APIs is no longer supported, and publishing an erased
generic event fails explicitly.
Handlers must name a declared concrete binding (`Changed<Customer>`). Raw, wildcard,
unresolved, incorrectly bounded and undeclared bindings are compiler errors; arguments
must be non-generic class literals. Generic Avro supports code-first records, not
generic interfaces or `@Avsc` contracts. See [the event guide](feature-guides.md#72-event-publishing)
for stream tokens, migrations and transport limits.

**Format resolution.** The processor resolves the format of an event as: an explicit `format`, the compiler option
`-Aprefab.events.format=<fully qualified class name>` (the default of a module,
for example in the `maven-compiler-plugin` configuration), and finally `JsonFormat`. A format class without a
matching `SerializationFormatPlugin` on the annotation processor path is a compile error
that names the module to add (`prefab-avro-processor` for `AvroFormat`). Avro also
requires the `prefab-avro` runtime module as an application dependency; the processor reports a compile error when it
is missing. Each generated registrar records the resolved format class, so modules compiled with different defaults
work together. Writing a format of your own: [extension points](extension-points.md#810-serialization-formats).

**Platforms:**

| Value     | Module Required  | Description                  |
|-----------|------------------|------------------------------|
| `DERIVED` | —                | Auto-detected from classpath |
| `KAFKA`   | `prefab-kafka`   | Apache Kafka                 |
| `PUB_SUB` | `prefab-pubsub`  | Google Cloud Pub/Sub         |
| `SNS_SQS` | `prefab-sns-sqs` | AWS SNS/SQS                  |

**Generated artefacts:**

- `{Type}Producer` / `{EventInterface}Producer` — Spring `@Component` that publishes to the topic
- `{Type}KafkaEventTypeRegistrar` — registers the event type (and its partitioning key extractor, if any) with
  `EventRegistry`
- Consumer class registered in the messaging platform subscriber
- `{Type}EventTypeRegistrar` — registers the event type, its topic and its format class with `EventRegistry`

```java
// Single topic (backward-compatible):
@Event(topic = "${topics.order.name}")
public record OrderCreated(
                @PartitioningKey Reference<Order> id,
                String customerName
        ) {
}

// Sealed interface with multiple sub-events on a single topic:
@Event(topic = "${topics.user.name}")
@JsonTypeInfo(use = JsonTypeInfo.Id.NAME)
public sealed interface UserEvent permits UserEvent.Created, UserEvent.Updated {
    @PartitioningKey
    Reference<User> reference();

    record Created(Reference<User> reference, String name) implements UserEvent {
    }

    record Updated(Reference<User> reference, String name) implements UserEvent {
    }
}

// Multiple topics — publish to both, consumers subscribe to both by default:
@Event(topic = {"${topics.user.primary}", "${topics.user.secondary}"}, publishTo = PublishTo.ALL)
@JsonTypeInfo(use = JsonTypeInfo.Id.NAME)
public sealed interface UserEvent permits UserEvent.Created, UserEvent.Updated { ...
}
```

---

### `@StreamState`

Selects the serialization format in which Prefab Streams stores a state type, on a record or class.

| Attribute | Type | Default | Description |
|---|---|---|---|
| `format` | `Class<? extends SerializationFormat>` | `JsonFormat` | The format of the state. The format module must be on the annotation processor path. |

```java
@StreamState(format = AvroFormat.class)
public record RunningTotal(Reference<Customer> customer, BigDecimal total) implements Keyed<Reference<Customer>> {
    @Override
    public Reference<Customer> key() {
        return customer;
    }
}
```

It selects the values (and, on Kafka, the keys) of the state stores and changelog topics that Prefab Streams creates
for the type, and the rows of the Postgres and MongoDB stores of the in-process engine. Without it state stays JSON,
also when the type is an `@Event` in another format. Stores that Kafka Streams rebuilds straight from a topic use the
format of that topic; a conflicting `@StreamState` fails when the topology is built. The processor rejects a format
that needs transport metadata to decode (`SerializationFormatPlugin.requiresMetadata()`), because stores carry none.
Changing the format of an existing store needs a store reset. Details:
[state formats](feature-guides.md#state-formats-streamstate).

### `@Avsc`

**Package:** `be.appify.prefab.core.annotations`
**Target:** `TYPE` (interface)
**Retention:** `CLASS`

AVSC-first event generation. Must be combined with `@Event(format = AvroFormat.class)` on the same interface.
Prefab generates the Java records, and their event type registrars, in the package of the annotated interface, even
when the `namespace` in the schema is different. The schema namespace is kept in the Avro schema itself.

| Attribute | Type         | Default | Description                                                                                  |
|-----------|--------------|---------|----------------------------------------------------------------------------------------------|
| `value`   | `String[]`   | `{}`    | Preferred form when all referenced AVSC events share the same `@PartitioningKey` contract method, including a derived default method. |
| `files`   | `AvscFile[]` | `{}`    | Explicit schema declarations with optional per-file `keyProperty` partitioning-key metadata. |

See [Feature Guides — Avro / AVSC-first Events](feature-guides.md#74-avro--avsc-first-events) for full details.

```java

@Event(topic = "sale", format = AvroFormat.class)
@Avsc({"avro/sale-created.avsc", "avro/sale-paid.avsc"})
public interface SaleEvent {
    String tenantId();
    String saleId();

    @PartitioningKey
    default String tenantSaleKey() {
        return tenantId() + ":" + saleId();
    }
}
```

---

### `@AvscInterface`

**Package:** `be.appify.prefab.core.annotations`
**Target:** `TYPE` (repeatable on the top-level `@Avsc` contract interface)
**Retention:** `CLASS`

Maps an Avro schema `name` (and optionally `namespace`) to a Java interface that the matching generated AVSC
record or enum must implement.

| Attribute   | Type       | Default | Description |
|-------------|------------|---------|-------------|
| `type`      | `Class<?>` | —       | Java interface to add to the generated type's `implements` clause |
| `namespace` | `String`   | `""`    | Avro namespace to match exactly. Leave it out to match a type without namespace, or else the only type with `name` |
| `name`      | `String`   | —       | Avro type name to match |

```java
@Event(topic = "sale", format = AvroFormat.class)
@Avsc({"avro/sale-created.avsc", "avro/sale-paid.avsc"})
@AvscInterface(type = LifecycleEvent.class, name = "saleCreated")
@AvscInterface(type = LifecycleEvent.class, name = "salePaid")
@AvscInterface(type = SaleStatus.class, name = "saleStatus")
public interface SaleEvent {
}

interface LifecycleEvent {
    String saleId();
}

interface SaleStatus {
}
```

Resolution of a mapping against the named types (records, enums and nested types) of all schemas of the contract
(types of other `@Avsc` contracts are not candidates):

1. A non-blank `namespace` matches the type with that namespace and name exactly.
2. A blank `namespace` matches a type that has no namespace.
3. Otherwise the only type with that `name`, whatever its namespace, is used.
4. When several types have that `name`, compilation fails on the contract and lists their full names; set
   `namespace` to choose between them.
5. A mapping that matches no type is reported as a compiler warning that names the annotation, `name` and
   `namespace`, with the closest name when there is one; the interface is then not implemented by any type.

Names are the Avro names (`saleCreated`), not the capitalised Java names.

Multiple generated AVSC records or enums may target the same Java interface by repeating the
annotation with different Avro `namespace`/`name` pairs.

---

### `@AvroSchema`

**Package:** `be.appify.prefab.core.annotations`
**Target:** `TYPE`
**Retention:** `SOURCE`

Overrides the Avro schema `name` and/or `namespace` for a generated record or enum type. Emitted
automatically by AVSC-first generation when the original Avro name or namespace differs from the Java
type name or package name.

| Attribute   | Type     | Default | Description                                                                           |
|-------------|----------|---------|---------------------------------------------------------------------------------------|
| `name`      | `String` | `""`    | Avro schema name. Set when the Avro name differs from the capitalised Java type name. |
| `namespace` | `String` | `""`    | Avro namespace. Set when it differs from the Java package name.                       |

---

### `@PartitioningKey`

**Package:** `be.appify.prefab.core.annotations`
**Target:** `FIELD`, `METHOD`
**Retention:** `SOURCE`

Marks the field or no-argument method that determines which partition (Kafka) or ordering key (Pub/Sub,
SQS) an event is routed to. Ensures that events for the same entity arrive in order.

**Attributes:** None

```java

@Event(topic = "orders")
public record OrderCreated(
        @PartitioningKey Reference<Order> id,
        String customerName
) {
}
```

```java
@Event(topic = "orders")
public record OrderExported(String tenantId, String orderId) {
    @PartitioningKey
    public String tenantOrderKey() {
        return tenantId + ":" + orderId;
    }
}
```

Method-based partitioning keys must take no arguments and must resolve to `String`, either directly or
through a single-value wrapper. For `@Avsc` contracts, prefer a default method when the key is derived
from other shared schema-backed accessors, and use `keyProperty` when each schema needs a different
physical field.

---

### `@PreviousName`

Declares former names of an event type or event field so that messages written under the old contract still deserialize.

```java
@Event(topic = "orders")
public record OrderPlaced(
        @PreviousName("customer") String customerId,
        @Default("EUR") String currency) {}
```

- On a record component: JSON property names and Avro field names (emitted as Avro aliases).
- On an event type or sealed subtype: resolves the old type id (JSON) / record name (Avro) / `Subject` (SNS/SQS) to the current type.
- Compile-time errors: blank or duplicate names, a previous name equal to a current name, the same previous name claimed twice.
- Names that are not valid Avro names (e.g. containing `$`) are not emitted as Avro aliases.

### `@Default`

Declares a literal default for a field added later. It is applied when a message lacks the field.

- Supported types: `String`, numeric primitives and wrappers, `boolean`, enums (constant name) and `List` (`"[]"` only).
- JSON: applied when the property is absent (an explicit `null` is not replaced).
- Avro: emitted as the schema field default; on Kafka it is applied through reader/writer schema resolution.
- Not allowed on nullable components (they already default to `null`) or when the literal does not match the type.

#### Guarantees per format and transport

| Format / transport | Previous names | Defaults |
|---|---|---|
| JSON (Kafka, Pub/Sub, SNS/SQS) | fields and types | yes |
| Avro on Kafka | fields (aliases) and types | yes, plus type promotion |
| Avro on Pub/Sub, SNS/SQS | fields (aliases) and types | yes, plus type promotion; the writer schema of an older version must be registered with `AvroFormat.registerWriterSchema` |

On Pub/Sub and SNS/SQS the payload is a single-object message that carries the fingerprint of its writer schema; see [Avro on Pub/Sub and SNS/SQS](feature-guides.md#avro-on-pubsub-and-snssqs).
If a writer schema is incompatible with the reader schema, the record is converted as written and a warning is logged.
Build-time compatibility gating is tracked in TASK-301.
## 4.4 Event Handler Annotations

### `@EventHandler`

**Package:** `be.appify.prefab.core.annotations`
**Target:** `METHOD`
**Retention:** `SOURCE`

Marks a method to process a domain event. The method parameter type determines which event type it handles.
The parameter may be a concrete event record/class, or an event contract such as an interface or sealed
supertype.

| Attribute | Type       | Default      | Description                                                                            |
|-----------|------------|--------------|----------------------------------------------------------------------------------------|
| `value`   | `Class<?>` | `void.class` | Aggregate class whose service this handler merges into (for cross-aggregate handlers). |

**Variants:**

| Placement                           | Rules                                                            | Behaviour                                                                |
|-------------------------------------|------------------------------------------------------------------|--------------------------------------------------------------------------|
| **Static method** on aggregate      | `public static`, returns aggregate type or `Optional<Aggregate>` | Creates a new aggregate from the event                                   |
| **Instance method** on aggregate    | Instance method                                                  | Updates existing aggregate (combine with `@ByReference` or `@Multicast`) |
| **Instance method** on `@Component` | Class must have `@Component`                                     | Injected as service dependency; called directly                          |

An aggregate instance handler must use `@ByReference` or `@Multicast` to select existing aggregates.
Without either annotation, Prefab reports an error on the handler before generation: an event-driven factory
must be `static`. Add `static` when creating a new aggregate, returning the aggregate or `Optional<Aggregate>`;
for updates, add the appropriate selection annotation instead.

```java
public sealed interface MessageEvent permits MessageSent {
    Reference<ChannelSummary> summary();
}

// Static (create pattern):
@EventHandler
public static ChannelSummary onCreate(MessageEvent event) {
    return new ChannelSummary(event.summary(), 1);
}

// Instance + @ByReference (update pattern):
@EventHandler
@ByReference(property = "summary")
public void onUpdate(MessageEvent event) {
    this.messageCount++;
}
```

---

### `@EventHandlerConfig`

**Package:** `be.appify.prefab.core.annotations`
**Target:** `TYPE`

Configures dead-lettering and retry behaviour for all `@EventHandler` methods on the annotated class. Every attribute
is honoured by Kafka, Pub/Sub and SNS/SQS, except `autoOffsetReset`, which only Kafka honours.

| Attribute              | Type       | Default                                            | Description                                                                                                                                                                                                       |
|------------------------|------------|----------------------------------------------------|-------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| `concurrency`          | `String`   | `"1"`                                              | Number of parallel consumer threads. Supports Spring property placeholders.                                                                                                                                       |
| `deadLetteringEnabled` | `boolean`  | `true`                                             | Whether to enable dead-letter routing on failure.                                                                                                                                                                 |
| `deadLetterTopic`      | `String`   | `"${prefab.dlt.topic.name}"`                       | Dead-letter topic.                                                                                                                                                                                                |
| `retryLimit`           | `String`   | `"${prefab.dlt.retries.limit:5}"`                  | Max retry attempts before dead-lettering.                                                                                                                                                                         |
| `minimumBackoffMs`     | `String`   | `"${prefab.dlt.retries.minimum-backoff-ms:1000}"`  | Min retry delay (ms).                                                                                                                                                                                             |
| `maximumBackoffMs`     | `String`   | `"${prefab.dlt.retries.maximum-backoff-ms:30000}"` | Max retry delay (ms).                                                                                                                                                                                             |
| `backoffMultiplier`    | `String`   | `"${prefab.dlt.retries.backoff-multiplier:1.5}"`   | Exponential backoff multiplier.                                                                                                                                                                                   |
| `autoOffsetReset`      | `String`   | `""`                                               | **Kafka only** (ignored by Pub/Sub and SNS/SQS): listener override for `auto.offset.reset`; supports literals and placeholders.                                                                                                                         |
| `consumeFromTopics`    | `String[]` | `{}`                                               | Restricts which topics this handler subscribes to. When non-empty, must be a subset of the topics declared on the `@Event`. When empty (default), the handler subscribes to **all** topics declared on the event. |

```java

@Aggregate
@EventHandlerConfig(concurrency = "4", retryLimit = "3")
public record Channel(...) {
    @EventHandler
    @ByReference(property = "channel")
    public void onMessageSent(MessageSent event) { ...}
}
```

To subscribe to only a subset of the event's topics, use `consumeFromTopics`:

```java
// UserEvent is declared with topic = {"${topics.user.primary}", "${topics.user.secondary}"}
@Component
@EventHandlerConfig(consumeFromTopics = "${topics.user.primary}")
public class UserPrimaryHandler {
    @EventHandler
    public void onUserCreated(UserEvent.Created event) { ...}
}
```

When `autoOffsetReset` is set, generated Kafka listeners add
`@KafkaListener(properties = "auto.offset.reset=...")`. This per-listener setting takes
precedence over `spring.kafka.consumer.auto-offset-reset`.

---

### `@ByReference`

**Package:** `be.appify.prefab.core.annotations`
**Target:** `METHOD`
**Retention:** `SOURCE`

Used on an instance `@EventHandler` method to specify which field or zero-argument accessor on the event
contract holds the reference to the aggregate to update.

| Attribute  | Type     | Default | Description                                                                                         |
|------------|----------|---------|-----------------------------------------------------------------------------------------------------|
| `property` | `String` | `""`    | Name of the event field or zero-argument accessor of type `Reference<Aggregate>`. If empty, uses the default reference field. |

```java

@EventHandler
@ByReference(property = "channel")
public void onMessageSent(MessageSent event) {
    messageCount++;
}
```

---

### `@Multicast`

**Package:** `be.appify.prefab.core.annotations`
**Target:** `METHOD`
**Retention:** `SOURCE`

Used on an instance `@EventHandler` method to deliver an event to **multiple** aggregate instances fetched
by a repository query.

| Attribute     | Type       | Default          | Description                                                         |
|---------------|------------|------------------|---------------------------------------------------------------------|
| `queryMethod` | `String`   | — **(required)** | Name of the repository method that fetches the target aggregates.   |
| `parameters`  | `String[]` | `{}`             | Event field or zero-argument accessor names mapped to the query method parameters (in order). |
| `failWhenEmpty` | `boolean` | `true` | Throw when no aggregates are found and no static companion handler exists. Set to `false` for a normal empty result. |

By default, if no aggregates are found and there is no static companion handler, `IllegalStateException` is thrown to
trigger retry and eventually dead-letter handling. Set `failWhenEmpty = false` when an empty target set is expected;
the generated handler returns without saving anything. A matching static companion handler still creates the aggregate
when the query is empty.

```java

@EventHandler
@Multicast(queryMethod = "findByChannel", parameters = "channel", failWhenEmpty = false)
public ChannelSummary onMessageSent(MessageSent event) {
    return new ChannelSummary(id, version, channel, name, totalMessages + 1, totalSubscribers);
}
```

---

## 4.5 Database Annotations

### `@DbMigration`

**Package:** `be.appify.prefab.core.annotations`
**Target:** `TYPE`
**Retention:** `SOURCE`

Controls database migration script generation.

| Attribute | Type      | Default | Description                                                         |
|-----------|-----------|---------|---------------------------------------------------------------------|
| `enabled` | `boolean` | `true`  | Set to `false` to suppress migration generation for this aggregate. |

```java

@Aggregate
@DbMigration(enabled = false)
public record ExternalData(...) {
}
```

---

### `@DbDocument`

**Package:** `be.appify.prefab.core.annotations`
**Target:** `FIELD`
**Retention:** `RUNTIME`

Stores a field as a JSONB column in PostgreSQL instead of a separate table or VARCHAR column.
A GIN index and expression indexes are automatically generated.

**Database mapping:**

- Column type: `JSONB`
- Index: `GIN` index on the column + expression indexes for searched fields

JSONB lists are serialized using the property's declared generic type. For a polymorphic
`List<HistoryEntry>`, register all names on `HistoryEntry` with Jackson `@JsonTypeInfo(use = Id.NAME)`
and `@JsonSubTypes`. Mixed concrete subtypes retain those registered IDs in either list order,
even when their version-specific subinterfaces register only their own subtypes; concrete records
do not need `@JsonTypeName`. Keep the declared base interface, rather than a raw `List`.

```java

@DbDocument
List<Tag> tags
```

---

### `@DbDefaultValue`

**Package:** `be.appify.prefab.core.annotations`
**Target:** `FIELD`
**Retention:** `SOURCE`

Sets a database-level default value on the generated column. Provide the plain value; Prefab adds SQL quotes for
string and enum columns.

| Attribute | Type     | Description                                                                     |
|-----------|----------|---------------------------------------------------------------------------------|
| `value`   | `String` | Plain default value (e.g. `"0"` or `"PENDING"`); string values are quoted by Prefab. |

```java
@DbDefaultValue("PENDING")
Status status;
```

For this string field, the generated column definition includes `DEFAULT 'PENDING'`.

---

### `@DbRename`

**Package:** `be.appify.prefab.core.annotations`
**Target:** `FIELD`
**Retention:** `SOURCE`

Generates a migration script that renames a column from its previous name to the current field name.

| Attribute | Type     | Description                            |
|-----------|----------|----------------------------------------|
| `value`   | `String` | Previous column name in the database. |

```java
import be.appify.prefab.core.annotations.DbRename;

class Customer {
    @DbRename("full_name")
    String customerName;
}
```

---

### `@Indexed`

**Package:** `be.appify.prefab.core.annotations`
**Target:** `FIELD`
**Retention:** `SOURCE`

Creates a database index on the corresponding column.

| Attribute | Type      | Default | Description                         |
|-----------|-----------|---------|-------------------------------------|
| `unique`  | `boolean` | `false` | Whether to create a `UNIQUE` index. |

Indexes are also created automatically for `@Filter`-annotated fields and foreign key columns.

```java

@Indexed(unique = true)
String email;
```

---

### `@Text`

**Package:** `be.appify.prefab.core.annotations`
**Target:** `FIELD`, `RECORD_COMPONENT`
**Retention:** `SOURCE`

Maps a `String` field to an unbounded `TEXT` column (instead of the default `VARCHAR(255)`).

Generated create and update requests do not add the default `@Size(max = 255)` to a `String` parameter whose
name matches a `@Text` field, so long text is accepted over REST. Add an explicit `@Size(max = N)` on the parameter
to set an API limit.

Use Jakarta Validation's `@Size(max = N)` to generate `VARCHAR(N)`.

```java

@Text
String description;

@Size(max = 500)
String summary;  // generates VARCHAR(500)
```

---

### `@Decimal`

**Package:** `be.appify.prefab.core.annotations`
**Target:** `FIELD`, `PARAMETER` (a record component)
**Retention:** `CLASS`

Declares the precision (`precision`, all digits) and scale (`scale`, digits after the decimal point) of a
`BigDecimal` or `BigInteger` field. One declaration drives the column type, the Avro logical type and request
validation:

| Where | Effect |
|-------|--------|
| Database | `DECIMAL (precision, scale)`; changing the values generates an `ALTER COLUMN ... TYPE` migration |
| Avro event field | `decimal(precision, scale)` logical type |
| Generated create/update request | `@Digits(integer = precision - scale, fraction = scale)`; a value with more digits is rejected with `400` instead of being rounded |

Without `@Decimal`, a `BigDecimal` is `DECIMAL (19, 4)` (up to 15 digits before and 4 after the decimal point) and a
`BigInteger` is `DECIMAL (38, 0)`. A `BigInteger` requires `scale = 0`; a scale larger than the precision is a compile
error. An explicit `@Digits` on a parameter wins over the generated one.

Place the annotation on the aggregate field. A `@Create` constructor or `@Update` method parameter of the same name
and type that declares no constraint inherits it (see [Inherited field constraints](#inherited-field-constraints)); a
parameter that declares its own constraint needs its own `@Decimal`, because the request validates the parameter.

```java
public record Invoice(
        @Id Reference<Invoice> id,
        @Version long version,
        @Decimal(precision = 12, scale = 2) BigDecimal amount) {

    @Create
    public Invoice(BigDecimal amount) {
        this(Reference.create(), 0L, amount);
    }
}
```

`Double` maps to `DOUBLE PRECISION` and `Float` to `REAL`: they are approximate and cannot carry `@Decimal`. Use
`BigDecimal` for money. See [Numeric types](built-in-types.md#numeric-types).

---

### `@DbColumn`

**Package:** `be.appify.prefab.core.annotations`
**Target:** `FIELD`
**Retention:** `RUNTIME`

Declares a **custom SQL column type** for an aggregate field, bypassing Prefab's built-in type validation.

Use this annotation when a field's Java type is not in Prefab's supported set — for example, `float[]`,
custom value types, or PostgreSQL extension types such as `vector(N)` (pgvector), PostGIS geometry,
or `hstore`.

| Attribute   | Type       | Default      | Description                                                                                  |
|-------------|------------|--------------|----------------------------------------------------------------------------------------------|
| `type`      | `String`   | *(required)* | Exact SQL column type in the generated DDL (e.g. `"vector(1536)"`, `"geometry(Point,4326)"`) |
| `converter` | `Class<?>` | `void.class` | Optional converter class auto-registered with `JdbcCustomConversions`.                       |

**Behaviour:**

- The annotation processor accepts the field **without** throwing `IllegalArgumentException`, regardless of Java type.
- When `@DbMigration` is enabled, the value of `type()` is emitted **verbatim** in the generated `CREATE TABLE` or
  `ALTER TABLE` statement.
- When `converter()` is specified (non-void), the class is instantiated and registered automatically as a
  `JdbcCustomConversions` contributor. The converter must have a public no-argument constructor.
- A compile-time error is emitted if `type()` is blank.

**Example — pgvector embedding:**

```java

@Aggregate
public record MemoryEntry(
        @Id Reference<MemoryEntry> id,
        @Version long version,
        String content,
        @DbColumn(type = "vector(1536)", converter = FloatArrayToVectorConverter.class)
        float[] embedding
) {
}
```

The generated DDL will contain:

```sql
CREATE TABLE "memory_entry"
(
    "id"        VARCHAR(255) NOT NULL,
    "version"   BIGINT       NOT NULL,
    "content"   VARCHAR(255) NOT NULL,
    "embedding" vector(1536)  NOT NULL,
    PRIMARY KEY ("id")
);
```

---

### `@Doc`

**Package:** `be.appify.prefab.core.annotations`
**Target:** `TYPE`, `FIELD`, `PARAMETER`; runtime retention

Documents a type, field, or operation parameter. The REST frontend uses field and parameter descriptions in
OpenAPI property schemas, including generated request records; an explicit Swagger schema description takes
precedence. Event generators also use the description in AsyncAPI and Avro schemas.

---

### `@Example`

**Package:** `be.appify.prefab.core.annotations`
**Target:** `FIELD`, `PARAMETER`; runtime retention

Provides example values for generated mothers and documentation. The REST frontend uses the annotation in
OpenAPI property schemas, including generated request records; an explicit Swagger schema example takes precedence.

---

### `@MongoMigration` *(deprecated)*

Use `@DbMigration` instead. `@DbMigration` works transparently for both SQL and MongoDB backends.

---

## 4.6 Audit Annotations

All audit annotations are in `be.appify.prefab.core.annotations.audit` with `@Retention(RUNTIME)`.

### `@CreatedAt`

**Target:** `FIELD`

Field type must be `Instant`. Populated once on creation; never overwritten on update.

### `@CreatedBy`

**Target:** `FIELD`

Field type must be `String`. Populated with `AuditContextProvider.currentUserId()` on creation only.

### `@LastModifiedAt`

**Target:** `FIELD`

Field type must be `Instant`. Updated on every write (create and update).

### `@LastModifiedBy`

**Target:** `FIELD`

Field type must be `String`. Updated with `AuditContextProvider.currentUserId()` on every write.

**Convenience alternative:** Use `AuditInfo` as a single field instead of the four annotations individually.

```java

@Aggregate
public record Order(
        @Id Reference<Order> id,
        @Version long version,
        String customerName,
        AuditInfo audit           // groups all four audit fields
) {
}
```

---

## 4.7 Multi-tenancy Annotations

### `@TenantId`

**Package:** `be.appify.prefab.core.annotations`
**Target:** `FIELD`
**Retention:** `RUNTIME`

Marks the tenant discriminator field. Must be of type `String` or `Reference`.

**Behaviour:**

- Populated from `TenantContextProvider.currentTenantId()` on every write
- Added as `WHERE tenantField = :tenantId` to every read (GetById, GetList, Update, Delete)
- Generates a `NOT NULL` column with a database index

**Rules:**

- Only one `@TenantId` field per aggregate
- Must not appear in any `@Create` constructor or `@Update` method parameters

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
        this(Reference.create(), 0L, null, name);
    }
}
```

### `@Owner`

**Package:** `be.appify.prefab.core.annotations`
**Target:** `FIELD`
**Retention:** `RUNTIME`
**Attributes:** `bypassAuthorities` (`String[]`, default empty)

Marks the field that holds the owner of a record, so only that principal can read or change it. Must be a non-null
`String` or `Reference`.

**Behaviour:**

- Set from `OwnerContextProvider.requireOwnerId()` on create; an anonymous principal cannot create the record (`401`)
- Get, list, update and delete (REST and Thymeleaf), views, downloads and streams only reach the owner's records. The
  predicate is part of the query, so paging, sorting, filters and the total count only cover the owner's records
- `@Autocomplete` suggests only values of the owner's records
- Another principal's record answers `404`, never `403`, exactly like a record that does not exist
- A principal with one of `bypassAuthorities` (or of `prefab.security.owner.bypass-authorities`) reaches the records
  of every owner. It never skips `@TenantId` scoping or `@Security`
- Fails closed: when no owner can be resolved, nothing is visible
- Generates a `NOT NULL` column with a database index

**Rules:**

- Only one `@Owner` field per aggregate; not on polymorphic aggregates
- Must not appear in any `@Create` constructor or `@Update` method parameters, so a client can neither set nor
  change the owner
- Combines with `@TenantId` (both predicates apply) and `@Security` (the role check answers `403` first)
- Event handlers and scheduled work run without a principal and load aggregates through the repository; an
  aggregate that an event handler creates must receive its owner from the event

```java

@Aggregate
@GetList
@GetById
public record Note(
        @Id Reference<Note> id,
        @Version long version,
        @Owner(bypassAuthorities = "ROLE_ADMIN") String createdBy,
        String title
) {
    @Create
    public Note(String title) {
        this(Reference.create(), 0L, null, title);
    }
}
```

---

## 4.8 Validation Annotations

These annotations are in `be.appify.prefab.core.annotations.validation` and are used on `Binary` fields.

### `@ContentType`

**Target:** `FIELD`, `PARAMETER`

Restricts the allowed MIME content types for a `Binary` upload.

| Attribute | Type       | Description                                              |
|-----------|------------|----------------------------------------------------------|
| `value`   | `String[]` | Allowed MIME types (e.g. `{"image/jpeg", "image/png"}`). |

```java

@Create
public Profile(@ContentType({"image/jpeg", "image/png", "image/gif"}) Binary profilePicture) { ... }
```

Place the annotation on the `@Create` / `@Update` parameter that receives the upload: the generated controller
enforces it and answers `400 Bad Request` for a violating file.

### Inherited field constraints

A request validates the parameters of the `@Create` constructor and `@Update` methods, so a rule written only on the
aggregate component used to be ignored. A parameter now **inherits** the Jakarta Validation constraints
(`jakarta.validation.constraints.*`) and `@Decimal` of the component it initialises when it

- has the same name and type as a component (field) of the declaring type, and
- declares no constraint of its own (`@Valid`, `@Nullable`, `@Doc` and `@Example` are not constraints).

```java
public record Product(
        @Id Reference<Product> id,
        @Version long version,
        @NotBlank @Size(max = 255) String name,
        @NotNull @Positive @Decimal(precision = 12, scale = 2) BigDecimal price,
        @Nullable @Text String description) {

    @Create
    public Product(
            String name,                                          // inherits @NotBlank @Size(max = 255)
            @Nullable @Size(max = 2000) String description,       // declares its own: keeps only @Size(max = 2000)
            BigDecimal price) {                                   // inherits @NotNull @Positive @Decimal(12, 2)
        this(Reference.create(), 0L, name, price, description);
    }

    @Update
    public Product reprice(BigDecimal price) { ... }              // inherits as well
}
```

- A parameter that declares **any** constraint keeps exactly what it declares; nothing is merged.
- A `@Nullable` parameter does not inherit `@NotNull`, `@NotBlank` or `@NotEmpty`.
- The default `@Size(max = 255)` of a `String` parameter and the `@Digits` derived from `@Decimal` apply to the
  inherited declaration.
- Every inherited constraint is reported as a compiler `NOTE`. `-Aprefab.validation.inheritFieldConstraints=false`
  turns the inheritance off for a project (see [decision-034](../decisions/decision-034%20-%20Inherit-field-constraints-on-create-and-update-parameters.md)).
- The rule applies to the generated request of every frontend. A constraint on a record component is not applied to
  the aggregate itself.

### Nested records and `@Valid`

A `@Create` / `@Update` parameter whose type is a record is validated as a nested object: Prefab adds `@Valid` to
the parameter of the generated request record. Writing `@Valid` on the parameter yourself is allowed and has the same
effect; Prefab does not add it twice.

---

### `@FileSize`

**Target:** `FIELD`, `PARAMETER`

Restricts the maximum file size for a `Binary` upload.

| Attribute | Type   | Description                 |
|-----------|--------|-----------------------------|
| `max`     | `long` | Maximum file size in bytes. |

```java

@Update
@RestEndpoint(path = "/document")
public Profile replaceDocument(@FileSize(max = 5 * 1024 * 1024) Binary document) { ... }  // 5 MB
```

---

## 4.9 Extension Annotations

### `@RepositoryMixin`

**Package:** `be.appify.prefab.core.annotations`
**Target:** `TYPE` (interface)
**Retention:** `RUNTIME`

Marks an interface as a repository mixin. The interface is added as a super-interface of the generated
repository for the specified aggregate.

| Attribute | Type       | Description                   |
|-----------|------------|-------------------------------|
| `value`   | `Class<?>` | The aggregate type to extend. |

See [Feature Guides — Repository Mixins](feature-guides.md#710-repository-mixins) for a full example.

---

## 4.10 Test Annotations

### `@IntegrationTest`

**Package:** `be.appify.prefab.test`
**Target:** `TYPE`
**Retention:** `RUNTIME`

Combines `@SpringBootTest`, `@AutoConfigureMockMvc` and the `test` profile. By default the test runs on the in-memory
backend (no Docker). See [Feature Guides, 7.20](feature-guides.md#720-integration-tests-in-memory-or-containers).

| Attribute    | Type      | Default | Description |
|--------------|-----------|---------|-------------|
| `containers` | `boolean` | `false` | `true` runs the test class on Testcontainers (Postgres, MongoDB, Kafka, Pub/Sub, SNS/SQS). It sets `prefab.test.containers=true` with the highest precedence and gives the class its own cached application context. When `false`, the `prefab.test.containers` property of the test configuration decides (default `false`). |

Use `containers = true` for tests that call native `@Query` methods of a `@RepositoryMixin`, depend on database
constraints, rollbacks, retries or dead-letter topics, or run Prefab Streams topologies.

### `@TestEventConsumer`

**Package:** `be.appify.prefab.test`
**Target:** `FIELD`
**Retention:** `RUNTIME`

Injects an `EventConsumer<T>` that collects the events published on a topic, for assertions with
`EventConsumerAssert`. It works in both modes: on the broker with containers, on the in-memory bus otherwise.

| Attribute | Type     | Default | Description |
|-----------|----------|---------|-------------|
| `topic`   | `String` | `""`    | The topic to consume from; supports Spring property placeholders. When empty, the topic is inferred from the field's event type: the `@Event(topic = ...)` of `T` in `EventConsumer<T>`, the declaration of its sealed parent when `T` has none, or the declaration whose `typeArguments` match a generic `T` such as `Changed<Customer>`. |

```java
@TestEventConsumer                       // the topic of @Event on ShipmentDispatched
EventConsumer<ShipmentDispatched> dispatched;

@TestEventConsumer(topic = "audit")      // an explicit topic always wins
EventConsumer<ShipmentDispatched> audited;
```

The test context fails with a message that names the field and the event type when the topic is inferred and the type
declares no topic, or several (several `@Event` topics, or one `@Event` with several topics). Set `topic` explicitly
then. A field that does not name its event type (a raw `EventConsumer`) needs an explicit `topic` as well.

---

## Quick Reference Table

| Annotation            | Target                    | Retention | Purpose                                                                                                                                                                                                                                                               |
|-----------------------|---------------------------|-----------|-----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| `@Aggregate`          | Type                      | RUNTIME   | Marks an aggregate root; configures default exposure and frontends                                                                                                                                                                                                            |
| `@AsyncCommit`        | Type, Constructor, Method | SOURCE    | Async-commit (listen-to-self) pattern. At **type level**: all `@Create` and `@Update` methods become async (202, no `repository.save()`). At **method level**: only that method is async. `@Create` methods must be `void` and publish through a bound `EventPublisher`. |
| `@CustomType`         | Type                      | RUNTIME   | Opt out of automatic field mapping                                                                                                                                                                                                                                    |
| `@Generate`           | Type                      | SOURCE    | Per-aggregate plugin override (`enabled` and output `target`)                                                                                                                                                                                                         |
| `@Create`             | Type, Constructor, Method | SOURCE    | Create operation or a `@ViewOf` create form                                                                                                                                                                                                                           |
| `@Update`             | Method                    | SOURCE    | Update operation                                                                                                                                                                                                                                                     |
| `@Delete`             | Type, Method              | SOURCE    | Delete operation                                                                                                                                                                                                                                                     |
| `@GetById`            | Type                      | SOURCE    | Get-by-ID operation                                                                                                                                                                                                                                                   |
| `@GetList`            | Type                      | SOURCE    | Paginated list operation                                                                                                                                                                                                                                              |
| `@ViewOf`             | Type                      | SOURCE    | Binds a frontend view record to its aggregate service                                                                                                                                                                                                                |
| `@Filter`             | Field                     | SOURCE    | Enable filtering on `@GetList`                                                                                                                                                                                                                                        |
| `@Download`           | Field                     | SOURCE    | Binary download operation                                                                                                                                                                                                                                             |
| `@Streaming`          | Method                    | SOURCE    | SSE streaming endpoint                                                                                                                                                                                                                                                |
| `@Computed`           | Method                    | RUNTIME   | Synthetic read-only field in REST responses                                                                                                                                                                                                                           |
| `@DisplayField`       | Type                      | RUNTIME   | Names the aggregate's readable text component for reference pickers                                                                                                                                                                                                   |
| `@Omit`               | Field, Record component   | RUNTIME   | Keeps a field out of every generated response (still stored)                                                                                                                                                                                                          |
| `@Parent`             | Field, Method             | SOURCE    | Parent aggregate reference for nested paths                                                                                                                                                                                                                           |
| `@ScreenField`        | Field, Record component   | RUNTIME   | Orders or hides generated screen fields without changing the response contract                                                                                                                                                                                        |
| `@Security`           | (attribute only)          | SOURCE    | Security settings for operations                                                                                                                                                                                                                                      |
| `@Event`              | Type                      | CLASS     | Domain event for a messaging topic                                                                                                                                                                                                                                    |
| `@Avsc`               | Type                      | CLASS     | AVSC-first event generation                                                                                                                                                                                                                                           |
| `@AvscInterface`      | Type                      | CLASS     | Map an AVSC namespace/name pair to a Java interface for generated records/enums                                                                                                                                                                                       |
| `@AvroSchema`         | Type                      | SOURCE    | Override Avro schema name/namespace                                                                                                                                                                                                                                   |
| `@PartitioningKey`    | Field, Method             | SOURCE    | Event partitioning/ordering key                                                                                                                                                                                                                                       |
| `@EventHandler`       | Method                    | SOURCE    | Processes a domain event                                                                                                                                                                                                                                              |
| `@EventHandlerConfig` | Type                      | —         | Dead-letter and retry configuration                                                                                                                                                                                                                                   |
| `@ByReference`        | Method                    | SOURCE    | Event handler — update by reference                                                                                                                                                                                                                                   |
| `@Multicast`          | Method                    | SOURCE    | Event handler — broadcast to many                                                                                                                                                                                                                                     |
| `@DbMigration`        | Type                      | SOURCE    | Control migration script generation                                                                                                                                                                                                                                   |
| `@DbDocument`         | Field                     | RUNTIME   | Store field as JSONB                                                                                                                                                                                                                                                  |
| `@DbColumn`           | Field, Record Component   | RUNTIME   | Custom SQL column type; bypasses built-in type validation                                                                                                                                                                                                             |
| `@DbDefaultValue`     | Field                     | SOURCE    | Database column default value                                                                                                                                                                                                                                         |
| `@DbRename`           | Field                     | SOURCE    | Generate rename migration                                                                                                                                                                                                                                             |
| `@Indexed`            | Field                     | SOURCE    | Create a database index                                                                                                                                                                                                                                               |
| `@Text`               | Field                     | SOURCE    | Map `String` to `TEXT` column                                                                                                                                                                                                                                         |
| `@Decimal`            | Field, Parameter          | CLASS     | Precision and scale of a `BigDecimal`/`BigInteger`: column type, Avro decimal and request validation                                                                                                                                                                   |
| `@CreatedAt`          | Field                     | RUNTIME   | Audit: creation timestamp                                                                                                                                                                                                                                             |
| `@CreatedBy`          | Field                     | RUNTIME   | Audit: creator user ID                                                                                                                                                                                                                                                |
| `@LastModifiedAt`     | Field                     | RUNTIME   | Audit: last-modified timestamp                                                                                                                                                                                                                                        |
| `@LastModifiedBy`     | Field                     | RUNTIME   | Audit: last-modifier user ID                                                                                                                                                                                                                                          |
| `@TenantId`           | Field                     | RUNTIME   | Multi-tenancy discriminator                                                                                                                                                                                                                                           |
| `@Owner`              | Field                     | RUNTIME   | Owner of a record: only the owner (and bypass authorities) reach it                                                                                                                                                                                                   |
| `@RepositoryMixin`    | Type                      | RUNTIME   | Add custom query methods to repository                                                                                                                                                                                                                                |
| `@IntegrationTest`    | Type                      | RUNTIME   | Full-context test on the in-memory backend, or on Testcontainers with `containers = true`                                                                                                                                                                             |
| `@ContentType`        | Field                     | —         | Allowed MIME types for `Binary` uploads                                                                                                                                                                                                                               |
| `@FileSize`           | Field                     | —         | Maximum file size for `Binary` uploads                                                                                                                                                                                                                                |


## Event versioning and migrations

`@Event(version = "2.1.0")` declares the semantic version (default `1.0.0`). PATCH = no contract change, MINOR = backward-compatible change, MAJOR = breaking change requiring a migration.

### Migrations

```java
@EventMigration(from = "1", to = "2")
class UserCreatedMigration implements Migration<UserCreatedV1, UserCreated> {
    public UserCreated migrate(UserCreatedV1 old) { ... }
}
```

- Snapshots (`UserCreatedV1`) are hand-written records of the historic shape; for Avro events they can be generated with `@EventSnapshot(avsc = "...", name = "UserCreatedV1")`.
- Migrations are Spring beans (dependency injection allowed) and are chained per major (1 → 2 → 3). `@EventMigration(fromType = "OldName")` resolves renamed event types.
- A migration on a `@Versioned` nested type (`Migration<AddressV1, Address>`) applies wherever the type occurs (collections, optionals, maps) and runs before enclosing event migrations. Event snapshots must contain the current nested types.
- Unit-test a migration by calling `migrate` directly.

### Transport headers

Producers stamp `prefab-event-version` and `prefab-component-versions` (`fqcn=version,...`) on Kafka headers, Pub/Sub attributes and SNS/SQS message attributes. A missing header means `1.0.0`.

### Runtime routing

| Message major vs. current | Behaviour |
|---|---|
| equal | read directly (unknown fields ignored) |
| lower, chain available | migrate through the chain |
| lower without chain, below `minSupportedVersion`, or higher | `UnsupportedEventVersionException` → DLT / nack / redrive |

Migrations run from the version header on every transport; Avro on Pub/Sub and SNS/SQS needs the writer schema of the old version registered (see the evolution guarantees above).

### Compatibility and baselines

`@Event(compatibility = BACKWARD|FORWARD|FULL|NONE)`; the default is `BACKWARD`, overridable with `-Aprefab.events.compatibility`. The processor compares each event with the baseline `prefab/event-baseline/<fqcn>.properties` (on `src/main/resources`, or the directory in `-Aprefab.events.baselineDir`). A missing baseline is written (or generated as a candidate under `prefab/event-baseline-generated/`). Compile errors: version decrease, major bump without a migration chain, mode violation within a major, changed contract without a minor bump. Fields count as optional when `Optional<>`, JSpecify `@Nullable` (or a legacy annotation named `Nullable`) or `@Default`; `@PreviousName` renames are backward but not forward compatible. JSpecify describes static nullness; Jakarta Validation constraints such as `@NotNull` remain responsible for runtime validation.
