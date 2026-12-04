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
  deprecation is listed under **Deprecations** with its replacement.
- **PATCH** versions contain backwards-compatible bug fixes and internal changes.

## [Unreleased]

### Breaking Changes

- REST generation is now provided by the optional `prefab-rest` module. Applications that generate REST endpoints must add
  `prefab-rest` as an application dependency and keep it on the annotation-processor path; applications that omit it
  generate application services without REST controllers. `prefab-core` no longer supplies the Spring MVC, actuator or
  REST error-handling starter dependencies transitively; applications that use those APIs directly must declare them.
  Aggregate sources and the generated REST contract are unchanged. Not automated: adding the frontend is an application
  dependency choice; no source changes are required.
- Frontend-neutral operation annotations move from `be.appify.prefab.core.annotations.rest` to
  `be.appify.prefab.core.annotations.operation`. REST `method` and `path` attributes move to repeatable
  `@RestEndpoint(operation = ..., method = ..., path = ...)` annotations in `core.annotations.rest`.
  Recipe: `be.appify.prefab.rewrite.MigrateOperationAnnotations`
- Generated delete services now throw `NotFoundException` when the aggregate is absent instead of silently succeeding.
  Not automated: applications relying on idempotent deletion should handle `NotFoundException` at their application boundary.
- Exposed polymorphic create or update variants sharing one REST endpoint must use the same security rule.
- Exposed bodyless polymorphic create or update variants cannot share a REST endpoint; assign distinct
  `@RestEndpoint` routes. Not automated: the desired routes depend on the application.
- Exposed polymorphic updates with different names cannot share a REST endpoint. Not automated: the desired routes
  depend on the application.
  Not automated: selecting authorization rules or separate routes requires an application-specific decision.
- Shared create/update composition and polymorphic request unions are now declared explicitly, independent of REST
  routes. Compatible nested subtype routes are migrated where the relationship is unambiguous. Recipe:
  `be.appify.prefab.rewrite.MigrateCreateOrUpdate` and `be.appify.prefab.rewrite.MigrateRequestGroups`; unresolved,
  ambiguous, or external subtype declarations require manual migration.
- Remove the unused `prefab-terraform` artifact and compile-time GCP generator. This owner-approved removal needs no migration or deprecation; no replacement provider is included. Not automated: there is no replacement to migrate to; remove the dependency.
- Avro runtime support is now optional and lives in `prefab-avro`; applications using `AvroFormat` must add
  `prefab-avro` as a compile and runtime dependency and keep `prefab-avro-processor` on the annotation-processor path.
  The `AvroFormat` class name and package are unchanged. Not automated: adding a dependency to the application's
  `pom.xml` is a choice (only applications that use Avro need it); no source changes are required.
- The generated `{Aggregate}SseRegistry` (package `...infrastructure.http`) is replaced by the transport-neutral `{Aggregate}StreamPublisher` (package `...application`); several clients can now watch the same aggregate. Recipe: `be.appify.prefab.rewrite.MigrateSseRegistry` renames the type; calls to the registry's methods (`findById`, `register`) have no equivalent and need a hand edit.

### Deprecations

- `@Event(serialization = ...)` is deprecated in favour of `@Event(format = ...)`. Recipe: `be.appify.prefab.rewrite.MigrateEventSerialization`

### New Features

- Add `prefab-rewrite`, OpenRewrite recipes that upgrade an application from the previous minor version: `be.appify.prefab.rewrite.UpgradePrefab` raises every `be.appify.prefab` dependency version and migrates deprecated code.
- Add generated Thymeleaf screens, theme metadata, localization, and theme overrides.
- Add opt-in Micrometer observations and propagate message lineage across application boundaries.
- Add custom serialization formats for Prefab Streams state and in-process wall-clock punctuation.
- Add `prefab-maven-plugin` with the `install-agent-guidance` goal, which installs the cheat sheet, task recipes and reference docs of the Prefab version in use into an application project for Claude Code and `AGENTS.md`-based agents without overwriting project-specific instructions.

### Bug Fixes

- Fix audit timestamp handling and isolate SNS/SQS subscriptions between tests.
- Share Testcontainers instances between contexts when container reuse is disabled.
