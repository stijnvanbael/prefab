---
id: TASK-499
title: Publish configuration metadata for prefab properties and warn about unknown ones
status: To Do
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
- [ ] #1 Every application property of every Prefab runtime module has configuration metadata with a description and default
- [ ] #2 Renamed keys appear as deprecated metadata entries with their replacement
- [ ] #3 An application that sets an unknown `prefab.*` key gets a startup warning naming the key and the closest known key
- [ ] #4 A test keeps the metadata and the configuration reference in line
<!-- AC:END -->

## Definition of Done
<!-- DOD:BEGIN -->
- [ ] #1 All acceptance criteria are tested
- [ ] #2 The build is green
- [ ] #3 Code is clean (refactored)
<!-- DOD:END -->
