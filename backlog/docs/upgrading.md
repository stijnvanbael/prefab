# Upgrading Prefab

**Part of the [Prefab Developer Guide](developer-guide.md).** Upgrade one minor version at a time and **run the
OpenRewrite recipe first**. It is deterministic and reviewable, and it fixes the mechanical part of every breaking
change and deprecation, so what is left for you (or an agent) is small. Do not follow the changelog by hand
before the recipe has run.

## Run the recipe

From the previous minor version, in the directory of the application's `pom.xml`:

```bash
mvn org.openrewrite.maven:rewrite-maven-plugin:run \
  -Drewrite.recipeArtifactCoordinates=be.appify.prefab:prefab-rewrite:RELEASE_VERSION \
  -Drewrite.activeRecipes=be.appify.prefab.rewrite.UpgradePrefab
```

Replace `RELEASE_VERSION` with the release you upgrade to. The recipe version *is* the target version: each release of
`prefab-rewrite` upgrades applications from the previous minor version to that release. Then:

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
| `RenamePage` | `be.appify.prefab.core.spring.Page`, the return type of generated test-client list methods, is renamed to `be.appify.prefab.core.spring.PrefabPage`; imports and usages change. |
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
| `DomainEventPublisher`, `PublishesEvents.publish(Object)`, `DomainEventDispatcher.publish(Object, String...)` (deprecated since 0.12.2) | The replacement is a collaborator that must be injected or bound per class, which needs a design decision. | Bind an `EventPublisher<E>` once (`EventPublisher.bind(E.class)`) and publish through it. |
| `Key.register`, `Key.parse` (deprecated since 0.11.0, for removal) | Nothing replaces them; JSON serialization makes them unnecessary. | Delete the registration and the `parse(String)` / `toString()` implementations after checking that nothing else calls them. |
| `@Update void` methods (compiler warning) | The new body must return the changed aggregate, which depends on the method. | Return a new record instance (`return new Order(id, version, status, …);` or a `withX` copy), see [Updates and domain logic](recipes/updates-and-domain-logic.md). |
| `prefab-kafka`, `prefab-pubsub`, `prefab-sns-sqs`, `prefab-async-api` and `prefab-thymeleaf` no longer bring `prefab-annotation-processor` (and `prefab-avro-processor`, `compile-testing`) onto the application classpath | Adding a dependency to an application's `pom.xml` is a choice; applications that followed the documented setup already declare the processor. | Declare `prefab-annotation-processor` with `<scope>provided</scope>` (and `prefab-avro-processor` for Avro) if the build reports missing Prefab processor or `PrefabProcessor` classes. |
| `Double` and `Float` columns change from `DECIMAL (19, 4)` to `DOUBLE PRECISION` and `REAL`; generated requests reject a `BigDecimal` or `BigInteger` with more digits than its column holds | The migration is generated by the next build, and the right precision of an amount is a domain decision. | Review the generated `ALTER COLUMN ... TYPE` migration. Keep money in `BigDecimal`, declare its limits with `@Decimal(precision, scale)` on the field and on the `@Create`/`@Update` parameter (see [Numeric types](built-in-types.md#numeric-types)), and fix clients that send more digits than the column holds. |
| `EventRegistry` methods for Avro and `Event.Serialization` (`registerReaderSchema`, `readerSchemaFor`, `registerAvroConverters`, `toAvro`, `fromAvro`, `serialization(String)`, `hasSerialization`, `topicsWithSerialization`, `register(String, EventType, Serialization, Function)`) | Only an `EventRegistryCustomizer` that called them is affected, and the right format class and Avro set-up depend on the application. | Register Avro schemas and converters on the `AvroFormat` bean (`registerReaderSchema`, `registerConverters`, `toAvro`, `fromAvro`) and use `format(String)`, `hasFormat`, `topicsWithFormat` and `register(..., Class<? extends SerializationFormat>, ...)` with the format class instead of the `Serialization` constant. |
| `StreamBackend.CUSTOM` | A custom backend needs its own name. | Use `StreamBackend.named("<your backend>")`. |
| Removal of `ServiceLocator` and `SpringServiceLocator` | Nothing in Prefab or generated code used them. | Inject the bean you need, or an `ApplicationContext`, instead. |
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
