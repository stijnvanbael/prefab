# Built-in Types

**Part of the [Prefab Developer Guide](developer-guide.md)**

---

## `Reference<T>`

**Package:** `be.appify.prefab.core.service`

A typed wrapper around a string ID. Used as the `@Id` field and for cross-aggregate references.

```java
public record Reference<T>(@JsonValue String id) {
    public static <T> Reference<T> create()           // random UUID
    public static <T> Reference<T> fromId(String id)  // from known ID
}
```

**Usage:**
```java
@Id Reference<Order> id           // primary key
Reference<Customer> customer      // foreign key to Customer aggregate
```

**Database mapping:** Stored as `VARCHAR(36)` (UUID string).
**JSON mapping (REST):** Serialized as a plain string (not an object).
**Kafka key mapping:** Automatically serialized to JSON; no manual registration required. The `@JsonValue` and `@JsonCreator` annotations ensure proper JSON round-trip.

---

## `Binary`

**Package:** `be.appify.prefab.core.domain`

Represents a file stored with an aggregate.

```java
public record Binary(
        String name,          // original filename
        String contentType,   // MIME type (e.g. "image/jpeg")
        BinaryContent data    // the content
) {
    static Binary of(String name, String contentType, byte[] content);
    static Binary of(String name, String contentType, Path content);  // reads a file you own, never copied or deleted
    long size();
    InputStream openStream() throws IOException;                       // a new stream per call; close it
}
```

`BinaryContent` (same package) is a final class with `size()`, `openStream()` and `bytes()`. Two contents are equal
when their bytes are equal. How it holds the bytes is not part of the contract: Prefab keeps the content of an uploaded
or loaded `Binary` in memory and writes no temporary files.

**Storage:** three columns (or document fields) per `Binary` field: `<field>_name`, `<field>_content_type` and
`<field>_data` (`BYTEA` in PostgreSQL, binary data in MongoDB).

**JSON:** `{"name": "...", "contentType": "...", "size": 123}`. The content is never part of JSON, for example of a
generated response; the `@Download` endpoint serves it. A `Binary` read from JSON (such as by a generated test client)
knows its size, but `openStream()` throws `IllegalStateException`.

**Usage:** Use as a field type and annotate with `@Download` to generate a download endpoint.
Combine with `@ContentType` and `@FileSize` for validation.

**REST mapping:** Multipart form upload. The processor generates a `multipart/form-data` controller
parameter; the request record and service hold a transport-neutral `BinaryUpload`
(`be.appify.prefab.core.domain`), and the service reads it into a `Binary` with `StorageService.store(BinaryUpload)`.

---

## Numeric types

**Package:** `java.math`, `java.lang`

| Java type | Column (PostgreSQL) | Avro | Use for |
|-----------|---------------------|------|---------|
| `BigDecimal` | `DECIMAL (19, 4)`, or `DECIMAL (precision, scale)` with `@Decimal` | `decimal(19, 4)`, or the `@Decimal` values | Money and every exact amount |
| `BigInteger` | `DECIMAL (38, 0)`, or `DECIMAL (precision, 0)` with `@Decimal` | `decimal(38, 0)`, or the `@Decimal` precision with scale 0 | Whole numbers beyond `long` |
| `Double` / `double` | `DOUBLE PRECISION` | `double` | Measurements where approximation is acceptable |
| `Float` / `float` | `REAL` | `float` | Same, with less precision |

`BigDecimal` and `BigInteger` work as aggregate and event fields, in JSON, in `@Filter` (equality and range operators),
in test mothers (`@Example("12345678901234567890")`) and assertions. The `@Decimal` annotation sets the limits:

```java
@Decimal(precision = 12, scale = 2) BigDecimal amount   // DECIMAL (12, 2), at most 10 digits before the point
```

A generated create or update request rejects a value that has more digits than declared with `400 Bad Request`
(`@Digits`), so the database never rounds an amount silently. Without `@Decimal` the default `DECIMAL (19, 4)`
applies the same check. Avro serialization of an event rejects a value that would be rounded, and rescales one that
only differs in trailing zeros.

**Upgrading `Double` and `Float` columns:** before this mapping both were generated as `DECIMAL (19, 4)`, which
rounded their values to four decimals. The next compilation generates an `ALTER COLUMN ... TYPE DOUBLE PRECISION` (or
`REAL`) migration for them. Review it, and keep `BigDecimal` for money: change the field type, which generates the
same kind of migration back to `DECIMAL`.

---

## `OutputTarget`

**Package:** `be.appify.prefab.core.annotations`

Enum used by `@Generate(target = ...)` to control where plugin-generated artefacts are written.

| Value | Meaning |
|-------|---------|
| `DEFAULT` | Use the plugin's default output location |
| `MAIN` | Force generation to main sources (`src/main/java`) |
| `TEST` | Force generation to test sources (`src/test/java` or generated test output) |

Example:

```java
@Generate(plugin = CreatePlugin.class, target = OutputTarget.TEST)
@Aggregate
public record Order(...) { }
```

---

## `AuditInfo`

**Package:** `be.appify.prefab.core.audit`

Convenience record grouping the four audit fields.

```java
public record AuditInfo(
        @CreatedAt Instant createdAt,
        @CreatedBy String createdBy,
        @LastModifiedAt Instant lastModifiedAt,
        @LastModifiedBy String lastModifiedBy
) { }
```

**Usage:** Declare as a single field on the aggregate instead of the four individual fields.

**Database mapping:** Four separate columns: `created_at`, `created_by`, `last_modified_at`,
`last_modified_by`.

---

## `PrefabPage<T>`

**Package:** `be.appify.prefab.core.spring`

The return type of the generated `@GetList` test client methods. Implements `org.springframework.data.domain.Page<T>`;
the separate name keeps it from being confused with that interface (it was called `Page` in earlier releases). Its
shape is the JSON that generated list endpoints return (Spring Data's `PagedModel`): the content and a `page` object.

```java
public record PrefabPage<T>(
        List<T> content,
        PageMetadata page
) implements Page<T> {

    public record PageMetadata(int size, int number, long totalElements, int totalPages) { }
}
```

Construct one with `new PrefabPage<>(content, new PrefabPage.PageMetadata(size, number, totalElements, totalPages))`,
for example for a test double. `getTotalPages()` is the `totalPages` of the metadata, and `getPageable()`,
`nextPageable()` and `previousPageable()` are page requests for the current and neighbouring pages (unpaged when
there is no such page, or when the result was unpaged and has size 0). The JSON carries no sort, so `getSort()` is
`Sort.unsorted()` and so is the sort of the derived page requests: to page through a sorted list, call `next()` on the
`Pageable` you requested the page with.

**Query parameters accepted by generated list endpoints:**

| Parameter     | Type     | Default | Description                                 |
|---------------|----------|---------|---------------------------------------------|
| `page`        | `int`    | `0`     | Zero-based page number                      |
| `size`        | `int`    | `20`    | Page size                                   |
| Filter fields | `String` | —       | One parameter per `@Filter`-annotated field |

---

## `AuditContextProvider`

**Package:** `be.appify.prefab.core.audit`

Strategy interface for resolving the current user's identity.

```java
public interface AuditContextProvider {
    String currentUserId();
}
```

**Default:** `SystemAuditContextProvider` returns `"system"`.

**Override:** Declare a `@Bean` of type `AuditContextProvider`:

```java
@Bean
public AuditContextProvider auditContextProvider() {
    return () -> SecurityContextHolder.getContext()
        .getAuthentication().getName();
}
```

---

## `TenantContextProvider`

**Package:** `be.appify.prefab.core.tenant`

Strategy interface for resolving the current tenant ID.

```java
public interface TenantContextProvider {
    Optional<String> currentTenantId();  // return Optional.empty() to disable tenant filtering
}
```

**Default:** No-op bean that returns `Optional.empty()` (no tenant filtering).

**Override:**

```java
@Component
public class JwtTenantContextProvider implements TenantContextProvider {
    @Override
    public Optional<String> currentTenantId() {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth instanceof JwtAuthenticationToken jwt) {
            return Optional.ofNullable(jwt.getToken().getClaimAsString("organisation_id"));
        }
        return Optional.empty();
    }
}
```

---

## `OwnerContextProvider`

**Package:** `be.appify.prefab.core.owner`

Strategy interface for resolving the owner of a record, for aggregates with an `@Owner` field.

```java
public interface OwnerContextProvider {
    Optional<String> currentOwnerId();            // empty: anonymous or unknown, nothing is visible
    default Set<String> currentAuthorities() { return Set.of(); }
    default Set<String> bypassAuthorities() { return Set.of(); }
    default OwnerScope scope(Collection<String> aggregateBypassAuthorities) { ... }
}
```

**Default:** with `prefab-security`, the Spring Security authentication name of an authenticated, non-anonymous
principal, its authorities, and the authorities of the property `prefab.security.owner.bypass-authorities`
(comma separated, for example `ROLE_ADMIN`). Without `prefab-security` a fallback bean resolves no owner, so owned
records are invisible and cannot be created. `OwnerScope` is `all()`, `only(ownerId)` or `none()`.

**Override:**

```java
@Component
public class JwtOwnerContextProvider implements OwnerContextProvider {
    @Override
    public Optional<String> currentOwnerId() {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        return auth instanceof JwtAuthenticationToken jwt
                ? Optional.ofNullable(jwt.getToken().getSubject())
                : Optional.empty();
    }
}
```

---

## `EventPublisher`

**Package:** `be.appify.prefab.core.domain`

Bind a type-safe event publisher once and use it to publish events without making an aggregate
implement a publishing interface.

```java
private static final EventPublisher<OrderCreated> CREATED = EventPublisher.bind(OrderCreated.class);
```

Generic events use an `EventType` token to retain their type arguments:
`EventPublisher.bind(new EventType<Changed<Customer>>() {})`. Publishing requires an active
infrastructure publisher; tests can install one with `PublishedEventsExtension` from `prefab-test`.

---

## `EventRegistry`

**Package:** `be.appify.prefab.core.messaging`

Central registry that maps topic names to Java types, serialization formats, and partitioning
key extractors.

| Method | Description |
|--------|-------------|
| `register(topic, type, format)` | Register a type with its serialization format class |
| `register(topic, type, format, keyExtractor)` | Register with a partitioning key extractor |
| `register(topic, serialization)` | Register serialization format only (non-Kafka transports) |
| `contains(topic)` | Check if a serialization format is registered |
| `serialization(topic)` | Look up the serialization format for a topic |
| `topicForType(type)` | Resolve the single registered topic for a Java type |
| `keyFor(event)` | Extract the partitioning key for an event instance |

Prefab generates one `*KafkaEventTypeRegistrar` (implementing `EventRegistryCustomizer`) per
`@Event`-annotated type for Kafka and one `*SerializationRegistryConfiguration`
(also implementing `EventRegistryCustomizer`) per event package for other transports. You do not
normally interact with this directly.

### `EventRegistryCustomizer`

**Package:** `be.appify.prefab.core.messaging`

Callback interface for populating an `EventRegistry` at startup. All `@Component` beans
implementing this interface are collected by `PrefabRegistryConfiguration` and applied
atomically before the `EventRegistry` bean is exposed to any consumer.

```java
@Component
public class MyCustomizer implements EventRegistryCustomizer {
    @Override
    public void customize(EventRegistry registry) {
        registry.register("my-topic", EventType.of(MyEvent.class), JsonFormat.class);
    }
}
```

---

## Service Error Vocabulary

These errors are independent of any frontend. A lookup that may be absent returns `Optional.empty()`; an operation
that requires an existing aggregate throws `NotFoundException` when it is absent. Generated delete services also
throw `NotFoundException` instead of silently succeeding for a missing aggregate.

| Error | Meaning | Package |
|---|---|---|
| `NotFoundException` | Required aggregate or resource is absent | `be.appify.prefab.core.problem` |
| `ConflictException` | State conflict, including an optimistic-lock failure | `be.appify.prefab.core.problem` |
| `BadRequestException` | The requested operation or input is invalid | `be.appify.prefab.core.problem` |
| `ConstraintViolationException` | Jakarta Bean Validation rejected input | `jakarta.validation` |
| `AccessDeniedException` | The caller is not authorized | `org.springframework.security.access` |

With `prefab-rest`, the REST frontend maps not-found to 404, conflict to 409, bad request and validation failures to
400, and security failures to 403. Other frontends can map the same service vocabulary to their own protocols.
