---
id: TASK-552
title: Remove or wire the unused PrefabTestContainerProperties
status: To Do
assignee: []
created_date: '2026-12-14 09:00'
labels:
  - configuration
  - testing
milestone: m-14
dependencies: []
priority: low
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
`prefab-test` has a public `PrefabTestContainerProperties` record under `prefab.test`, but nothing registers or reads it:
the container names are read through `TestContainerNameResolver` and `PropertyResolver`. It also declares
`prefab.test.kafka.schema-registry.container-name`, while the code reads `prefab.test.schema-registry.container-name`.
TASK-499 therefore declares the `prefab.test.*` keys by hand in `additional-spring-configuration-metadata.json`.

Decide: remove the record (check japicmp and the API tier), or bind it for real and let the configuration processor
generate the metadata, with one key name for the schema registry container.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 No unused public properties type remains in `prefab-test`, or it is the single source of the `prefab.test.*` keys
- [ ] #2 `ConfigurationReferenceTest` still passes
<!-- AC:END -->
