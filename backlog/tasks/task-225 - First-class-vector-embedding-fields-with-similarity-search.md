---
id: TASK-225
title: First-class vector embedding fields with similarity search
status: To Do
assignee: []
created_date: '2026-11-29 12:00'
updated_date: '2026-11-29 12:00'
labels:
  - feature
  - new-module
  - persistence
dependencies: []
priority: medium
ordinal: 143000
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Embeddings can be stored today with `@DbColumn(type = "vector(N)", converter = ...)` and a hand-written converter
(feature guide §7.13 cookbook), but the pgvector extension, index, converters and similarity queries remain
hand-written per field. Add an optional `prefab-vector` module with an `@Embedding(dimensions = N)` annotation that
builds on `@DbColumn` and generates the rest.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 `@Embedding` generates the `vector(N)` column, the extension migration and an IVFFlat or HNSW index with configurable parameters
- [ ] #2 Converters for `float[]` are auto-configured; no hand-written converter is needed
- [ ] #3 A similarity query (nearest N by the configured distance function, optionally combined with `@Filter` fields and tenant scoping) is generated on the repository and optionally exposed on the list endpoint
- [ ] #4 Embedding fields are omitted from responses by default (TASK-042)
- [ ] #5 Testcontainers tests with the pgvector image cover migration, round trip and ranking; the in-memory backend either supports similarity or fails clearly
- [ ] #6 modules.md, annotation reference, the §7.13 cookbook, cheat sheet and a recipe are updated
<!-- AC:END -->
