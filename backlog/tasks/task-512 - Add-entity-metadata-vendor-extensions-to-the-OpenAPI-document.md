---
id: TASK-512
title: Add entity metadata vendor extensions to the OpenAPI document
status: To Do
assignee: []
created_date: '2026-12-08 10:30'
labels:
  - rest
  - openapi
  - documentation
dependencies: []
references:
  - 'https://github.com/stijnvanbael/prefab/issues/376'
priority: medium
type: feature
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
GitHub issue #376. Prefab Flutter (`prefab_flutter`) scaffolds annotated Dart models from a Prefab service's OpenAPI
document, but metadata the backend already knows is missing from it: which operations belong to one aggregate,
searchable and sortable fields, the default sort, the title field, human-readable labels, the link from a `@ViewOf`
view to its aggregate, and which aggregates are `Exposure.INTERNAL`.

Add optional OpenAPI specification extensions (`x-` keys) to the document SpringDoc produces. A document without them
stays valid and consumers keep today's behaviour.

| Extension | On | Value | Meaning |
|---|---|---|---|
| `x-prefab-aggregate` | each operation of a collection, and the schema | aggregate schema name (`Product`) | groups operations into one aggregate |
| `x-prefab-kind` | schema | `aggregate`, `view` or `internal` | read-only views; internal ones are skipped |
| `x-prefab-view-of` | schema of a view | aggregate schema name | links a view to its aggregate |
| `x-prefab-searchable` | property | `true` | the field is searched by `q` |
| `x-prefab-sortable` | property | `true` | the field can be sorted on |
| `x-prefab-default-sort` | schema | `name,asc` (Spring `sort` syntax) | default sort of the list |
| `x-prefab-title-field` | schema | property name | property used as the item title |
| `title` (standard) | property | label | human-readable label |

The names are not yet validated against a real Prefab document (PF-78 in prefab_flutter), so they are open to change.
The consumer-side write-up is `decision-4` (PF-77) in prefab_flutter.

Starting points: `PrefabOpenApiConfiguration` (`rest` module) already customises properties for `@Doc`/`@Example`;
operation and schema-level extensions need an `OperationCustomizer` / `OpenApiCustomizer`, fed by metadata the
annotation processor already resolves (`ExposureResolver`, `ViewOperations`, `@GetList`/`@Filter` settings).
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 Analysis recorded in this task: where each piece of metadata comes from (annotation processor vs. runtime reflection) and how it reaches the SpringDoc customizers; open questions (names, `internal` handling) settled or raised.
- [ ] #2 Every extension in the table is emitted on the stated element, and omitted when the source metadata is absent.
- [ ] #3 Aggregates with `Exposure.INTERNAL` are marked `x-prefab-kind: internal`; `@ViewOf` views are marked `view` with `x-prefab-view-of`.
- [ ] #4 A document produced without any Prefab metadata is unchanged and still valid.
- [ ] #5 Tests cover each extension, including a real generated document (example module) and the no-extension case.
- [ ] #6 Reference docs in `backlog/docs/`, the cheat sheet and recipe, and a benchmark task are updated, or the PR explains why not.
- [ ] #7 Decision recorded as an ADR in `backlog/decisions/` for the extension names and their stability.
<!-- AC:END -->
