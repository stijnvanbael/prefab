---
id: TASK-379
title: Ship OpenRewrite recipes to upgrade Prefab applications
status: Done
assignee: []
created_date: '2026-11-24 10:00'
updated_date: '2026-12-02 08:00'
labels:
  - dx
  - agents
  - productivity
dependencies:
  - TASK-179
priority: medium
type: feature
ordinal: 208000
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Prefab is pre-1.0 and its API still moves: deprecations such as the mutable `@Update void` pattern (TASK-176),
renamed attributes, annotations moving packages. Every application then has to be migrated by hand, and an agent
migrating it works from a changelog it may not have, against docs for a version it may not use (TASK-350). Upgrades
that take an afternoon get postponed, and stale applications miss fixes.

OpenRewrite recipes make an upgrade one command (`mvn rewrite:run` with Prefab's recipe), deterministic and
reviewable, and they double as a precise description of each breaking change. They fit the semantic-versioning
contract (TASK-179) and the stable API surface (TASK-367).
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [x] #1 A `prefab-rewrite` module publishes a recipe per release that upgrades applications from the previous minor version (dependency versions plus code changes)
- [x] #2 Every deprecation or breaking change in the stable API (TASK-367) comes with a recipe or a documented reason why it cannot be automated; the release checklist enforces this
- [x] #3 Recipes are tested with OpenRewrite's before/after tests, and the showcase compiled against the previous release upgrades cleanly in CI
- [x] #4 The CHANGELOG (TASK-179) and the agent guidance tell users and agents to run the recipe first
<!-- AC:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
**Module.** `rewrite` (`prefab-rewrite`, added to the release manifest) holds the recipes. The entry point
`be.appify.prefab.rewrite.UpgradePrefab` lives in `META-INF/rewrite/prefab.yml`, which Maven filters with
`@project.version@`: the recipe artifact version *is* the target version, so every release publishes its own upgrade
recipe and applications run `rewrite-maven-plugin:run` with `prefab-rewrite:<release>`. Spring Boot's parent switches
resource filtering to `@...@`, hence the delimiter.

**Recipes.**
- `UpgradePrefabDependencies` is a plain-XML recipe instead of OpenRewrite's `UpgradeDependencyVersion`: that one
  resolves the target version from a repository, which fails for a release that is not on Central yet and makes tests
  network-dependent. It sets parent, dependency, plugin and annotation-processor-path versions and the property that
  holds them.
- `MigrateEventSerialization` rewrites the deprecated `@Event(serialization = ...)` attribute to `format = ...`.
- `MigrateSseRegistry` renames the generated `{Aggregate}SseRegistry` to `{Aggregate}StreamPublisher` (TASK-428). It
  was found by running the recipe on the 0.13.2 Kafka example: the rename was missing from the changelog and breaks
  applications that inject the registry. Calls to the registry's methods stay manual.

**Tests.** One before/after `RewriteTest` per recipe. The previous release's API is stubbed with `dependsOn`, so the
tests survive removal of the deprecated API; `UpgradePrefabRecipeTest` checks that the declarative recipe loads, names
this release and migrates to classes that exist in `prefab-core`.

**Release checklist (AC #2).** `release.sh` now requires every entry under `### Breaking Changes` and the new optional
`### Deprecations` of the release section to end with ``Recipe: `<name>` `` (a recipe that exists in `rewrite/`) or
`Not automated: <reason>`; `release/test-release-flow.sh` covers missing marker, unknown recipe and empty reason. The
rule is also in AGENTS.md (living document rule, item 5). Deprecations that shipped before this task
(`DomainEventPublisher`, `Key.register`, `@Update void`, terraform removal) are listed with their reason in
`backlog/docs/upgrading.md`.

**Real-application check (AC #3).** `rewrite/verify-showcase-upgrade.sh` takes the showcase as the previous release
shipped it, runs the recipe through the real OpenRewrite Maven plugin, compiles the result against this build and runs
the recipe again to prove it is idempotent. CI runs it whenever the `rewrite` module is selected (a change to the
module or to anything it depends on, such as `prefab-core`). Release 0.13.2 predates the showcase, so the script
reports a skip until the first release that contains it; that is the follow-up to watch. Running the recipe by hand on
the 0.13.2 Kafka example confirmed the version bump and the registry rename end to end; the example still needs the
manual registry-method edit, which is why it is not a stand-in for the showcase.

**Guidance (AC #4).** CHANGELOG.md starts with an "Upgrading" section (run the recipe first), plus
`backlog/docs/upgrading.md`, a cheat sheet entry and "Do not", the recipe `recipes/upgrade-prefab.md` (index, benchmark
copy list, `RecipeDocumentationTest` source root), the modules table and the developer guide index. Benchmark task
`upgrade-event-format` mirrors the event serialization step. The per-project generated agent context
(TASK-345) is unaffected: nothing it describes changed.

**Follow-ups.** TASK-447 to TASK-451 (package moves, removals) each add their recipe or `Not automated` reason
to the changelog; `MigrateEventSerialization` points at `be.appify.prefab.avro.format.AvroFormat` and must follow
TASK-423 when Avro moves out of `prefab-core`. Not verified locally: the benchmark task needs Docker (`validate`), and
Maven Central rate-limited the sandbox during OpenRewrite's own POM downloads, so the plugin run needed a retry.
<!-- SECTION:NOTES:END -->
