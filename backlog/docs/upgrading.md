# Upgrading Prefab

**Part of the [Prefab Developer Guide](developer-guide.md).** Upgrade one minor version at a time and **run the
OpenRewrite recipe first**. It is deterministic and reviewable, and it fixes the mechanical part of every breaking
change and deprecation, so what is left for you (or an agent) is small. Do not follow the changelog by hand
before the recipe has run. What a minor release may and may not change is in the [Compatibility Policy](compatibility.md).

## Run the recipe

From the previous minor version, in the directory of the application's `pom.xml`:

```bash
mvn org.openrewrite.maven:rewrite-maven-plugin:run \
  -Drewrite.recipeArtifactCoordinates=be.appify.prefab:prefab-rewrite:RELEASE_VERSION \
  -Drewrite.activeRecipes=be.appify.prefab.rewrite.UpgradePrefab
```

Replace `RELEASE_VERSION` with the release you upgrade to. The recipe version *is* the target version: each release of
`prefab-rewrite` upgrades applications from the previous minor version to that release.

**Do not raise the Prefab version yourself first.** The recipe raises it. The `run` goal compiles the application
before it applies any recipe, and it reads the types of the version in `pom.xml`: on the new version the old imports
no longer compile (`package be.appify.prefab.core.kafka does not exist`), and recipes that recognise code by its type
find nothing to change. `MigrateEventPublishing` also recognises the removed `PublishesEvents` and
`DomainEventPublisher` by name when their types are gone, but the other recipes do not. If you already raised the
version, put the previous version back (`git checkout pom.xml`) and run the recipe again.

Then:

1. Review the diff (`git diff`); nothing is committed for you.
2. Run `mvn verify`. Fix remaining compiler errors and warnings with the
   [changelog](https://github.com/stijnvanbael/prefab/blob/main/CHANGELOG.md) of every release you skipped. A deprecation warning that names a replacement is
   the next step of the upgrade.
3. Run the recipe once more. An upgraded application stays unchanged.

Skipping a minor version is not covered by the recipe: run the recipe of each release in order.

## What `UpgradePrefab` does

| Recipe | Effect |
|---|---|
| `UpgradePrefabDependencies` | Sets the version of every `be.appify.prefab` parent, dependency, plugin and annotation processor path in `pom.xml` to the release. A version held by a property such as `prefab.version` changes in the property, wherever in your parent or child poms it is defined; when something else uses the same property, only the Prefab reference gets the literal version. It does not resolve the version, so it works offline. |
| `MigrateSseRegistry` | The generated `{Aggregate}SseRegistry` (`...infrastructure.http`) becomes `{Aggregate}StreamPublisher` (`...application`) in every file that uses it, through an import, a wildcard import or a fully qualified name. Only the type changes: code that calls the registry's methods (`findById`, `register`) must be rewritten to `StreamPublisher.publish` / `subscribe` by hand. |
| `MigrateStreamBackend` | `StreamBackend.KAFKA` becomes `KafkaStreamBackend.KAFKA` (`prefab-streams-kafka`), now that `StreamBackend` is a record each backend module names. `StreamBackend.CUSTOM` has no replacement constant and stays for a hand edit. |
| `MoveEventRegistry` | `EventRegistry`, `EventRegistryCustomizer`, `PrefabRegistryConfiguration` and `UnknownEventTypeException` move from `be.appify.prefab.core.kafka` to `be.appify.prefab.core.messaging` (imports and fully qualified names). The Kafka, Pub/Sub and SNS/SQS runtime now ships in `prefab-kafka`, `prefab-pubsub` and `prefab-sns-sqs`; add the artifact of your platform when only `prefab-core` provided it. |
| `MoveMessagingRuntimePackages` | `be.appify.prefab.core.kafka`, `core.pubsub`, `core.sns` and `core.security` become `be.appify.prefab.kafka`, `pubsub`, `sns` and `security` (imports, fully qualified names and subpackages such as `security.diagnostics`), so `be.appify.prefab.core` belongs to `prefab-core` alone. This includes the API type `HttpSecurityCustomizer`. Strings that name these classes, for example `@AutoConfiguration(afterName = "be.appify.prefab.core.security.WebSecurityConfiguration")`, are not changed: update them by hand. |
| `MigrateBinaryContent` | `new Binary(name, contentType, file)` becomes `Binary.of(name, contentType, file.toPath())`, `binary.data().length()` becomes `binary.size()` and `new FileInputStream(binary.data())` becomes `binary.openStream()`. Other uses of the former `File` (its path, deleting it) have no equivalent: read the content with `binary.openStream()` or `binary.data().bytes()`. A `catch (FileNotFoundException e)` around a rewritten `openStream()` must catch `IOException` instead. API clients that read `data` from a JSON `Binary` get `size` instead and download the content from the `@Download` endpoint. |
| `MigrateEventPublishing` | `publish(event)` in a class that implements `PublishesEvents`, `PublishesEvents.publishEvent(event)` and `DomainEventPublisher.getInstance().publish(event)` become `EVENT_NAME.publish(event)` on a `private static final EventPublisher<E> EVENT_NAME = EventPublisher.bind(E.class)` field added to the class (an existing field for the same event is reused; the event type is imported when the file did not import it, as for an event generated from an AVSC file that comes from a helper in the contract's package), and `implements PublishesEvents` is removed. In an interface or enum the publisher is bound inline. Calls whose argument has a generic or unknown static type (`Object`, a type variable) are left unchanged, and the class keeps `PublishesEvents` until you migrate them. `EventPublisher.publish` throws `IllegalStateException` when no publisher is registered, where `publishEvent` did nothing: a unit test that publishes without one needs `PublishedEventsExtension`. |
| `MigrateDomainEventDispatcher` | `publish(event)` and `publish(event, topics...)` on `GenericKafkaProducer`, `GenericPubSubPublisher`, `GenericSnsPublisher` or any `DomainEventDispatcher` become `dispatch(...)`: the removed `publish` was a default method of the dispatcher that these classes inherited. `publish` skipped an event the dispatcher could not handle, `dispatch` does not check `canDispatch` first, so add that check where the difference matters, or publish through a bound `EventPublisher<E>`. |
| `RenamePage` | `be.appify.prefab.core.spring.Page`, the return type of generated test-client list methods, is renamed to `be.appify.prefab.core.spring.PrefabPage`; imports and usages change. |
| `MigrateDeadLetterProperties` | In `application.properties` and `application.yml`, renames `prefab.dlt.name` to `prefab.dlt.topic.name`, `prefab.dlt.retries.multiplier` to `prefab.dlt.retries.backoff-multiplier`, `prefab.dlt.retries.initial-interval-ms` to `prefab.dlt.retries.minimum-backoff-ms` and `prefab.dlt.retries.max-interval-ms` to `prefab.dlt.retries.maximum-backoff-ms`. Every `.properties` and `.yml` file is changed, profile files included; environment variables (`PREFAB_DLT_NAME`) and command-line arguments are not, so rename those by hand. |
| `MigrateEventSerialization` | `@Event(serialization = Serialization.JSON)` becomes `@Event(format = JsonFormat.class)`; `Serialization.AVRO` becomes `AvroFormat.class`. |
| `MigrateOperationAnnotations` | Moves frontend-neutral annotations from `core.annotations.rest` to `core.annotations.operation` and converts route attributes into `@RestEndpoint` annotations. |
| `MigrateCreateOrUpdate` | Adds explicit `@CreateOrUpdate` metadata to an unambiguous create/update pair with compatible literal REST routes. |
| `MigrateRequestGroups` | Adds `@RequestGroup` to nested polymorphic create/update operations with matching literal REST routes. External subtype declarations, unresolved or ambiguous routes, and multiple unions require manual migration. |
| `MigrateServiceKeys` | Adds `@ServiceKey` to standalone `String` create/update parameters identified by a literal REST route. It marks unresolved routes, parent or polymorphic operations, potential upserts and unsupported key types for manual review; it also flags potentially polymorphic operations whose request group was not resolved, even without route parameters. Grouped create fields remain in their request union. |

It does not change a version that comes from a repository you do not control, such as a company-wide parent that
imports a Prefab BOM; change that version there.

## Changes without a recipe

Every breaking change and deprecation either has a recipe above or is listed here with the reason it cannot be
automated. The changelog repeats the reason in the release that introduced the change (`Not automated:`).

| Change | Why there is no recipe | What to do |
|---|---|---|
| Pub/Sub subscriptions and SQS queues are named `{application}-...` | The old subscriptions and queues are broker resources holding unacknowledged messages, which a source rewrite cannot move. | Run old and new versions side by side, stop the old one when its subscriptions or queues are empty, then delete them (see [configuration](configuration.md#subscription-names)). |
| A `Binary` in JSON responses carries `size` instead of `data` (a server file path) | The change is in HTTP clients outside the application, which the recipe cannot see. | Read `size` if a client used `data`, and download the content from the `@Download` endpoint. |
| Event publication the `MigrateEventPublishing` recipe leaves alone: an injected `DomainEventPublisher`, and events of a generic or unknown static type | Replacing a global call with a per-event handle can require an application design choice, and the event type is not known at compile time. | Bind an `EventPublisher<E>` once (`EventPublisher.bind(E.class)`) and publish through it. |
| `CapturingDomainEventPublisher` as a `DomainEventPublisher` | The capture handle no longer extends the internal publisher bridge. | Use `PublishedEventsExtension` to install it and inject the capture handle into the test. |
| `SerializationFormat.encode`, `encodeKey` and `decodeKey` take `EncodeContext`, `EncodeKeyContext` and `DecodeKeyContext<K>` | A custom format is application-specific and rare; the rewrite is a signature change plus reading each former parameter from the context, which a recipe cannot do safely. | Change the three signatures to `encode(EncodeContext context)`, `encodeKey(EncodeKeyContext context)` and `<K> K decodeKey(DecodeKeyContext<K> context)`, and read `context.topic()`, `context.publication()`, `context.key()`, `context.bytes()`, `context.keyType()` and `context.wire()`. Callers of `SerializationFormats.encode(type, topic, publication, wire)` pass `new SerializationFormat.EncodeContext(topic, publication, wire)` instead. |
| `EventConsumer`, `CapturingDomainEventPublisher` and `PublishedEventsExtension` are `final` | A subclass needs an application-specific replacement. | Hold the class in a field and delegate to it instead of extending it. |
| `InMemoryEventBus` as a `DomainEventDispatcher` | The in-memory bus no longer exposes the internal dispatcher interface; its auto-configuration installs an adapter. | Use the bus directly in tests, or publish through a bound `EventPublisher<E>`. |
| `EventRegistry.register` overloads that accepted `Event.Serialization` | The old enum is removed; registry registration now accepts a `SerializationFormat` class. | Pass the format class, such as `JsonFormat.class` or `AvroFormat.class`, to the current overload. |
| `EventRegistry.formatOf(Event.Serialization)` | The old serialization enum no longer exists. | Use the format class directly; use `EventRegistry.declaredFormat` for an `@Event` annotation. |
| Avro-specific `PrefabPlugin` hooks | The equivalent custom-type mapping depends on the application's type and conversion methods. | Implement `SerializationFormatPlugin.customType` for the format; see [format extension points](extension-points.md#810-serialization-formats). |
| `Key` registration and parsing helpers | No replacement is needed for record keys. | Remove custom registration, parsing and formatting code; let framework-managed key serdes handle records. |
| Processor helpers and validators in annotation packages (`EventHandlerConfig.Util`, `AvscFiles`, `ContentTypeValidator`, `FileSizeValidator`) | Only Prefab's own processor plugins and constraint annotations used them. | Use `EventHandlerConfigs` and `AvscFiles` in the processor modules; stop referencing the validators directly. |
| Aggregate `@Update` methods that return `void` or a non-aggregate type | The processor now rejects these methods because generated persistence requires the updated aggregate; `ViewCommands` methods are unaffected. | Return the updated aggregate instance; see [Updates and domain logic](recipes/updates-and-domain-logic.md). |
| `UpdateBinding.stateful` and `UpdateManifest.stateful` | The removed mutable-update path is no longer represented in processor metadata. | Remove uses of the component and the corresponding constructor argument in custom processor extensions. |
| `PostgresTestEnvironmentPostProcessor` | Its environment-based fallback is removed in favour of bean-based test support. | Remove its `spring.factories` registration and use `PostgresTestAutoConfiguration`. |
| `prefab-kafka`, `prefab-pubsub`, `prefab-sns-sqs`, `prefab-async-api` and `prefab-thymeleaf` no longer bring `prefab-annotation-processor` (and `prefab-avro-processor`, `compile-testing`) onto the application classpath | Adding a dependency to an application's `pom.xml` is a choice; applications that followed the documented setup already declare the processor. | Declare `prefab-annotation-processor` with `<scope>provided</scope>` (and `prefab-avro-processor` for Avro) if the build reports missing Prefab processor or `PrefabProcessor` classes. |
| `Double` and `Float` columns change from `DECIMAL (19, 4)` to `DOUBLE PRECISION` and `REAL`; generated requests reject a `BigDecimal` or `BigInteger` with more digits than its column holds | The migration is generated by the next build, and the right precision of an amount is a domain decision. | Review the generated `ALTER COLUMN ... TYPE` migration. Keep money in `BigDecimal`, declare its limits with `@Decimal(precision, scale)` on the field and on the `@Create`/`@Update` parameter (see [Numeric types](built-in-types.md#numeric-types)), and fix clients that send more digits than the column holds. |
| `EventRegistry` methods for Avro and `Event.Serialization` (`registerReaderSchema`, `readerSchemaFor`, `registerAvroConverters`, `toAvro`, `fromAvro`, `serialization(String)`, `hasSerialization`, `topicsWithSerialization`, `register(String, EventType, Serialization, Function)`) | Only an `EventRegistryCustomizer` that called them is affected, and the right format class and Avro set-up depend on the application. | Register Avro schemas and converters on the `AvroFormat` bean (`registerReaderSchema`, `registerConverters`, `toAvro`, `fromAvro`) and use `format(String)`, `hasFormat`, `topicsWithFormat` and `register(..., Class<? extends SerializationFormat>, ...)` with the format class instead of the `Serialization` constant. |
| `EventRegistry`, `JsonFormat` and `AvroFormat` are `final` | Subclassing them was never a documented extension point, and what a subclass did is application-specific. | Move registrations into an `EventRegistryCustomizer` bean, and implement `SerializationFormat` for a format of your own. |
| `StreamBackend.CUSTOM` | A custom backend needs its own name. | Use `StreamBackend.named("<your backend>")`. |
| Removal of `ServiceLocator` and `SpringServiceLocator` | Nothing in Prefab or generated code used them. | Inject the bean you need, or an `ApplicationContext`, instead. |
| Code that refers to Kafka, Pub/Sub or SNS/SQS runtime types (`KafkaUtil`, `PubSubUtil`, `SqsUtil`, ...) of a platform the application does not declare | In 0.13 these types sat in `prefab-core`, so any module could name them; they now live in `prefab-kafka`, `prefab-pubsub` and `prefab-sns-sqs`. Adding the artifact also turns on that platform's auto-configuration, so whether to add it is an application decision. | After `MoveMessagingRuntimePackages`, a `package be.appify.prefab.pubsub does not exist` (or `kafka`, `sns`) error names the platform. If the application runs on it, add the platform artifact. If the code only detects which platform is present, check by class name instead, for example `ClassUtils.isPresent("be.appify.prefab.pubsub.PubSubUtil", classLoader)`, so the module does not depend on platforms it does not use. |
| Removal of `PubSubConnectionDetails` and `PropertiesPubSubConnectionDetails` | Nothing read the bean, so there is nothing to migrate to. | Delete your `PubSubConnectionDetails` bean or implementation. Choose the emulator with `spring.cloud.gcp.pubsub.emulator-host`, or let `prefab-test` start one. |
| Removal of `prefab-terraform` and the GCP Terraform generator | No replacement exists. | Remove the dependency. |
| `PubSubUtil.deleteAllTopics()`, `deleteAllSubscriptions()`, `deleteSubscription(String)`, `resetSubscriptions()` and `SqsUtil.deleteAllQueues()`, `deleteAllTopics()`, `resetSubscriptions()` | The methods only served `prefab-test`; a caller deleting infrastructure must pick the right client and scope. | Stop calling them from tests: `prefab-test` cleans up and isolates tests itself. Elsewhere, use `PubSubAdmin`, `SnsClient` or `SqsAsyncClient` directly. |
| REST generation moved to `prefab-rest` | REST is now an optional frontend module; the migration depends on whether the application uses HTTP endpoints. | Add `prefab-rest` as an application dependency and ensure it is available on the annotation-processor path. REST applications keep their aggregate source and generated HTTP contract. |
| Shared request fields no longer carry generated Swagger `@Schema` annotations | Consumers of generated annotations may use different schema tooling or reflection. | Continue using SpringDoc with `prefab-rest`, or adapt other tooling to read the runtime `@Doc` and `@Example` annotations on generated fields. |
| Generated delete now reports a missing aggregate | The change is semantic rather than syntactic. | Handle `NotFoundException` where idempotent deletion is required. |
| Conflicting security rules on polymorphic REST variants | The correct authorization policy and routes depend on the application. | Give exposed variants sharing an endpoint the same rule, or separate their routes. |
| Bodyless polymorphic REST variants sharing a route | The correct routes depend on the application. | Give each exposed variant a distinct `@RestEndpoint` route. |
| Differently named polymorphic updates sharing a route | The correct routes depend on the application. | Give each exposed update a distinct `@RestEndpoint` route. |
| Implicit create/update pairing or polymorphic request unions not recognized by the migration recipes | The route pair or union membership is ambiguous, uses unresolved/nonliteral routes, or spans external subtype declarations. | Declare `@CreateOrUpdate(update = "...", lookupKey = "...")` or matching `@RequestGroup("...")` annotations explicitly after reviewing the generated service and request signatures. |
| Legacy route-derived service keys not recognized by `MigrateServiceKeys` | The route, parent binding, subtype grouping, upsert or parameter type cannot safely be inferred from one operation. | Review each marked operation and compare its previous generated service signature. Add `@ServiceKey` to the parameters that were independent service arguments; retain grouped create fields in the request union. A `@CreateOrUpdate` lookup key is already declared by `lookupKey`. Remove the review comment after resolving it. |
| JSON requests for grouped polymorphic variants with binary uploads | JSON cannot carry the required multipart file and previously discarded it silently. | Send the JSON discriminator/body and file as multipart parts using the generated client. |
