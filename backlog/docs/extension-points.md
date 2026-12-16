# Extension Point Guide

**Part of the [Prefab Developer Guide](developer-guide.md)**

---

## 8.0 Customization Coverage

Prefab's opinions can be adjusted at four levels. Prefer the first one that fits:

1. **Declarative**: annotations, `-Aprefab.*` compiler options and `prefab.*` properties.
2. **Supported hook**: a documented interface, plugin callback or bean.
3. **Whole-class override**: take over one generated class (§8.6). You maintain it from then on.
4. **Not customizable**: identity, optimistic locking and applied migration history are protected invariants.

[decision-009](../decisions/decision-009%20-%20Stable-extension-contracts-versus-internals.md) defines which of
these are stable contracts and the rules every extension point follows (no-op default, deterministic order,
defined conflict behaviour, regeneration safety). Everything not listed there, such as generated method bodies,
`*Writer` classes and undocumented bean names, is internal.

| Area | Declarative | Supported hooks | Escape hatch / gap |
|---|---|---|---|
| Plugin selection | `-Aprefab.plugin.<id>.enabled`, `@Generate(plugin, enabled, target)` ([feature guide](feature-guides.md)) | Custom `PrefabPlugin` (§8.1) | — |
| Frontends (REST, MCP, GraphQL, Thymeleaf) | `frontends` on `@Aggregate`, operation annotations and `@ViewOf`; `-Aprefab.frontend.<id>.default=all\|explicit` ([annotation reference](annotation-reference.md#frontend-selection)) | `FrontendPlugin` and the operation model (§8.11) | Plugin API, see §8.13 |
| Thymeleaf shell and navigation | `prefab.thymeleaf.{title,home-path,landing,navigation.*}` ([configuration](configuration.md)) | A `NavigationContributor` bean adds links to the navigation and landing page; hand-written pages use the `prefab/fragments/layout` fragment ([feature guide](feature-guides.md#application-shell-and-navigation)) | Replace `prefab/fragments/{header,breadcrumbs,styles}` or `prefab/screens/landing` |
| Thymeleaf theme | `prefab.thymeleaf.theme`, `prefab.thymeleaf.stylesheets` ([configuration](configuration.md)); the `--prefab-*` CSS tokens ([feature guide](feature-guides.md#themes)) | A jar with `META-INF/prefab/themes/<id>/{theme.properties,static/**,templates/prefab/**}`; static files are served at `/prefab/theme/**`, application files win over the theme's | Resolution: application, selected theme, Prefab defaults; one theme per application |
| Thymeleaf page | `templates/prefab/screens/<fully.qualified.Type>/<kind>.html` | Copy the built-in starting point with `java -cp <path-to-prefab-thymeleaf.jar> be.appify.prefab.thymeleaf.TemplateEjector com.example.Product detail src/main/resources` | Application > selected theme > Prefab defaults; kinds: `list`, `detail`, `form`, `confirm` |
| Thymeleaf screen fragment | `templates/prefab/fragments/screens/<type>/<kind>/<slot>.html` | Use a named slot; keep the rest of the generated page | Slots and stale-name validation: §8.12 |
| Thymeleaf field widget | `templates/prefab/widgets/fields/<type>/<field-path>.html` or `widgets/types/<fully.qualified.JavaType>.html` | Display widget fragments use `value(field)`; field wins over type within each layer | Form inputs use matching paths under `prefab/inputs/` and `input(field)` |
| REST contracts and controllers | `@Aggregate(exposure, plural, frontends)`, operation `path` / `method` / `exposure` / `frontends`, `@Filter`, `@GetList(sorted)`, `@Doc`, `@ViewOf` ([annotation reference](annotation-reference.md)) | `PrefabPlugin.writeController`, `requestBodyParameter`, `mapRequestParameter`; handwritten adapters (§8.7) | §8.6 override |
| Application services | `Exposure.INTERNAL` operations, `@Computed` | `PrefabPlugin.writeService`, `getServiceDependencies`; domain events and `@EventHandler`s for side effects | §8.6 override; no per-operation metrics yet (TASK-366) |
| Repositories and queries | `@Filter`, `@Indexed`, `@Autocomplete` | `@RepositoryMixin` (§8.2), `PrefabPlugin.writeRepository`, replaceable `RangeQueryExecutor` / `FullTextQueryExecutor` beans | Row-level read scoping is planned (TASK-322) |
| Persistence and migrations | `@DbColumn`, `@DbRename`, `@DbDefaultValue`, `@DbDocument`, `@DbMigration(enabled)`, `@CustomType` | `PrefabPlugin.dataTypeOf`; manual `V{n}__*.sql` migrations ([database migrations](database-migrations.md)) | Applied generated migrations are immutable |
| Messaging and serialization | `@Event(topic, platform, format, publishTo, version, compatibility)`, `-Aprefab.events.format`, `@EventHandlerConfig`, `prefab.dlt.*` ([configuration](configuration.md)) | `EventRegistryCustomizer` (§8.5), event `Migration` beans, Kafka producer/consumer factory customizers, `ContainerCustomizer`, `CommonErrorHandler` | `SerializationFormatPlugin` is internal, not plugin API (§8.10); new brokers need a provider SPI (TASK-180) |
| Security | `@Security(enabled, authority, role)` | `HttpSecurityCustomizer`; an application bean named `rootSecurityFilterChain` to replace the default API chain | Field and row policies are planned (TASK-322) |
| Tenancy, ownership and audit | `@TenantId`, `@Owner`, audit fields | `TenantContextProvider` (§8.4), `OwnerContextProvider` (§8.4), `AuditContextProvider` (§8.3) | — |
| Tests | `@Generate(plugin = ..., target = OutputTarget.TEST)` | `PrefabPlugin.writeTestClient`; `prefab.test.*` container properties | Override `{Aggregate}Client` under `src/test/java` ([§6.9](generated-artefacts.md#69-generated-test-client)) |
| Observability | `prefab.streams.tracing.*` for streams, `prefab.security.events.*` | Spring Boot HTTP and Kafka container observations via the beans above; a `SecurityEvents` bean (§8.9); a Micrometer tracing bridge continues traces across brokers ([feature guide](feature-guides.md#distributed-tracing-across-brokers)) | Generated services and consumers are observed (§8.9); Prefab Streams does not propagate trace context yet |

---

## 8.1 PrefabPlugin Interface

All Prefab code generation is driven by `PrefabPlugin` implementations loaded via the Java `ServiceLoader`
(see `META-INF/services/be.appify.prefab.processor.PrefabPlugin`).

`PrefabPlugin` and the types a plugin uses are the plugin API, a stable contract with a compatibility promise and a
build check (§8.13).

To create a custom plugin:

1. Implement `be.appify.prefab.processor.PrefabPlugin`
2. Register it in `META-INF/services/be.appify.prefab.processor.PrefabPlugin`

```java
package com.example.processor;

import be.appify.prefab.processor.AggregateManifest;
import be.appify.prefab.processor.PrefabPlugin;
import com.palantir.javapoet.TypeSpec;
import java.util.List;

public class MyCustomPlugin implements PrefabPlugin {

    @Override
    public void writeController(AggregateManifest manifest, TypeSpec.Builder builder) {
        // Add custom methods to the generated controller
    }

    @Override
    public void writeService(AggregateManifest manifest, TypeSpec.Builder builder) {
        // Add custom methods to the generated service
    }

    @Override
    public void writeAdditionalFiles(List<AggregateManifest> manifests) {
        // Generate entirely new source files
    }
}
```

Aggregate callbacks receive `AggregateManifest`, which extends `ClassManifest`. Use it for aggregate-specific metadata
such as `idField()`, `tenantIdField()` and `isAsyncCommit()`. Use `ClassManifest` for general class and record
inspection, including views, create forms and nested value objects. When a plugin resolves a known concrete aggregate
itself, use `AggregateManifest.from(typeElement, processingEnvironment)`.

**`META-INF/services/be.appify.prefab.processor.PrefabPlugin`:**
```
com.example.processor.MyCustomPlugin
```

### PrefabPlugin Callback Methods

| Method                                              | When Called                | Purpose                                          |
|-----------------------------------------------------|----------------------------|--------------------------------------------------|
| `order()`                                           | Once at startup            | Position relative to other plugins (default `0`) |
| `initContext(PrefabContext)`                        | Once at startup            | Inject processing environment                    |
| `writeController(manifest, builder)`                | Per aggregate              | Add methods to controller                        |
| `writeService(manifest, builder)`                   | Per aggregate              | Add methods to service                           |
| `writeRepository(manifest, builder)`                | Per aggregate              | Add methods to repository                        |
| `writeTestClient(manifest, builder)`                | Per aggregate              | Add methods to test REST client                  |
| `writeAdditionalFiles(manifests)`                   | Once, after all aggregates | Generate extra source files                      |
| `additionalFileEventScope()`                        | With `writeAdditionalFiles`| Declare whether event-triggered reruns use local or consumed dependency events |
| `writeGlobalFiles(manifests, polymorphicManifests)` | Once, all rounds done      | Generate files spanning all aggregates           |
| `writeEventFiles()`                                 | Round 1 only               | Generate event types (before aggregate code)     |
| `getServiceDependencies(manifest)`                  | Per aggregate              | Add Spring beans injected into service           |
| `requestBodyParameter(parameter)`                   | Per method parameter       | Override how a parameter maps to request body    |
| `requestMethodParameter(parameter)`                 | Per method parameter       | Override a shared or frontend-specific method parameter |
| `mapRequestParameter(parameter)`                    | Per method parameter       | Override how a request param maps to domain type |
| `dataTypeOf(typeManifest)`                          | Per `@CustomType` field    | Provide SQL column type for custom types         |

### Plugin order and member conflicts

Plugins run in ascending `order()`, then by fully-qualified class name, whatever the order of jars on the
processor path. All built-in plugins use `PrefabPlugin.DEFAULT_ORDER` (`0`). Return a positive value to run after
them, so your methods appear later in generated types, or a negative value to run first and win hooks where the
first non-empty result is used (`requestBodyParameter`, `mapRequestParameter`, `dataTypeOf`, ...).

Shared request records and service mappings consult these parameter hooks only on non-frontend plugins; a
`FrontendPlugin` cannot change the shared application contract through them. Frontend adapters should use
`RequestParameterBuilder.buildMethodParameter(parameter, frontendId)` and
`buildTestClientParameter(parameter, frontendId)` to include shared plugins and their own transport hooks without
consulting other frontends. For example, REST's binary method hook provides multipart parameters while the shared
request continues to use `BinaryUpload`.
For polymorphic REST creates and updates, extra multipart parameters must be `MultipartFile` parts. Generation
rejects other contributed parameter types instead of silently omitting them from the generated client; same-named
parts in grouped variants must also have identical constraints.

Plugins only add to generated types. Adding a method with the same name and parameter types, a field or a nested
type that Prefab or an earlier plugin already added to a generated controller, service, repository or test client
fails compilation with an error on the aggregate:

```
Plugin com.example.processor.MetricsPlugin adds method metrics() to generated OrderService, but
com.example.processor.AuditTrailPlugin already contributes it. Disable one of them for this aggregate with
@Generate(plugin = ..., enabled = false) or give the member a distinct signature.
```

javac's own "already defined" error for the generated file follows it. A plugin that overrides no hook leaves
generated output byte-identical, and recompiling unchanged sources regenerates identical files.

### Event discovery scope for plugins

`PrefabContext.eventElements()` is the safe default for plugin authors. It returns only `@Event` types that belong
to the current compilation, including AVSC-generated records emitted in the same module.

Use `PrefabContext.eventElementsIncludingConsumedDependencies()` only when a plugin intentionally generates
infrastructure for dependency events referenced from the current module, such as messaging producers or
documentation for consumed events.

If your plugin's `writeAdditionalFiles(...)` depends on consumed dependency events, also override
`PrefabPlugin.additionalFileEventScope()` and return
`PrefabContext.EventScope.CURRENT_COMPILATION_AND_CONSUMED_DEPENDENCIES`. Otherwise the default
`CURRENT_COMPILATION` scope is correct and avoids accidental regeneration of dependency-owned artefacts.

### Built-in Plugins

The following plugins are included in `prefab-annotation-processor`:

| Plugin                           | Handles                                                   |
|----------------------------------|-----------------------------------------------------------|
| `DbMigrationPlugin`              | `@DbMigration` → Flyway SQL scripts                       |
| `MongoMigrationPlugin`           | `@DbMigration` on MongoDB → JS migration scripts          |
| `MongoIndexPlugin`               | `@Indexed` for MongoDB                                    |
| `SerializationPlugin`            | `@Event` → `SerializationRegistryConfiguration`           |
| `EventSchemaDocumentationPlugin` | `@Event` → AsyncAPI schema                                |
| `StaticEventHandlerPlugin`       | Static `@EventHandler` methods                            |
| `ByReferenceEventHandlerPlugin`  | `@ByReference` event handlers                             |
| `MulticastEventHandlerPlugin`    | `@Multicast` event handlers                               |
| `CreatePlugin`                   | `@Create` → controller + service create method            |
| `GetByIdPlugin`                  | `@GetById` → controller + service getById method          |
| `DeletePlugin`                   | `@Delete` → controller + service delete method            |
| `GetListPlugin`                  | `@GetList` + `@Filter` → controller + service list method |
| `UpdatePlugin`                   | `@Update` → controller + service update method            |
| `BinaryPlugin`                   | `Binary` fields + `@Download`                             |
| `AggregateParameterPlugin`       | Handles `@Aggregate`-typed method parameters              |
| `TenantPlugin`                   | `@TenantId` → tenant filtering code                       |
| `OwnerPlugin`                    | `@Owner` → owner scoping code (`ownerScope()` in the service) |
| `AuditPlugin`                    | Audit field population code                               |
| `MotherPlugin`                   | Test object mother generation                             |
| `RestFrontendPlugin`             | The `rest` frontend: id, default policy, "REST endpoints" agent context section |

---

## 8.2 Repository Mixins

`@RepositoryMixin` is the **simplest extension point** for adding custom query methods to a generated
repository — no plugin authoring required.

Annotate an interface with `@RepositoryMixin(YourAggregate.class)` and Prefab adds it as a
super-interface of the generated `YourAggregateRepository`:

```java
// Simple Spring Data derived query
@RepositoryMixin(ChannelSummary.class)
public interface ChannelSummaryRepositoryMixin {
    List<ChannelSummary> findByChannel(Reference<Channel> channel);
}
```

For queries that cannot be expressed as derived method names, use `@Query`:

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

The mixin is picked up automatically at compile time — no additional wiring or `@Component`
annotation is needed. Spring Data resolves derived queries and `@Query` methods through the
generated repository interface at startup.

> **When to use `@RepositoryMixin` vs. `@Filter`**
>
> | Need                                              | Use              |
> |---------------------------------------------------|------------------|
> | Standard equality / range filter on a REST `GET /list` endpoint | `@Filter` on the aggregate field |
> | Custom SQL, multi-table joins, or aggregations    | `@RepositoryMixin` + `@Query` |
> | Custom method used by an `@EventHandler @Multicast` | `@RepositoryMixin` (required) |

---

## 8.3 AuditContextProvider

Implement and register as a `@Bean` to integrate audit with your authentication mechanism. See
[Built-in Types — AuditContextProvider](built-in-types.md#auditcontextprovider).

---

## 8.4 TenantContextProvider

Implement and register as a `@Component` or `@Bean` to provide the tenant ID. See
[Built-in Types — TenantContextProvider](built-in-types.md#tenantcontextprovider).

`OwnerContextProvider` resolves the owner for `@Owner` aggregates. With `prefab-security` the default uses the
authenticated principal and needs no bean; register your own to take the owner from another claim. See
[Built-in Types — OwnerContextProvider](built-in-types.md#ownercontextprovider). Plugin authors scope custom
operations with the `ownerScope()` method that `OwnerPlugin` adds to the generated service.

---

## 8.5 EventRegistryCustomizer

Implement as a bean to register topic → event type and serialization mappings that Prefab does not derive from
`@Event`, for example for events owned by another service:

```java
@Bean
EventRegistryCustomizer legacyTopics() {
    return registry -> registry.register("legacy-orders", EventType.of(LegacyOrderPlaced.class),
            JsonFormat.class);
}
```

Customizers are applied in `@Order` order before the `EventRegistry` is exposed. See
[Built-in Types — EventRegistryCustomizer](built-in-types.md#eventregistrycustomizer).

---

## 8.6 Source-File Override (Escape Hatch)

When `@RepositoryMixin`, `PrefabPlugin`, and the provider extension points are not sufficient,
you can take full ownership of any generated main-source class by placing a hand-crafted file
with the same qualified name under `src/main/java/`.

The annotation processor detects the existing source file, emits a compiler `NOTE`, and skips
generation — your file is compiled instead:

```
Note: Skipping generation of com.example.order.OrderService: a source file with this name already
      exists and will be used as-is. Remove it to let the annotation processor regenerate it.
```

To revert, delete the file from `src/main/java/` and the processor regenerates it on the next build.

> **Keep overrides in sync manually.** Prefab never updates an override file. If the aggregate's API
> changes (new `@Create`, `@Update`, etc.) you must update the override yourself.

Prefab reports hand-written controllers, entities, repositories and migrations that *duplicate* generated code,
but not overrides like this one or other documented extension points; see
[Hand-Written Code Checks](generated-artefacts.md#613-hand-written-code-checks).

For full details, worked examples, and a decision matrix on when to use this approach, see
[Generated Artefacts — §6.11 Overriding a Generated Class](generated-artefacts.md#611-overriding-a-generated-class-escape-hatch).
To take ownership of every generated class at once and remove the annotation processor from the build, run
`mvn prefab:eject` ([§6.19](generated-artefacts.md#619-ejecting-from-code-generation)); it is a one-way operation.

## 8.7 Application-Service Composition

Frontend-specific read DTOs and multi-step use cases can live in handwritten Spring `@Service` adapters that
inject Prefab-generated aggregate services. Use generated services for ordinary aggregate operations and a
`@RepositoryMixin` for a purpose-built batch read; keep presentation DTOs out of aggregate write records and
avoid per-item repository lookups. The [BFF composition decision](../decisions/decision-005%20-%20Backend-for-frontend-composition.md)
records transaction, authorization, tenant, timeout and deployment boundaries. Runnable examples and focused
tests are in `examples/showcase` (`OrderOverview` and its integration test).

This is the escape hatch. The preferred direction is declarative: an aggregate-bound view model
(planned in TASK-326, with reference expansion in TASK-327) will generate the mapper, endpoint and tests so
that no handwritten adapter is needed for common screens. Generated services are
in-process collaborators; a separately deployed BFF must use versioned network contracts and cannot share
their local database transaction. In-process composition also does not grant authorization automatically:
derive identity from the authenticated principal, and explicitly scope custom repository queries for tenant
and row-level access.

## 8.8 Compiler Diagnostics and Failure Handling

The annotation processor never lets an expected problem surface as a raw processor stack trace. Every failure is
classified at the closest boundary that knows its context (the aggregate being generated, or the plugin hook being
called) and reported as a compiler diagnostic through `ErrorReporter`.

| Category | Examples | Reported as |
|----------|----------|-------------|
| Expected input | unsupported field type, type without a database column mapping, invalid `@Computed` or `@Security` use, circular foreign keys, `@AvscInterface` type that cannot be resolved, `@AvscInterface` name that several schema types share | One `ERROR` on the offending element: `[tag] Element: rule violated` + `Suggested fix: ...` |
| Resource | malformed or unreadable AVSC file, existing `db/migration` SQL that Prefab cannot interpret | One `ERROR` that names the file, the cause and the fix |
| Infrastructure | generated file cannot be written (disk full, read-only output directory), migration or `asyncapi.json` cannot be written | One `ERROR` with the I/O cause and a hint to check the output directory |
| Programming / plugin bug | any other `RuntimeException` from Prefab or a plugin | One `ERROR` `[Prefab] Internal error in plugin <FQCN>` (or `the Prefab annotation processor`) with the full cause chain |
| Fatal JVM failure | `OutOfMemoryError`, `StackOverflowError`, `LinkageError`, `AssertionError` | Never caught; javac reports it and stops |

Compilation always fails when an error is reported; there is no success-shaped fallback.

**Independent errors are all reported, consequent errors are suppressed.** Each aggregate, polymorphic aggregate,
view and plugin hook runs behind its own `ProcessingGuard`, so a failure in one aggregate does not hide a failure
in another. The files of an aggregate are buffered while it is generated and are only emitted when all of its layers
succeeded, so a failed aggregate does not trigger a wave of `cannot find symbol` errors from half-generated code.
Identical errors reached through several code paths are reported once.

### Getting detailed evidence for an internal failure

Internal errors show the exception chain but not the stack trace. To get the full stack trace, re-run the
compilation with `-Aprefab.diagnostics.stacktrace=true`:

```xml
<compilerArgs>
    <arg>-Aprefab.diagnostics.stacktrace=true</arg>
</compilerArgs>
```

Include that output when reporting a bug. The cause chain and the failing plugin or component are always printed.

### Obligations for plugin authors

* **Report invalid user input with `PrefabProcessingException`**, not with `IllegalStateException`,
  `IllegalArgumentException` or a manual `Messager` call followed by a return:

  ```java
  throw new PrefabProcessingException(
          element,                       // where the error is shown (null = the aggregate being processed)
          "@MyAnnotation",               // tag in brackets
          "value() must not be empty",   // what is wrong
          "set value() to a topic name", // how to fix it (may be null)
          cause);                        // optional underlying exception
  ```

  The processor turns it into exactly one `ERROR`. Do not also print your own message.
* **Wrap I/O and resource failures** (unreadable files, `IOException` from the `Filer`) in a
  `PrefabProcessingException` with the file name and a corrective action. Never swallow them, never print them to
  `System.err`, and never continue generating output that depends on the failed step.
* **Let programming errors escape.** Do not catch `RuntimeException` to "keep going": the processor reports it as an
  internal error that names your plugin and keeps the cause. Never catch `Error`s.
* **Use `context.guard()`** when you run user-supplied or independent work yourself and want one failure not to stop
  the rest: `context.guard().run("plugin " + getClass().getName(), element, () -> ...)` reports failures with the same
  rules and returns `false` instead of throwing.
* **Write files through `context.fileWriter(...)` / `testFileWriter(...)`**, so that output of a failed aggregate is
  discarded.

## 8.9 Generated Operation Observations

Generated aggregate service operations and each generated event-consumer invocation are wrapped in Micrometer
observations. They are on by default when Micrometer's `ObservationRegistry` is on the compile classpath, which
`prefab-core` guarantees; `-Aprefab.observations.enabled=false` turns them off, and then generated sources have no
Observation API references. Without a handler or meter registry an observation records nothing. See the
[configuration reference](configuration.md#annotation-processor-options) for build configuration.

| Observation name | Low-cardinality tags |
|------------------|----------------------|
| `prefab.service.operation` | `aggregate`, `operation`, `outcome` |
| `prefab.event.consume` | `aggregate`, `event.type`, `topic`, `outcome` |
| `prefab.event.publish` (publishers of `prefab-kafka`, `prefab-pubsub`, `prefab-sns-sqs` and the in-memory bus) | `platform`, `topic`, `event.type`, `outcome` |

`aggregate` is the generated aggregate/service name, `operation` is the generated service method name, and
`event.type` is the fully qualified event type. Consumer `topic` is the actual delivered topic, including for
subscriptions whose topic is resolved at runtime. `outcome` is `success` or `error`; runtime exceptions and errors
are recorded on the observation and rethrown unchanged. Every tag takes its value from the code (aggregate, method,
event type, topic), so the number of tag combinations is bounded by the application's model; ids are never tags.

Generated beans use Spring Boot's `ObservationRegistry`. A `LoggingContextObservationHandler` bean (`prefab-core`)
is one of its handlers: it mirrors `aggregate`, `operation`, `event.type` and `topic` in the SLF4J MDC as
`prefab.aggregate`, `prefab.operation`, `prefab.event` and `prefab.topic` while the observation runs, and restores the
previous values when it stops. Operations that take an `id` also put it on the observation context (not as a tag), and
the handler adds it as `prefab.aggregateId` when `prefab.logging.context.aggregate-id=true`; `prefab.tenant` follows
`prefab.logging.context.tenant=true`. See [logging context](feature-guides.md#logging-context).

Generated observations are opened as the current scope, so what runs inside them, such as an event the operation
publishes, is their child. `prefab.event.publish` uses a `SenderContext` and `prefab.event.consume` a `ReceiverContext`
whose carrier is the headers of the message, so a tracing bridge continues the trace of the publisher in the consumer
(see [distributed tracing across brokers](feature-guides.md#distributed-tracing-across-brokers)). A consumer
that is invoked without a message, or for a message without trace context, starts a new trace.

Applications customize observations through ordinary Spring
`ObservationHandler` and `ObservationFilter` beans; Prefab adds no handler/filter SPI. Message-consumer attempts are
observed per invocation, so broker retries produce distinct observations.

**Security events.** Separate from the observations above, `SecurityEvents` (`@Implementable`, `prefab-core`) records
every request that a generated or hand-written REST endpoint rejects with `400`, `401`, `403`, `404` or `429`, and every
MCP tool call (`toolCall`). The built-in recorder writes a structured log event to the logger `prefab.security.events`
and increments the counter `prefab.security.events` (tags `type`, `aggregate`, `operation`, `outcome`) when a
`MeterRegistry` exists; the principal is a keyed-hash pseudonym and never a tag. Register a `SecurityEvents` bean to
replace it, for example to forward events to a SIEM; the interface takes no token, body or header, so an
implementation cannot record them either. `RequestTargetResolver` (`@Implementable`, provided by `prefab-rest`) maps a
request to its aggregate and operation for requests that the security filter chain rejects before dispatch. See the
[feature guide](feature-guides.md#719-security-and-api-documentation).

---

## 8.10 Serialization Formats

A serialization format has two halves that you ship together, like `prefab-avro` and `prefab-avro-processor`:

| Half | Interface | Where | Found by |
|---|---|---|---|
| Runtime | `be.appify.prefab.core.format.SerializationFormat` | `prefab-core` (interface); format implementation module such as `prefab-avro` | Spring bean, one per class |
| Compile time | `be.appify.prefab.processor.format.SerializationFormatPlugin` | `prefab-annotation-processor` | `ServiceLoader` (a `PrefabPlugin`) |

JSON (`JsonFormat`, `be.appify.prefab.core.format`) and Avro (`AvroFormat`, `be.appify.prefab.avro.format`) are the two
built-in formats and implement the same contract. Transports (Kafka, Pub/Sub, SNS/SQS), Prefab Streams (keys, values
and state) and the in-memory test bus never branch on a format: a new format needs no Streams-specific code.

### Selecting a format

`@Event(format = MyFormat.class)`, or `-Aprefab.events.format=com.example.MyFormat` for the default of a module (see
[the annotation reference](annotation-reference.md#event) for the resolution order). The generated registrar records the
format class, and `EventRegistry` holds one format class per topic.

### The runtime half

| Method | Responsibility |
|---|---|
| `contentType()` | Media type; every transport stamps it as `prefab-content-type` |
| `binary()` | `true` when payloads are binary: text-only transports (SNS bodies) base64-encode them |
| `temporalPrecision()` | The finest `ChronoUnit` of `Instant` and the other temporal values that survives a round trip; `NANOS` (lossless) by default, `MILLIS` for Avro. A `default` method: declare it only when the format loses precision |
| `encode(context)` | Takes an `EncodeContext` (`topic()`, `publication()`, `wire()`) and returns the bytes and *format metadata* (for example a schema id); transports pass the metadata through unchanged as headers, attributes or message attributes. `publication()` is a `TypedEvent` for a generic binding |
| `read(context)` | Returns a `Payload` with the resolved `target()`, the bound `value()` and the `tree()`; `decode` and `decodeTree` are shortcuts. A format whose payload names its own type may resolve another target than the transport hint |
| `encodeKey(context)` / `decodeKey(context)` | Keys of the state stores and global stores of Prefab Streams on Kafka. They take an `EncodeKeyContext` (`topic()`, `key()`, `wire()`) and a `DecodeKeyContext<K>` (`topic()`, `bytes()`, `keyType()`, `wire()`) |
| `prepare(wire)` | Optional fail-fast check when a transport is created |

Every method takes a context record, so Prefab can pass a format more information in a minor release without breaking
your implementation. `Wire` tells the format which transport the payload travels on and carries its client properties. Most formats ignore it;
Avro uses it because Kafka uses the Confluent framing with a schema registry while Pub/Sub and SNS/SQS carry an Avro single-object message (marker, writer schema fingerprint and datum) and mark it with the format metadata entry `prefab-avro-encoding`.

### Transports on the wire

The set of transports is open. `Wire.Transport` is a record identified by a case-insensitive name; Prefab ships
`Wire.Transport.KAFKA`, `PUB_SUB`, `SNS_SQS` and `STATE` (the state stores of the in-process engine). A transport that
Prefab does not ship names its own and needs no change to Prefab:

```java
public final class RabbitTransport {
    public static final Wire.Transport RABBITMQ = Wire.Transport.named("rabbitmq");

    private final Wire wire;

    RabbitTransport(SerializationFormats formats, Map<String, Object> clientProperties) {
        this.wire = Wire.of(RABBITMQ, clientProperties);
        formats.all().forEach(format -> format.prepare(wire));
    }
}
```

Create the `Wire` once, when the transport is constructed, and pass the same instance on every call: a format may
cache its configured codecs per wire. Pick a name that no other transport uses, such as the name of the broker.

A format compares transports with `equals`, never `==`, and treats a transport it does not know like one without
transport-specific framing. `JsonFormat` and `AvroFormat` do exactly that: only Kafka gets the Kafka JSON mapper and the
Confluent framing, every other transport, including yours, gets plain JSON or a bare Avro datum (Pub/Sub and SNS/SQS are the exceptions that Avro knows: they get the single-object message). Avro keys are only
supported on Kafka.

For external Confluent serializers or Kafka Streams serdes, use the stable
`SchemaRegistrySupport.resolve(commonProperties, scopedProperties)` API from `prefab-avro`, rather than interpreting
Prefab's mock-registry flag yourself. It preserves unrelated options, enforces the test-only mock policy and returns
a new map. The [configuration contract](configuration.md#external-confluent-serializers-and-kafka-streams-serdes)
documents precedence, dependencies and the shared mock scope.

Transports keep type identity (`prefab-event-type`, the `type` header or attribute), version headers and generic
binding identity. Event migrations (`@EventMigration`) run on `tree()`, so they work for every format with no extra code.
Register the format as a bean; a bean of an existing format class replaces the built-in one:

```java
@Bean
KeyValueTextFormat keyValueTextFormat() {
    return new KeyValueTextFormat(false);
}
```

### The compile-time half

```java
public class KeyValueFormatPlugin implements SerializationFormatPlugin {
    @Override
    public Class<? extends SerializationFormat> formatType() {
        return KeyValueTextFormat.class;
    }
}
```

A format that loses temporal precision also overrides `temporalPrecision()` in the plugin, with the same unit as the runtime
format (the processor cannot instantiate the runtime format, so `AvroPlugin` returns the `AvroFormat.TEMPORAL_PRECISION`
constant). Generated Object Mothers truncate the values they create to it and generated conformance tests compare at
exactly that precision. A plugin that does not override it is treated as lossless, and its conformance tests compare
temporal values with `equals`.

Register it in `META-INF/services/be.appify.prefab.processor.PrefabPlugin` and put the module on the annotation
processor path. A format class without a plugin is a compile error that names the module to add. The plugin generates
the schemas, converters and registrars the format needs for the events that resolve to it, in
`writeAdditionalFiles` like any other plugin, using `EventFormats.uses(element, MyFormat.class, context)` to select them.
`customType(type)` describes how a `@CustomType` is represented by that format. It supplies the schema and value
conversion behavior needed by generated serializers and deserializers.

### Worked example

[`KeyValueTextFormat`](../../core/src/test/java/be/appify/prefab/core/format/KeyValueTextFormat.java) is a test-only format
that writes one `name=value` line per record component. It is a complete runtime half in about a hundred lines, and
[`CustomFormatTransportTest`](../../core/src/test/java/be/appify/prefab/core/format/CustomFormatTransportTest.java) shows
that the same format round-trips on Kafka, Pub/Sub and SNS/SQS, is migrated from an older version, gets its content type
and metadata stamped on every transport, and is base64-encoded on SNS when `binary()` is `true`.

### Streams, state and the test harness

* Prefab Streams writes and reads the values of source and sink topics with the format of the topic, on the Kafka
  backend and on the in-process engine (see [Prefab Streams](feature-guides.md#keys-values-and-state-serialization-formats)).
* State is JSON unless the state type declares `@StreamState(format = MyFormat.class)`. Stores carry no transport
  metadata: the format receives an empty `metadata` map, the known state type as `target()` and, on the engine's
  Postgres and MongoDB stores, `Wire.state()`. The plugin of a format that cannot decode that way returns
  `requiresMetadata() == true`, and the processor then rejects `@StreamState` with it. A plugin that generates
  artefacts for the events of its format also generates them for the `@StreamState` types of that format, selected with
  `StreamStateFormats.uses(element, MyFormat.class, context)`. `PrefabContext.streamStateElementsFromCurrentCompilation()`
  lists them.
* The in-memory test bus uses the same transport encoders as production, so a format that is a bean of the test
  application works there. `KafkaTopologyTestHarness` also loads formats from
  `META-INF/services/be.appify.prefab.core.format.SerializationFormat` (public class, no-argument constructor).
* [`TextRecordFormat`](../../streams-engine/src/test/java/be/appify/prefab/streams/testformat/TextRecordFormat.java) is the
  test-only format that proves it: `CustomFormatTopologyTest` runs a topology with source and sink values and a
  `@StreamState` store on both backends, and `FormatStreamStateTest` stores state in it through the engine codec.

### Rules

* The class names `JsonFormat` and `AvroFormat` and the `SerializationFormat` interface are stable contracts
  ([decision-015](../decisions/decision-015%20-%20Pluggable-serialization-format-contract.md)). `JsonFormat` and
  `AvroFormat` are final: register your own `SerializationFormat` instead of extending one.
* `SerializationFormatPlugin` and the rest of the processor's `format` package are internal (`@PrefabInternal`), not
  part of the plugin API (§8.13), so an external format plugin must be built against the exact Prefab version it runs
  with. Promoting the package to the plugin API later is a compatible addition.
* Settings that only one format needs go on that format's own annotation, never on `@Event`.
* Avro runtime support lives in `prefab-avro` (package `be.appify.prefab.avro.format`); add that module to application
  dependencies and keep `prefab-avro-processor` on the annotation-processor path (TASK-423).

---

## 8.11 Frontends and the Operation Model

*Plugin API (decision-009, decision-016): stable and checked for binary compatibility, see §8.13.*

A frontend is a module that generates adapters (HTTP controllers, MCP tools, GraphQL fields, screens) on top of the
generated application layer. The generated `<Aggregate>Service` and `<View>Service` are the contract: a frontend never
generates or changes service methods, request records or query objects, and never calls another frontend's generated
code.

### The operation model

The processor derives the operations of each aggregate and view once and hands every frontend the same immutable,
sealed model (`be.appify.prefab.processor.operation`): `AggregateOperations.of(AggregateManifest)`,
`AggregateOperations.of(PolymorphicAggregateManifest)`, `ViewOperations.ofView(...)` and `ViewOperations.ofCommands(...)`.
Each `Operation` states:

| Element | Content |
|---|---|
| Kind | `Create`, `AsyncCreate`, `Update`, `AsyncUpdate`, `Delete`, `GetById`, `GetList`, `Download`, `Streaming` (pull or push), `Autocomplete`, `ViewQuery`, `ViewCommand` |
| Service binding | `service()`: the service method and its parameters by role (`ID`, `PARENT_ID`, `KEY`, `REQUEST`, `QUERY`, `PAGE`, `FILTER`, `PRINCIPAL`) |
| Input | `input()`: the generated request record or query type with field types, validation constraints, `@Doc` and `@Example` |
| Result | `result()`: id, aggregate, view, page, binary, stream, autocomplete, accepted or none; `optional()` means empty is "not found"; result fields come from `responseFields()` (so `@Omit` fields never reach a frontend) plus `@Computed` values |
| Access | `access()`: the rule from `@Security` |
| Exposure | `exposure()` (resolved `PUBLIC` / `INTERNAL`) and `frontends()` declared on the operation; `AggregateOperations.frontends()` for the aggregate |
| Context | parent, tenant field, polymorphic subtypes, list filters and default sort |

The model carries no HTTP method or path. REST-only attributes (`method`, `path`) stay on the operation annotations
and are read, through `Operation.source()`, only by the REST frontend (`RestEndpoints`). A frontend puts its own
protocol options on annotations in its own module, never in `prefab-core`.

### The `FrontendPlugin` hook

Implement `be.appify.prefab.processor.frontend.FrontendPlugin` (a `PrefabPlugin`) and register it like any plugin:

| Method | Purpose |
|---|---|
| `id()` | The id applications use in `frontends = ...` and `-Aprefab.frontend.<id>.default` |
| `defaultPolicy()` | `ALL_PUBLIC` (default) or `EXPLICIT`; applications can override it with the compiler option |
| `writeFrontend(AggregateOperations, List<Operation>)` | Generate the adapter of one aggregate; called only with the operations this frontend exposes, and only when there is at least one |
| `writeFrontend(ViewOperations, List<Operation>)` | Same for a view or `ViewCommands` type |
| `writeTestSupport(AggregateOperations, List<Operation>)` | Generate test support (a test client) right after `writeFrontend` |
| `checkHandWrittenTypes(List<TypeElement>, List<ExposedOperations>)` | Check original source types against this frontend's exposed adapters; called by `HandWrittenCodePlugin` for aggregates enabled for that plugin |
| `writeConformanceTests(List<ExposedOperations>)` | Generate frontend conformance tests for aggregates enabled for `ConformanceTestPlugin` and not opted out with `conformanceTest = false`, in its output-target scope |
| `agentContextSection(List<ExposedOperations>)` | The frontend's section of the agent context ("REST endpoints", "MCP tools", ...) |
| `routes(List<ExposedOperations>)` | The method and path (`ExposedRoute`) at which the frontend makes each operation reachable, listed in the security report |

`Frontends.of(context)` (or `PrefabContext.frontends()`) answers which operations a frontend exposes (selection rules
in the [annotation reference](annotation-reference.md#frontend-selection)). Every frontend must enforce `Access` from the
model and map the service's error vocabulary to its protocol. The check hooks receive regular and polymorphic
aggregates with only the operations selected for that frontend. The handwritten and conformance plugin switches and
their per-aggregate `@Generate` overrides control these hooks.

The built-in REST operation plugins (`CreatePlugin`, ...) honour the same selection when they generate controllers
and test clients; `RestFrontendPlugin` declares the id and contributes the REST agent context section.

---

## 8.12 Thymeleaf Page, Fragment and Widget Overrides

The generated screen controller selects a stable page name from the fully qualified aggregate or view name and
screen kind. Application templates live under `src/main/resources/templates/prefab/`; selected-theme templates
live under `META-INF/prefab/themes/<id>/templates/prefab/`. Resolution is explicit: application, selected theme,
then the shared Prefab defaults. A whole-page override is
`screens/<type>/<kind>.html`. The generic landing and error pages remain at `screens/landing.html` and
`screens/error.html`. `TemplateEjector` copies one built-in list, detail, form or confirm page into its type-specific
path and refuses to replace an existing file.

Shared pages expose these replaceable named slots:

| Kind | Slots |
|---|---|
| `list` | `heading`, `filters`, `table`, `pagination` |
| `detail` | `heading`, `actions`, `fields`, `children` |
| `form` | `heading`, `errors`, `fields`, `actions` |
| `confirm` | `heading`, `message`, `actions` |

Place a slot at `fragments/screens/<type>/<kind>/<slot>.html`; it must define the matching fragment name and keep the
same arguments as the built-in slot. For example, the detail heading is `heading(title)`.

Display widgets define `value(field)` at either `widgets/fields/<type>/<field-path>.html` or
`widgets/types/<fully.qualified.JavaType>.html`. Form input widgets define `input(field)` under the corresponding
`inputs/fields/` or `inputs/types/` path, keeping display and input templates independent. Nested field paths use
dot separators and collection elements use `[]`, for example `address.city` and `locations[].latitude`. Within
each layer the field-specific path wins; then resolution proceeds to the next layer. Missing overrides continue to
use Prefab's normal widget.

Generated controllers implement `ScreenTemplateProvider` and publish a `ScreenTemplateManifest` of screen kinds,
response fields, request fields and raw Java types. Startup scans application and selected-theme overrides against
those manifests. Unknown screen kinds, removed fragments or fields, and Java types no longer present fail with an
`IllegalStateException` that names the stale template paths. Keep override filenames in sync when the generated
screen contract changes; new fields otherwise keep using the shared default.

---

## 8.13 Compatibility Tiers

Every public type of a published Prefab runtime artifact and of the annotation processor belongs to exactly one tier
(decision-020). The tier is
marked in the code with an annotation from `be.appify.prefab.core.api`, so you and your tools can tell from the type
itself whether you may depend on it. The Javadoc of each artifact shows the marker on its packages and types. How records and enums may evolve, the platform
baseline, wire and storage contracts and the build tooling names are in the [Compatibility Policy](compatibility.md).

| Marker | Tier | Who may use it | Compatibility |
|--------|------|----------------|---------------|
| `@PrefabApi` | API | Application code: annotations, value types, SPIs you implement, customizers, exceptions you catch | Semantic versioning. A breaking change happens only in a major release, after a deprecation cycle |
| `@GeneratedCodeSupport` | Generated-code support | Only code generated by the matching processor version | May change in any minor release. Use one version for all Prefab artifacts (the BOM); the runtime refuses to start next to code generated by another version ([Generated Artefacts, 6.17](generated-artefacts.md#617-generated-code-version-marker)) |
| `@Incubating` | Incubating | Application code, for capabilities whose shape is still settling | May change in any minor release, with a changelog entry |
| `@PrefabInternal` | Internal | Prefab itself | No promise |

For 1.0 the incubating tier applies to the Thymeleaf frontend only: `prefab-thymeleaf`, its processor plugin, the
generated screens, templates and theme contract, and `@ScreenField`, which configures those screens although it sits
in `be.appify.prefab.core.annotations`. Prefab Streams and all other runtime modules are API.

**How a tier is resolved.** The marker on the type wins, then the marker on an enclosing type, then the marker on the
package (`package-info.java`). A type in a package named `internal` is internal. A public type without any marker is
internal: do not depend on it, even if your IDE offers it. Package markers do not apply to subpackages.

**Implementable and call-only types.** An API interface or abstract class says whether you may implement or extend it.
Each carries exactly one of two markers from `be.appify.prefab.core.api`:

| Marker | Meaning | What a minor release may add to it |
|--------|---------|------------------------------------|
| `@Implementable` | An SPI, customizer or callback you implement (`TenantContextProvider`, `AuditContextProvider`, `Migration`, `EventRegistryCustomizer`, `HttpSecurityCustomizer`, `SerializationFormat`, `StreamProcessor`, `PrefabPlugin`, `FrontendPlugin`, ...) | Only `default` methods (and static methods), so your implementation keeps compiling |
| `@CallOnly` | Prefab implements it and you call it (`Store`, `ReadableStore`, `GlobalStore`, `PrefabStream`, `PrefabGroupedStream`, `PrefabStreams`, `StreamProcessorContext`, `TopologyTestHarness`, `TopologySession`, `BinaryUpload`, `Operation`, ...) | Abstract methods as well |

Do not implement or extend a `@CallOnly` type, not even in a test double or a decorator: the next minor release may add an
abstract method and your class stops compiling. Inject or call the real thing (the in-memory test support of
`prefab-test` and the `TopologyTestHarness` exist for tests), or wrap it in your own type that holds a reference to it.
A marker interface that you add to your own class (`Key`, `Keyed`, `ViewCommands`) is `@Implementable`.
The Javadoc of an API type shows the marker. A public API interface or abstract class without one of the two is a build
failure, so the answer is always on the type itself.

**What the build enforces.** An architecture test over all runtime artifacts fails when

- a public type has no tier (by package or by type),
- an API interface or abstract class is not classified as `@Implementable` or `@CallOnly`, or either marker sits on
  anything else,
- a concrete API class other than an exception can be subclassed (it is not `final` and has a public or protected
  constructor),
- an API or incubating signature (a public or protected member, a supertype, a thrown type) exposes a type that
  application code may not use, or a generated-code support signature exposes an internal type, and
- an example application, a benchmark task, a recipe or the agent cheat sheet refers to a type that is neither API nor
  incubating.

**What you can rely on.** Application code that compiles against API types only keeps compiling and working across
minor releases. The build compares the API tier of the runtime artifacts and of the annotation processor with the
previous release and fails on a binary-incompatible change (see "Binary compatibility" below).

### The plugin API

`prefab-annotation-processor` follows the same tiers. A `PrefabPlugin` is compiled against the types below; they are
marked `@PrefabApi` and follow semantic versioning like the annotations (decision-009):

| Area | API types and members |
|---|---|
| Hooks | `PrefabPlugin`: every hook, `order()`, `DEFAULT_ORDER` and `EXECUTION_ORDER`, and the member-conflict rule of "Plugin order and member conflicts" (§8.1) |
| Context | `PrefabContext`: `processingEnvironment()`, `roundEnvironment()`, `logError`, `logNote`, `guard()`, `frontends()`, `requestParameterBuilder()`, the event discovery methods (`eventElements`, `eventElementsIncludingConsumedDependencies`, `eventElementsFromCurrentCompilation`, `streamStateElementsFromCurrentCompilation`, `avscElementsFromCurrentCompilation`, `isFromCurrentCompilation`) and `EventScope` |
| Manifests | The read accessors of `ClassManifest`, `AggregateManifest`, `PolymorphicAggregateManifest`, `TypeManifest`, `VariableManifest` and `AnnotationManifest` |
| Supporting types | `DataType` (§8.1 `dataTypeOf`), `RequestParameterBuilder`, `ProcessingGuard` and `PrefabProcessingException` (§8.8) |
| Frontends | `FrontendPlugin`, `Frontends`, `FrontendSelection`, `FrontendPolicy`, `ExposedOperations` and the operation model in `be.appify.prefab.processor.operation` (§8.11) |

Everything else that is `public` in the processor is internal and marked `@PrefabInternal`: the `*Writer` and
`*Support` classes, `PrefabConfiguration`, `FileOutput`, the `format` package, the built-in plugins and the other
members of `PrefabContext` (its constructors, `plugins()`, `configuration()`, `isPluginEnabledFor`,
`getOutputTargetFor`, `withPluginOutputTarget`, `withOutputTarget`, `deferEventHandler` and similar). Packages are not
moved yet; the marker, not the package, tells the tier. A type that is not in the table is not a contract: copy it into
your plugin or ask for it to be promoted. Promoting a type to API is a compatible change; demoting one is not.

**The compatibility promise.** Within a major version a plugin that implements the API hooks and calls only API
members keeps compiling and running, without a rebuild, against every minor and patch release. Prefab adds hooks
only as `default` methods with a no-op body, and never changes the meaning of an existing one. Two things are part of
the promise that are easy to miss:

- **JavaPoet.** The plugin API exposes `com.palantir.javapoet` types (`TypeSpec.Builder`, `ParameterSpec`,
  `CodeBlock`, `TypeName`). The JavaPoet major version is therefore part of the contract: a minor release never changes
  it, and a major release that does says so in the changelog. Use the JavaPoet that comes with
  `prefab-annotation-processor` instead of declaring your own version.
- **The javac API.** `ProcessingEnvironment` and the other `javax.lang.model` types in the API come from the JDK, not
  from Prefab; the promise covers how Prefab hands them to a plugin, not the JDK types themselves.

Internal types can change in any release, so a plugin that uses one has to pin the exact Prefab version
(decision-009, "Limits"). Prefab's own plugin modules (`prefab-kafka`, `prefab-pubsub`, `prefab-sns-sqs`,
`prefab-avro-processor`) are versioned together with the processor and still use a few internal types; the
architecture test lists each of these exceptions with its reason.

### Binary compatibility

The build runs `japicmp` in the `verify` phase of every module that has API types: `prefab-annotation-processor` and
the runtime artifacts `prefab-core`, `prefab-test`, `prefab-streams`, `prefab-streams-engine`, `prefab-streams-kafka`,
`prefab-security` and `prefab-avro`. It compares the API tier with the newest release before the current version, and
fails on a binary-incompatible change: a removed type or member, a changed signature or return type, a narrowed
visibility, a removed supertype and so on. A source-only change (a new default method, a new type) does not fail.
Generated-code support, incubating and internal types never do. A module whose baseline cannot be resolved fails the
build, so a lost baseline is never skipped silently. A module that is published for the first time sets
`<ignoreMissingOldVersion>true</ignoreMissingOldVersion>` in its own `japicmp-maven-plugin` configuration until its
first release exists, and removes the override afterwards.

Each module selects its API tier in its own `japicmp-maven-plugin` configuration:

- **The processor** selects by marker: `<include>@be.appify.prefab.core.api.PrefabApi</include>` and
  `<exclude>@be.appify.prefab.core.api.PrefabInternal</exclude>`, which also leaves out internal members of API types.
  Every plugin API type carries `@PrefabApi` itself (or on its directly enclosing type), because that is all japicmp
  looks at; `PluginApiBoundaryTest` checks it.
- **The runtime artifacts** select by name, because most of their API is marked on the package. japicmp applies a
  marker it finds on a `package-info` to all subpackages and lets an exclude win over a marker on the type, so marker
  filters would drop, for example, `be.appify.prefab.test.asserts` (API) because `be.appify.prefab.test` is internal.
  The configuration therefore lists an `<include>` for each `@PrefabApi` package (exactly that package:
  `includeExclusively`), an `<include>` for each `@PrefabApi` type in another package, and an `<exclude>` for each type
  of another tier in an API package (and `Type#member(...)` for a member marked `@PrefabInternal`).
  `RuntimeApiCompatibilityTest` (`api-boundary`) evaluates that filter with japicmp's own filter classes and fails when
  it compares a type that is not API, misses an API type, or when a module with API types has no check (and a module
  without one has it: an empty filter compares everything). When you mark a package or type `@PrefabApi`, add it to the
  module's list; the test names what is missing.

The first comparison of the processor that counts is the one against the first release that carries the markers; the
name-based filter of the runtime artifacts already compares the releases before that.

When a break is intended (a major release, or a deprecation that finally ends):

1. Make the change and list the entry under **Breaking Changes** in `CHANGELOG.md`, ending with `Recipe: <name>` or
   `Not automated: <reason>`.
2. Acknowledge it in the `excludes` of the module's `japicmp-maven-plugin` configuration, under "Acknowledged breaks",
   with a comment naming the changelog entry and the member or type that changed:
   `<exclude>be.appify.prefab.processor.PrefabPlugin#oldHook()</exclude>`
   (`<exclude>be.appify.prefab.core.annotations.rest.Create</exclude>` for a type). Remove the entry again once the
   release that contains the break is the baseline.
3. Never acknowledge a break to make the build pass. If the change is not intended, restore the member or add the new
   one next to it and deprecate the old one.

To skip the check on a machine without network access, use `-Djapicmp.skip=true`. CI never does.

The comparison needs the previous release from Maven Central. `api-boundary` is the other half of the check:
`ApiBoundaryTest` and `PluginApiBoundaryTest` fail when a public type has no tier, when an API signature exposes a type
its callers may not use, and when a plugin module of Prefab starts to depend on one more internal type.
