# Compatibility Policy

**Part of the [Prefab Developer Guide](developer-guide.md).** This is what Prefab promises to keep stable across the
1.x releases, and what it reserves the right to change in a minor release. The
[changelog](https://github.com/stijnvanbael/prefab/blob/main/CHANGELOG.md) states the version rules (major, minor,
patch); this page says which contracts those rules cover. The [compatibility tiers](extension-points.md#813-compatibility-tiers)
say which *types* are API; this page covers the rest: how a type may evolve, which platform versions 1.x stays on,
what travels over the wire or sits in a database, and the build tooling.

Within a major version, a minor or patch release does not break anything listed under "Stable". A break is made only
in a major release, after a deprecation cycle, and is listed in the changelog under **Breaking Changes** with a
`Recipe:` or `Not automated:` line ([Upgrading Prefab](upgrading.md)).

## Records

A record marked `@PrefabApi` (`Binary`, `Reference`, `ViewContext`, `PrefabPage`, `AuditInfo`, the operation model of the
plugin API, and so on) is stable as a *value you read and construct*:

- **Stable:** the component names and types you read through accessors (`binary.name()`), and every public constructor
  and static factory that exists in a release.
- **A minor release may** add a component. It then keeps the previous canonical constructor as an additional public
  constructor that supplies a default for the new component, so existing `new Record(...)` calls compile and behave as
  before. The new component is documented in its Javadoc and listed in the changelog.
- **Not covered:** record deconstruction patterns (`if (x instanceof Binary(var name, var type))`), because they must
  name every component, and reflection over `getRecordComponents()` that assumes a fixed number or order. Read
  components through accessors instead.
- **Never in a minor release:** removing or renaming a component, or changing its type.

## Enums

An enum marked `@PrefabApi` (`Exposure`, `PublishTo`, `Compatibility`, `ResultKind`, `ParameterRole`,
`FrontendPolicy`, and so on) keeps every constant, with the same meaning, for the whole major version.

- **A minor release may add constants.** An exhaustive `switch` over a Prefab enum without a `default` branch is
  therefore not covered: it stops compiling when a constant is added. Always give such a `switch` a `default` (or
  `case null, default`) that fails loudly or falls back safely.
- Do not depend on `ordinal()` or the declaration order; a constant may be added anywhere.
- Persist or transmit the constant *name*, never the ordinal. Names are never renamed in a minor release.

The same rule applies to a sealed API interface: a minor release may add a permitted subtype, so an exhaustive pattern
`switch` over it is not covered either.

## Interfaces and abstract classes

Every API interface and abstract class is marked `@Implementable` or `@CallOnly` (see the extension point guide, "Compatibility
Tiers").

- **`@Implementable`** (`TenantContextProvider`, `Migration`, `StreamProcessor`, `PrefabPlugin`, ...): your code may
  implement or extend it. A minor release adds only `default` methods (and static methods) to it, so your
  implementation keeps compiling.
- **`@CallOnly`** (`Store`, `PrefabStream`, `TopologyTestHarness`, `BinaryUpload`, ...): only Prefab implements it. A minor
  release may add abstract methods, so a test double or decorator that implements it can stop compiling. Call it, or wrap
  it in a type of your own that holds a reference.

## Platform baseline

1.x stays on the platform below. A minor release does not raise any of these; raising one needs a new major version
and is announced in the changelog.

| Platform | 1.x baseline | Where it shows in the API |
|----------|--------------|---------------------------|
| Java | 21 or newer. Every published artifact is compiled for release 21 | Language and runtime level of generated code and of the artifacts |
| Spring Boot | 4.x | Auto-configurations, starters, the Spring Framework types in API signatures |
| Jackson | 3.x (`tools.jackson`) | `JsonFormat(JsonMapper)`, `SerializationFormat.decodeTree` |
| Spring Data | The version managed by Spring Boot 4.x (`Page`) | `PrefabPage implements Page` |
| JavaPoet | `com.palantir.javapoet` | The plugin API ([extension points §8.13](extension-points.md#813-compatibility-tiers)) |

A minor release may move to a newer *minor or patch* version of these libraries within the same major version (for
example Spring Boot 4.2 to 4.3), because the BOM and the Spring Boot parent manage them. It may also add support for a
newer Java version. Use the Prefab BOM so all artifacts and the platform libraries stay aligned.

The major version of any other third-party library whose types appear in an API signature is part of the contract in
the same way: a minor release does not change it.

## Wire and storage contracts

Data that leaves the process, or that is written to a store, outlives the application version that wrote it. Prefab
therefore treats these as stable: a message or row written by one 1.x release can be read by any later 1.x release, and
the reverse holds for additions that older consumers ignore.

**Message headers and attributes.** These names and their meaning are stable:

| Name | Carries |
|------|---------|
| `prefab-event-type` | The event type identity |
| `prefab-event-version` | The full version of the event contract |
| `prefab-component-versions` | The versions of versioned components nested in the event |
| `prefab-content-type` | The content type of the payload |
| `prefab-message-id` | The ID of a published message |
| `prefab-correlation-ids` | The comma-separated IDs of messages that caused it |

A minor release may add headers, and a consumer must ignore headers it does not know.

**Event type identity.** The identity of an event on the wire is its fully qualified Java class name (with type
arguments for a generic event): the Kafka `__TypeId__` header, the Pub/Sub `type` attribute and the `prefab-event-type`
attribute of SNS/SQS. Renaming or moving an event class changes that
identity, so it is a breaking change of your own application's contract; Prefab never changes how the identity is
derived from the class within a major version.

**Payload format.** A format's encoding (`JsonFormat`, `AvroFormat`) does not change incompatibly. Fields added by a
minor release are optional for consumers.

**Polymorphic discriminator.** The discriminator of a polymorphic aggregate or value is the simple class name of the
subtype, in the `type` column of the table and in the `type` property of the JSON.

**Stream state.** The encoding of Prefab Streams state stores and changelog topics is stable.

**Database objects.** The names of generated tables, columns, indexes and constraints are derived from your model by
fixed rules ([Generated Artefacts](generated-artefacts.md), [Database Migration Lifecycle](database-migrations.md)).
Those rules do not change in a minor release. Consequently **an unchanged model generates no new migration after a
minor upgrade**. A release that must change the generated schema (for example a corrected column type) is a breaking
change, is listed under **Breaking Changes** and says that the next compilation generates a migration.

## Build tooling and configuration

These names are stable and follow the same rule as annotations: a break happens only in a major release, after a
deprecation cycle.

| Contract | Names |
|----------|-------|
| Maven plugin | The artifact `be.appify.prefab:prefab-maven-plugin`, the goal `install-agent-guidance`, and its properties `prefab.agent.directory` and `prefab.agent.targets` (values `claude`, `agents`, `copilot`, `cursor`; default `claude,agents`) |
| Upgrade recipe | The recipe name `be.appify.prefab.rewrite.UpgradePrefab` in `prefab-rewrite`, and the rule that its version is the version it upgrades to |
| Annotation processor options | Every `-Aprefab.*` option in the [annotation reference](annotation-reference.md) and the [configuration reference](configuration.md) |
| Configuration properties | Every `prefab.*` property in the [configuration reference](configuration.md) |

A minor release may add goals, parameters, recipes, options and properties, and may add values to the targets list. It
does not rename or remove an existing one, and does not change its default in a way that changes behaviour without a
changelog entry. A renamed option or property keeps working under its old name, with a deprecation warning, until the
next major version; the upgrade recipe migrates it where it can (for example `MigrateDeadLetterProperties`).

The individual recipes that `UpgradePrefab` runs are *not* stable names: each release composes the recipes it needs, and
a recipe may be removed once the release that needed it is no longer upgradable-from. Always run `UpgradePrefab`.

## What the build checks

| Contract | Check |
|----------|-------|
| API types, binary compatibility | `japicmp` against the previous release, and the tier architecture tests in `api-boundary` ([extension points §8.13](extension-points.md#813-compatibility-tiers)) |
| Record components and constructors | The same `japicmp` check: a record's constructors and accessors are members, so a removed, renamed or retyped component, or a new component without the previous canonical constructor, removes a member and fails the build. `CompatibilityPromiseTest` in `api-boundary` pins that japicmp reports each of these, and accepts a new component next to the previous constructor |
| Enum constants | The same `japicmp` check: a removed or renamed constant removes a field and fails the build, while a new constant is accepted (`CompatibilityPromiseTest`) |
| No new migration for an unchanged model | `FrozenMigrationTest` in `annotation-processor`: the processor must generate exactly the frozen migration of the previous release for the `Catalog` test model, and nothing more when that migration is already on the classpath |
| `prefab.*` properties | `ConfigurationReferenceTest` fails when a property that a runtime artifact reads is not documented |
| Maven plugin goal and properties | `BuildToolingContractTest` in `prefab-maven-plugin` fails when the goal, its properties or its default targets change |
| `UpgradePrefab` recipe name | `UpgradePrefabRecipeTest` in `prefab-rewrite` fails when the recipe is renamed or removed |
| Header names | The messaging modules assert the header names in their tests |

Some promises cannot be checked by the build and are reviewed by hand. A pull request that breaks one needs a changelog
entry under **Breaking Changes**, like any other break:

- The platform baseline.
- That a constant or component keeps its *meaning*: japicmp sees names and types, not behaviour.
- That a record or enum is compared at all: `japicmp` checks the types that the module's filter selects, and
  `RuntimeApiCompatibilityTest` keeps that filter in line with the API tier.
- That the generation rules also stay stable for models the frozen `Catalog` does not cover. `FrozenMigrationTest`
  freezes one model. A rule change that it does not exercise is reviewed by hand, so extend the model and the frozen
  file when you add a generation rule.

Updating `frozen/V1__generated.sql` is the signal that the generated schema changed: it is a breaking change that needs
the changelog entry described under "Wire and storage contracts".

One rule is checked when the application starts instead: generated code and the runtime must come from the same Prefab
version, and `prefab-core` refuses to start next to code generated by another version
([Generated Artefacts, 6.17](generated-artefacts.md#617-generated-code-version-marker)).
