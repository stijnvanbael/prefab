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
   [changelog](../../CHANGELOG.md) of every release you skipped. A deprecation warning that names a replacement is
   the next step of the upgrade.
3. Run the recipe once more. An upgraded application stays unchanged.

Skipping a minor version is not covered by the recipe: run the recipe of each release in order.

## What `UpgradePrefab` does

| Recipe | Effect |
|---|---|
| `UpgradePrefabDependencies` | Sets the version of every `be.appify.prefab` parent, dependency, plugin and annotation processor path in `pom.xml` to the release. A version held by a property such as `prefab.version` changes in the property. It does not resolve the version, so it works offline. |
| `MigrateSseRegistry` | The generated `{Aggregate}SseRegistry` (`...infrastructure.http`) becomes `{Aggregate}StreamPublisher` (`...application`) in every file that imports it. Only the type changes: code that calls the registry's methods (`findById`, `register`) must be rewritten to `StreamPublisher.publish` / `subscribe` by hand. |
| `MigrateEventSerialization` | `@Event(serialization = Serialization.JSON)` becomes `@Event(format = JsonFormat.class)`; `Serialization.AVRO` becomes `AvroFormat.class`. |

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
| Removal of `prefab-terraform` and the GCP Terraform generator | No replacement exists. | Remove the dependency. |

## Checking a recipe against a real application

`rewrite/verify-showcase-upgrade.sh` takes the example application as the previous release shipped it, runs
`UpgradePrefab` on it, compiles the result against the version under development and runs the recipe a second time to
prove it changes nothing. CI runs it whenever `prefab-rewrite` changes.
