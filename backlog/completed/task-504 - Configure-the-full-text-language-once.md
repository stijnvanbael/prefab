---
id: TASK-504
title: Configure the full-text language once
status: Done
assignee: []
created_date: '2026-12-07 12:00'
labels:
  - configuration
  - postgres
milestone: m-14
dependencies: []
priority: low
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
A non-default full-text language is configured twice: the compiler option `-Aprefab.fullText.language` decides the
language of the generated PostgreSQL index, and the application property `prefab.full-text.language` the language of the
queries. The configuration reference says the two must be equal; when they differ, queries do not use the index and
results differ from what the index would return, without any error. TASK-478 aligns the spelling but not the duplication.

Let the processor record the compile-time language in generated metadata and make it the runtime default, so only the
compiler option is needed. Warn at startup when an explicit runtime value differs from the language the indexes were
generated with.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [x] #1 An application that sets only the compiler option queries with the same language
- [x] #2 A runtime value that differs from the generated indexes' language produces a startup warning
- [x] #3 The configuration reference and full-text documentation describe one setting
<!-- AC:END -->

## Definition of Done
<!-- DOD:BEGIN -->
- [x] #1 All acceptance criteria are tested
- [x] #2 The build is green
- [x] #3 Code is clean (refactored)
<!-- DOD:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
- The annotation processor writes `META-INF/prefab/full-text.properties` (`language=<option value>`) once per
  compilation that has an aggregate with a `FULL_TEXT` filter (`FullTextLanguageMarker`, written after the global files).
- `FullTextLanguageSettings` (prefab-core) reads every copy on the classpath. The query language is the property, else
  the generated language, else `simple`. Modules that generated indexes with different languages have no common
  default. A property that differs (case-insensitive) from the generated language is a mismatch.
- `PrefabJdbcConfiguration` builds the executor from these settings and logs a warning for a mismatch (AC #2).
  `PrefabMongoConfiguration` uses the same default; MongoDB needs no warning because its index is built at startup with
  the property value, and the generated `MongoIndexConfiguration` now falls back to the compiler option instead of
  `simple`.
- Docs: configuration reference, `@Filter` reference, troubleshooting, cheat sheet, generated artefacts §6.18, Spring
  property metadata, `Filter` Javadoc, changelog. No recipe covers full-text search and the benchmark template has no
  per-task compiler options, so no recipe or benchmark task was added.
- Tests: `FullTextLanguageSettingsTest`, `PrefabJdbcConfigurationFullTextLanguageTest`, new cases in
  `DbMigrationWriterTest` and `MongoIndexWriterTest`.
<!-- SECTION:NOTES:END -->
