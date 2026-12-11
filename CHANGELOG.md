# Changelog

All notable Prefab changes are recorded here. Entries are grouped by release and distinguish breaking changes,
new features, and bug fixes. Use `- None.` when a category has no changes so each release states that explicitly.

## Upgrading

**Run the OpenRewrite recipe first**, then read the sections below for what it left. From the previous minor
version, in the application's project directory:

```bash
mvn org.openrewrite.maven:rewrite-maven-plugin:run \
  -Drewrite.recipeArtifactCoordinates=be.appify.prefab:prefab-rewrite:RELEASE_VERSION \
  -Drewrite.activeRecipes=be.appify.prefab.rewrite.UpgradePrefab
```

Review the diff, build, and fix what remains by hand. [Upgrading Prefab](backlog/docs/upgrading.md) lists the
steps and what the recipe covers. To keep the recipe complete, every entry under **Breaking Changes** and
**Deprecations** ends with `Recipe: \`<recipe name>\`` (a recipe in `prefab-rewrite`) or `Not automated: <reason>`;
`release.sh` refuses a release whose entries lack one. Do not follow the changelog by hand before the recipe has run.

## Versioning policy

Prefab follows [Semantic Versioning 2.0.0](https://semver.org/):

- **MAJOR** versions may remove or change public annotations, generated artefacts, extension points, or behavior
  incompatibly. Deprecate the old contract in a minor release and retain it for at least one minor-version cycle
  before removing or changing it in a major release. Document the deprecation and migration path.
- **MINOR** versions add backwards-compatible public capabilities and may deprecate existing contracts. Each
  deprecation is listed under **Deprecations** with its replacement. A minor release adds only `default` methods to an
  API interface or abstract class marked `@Implementable`, which applications may implement. It may also add abstract
  methods to one marked `@CallOnly`, which only Prefab implements and applications call.
- **PATCH** versions contain backwards-compatible bug fixes and internal changes.

The [Compatibility Policy](backlog/docs/compatibility.md) states what these rules cover beyond annotated API types:

- **Records:** a minor release may add a component and keeps the previous constructor. Record deconstruction patterns
  over Prefab records are not covered.
- **Enums:** a minor release may add constants. Exhaustive `switch`es without `default` over Prefab enums are not
  covered.
- **Platform baseline:** 1.x stays on Java 21 or newer, Spring Boot 4.x, Jackson 3 and the Spring Data of Spring
  Boot 4.x. A minor release does not raise a major version of these or of JavaPoet.
- **Wire and storage contracts:** message header names, event type identity on the wire, the polymorphic
  discriminator, stream state encoding and generated table, column and index names do not change in a minor release,
  so an unchanged model generates no new migration after a minor upgrade.
- **Build tooling and configuration:** the `prefab-maven-plugin` goal `install-agent-guidance` and its `prefab.agent.*`
  properties, the recipe `be.appify.prefab.rewrite.UpgradePrefab`, `-Aprefab.*` processor options and `prefab.*`
  configuration properties are stable.

## 1.1.0

### Breaking Changes

- None.

### Deprecations

- Generated REST endpoints without a security filter chain only log a startup warning (TASK-516). Without `prefab-security` (or another `SecurityFilterChain`) every endpoint is anonymously reachable; `prefab-rest` now warns once and names the fix. Set `prefab.security.require-authentication=true` to fail the startup instead, which becomes the default in 2.0, and `prefab.security.public-api=true` for an API that is public on purpose or secured outside the application. Not automated: whether an API is public on purpose cannot be inferred from source.
- The JWT resource server of `prefab-security` accepts tokens that the identity provider issued for other applications when no audience is configured (TASK-517). Signature, expiry and issuer are validated, the audience is not, so a token for another application of the same identity provider is accepted. `prefab-security` now warns once at startup; set `spring.security.oauth2.resourceserver.jwt.audiences` to your application's audience, or `prefab.security.require-audience=true` to fail the startup without one, which becomes the default in 2.0. Not automated: the audience of an application is a value of its identity provider that no source rewrite can know.

### New Features

- Warn at startup, or fail in strict mode, when REST endpoints have no `SecurityFilterChain` (TASK-516): `prefab.security.require-authentication` and `prefab.security.public-api`, documented in the [configuration reference](backlog/docs/configuration.md#application-properties). The benchmark template runs in strict mode.
- Warn at startup, or fail in strict mode, when the JWT resource server does not validate the audience of access tokens (TASK-517): `prefab.security.require-audience`, documented in the [configuration reference](backlog/docs/configuration.md#application-properties). The showcase's `production` profile and the benchmark security tasks configure an audience.

### Bug Fixes

- None.

## 1.0.0

### Breaking Changes

- Prefab generates only the applicable event conformance class, based on Spring Boot configuration visible at compile time. Clean and rebuild to remove the previously disabled class. Not automated: the choice depends on which application the compiler can see.
- `prefab-security` no longer treats every `SecurityFilterChain` bean as a full replacement for its default API chain. Name a full replacement `rootSecurityFilterChain`; existing replacements named `securityFilterChain` still work. Use distinct names for supplemental path-scoped chains. Not automated: a bean's intended role cannot be reliably inferred from source.
- `DomainEventDispatcher.publish(Object, String...)` is removed; `GenericKafkaProducer`, `GenericPubSubPublisher` and `GenericSnsPublisher` only declare `dispatch(Object, String...)`, which `publish` was a default method of. Call `dispatch` instead. `publish` skipped an event whose type the dispatcher could not handle (`canDispatch` was false); `dispatch` does not check, so test `canDispatch` first where that mattered, or publish through a bound `EventPublisher<E>`. Recipe: `be.appify.prefab.rewrite.MigrateDomainEventDispatcher`
- `SerializationFormat.encode`, `encodeKey` and `decodeKey` take a parameter object, like `read(DecodeContext)`:
  `encode(EncodeContext)`, `encodeKey(EncodeKeyContext)` and `decodeKey(DecodeKeyContext<K>)` replace
  `encode(String topic, Object publication, Wire wire)`, `encodeKey(String topic, Object key, Wire wire)` and
  `decodeKey(String topic, byte[] bytes, Class<K> keyType, Wire wire)`. Prefab can now pass a format more information
  (the generic event binding, headers) as a record component instead of a parallel method for all of 1.x.
  `SerializationFormats.encode` takes an `EncodeContext` too. Only custom formats are affected; `JsonFormat` and
  `AvroFormat` are updated. Not automated: a custom format is application-specific; change the three signatures and
  read `context.topic()`, `context.publication()` (or `key()`, `bytes()`, `keyType()`) and `context.wire()`.
- `EventConsumer`, `CapturingDomainEventPublisher` and `PublishedEventsExtension` in `prefab-test` are now `final`
  (`InMemoryEventBus`, new in this release, is final too); they were never designed for subclassing. Not automated:
  a subclass needs an application-specific replacement, so compose the class (hold it in a field) instead of extending it.
- Pub/Sub subscriptions and SQS queues of generated consumers contain the application name: `{application}-{handler}-on-{event}[-{topic}]`, and `{application}-prefab-{digest}` (or `prefab-{digest}` when the name would exceed 80 characters) for generic events. Two services in one GCP project or AWS account that handled the same event with a handler of the same name used to share one subscription or queue and consume only part of the messages. The new resources are created on startup and only receive messages published after that; start the new version next to the old one (handlers must be idempotent), stop the old version when its old subscriptions or queues are drained, then delete them. Not automated: broker resources.
- `Binary` holds its content as `BinaryContent` instead of a `java.io.File`: `binary.data()` returns `BinaryContent` (`size()`, `openStream()`, `bytes()`), and `Binary.of(name, contentType, bytes)` and `Binary.of(name, contentType, path)` replace the constructor that took a file. Uploads and database reads keep the content in memory, so Prefab no longer writes temporary files (each read of a `Binary` used to leave one behind). The JSON form of a `Binary`, for example in a generated response, is `{name, contentType, size}` instead of carrying a server file path in `data`. The database columns and MongoDB fields are unchanged. Recipe: `be.appify.prefab.rewrite.MigrateBinaryContent`
- `TenantContextProvider.currentTenantId()` returns `Optional<String>` instead of a nullable `String`; return `Optional.empty()` to disable tenant filtering. `core.util.Objects` (`mapIfNotNull`, unused) is removed. Generated services use the new contract. Not automated: implementations are application-specific; change the return type and wrap the tenant in `Optional.ofNullable`.
- Remove `@Event.serialization` and its `Event.Serialization` enum; use `@Event(format = JsonFormat.class)` or `@Event(format = AvroFormat.class)`. Recipe: `be.appify.prefab.rewrite.MigrateEventSerialization`
- Remove `PublishesEvents` and publication through `DomainEventPublisher`: publish through an `EventPublisher<E>` bound once per event type (`EventPublisher.bind(E.class)`). `EventPublisher.publish` throws `IllegalStateException` when no publisher is registered, where `publishEvent` did nothing. Recipe: `be.appify.prefab.rewrite.MigrateEventPublishing`
- Remove the remaining deprecated APIs before 1.0: replace direct `DomainEventDispatcher` publication with a bound `EventPublisher`; use `PublishedEventsExtension` to install a `CapturingDomainEventPublisher`, which no longer extends the internal publisher bridge; use `InMemoryEventBus` directly rather than as a `DomainEventDispatcher`; pass a `SerializationFormat` class to `EventRegistry.register` instead of the removed enum and `EventRegistry.formatOf`; configure custom Avro types through `SerializationFormatPlugin.customType`; remove `Key` registration/parsing helpers; replace `PostgresTestEnvironmentPostProcessor` registration with `PostgresTestAutoConfiguration`. Aggregate `@Update` methods must return the aggregate; void and other return types are compile-time errors, and the obsolete `stateful` component is removed from `UpdateBinding` and `UpdateManifest`. Not automated: adapting dispatcher publication, custom type plugins, updates and test-harness usage requires application-specific edits.
- Processor logic and constraint validators leave the annotation packages of `prefab-core`: `EventHandlerConfig.Util` becomes `be.appify.prefab.processor.event.EventHandlerConfigs` (`prefab-annotation-processor`), `AvscFiles` becomes `be.appify.prefab.avro.processor.AvscFiles` (`prefab-avro-processor`), and `ContentTypeValidator` and `FileSizeValidator` move to the internal package `be.appify.prefab.core.internal.validation`. `@ContentType` and `@FileSize` are unchanged. `EventHandlerConfig.autoOffsetReset` stays and is documented as honoured by Kafka only. Not automated: these types were only meant for Prefab's own processor plugins and validation; code that used them must reference the new locations by hand.
- `PubSubUtil` and `SqsUtil` no longer expose the bulk-destructive test helpers `deleteAllTopics()`, `deleteAllSubscriptions()`, `deleteSubscription(String)`, `deleteAllQueues()` and `resetSubscriptions()`, so no application bean can delete topics, queues or subscriptions by mistake. `prefab-test` now performs this cleanup through `PubSubTestCleaner` and `SnsTestCleaner`, with unchanged test isolation. Not automated: the removed methods were only meant for `prefab-test`; applications that called them must delete the infrastructure through the Pub/Sub or AWS client instead.
- REST generation is now provided by the optional `prefab-rest` module. Applications that generate REST endpoints must add
  `prefab-rest` as an application dependency and keep it on the annotation-processor path; applications that omit it
  generate application services without REST controllers. `prefab-core` no longer supplies the Spring MVC, actuator or
  REST error-handling starter dependencies transitively; applications that use those APIs directly must declare them.
  See the operation and service-key migrations below for source changes. Not automated: adding the frontend is an
  application dependency choice.
- Frontend-neutral operation annotations move from `be.appify.prefab.core.annotations.rest` to
  `be.appify.prefab.core.annotations.operation`. REST `method` and `path` attributes move to repeatable
  `@RestEndpoint(operation = ..., method = ..., path = ...)` annotations in `core.annotations.rest`.
  Recipe: `be.appify.prefab.rewrite.MigrateOperationAnnotations`
- Generated delete services now throw `NotFoundException` when the aggregate is absent instead of silently succeeding.
  Not automated: applications relying on idempotent deletion should handle `NotFoundException` at their application boundary.
- Exposed polymorphic create or update variants sharing one REST endpoint must use the same security rule.
  Not automated: selecting authorization rules or separate routes requires an application-specific decision.
- Exposed bodyless polymorphic create or update variants cannot share a REST endpoint; assign distinct
  `@RestEndpoint` routes. Not automated: the desired routes depend on the application.
- Exposed polymorphic updates with different names cannot share a REST endpoint. Not automated: the desired routes
  depend on the application.
- Shared create/update composition and polymorphic request unions are now declared explicitly, independent of REST
  routes. Compatible nested subtype routes are migrated where the relationship is unambiguous. Recipe:
  `be.appify.prefab.rewrite.MigrateCreateOrUpdate` and `be.appify.prefab.rewrite.MigrateRequestGroups`; unresolved,
  ambiguous, or external subtype declarations require manual migration.
- Route-derived shared service arguments of polymorphic, grouped and paired operations now require explicit
  `@ServiceKey` parameters (upsert lookup keys use `@CreateOrUpdate`). A `String` parameter of a standalone
  `@Create` or `@Update` that is named like a placeholder of its `@RestEndpoint` path is a service key without the
  annotation. The migration marks cases that require application-specific review.
  Recipe: `be.appify.prefab.rewrite.MigrateServiceKeys`
- Shared request records retain runtime `@Doc` and `@Example` instead of generated Swagger `@Schema` annotations.
  The REST frontend supplies their description and example to SpringDoc. Not automated: reflection or other schema
  tooling that reads Swagger annotations directly from generated requests must interpret Prefab annotations instead.
- Grouped polymorphic REST requests carrying binary uploads must use multipart; JSON for a file-bearing variant now
  returns 415 instead of silently discarding the upload. Not automated: clients must send a file and cannot be migrated
  safely from source metadata alone.
- Remove the unused `prefab-terraform` artifact and compile-time GCP generator. This owner-approved removal needs no migration or deprecation; no replacement provider is included. Not automated: there is no replacement to migrate to; remove the dependency.
- Avro runtime support is now optional and lives in `prefab-avro`; applications using `AvroFormat` must add
  `prefab-avro` as a compile and runtime dependency and keep `prefab-avro-processor` on the annotation-processor path.
  The `AvroFormat` class name and package are unchanged. Not automated: adding a dependency to the application's
  `pom.xml` is a choice (only applications that use Avro need it); no source changes are required.
- The generated `{Aggregate}SseRegistry` (package `...infrastructure.http`) is replaced by the transport-neutral `{Aggregate}StreamPublisher` (package `...application`); several clients can now watch the same aggregate. Recipe: `be.appify.prefab.rewrite.MigrateSseRegistry` renames the type; calls to the registry's methods (`findById`, `register`) have no equivalent and need a hand edit.
- `prefab-kafka`, `prefab-pubsub`, `prefab-sns-sqs`, `prefab-async-api` and `prefab-thymeleaf` no longer bring `prefab-annotation-processor`, `prefab-avro-processor` or `compile-testing` onto an application's compile and runtime classpath; the processors are `provided` and `compile-testing` is test-scoped, so JavaPoet, JSqlParser, JavaLite, Guava, Truth and JUnit 4 no longer ship with messaging applications. The showcase and its variants fail the build through the Maven Enforcer `bannedDependencies` rule when one returns. Not automated: adding a dependency to the application's `pom.xml` is a choice, and an application that followed the documented setup already declares `prefab-annotation-processor` with `provided` scope; add it (and `prefab-avro-processor` for Avro) if the build misses them.
- `Double` and `Float` fields are now generated as `DOUBLE PRECISION` and `REAL` columns instead of `DECIMAL (19, 4)`, and a generated create or update request rejects a `BigDecimal` or `BigInteger` with more digits than its column holds (`DECIMAL (19, 4)` unless `@Decimal` says otherwise) with `400 Bad Request`, where the database used to round it silently. The next compilation of an existing application generates an `ALTER COLUMN ... TYPE` migration for each `Double` and `Float` column; review it before deploying. Not automated: the new migration is generated by the build and the right precision of an amount is a domain decision; keep money in `BigDecimal` and declare its limits with `@Decimal`, see [Numeric types](backlog/docs/built-in-types.md#numeric-types).
- Remove `ServiceLocator` and `SpringServiceLocator` from `prefab-core`: nothing in Prefab, the examples or generated code used them, and the Spring implementation was registered as a bean by the component scan. Not automated: nothing replaces them; inject the bean you need (or an `ApplicationContext`) instead.
- Rename `be.appify.prefab.core.spring.Page` to `PrefabPage`, so it is no longer confused with the Spring Data `Page` it implements. It is the return type of generated test-client list methods. Recipe: `be.appify.prefab.rewrite.RenamePage`
- `StorageService.store(BinaryUpload)` now throws `UncheckedIOException` instead of a bare `RuntimeException` when the temporary file cannot be written. `StorageService` stays generated-code support: it stages uploads in temporary files that are deleted on JVM exit and has no storage backend to configure. Not automated: `UncheckedIOException` is a `RuntimeException`, so no source change is needed.
- `EventRegistry` (`be.appify.prefab.core.kafka`) no longer carries Avro or `Event.Serialization` methods. `registerReaderSchema`, `readerSchemaFor`, `toAvro` and `fromAvro` moved to `AvroFormat` in `prefab-avro`, and `registerAvroConverters` became `AvroFormat.registerConverters`; `serialization(String)`, `hasSerialization`, `topicsWithSerialization` and `register(String, EventType, Serialization, Function)` are replaced by `format(String)`, `hasFormat`, `topicsWithFormat` and `register(String, EventType, Class<? extends SerializationFormat>, Function)`. Generated registrars already use the new methods. Not automated: only an `EventRegistryCustomizer` that called these methods is affected, and it must choose the format class and register Avro schemas on the `AvroFormat` bean, which depends on how the application uses Avro.
- `StreamBackend` (`prefab-streams`) is a record instead of an enum, so a backend module names its own constant without a change to the Streams API. `StreamBackend.KAFKA` becomes `KafkaStreamBackend.KAFKA` in `prefab-streams-kafka`; `StreamBackend.CUSTOM` is gone. Recipe: `be.appify.prefab.rewrite.MigrateStreamBackend` replaces `KAFKA`; replace `CUSTOM` by hand with `StreamBackend.named("<your backend>")`.
- `EventRegistry`, `EventRegistryCustomizer`, `PrefabRegistryConfiguration` and `UnknownEventTypeException` moved from `be.appify.prefab.core.kafka` to `be.appify.prefab.core.messaging`: they serve every messaging platform and stay in `prefab-core`. The package `be.appify.prefab.core.kafka` now belongs to `prefab-kafka` alone. Recipe: `be.appify.prefab.rewrite.MoveEventRegistry`
- `prefab-core` no longer contains the Kafka, Pub/Sub and SNS/SQS runtime, and no longer declares their client libraries as `provided` dependencies. The runtime classes keep their packages and move to the artifact that names the platform: `be.appify.prefab.core.kafka` to `prefab-kafka`, `be.appify.prefab.core.pubsub` to `prefab-pubsub` and `be.appify.prefab.core.sns` to `prefab-sns-sqs`, each with its auto-configuration, topic provisioning and startup diagnostics. Applications that use a platform already depend on that artifact for the annotation processor plugin, which now also supplies the runtime, so most need no change; an application that depended on `prefab-core` alone for a platform runtime must add the matching artifact. `prefab-streams-kafka` and `prefab-streams-sns-sqs` now depend on `prefab-kafka` and `prefab-sns-sqs`. `be.appify.prefab.core.kafka.KafkaSchemaRegistrySupport` (`prefab-core`, internal) became `be.appify.prefab.avro.format.SchemaRegistrySupport` (`prefab-avro`), because it holds the registry settings of the Avro format and the mock-registry switch for tests on any platform; `enableMockSchemaRegistry` takes the property map (for example `KafkaProperties.getProperties()`) instead of `KafkaProperties`. Not automated: adding a dependency to the application's `pom.xml` is a choice, and the platform packages did not change; only test helpers that called the internal support class are affected
- The packages of the platform and security artifacts no longer sit under `be.appify.prefab.core`, which now belongs to `prefab-core` alone: `be.appify.prefab.core.kafka` became `be.appify.prefab.kafka` (`prefab-kafka`), `core.pubsub` became `pubsub` (`prefab-pubsub`), `core.sns` became `sns` (`prefab-sns-sqs`) and `core.security` became `security` (`prefab-security`). This moves the API type `HttpSecurityCustomizer` and the internal auto-configurations, serializers and startup diagnostics with them; the entry above describes the earlier move of these classes between artifacts under their old packages. Recipe: `be.appify.prefab.rewrite.MoveMessagingRuntimePackages`. It does not change class names in strings, such as `@AutoConfiguration(afterName = "be.appify.prefab.core.security.WebSecurityConfiguration")`; update those by hand.
- Kafka, Pub/Sub and SNS/SQS read the same dead-letter and retry properties, with and without `@EventHandlerConfig`, under the names `configuration.md` documents. The aliases that only one platform read are removed: `prefab.dlt.name` (Pub/Sub, SNS/SQS) becomes `prefab.dlt.topic.name`, `prefab.dlt.retries.multiplier` (all platforms but Kafka event handlers) becomes `prefab.dlt.retries.backoff-multiplier`, and `prefab.dlt.retries.initial-interval-ms` and `prefab.dlt.retries.max-interval-ms` (Kafka default error handler) become `prefab.dlt.retries.minimum-backoff-ms` and `prefab.dlt.retries.maximum-backoff-ms`. A removed name is ignored silently, so the defaults apply until it is renamed. `configuration.md` now lists every `prefab.*` property that a runtime artifact reads, and `ConfigurationReferenceTest` keeps it complete. Recipe: `be.appify.prefab.rewrite.MigrateDeadLetterProperties`
- Backend plumbing of `prefab-streams` leaves the API tier: `StreamKeyEncoding` and `AggregationProcessor` (now `final`) are internal, and the backend hooks `PrefabStream.unwrap()`, `PrefabStream.knownEventType()` and `PrefabStream.knownValueType()` are marked `@PrefabInternal`. `knownValueType()` returns `Optional<Class<V>>` instead of a nullable `Class<V>`. Applications use `PrefabStream.aggregate(...)` and never call these; only custom `PrefabStream` implementations or decorators change. Not automated: only custom stream backends and decorators implement `knownValueType()`; return `Optional.ofNullable(valueClass)` instead of the nullable class.
- Remove `PubSubConnectionDetails` (`be.appify.prefab.core.pubsub`, `prefab-core`), `PropertiesPubSubConnectionDetails` and the `ConnectionDetailsFactory` of `prefab-test` that created one for a `PubSubEmulatorContainer` (TASK-475). Nothing read the bean: Prefab and Spring Cloud GCP connect to Pub/Sub through the `spring.cloud.gcp.pubsub.*` properties, so a bean an application supplied, or a `@ServiceConnection` on a `PubSubEmulatorContainer`, never changed the connection. Not automated: nothing replaces it; delete your `PubSubConnectionDetails` bean or implementation, and set `spring.cloud.gcp.pubsub.emulator-host` (or let `prefab-test` start the emulator) to choose the emulator.
- `EventRegistry`, `JsonFormat` and `AvroFormat` are `final`: they were open API classes with public constructors that nothing was meant to subclass. `@ScreenField` is incubating, like the Thymeleaf screens it configures, so it may change in a minor release. Not automated: an application customizes the registry with an `EventRegistryCustomizer` and adds a format by implementing `SerializationFormat`, never by extending these classes; a subclass must become such a customizer or format by hand.
- `@Security` and `@SortOrder` can only be used as the value of an operation annotation attribute, such as `@Create(security = @Security(...))` and `@GetList(sorted = @SortOrder(...))`: both now declare `@Target({})` and an explicit `@Retention`, so a stray `@Security` or `@SortOrder` on a class, field or method, where Prefab ignored it, no longer compiles. `@EventHandlerConfig` declares its retention (`CLASS`, unchanged). `ApiBoundaryTest` now fails when an application-facing annotation lacks `@Target` or `@Retention`. Not automated: only affects annotations that had no effect; remove them.

### Deprecations

- None.

### New Features

- Publish entity metadata as `x-prefab-*` vendor extensions in the OpenAPI document (TASK-512, #376): `x-prefab-aggregate` (schema and operations), `x-prefab-kind`, `x-prefab-view-of`, `x-prefab-searchable`, `x-prefab-sortable`, `x-prefab-default-sort`, `x-prefab-title-field` and a `title` label per property, so a client generator can derive aggregates, search and sort from the document. Applications with `prefab-rest` and SpringDoc get a generated `{Entity}OpenApiMetadata` configuration per exposed aggregate and view; see [OpenAPI vendor extensions](backlog/docs/generated-artefacts.md#openapi-vendor-extensions).
- Serialization formats can declare the precision of the temporal values they carry: `SerializationFormat#temporalPrecision()` (a `default` method returning `ChronoUnit.NANOS`) and `SerializationFormatPlugin#temporalPrecision()`. `prefab-test` ships `TemporalComparators` for recursive comparisons at such a precision (extension points §8.10).
- Make `operation` optional on `@RestEndpoint` (TASK-482): `@Update @RestEndpoint(path = "/approve")` configures the only operation annotation on the same element, so a route no longer repeats the operation. The HTTP method already derives from the operation (`POST` create, `PUT` update, `DELETE` delete, `GET` otherwise) and is documented as such. Leaving `operation` out on an element that declares no operation or several, or configuring one operation twice on an element, is a compile error that names the element and the fix. Existing `@RestEndpoint(operation = ...)` declarations keep working.
- Document every annotation-processor option in the [configuration reference](backlog/docs/configuration.md#annotation-processor-options) (TASK-476), among them the previously undocumented `prefab.builder.setterPrefix`, `prefab.diagnostics.stacktrace` and `prefab.handwritten.severity`, so the compatibility policy covers all of them. `ProcessorOptionsReferenceTest` fails when the processor supports an option that the table does not list.
- Detect generated code from another Prefab version at startup (TASK-466): the annotation processor records its version in `META-INF/prefab/generated-code.properties`, and `prefab-core` refuses to start next to code generated by another version, with a report that names both versions, the location of the code and the BOM. Before, such a mismatch failed late with a `NoSuchMethodError` or `NoSuchFieldError`.
- Complete the 1.x compatibility policy (TASK-461): the versioning policy and the new [Compatibility Policy](backlog/docs/compatibility.md) state the rules for records, enums, the platform baseline, wire and storage contracts and build tooling. `BuildToolingContractTest` pins the `install-agent-guidance` goal and its `prefab.agent.*` properties.
- Add `prefab-starter-postgres` and `prefab-starter-mongodb`, dependency-only starters that bring `prefab-core`, `prefab-rest` and the persistence module (TASK-457). The BOM manages them, and the benchmark template and `modules.md` snippet use them. Processors and `prefab-test` still need their own `provided`/`test` declarations.

- Add `@Decimal(precision, scale)` for `BigDecimal` fields: one declaration sets the database column, the Avro `decimal` logical type and the validation of generated requests, and a change generates a migration. Add `BigInteger` support (`DECIMAL (38, 0)` by default) in persistence, REST, JSON, Avro events, filters, mothers and assertions.
- Add `prefab-bom`, a bill of materials that manages the version of every Prefab dependency artifact. Import it in `dependencyManagement` and declare Prefab artifacts without a version, so all of them stay on one version (generated code may call generated-code support types that change in any minor release). The benchmark template, readme and docs use it; `UpgradePrefab` raises the BOM import like any other Prefab version.
- Mark the compatibility tier of every public type of the published runtime artifacts with `@PrefabApi`, `@GeneratedCodeSupport`, `@Incubating` or `@PrefabInternal` (package `be.appify.prefab.core.api`), and check the tiers with an architecture test. Application code should only use API and incubating types; `prefab-thymeleaf` is incubating and may change in any minor release.
- Mark the processor plugin API (`PrefabPlugin`, the manifests, the event discovery of `PrefabContext`, the frontend contract and the operation model) with `@PrefabApi` and every other public processor type with `@PrefabInternal`; `@PrefabInternal` can now also mark a member of an API type. The build of `prefab-annotation-processor` compares the plugin API with the previous release (japicmp) and fails on a binary-incompatible change; an intended break is acknowledged with an `exclude` in the module's `japicmp-maven-plugin` configuration. The plugin API is now stable instead of provisional, and the JavaPoet major version is part of it (extension point guide §8.13).
- The build compares the API tier of the runtime artifacts (`prefab-core`, `prefab-test`, `prefab-streams`, `prefab-streams-engine`, `prefab-streams-kafka`, `prefab-security` and `prefab-avro`) with the previous release and fails on a binary-incompatible change, as it does for the plugin API. Each module lists its API tier by package and type name in its `japicmp-maven-plugin` configuration, and `api-boundary` checks that the list matches the tier markers; an intended break is acknowledged with an `exclude` in the module's configuration (extension point guide §8.13, "Binary compatibility").
- Classify every API interface and abstract class as `@Implementable` (applications may implement or extend it; minor releases add only `default` methods) or `@CallOnly` (only Prefab implements it; minor releases may add abstract methods), with the new markers in `be.appify.prefab.core.api` and an architecture test that fails for an unclassified type (TASK-460). Do not implement or extend a call-only type such as `Store`, `PrefabStream` or `TopologyTestHarness`, not even in a test double.
- Add `prefab-rewrite`, OpenRewrite recipes that upgrade an application from the previous minor version: `be.appify.prefab.rewrite.UpgradePrefab` raises every `be.appify.prefab` dependency version and migrates deprecated code.
- Add generated Thymeleaf screens, theme metadata, localization, and theme overrides.
- Add opt-in Micrometer observations and propagate message lineage across application boundaries.
- Add custom serialization formats for Prefab Streams state and in-process wall-clock punctuation.
- A transport that Prefab does not ship can hand serialization formats its own `Wire`: `Wire.Transport` is a record identified by a case-insensitive name instead of an enum, and `Wire.of(transport, clientProperties)` creates the wire. Name a transport with `Wire.Transport.named("rabbitmq")`; compare transports with `equals`. `JsonFormat` and `AvroFormat` treat a transport they do not know like Pub/Sub and SNS/SQS (extension point guide §8.10, "Transports on the wire").
- Add `prefab-maven-plugin` with the `install-agent-guidance` goal, which installs the cheat sheet, task recipes and reference docs of the Prefab version in use into an application project for Claude Code and `AGENTS.md`-based agents without overwriting project-specific instructions.

### Bug Fixes

- Prefab enables global processing exception handling by default for Kafka Streams and its topology test harness, matching Kafka Streams 5.0 behavior.
- Generated Avro event conformance tests no longer fail on a machine whose clock is finer than a millisecond. Avro writes an `Instant` as `timestamp-millis` and drops everything below it, but the generated Mother filled `Instant` fields with `Instant.now()` and the generated test compared the decoded event with `equals`, so `decode(encode(x))` never equalled `x` (`expected 2026-12-07T13:50:14.292514800Z, actual 2026-12-07T13:50:14.292Z`); every event with an `Instant` failed, the others passed. A serialization format now declares the finest unit its round trip preserves with `SerializationFormat#temporalPrecision()` (default `ChronoUnit.NANOS`, a compatible `default` method; `AvroFormat` returns `MILLIS`) and the same on `SerializationFormatPlugin#temporalPrecision()` at compile time. The generated Mother truncates `Instant` and `LocalDateTime` values to the coarsest precision of the module's formats (`Instant.now().truncatedTo(ChronoUnit.MILLIS)` with Avro), and both generated conformance tests (`{Event}EventConformanceTest` and `{Event}EventFormatConformanceTest`) compare `Instant`, `LocalDateTime`, `LocalTime`, `OffsetDateTime`, `OffsetTime` and `ZonedDateTime` at exactly that precision through the new `TemporalComparators` of `prefab-test`; lossless formats such as JSON keep comparing with `equals`. Remove any hand-written Mother override that only worked around this. Production serialization is unchanged: an Avro `Instant` is still truncated to milliseconds on the wire (feature guide §7.4).
- The annotation processor no longer fails with `NullPointerException: Cannot read field "classfile" because the return value of "Symbol.enclClass()" is null` when a generator resolves the source file of a type that does not resolve yet (TASK-485). An IDE compiles in a different order than Maven and reaches this state; a source file now just contributes no module root.
- `PrefabPage` keeps the `Page` contract (TASK-475): `getTotalPages()` returns the `totalPages` of the page metadata instead of dividing by the size (a page of size 0 reported 0 pages whatever its metadata said), `nextPageable()`, `previousPageable()` and `getPageable()` return the page requests of the neighbouring and current page instead of an unpaged request (unpaged for a result of size 0), and `getContent()` is an unmodifiable copy. Its metadata type is public as `PrefabPage.PageMetadata`, named like the `page` object of Spring Data's `PagedModel`, so applications can read `page()` and construct a `PrefabPage`, for example in a test double. The JSON of a page carries no sort, so `getSort()` stays `Sort.unsorted()`.
- Fix audit timestamp handling and isolate SNS/SQS subscriptions between tests.
- Share Testcontainers instances between contexts when container reuse is disabled.
- Apply `@EventMigration` migrations in Kafka consumers: the `DynamicDeserializer` bean now receives the `EventMigrator` bean, so messages written with an older major version are migrated like on Pub/Sub and SNS/SQS (TASK-403).
