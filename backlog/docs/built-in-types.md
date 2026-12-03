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

Represents an uploaded file.

```java
public record Binary(
        String name,          // original filename
        String contentType,   // MIME type (e.g. "image/jpeg")
        File data             // temporary file on disk
) { }
```

**Usage:** Use as a field type and annotate with `@Download` to generate a download endpoint.
Combine with `@ContentType` and `@FileSize` for validation.

**REST mapping:** Multipart form upload. The processor generates a `multipart/form-data` controller
parameter; the request record and service hold a transport-neutral `BinaryUpload`
(`be.appify.prefab.core.domain`), and the service stages it as a temporary-file-backed `Binary` with `StorageService.store(BinaryUpload)`.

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
the separate name keeps it from being confused with that interface (it was called `Page` in earlier releases).

```java
public record PrefabPage<T>(
        List<T> content,
        PageInfo page
) { }

record PageInfo(int size, int number, long totalElements, int totalPages) { }
```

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
    String currentTenantId();  // return null to disable tenant filtering
}
```

**Default:** No-op bean that returns `null` (no tenant filtering).

**Override:**

```java
@Component
public class JwtTenantContextProvider implements TenantContextProvider {
    @Override
    public String currentTenantId() {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth instanceof JwtAuthenticationToken jwt) {
            return jwt.getToken().getClaimAsString("organisation_id");
        }
        return null;
    }
}
```

---

## `PublishesEvents`

**Package:** `be.appify.prefab.core.domain`

Implement on an aggregate to gain the `publish(Object event)` convenience method.

```java
public interface PublishesEvents {
    default void publish(Object event) { ... }
}
```

Internally delegates to `DomainEventPublisher.getInstance()`. In a running Spring application,
`SpringDomainEventPublisher` registers itself as the active instance on startup (via
`DomainEventPublisher.setInstance(this)`) and unregisters itself on shutdown (via
`DomainEventPublisher.reset()`). This ensures no static state leaks between Spring context
lifecycles.

When no publisher is registered (e.g. in plain unit tests without Spring), `publish()` silently
does nothing — unless you explicitly install a `CapturingDomainEventPublisher` via the
`PublishedEventsExtension` (see [Feature Guides — Unit Testing Domain Events](feature-guides.md#712-unit-testing-domain-events)).

---

## `EventRegistry`

**Package:** `be.appify.prefab.core.kafka`

Central registry that maps topic names to Java types, serialization formats, and partitioning
key extractors. It also implements `JacksonJsonTypeResolver` for the Kafka JSON deserializer.

| Method | Description |
|--------|-------------|
| `register(topic, type, serialization)` | Register a type with its serialization format |
| `register(topic, type, serialization, keyExtractor)` | Register with a partitioning key extractor |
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

**Package:** `be.appify.prefab.core.kafka`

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
