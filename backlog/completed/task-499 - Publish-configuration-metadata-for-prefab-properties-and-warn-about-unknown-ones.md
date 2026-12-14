---
id: TASK-499
title: Publish configuration metadata for prefab properties and warn about unknown ones
status: Done
assignee: []
created_date: '2026-12-07 12:00'
labels:
  - configuration
  - developer-experience
milestone: m-14
dependencies: []
priority: medium
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Prefab reads its application properties through 27 `@Value("${prefab....}")` injections and a handful of
`@ConfigurationProperties`, and only `prefab-postgres` ships `additional-spring-configuration-metadata.json`. IDEs
therefore offer no completion or documentation for most `prefab.*` keys, and a typo or a renamed key is silently
ignored: TASK-498 found eight test configurations that kept setting a key removed by TASK-459. TASK-478 and TASK-479
will rename more keys during 1.x.

1. Bind the properties of each module through `@ConfigurationProperties` records (keeping the key names), so the Spring
   Boot configuration processor generates metadata with descriptions and defaults. Keys that generated code reads through
   placeholders stay valid.
2. Declare renamed keys as deprecated in the metadata, with their replacement, so IDEs and
   `spring-boot-properties-migrator` report them.
3. At startup, log one warning that lists `prefab.*` keys no Prefab module recognises, with the closest known key
   ("did you mean ...?").
4. Make `ConfigurationReferenceTest` compare the metadata with `backlog/docs/configuration.md`.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [x] #1 Every application property of every Prefab runtime module has configuration metadata with a description and default
- [x] #2 Renamed keys appear as deprecated metadata entries with their replacement
- [x] #3 An application that sets an unknown `prefab.*` key gets a startup warning naming the key and the closest known key
- [x] #4 A test keeps the metadata and the configuration reference in line
<!-- AC:END -->

## Definition of Done
<!-- DOD:BEGIN -->
- [x] #1 All acceptance criteria are tested
- [x] #2 The build is green
- [x] #3 Code is clean (refactored)
<!-- DOD:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
- **Metadata, one mechanism per case.** The six existing `@ConfigurationProperties` classes (`prefab-thymeleaf`,
  `prefab-openapi`, `prefab-streams-postgres`, `-mongodb`, `-sns-sqs`) now generate
  `spring-configuration-metadata.json` (the `spring-boot-configuration-processor` is an optional dependency; Javadoc and
  `@DefaultValue` feed description and default). Keys that are read through `@Value`, `Environment`, `Binder`,
  `@ConditionalOnProperty` or generated-code placeholders are declared in each module's
  `additional-spring-configuration-metadata.json`, which is Spring Boot's mechanism for exactly that. Deviation from the
  task text: I did not rewrite the 27 `@Value` injections into `@ConfigurationProperties` records. They are shared across
  modules (`prefab.dlt.*`, `prefab.streams.tracing.*`), read by generated code, or bound to `DataSize`/`Duration` through
  `Binder`; converting them changes bean signatures and the generated sources for no extra metadata. The keys stay valid.
- A key is declared once, in the lowest module that reads it: `prefab-core` for `prefab.dlt.*`, `prefab.list.*`,
  `prefab.input.*`, `prefab.rate-limit.*`, `prefab.security.events.*`, `prefab.full-text.language` and the new
  `prefab.configuration.warn-unknown`; `prefab-streams` for the tracing and inbox keys shared by all backends.
- **Deprecated entries (AC #2):** `prefab.dlt.name`, `prefab.dlt.retries.multiplier`, `.initial-interval-ms` and
  `.max-interval-ms` are `deprecation.level=error` entries with their replacement, mirroring the `ChangePropertyKey`
  steps of `MigrateDeadLetterProperties`; a test requires one entry per rename of `rewrite/.../prefab.yml`.
- **Startup warning (AC #3):** `UnknownPropertiesCheck` (`prefab-core`, `SmartInitializingSingleton`, registered by
  `UnknownPropertiesConfiguration`) reads the metadata of every module on the class path, walks the `prefab.*` names of
  the environment through Spring's `ConfigurationPropertySources` (so relaxed binding and indexed keys work), and logs one
  warning with the closest known key (Levenshtein, tolerance `max(3, length/4)`) or the replacement of a renamed key.
  Map, list and set properties accept entries below them. Environment variables are skipped: the mapping from
  `PREFAB_STREAMS_SNS_SQS_...` to a dashed key is ambiguous, and a false warning is worse than a missed one.
  `prefab.configuration.warn-unknown=false` switches it off, for applications with their own `prefab.*` keys.
- **Tests (AC #4):** `ConfigurationReferenceTest` now also requires metadata for every key a runtime artifact reads, a
  description for every entry, metadata and the property table of `configuration.md` to list the same keys, equal
  defaults (durations compared as durations), deprecated entries for the recipe renames, and that every
  `application*.yml/properties` in `examples/` and `benchmark/` sets only declared `prefab.*` keys.
  `UnknownPropertiesCheckTest` covers the check, including a context start; the in-memory showcase starts without the
  warning.
- Docs: `configuration.md` (new row and "Unknown properties and IDE support"), `troubleshooting.md`, cheat sheet row,
  changelog. No recipe or benchmark task: no new application-building intent, the cheat sheet row tells agents to take
  keys from `configuration.md`. Not a breaking change, no upgrade recipe.
- Environment cache: five poms gained a dependency and an explicit `<proc>full</proc>` (CI's JDK 25 does not discover the
  configuration processor on the class path by itself); setup script key updated to `poms=c7797d25101c`. A `SessionStart`
  hook (`.claude/hooks/session-start.sh`) now reinstalls the reactor when the poms differ from the last install, so the
  Maven cache no longer depends on a manual key bump (images still do).
- Side finding: `PrefabTestContainerProperties` (`prefab-test`) is never registered or read (see the follow-up task), so no
  metadata is generated from it; the `prefab.test.*` keys are declared by hand.
<!-- SECTION:NOTES:END -->
