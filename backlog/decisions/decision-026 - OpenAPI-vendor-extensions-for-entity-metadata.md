---
id: decision-026
title: Publish entity metadata as OpenAPI vendor extensions
date: '2026-12-08'
status: accepted
related_tasks:
  - TASK-512
---

## Context

Client generators (such as the Prefab Flutter scaffolder) build screens from the OpenAPI document, but the document
lacks what Prefab knows: the aggregate an operation belongs to, searchable and sortable fields, the default sort, the
title field, labels, and the link from a view to its aggregate. The annotations that hold this are `SOURCE` retention,
so SpringDoc cannot read them at runtime.

## Decision

- The annotation processor generates one `{Entity}OpenApiMetadata` configuration per exposed aggregate and per view
  with a read operation. It registers an `EntityOpenApiCustomizer` (module `prefab-rest`) that writes `x-prefab-*`
  extensions into the document. One mechanism covers aggregates, views (whose class Prefab does not own) and
  operations, instead of Swagger annotations on some generated types and customizers for the rest.
- Names follow issue #376: `x-prefab-aggregate`, `x-prefab-kind`, `x-prefab-view-of`, `x-prefab-searchable`,
  `x-prefab-sortable`, `x-prefab-default-sort`, `x-prefab-title-field`, plus the standard `title` per property.
- `x-prefab-aggregate` holds the entity name (`Product`), not the schema key (`ProductResponse`), so it identifies the
  collection for an aggregate, its operations and a view alike. A view's operations carry the view's name.
- `x-prefab-default-sort` is a string for one sort order and a list of strings for several, mirroring repeated `sort`
  request parameters.
- `internal` only occurs for an `Exposure.INTERNAL` aggregate that still exposes an operation explicitly; a fully
  internal aggregate has no REST artefacts and therefore no schema.
- Searchable is the `FULL_TEXT` filter fields; sortable is every stored scalar response field of an aggregate with
  `@GetList`; the title field is `@DisplayField` or the only text field named `name`, `title` or `label`.
  Polymorphic aggregates get the entity-level extensions only.
- Operations are matched through the controller tag (the entity name), so hand-written controllers stay untouched.

## Consequences

The names are public contract once released. They were not yet validated against a real consumer (PF-78 in
prefab_flutter); until then they are listed as new features, and a rename would be a breaking change with a recipe.
