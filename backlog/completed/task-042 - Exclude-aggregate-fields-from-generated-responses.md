---
id: task-042
title: Exclude aggregate fields from generated responses
status: Done
assignee: []
created_date: '2025-11-29 11:08'
updated_date: '2026-11-29 20:40'
labels:
  - feature
  - rest
  - security
dependencies: []
priority: medium
ordinal: 484.375
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Some aggregate fields must never leave the server through generated responses: password hashes, internal scores,
embeddings. Today the workaround is a `@ViewOf` view without the field, which needs an extra record and endpoint.
Provide a field-level way to omit a field from generated responses (and from frontends other than REST) while keeping
it persisted and available to domain logic. Principal-dependent visibility is out of scope (TASK-322).
<!-- SECTION:DESCRIPTION:END -->

## Implementation Plan
<!-- SECTION:PLAN:BEGIN -->
Design (TASK-411 in mind: the rule must not be a REST-only feature):

1. `@Omit` (core, runtime retention) on an aggregate field; `@Omit(writeOnly = true)` keeps the field writable.
2. The omission is a fact of the shared manifest, not of the REST writer: `VariableManifest.omittedFromResponses()`
   and `ClassManifest.responseFields()`. REST uses it today; MCP, GraphQL and Thymeleaf frontends (TASK-127, 413, 415)
   ask the same question instead of re-implementing it.
3. Everything that would let a client read the value indirectly is a shared-layer rule: no `@Filter`/`@Autocomplete`
   on an omitted field, client-chosen sorting by it is rejected in the generated service (not the controller), a
   `@ViewOf` view cannot contain it.
4. Request side: a create/update parameter named like an omitted field is a compile error unless `writeOnly`.
5. Rejected placements: `@Id`, value-object components and events (shared with persistence and messaging, so a
   response-only omission is impossible there; follow-up).
6. Record the decision as an ADR so frontend authors know the contract.
<!-- SECTION:PLAN:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [x] #1 A field-level annotation or attribute omits the field from generated response records, OpenAPI, test clients and mothers of responses
- [x] #2 The field remains persisted, in events where declared, and usable by domain methods
- [x] #3 A request record never accepts an omitted field unless explicitly declared as write-only
- [x] #4 Annotation reference, cheat sheet and recipe are updated
<!-- AC:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
Decision recorded in decision-018. Summary of what was built:

- `@Omit` (core, `RUNTIME`, `writeOnly` attribute) on aggregate fields and polymorphic subtype fields.
- Frontend-neutral contract for TASK-411: `VariableManifest.omittedFromResponses()`/`writeOnly()` and
  `ClassManifest.responseFields()`/`omittedFieldNames()`. The REST response record (plain and polymorphic subtypes),
  its OpenAPI schema, the generated test clients and `{Type}ResponseAssert` all derive from `responseFields()`, so the
  field disappears from all of them. `fields()` is untouched, so persistence, events and domain logic keep the field
  (verified: the generated migration still has the column, the showcase test reads the stored value).
- Shared validation (`OmittedFields`, run for every aggregate, not by a REST plugin): `@Id`, `@Filter`/`@Filters`,
  `@Autocomplete`, a default `@GetList` sort property, a `@Create`/`@Update` parameter named like a non-`writeOnly`
  omitted field (AC #3), and `@Omit` outside an aggregate (value objects, events). `ViewWriter` rejects a `@ViewOf`
  component with an omitted name.
- Runtime: the generated `getList` service (plain and polymorphic) calls `SortRestrictions.rejectSortBy` so a client
  cannot sort by an omitted field; it is a service-layer rule, so any frontend gets it. Only emitted when an aggregate
  has omitted fields, so existing generated code is unchanged.
- Findings: a client-chosen sort leaked ordering of omitted fields; a name-matching request parameter would have let
  clients set the field (the create request is built from constructor parameters). Both are covered.
- Out of scope, follow-up TASK-434: omission inside value objects. `@Streaming` sources are hand-written and are not
  covered; a hand-written controller returning the aggregate bypasses `@Omit` (documented in decision-018).
- Docs: annotation reference (`@Omit`), cheat sheet (intent row, do-not row, package list), recipe
  `omit-response-fields.md` (+ index, `benchmark/contexts/recipes` copy list), generated-artefacts 6.4, benchmark task
  `rest-omit-field` (`benchmark/run.sh validate` passes). The per-project agent context does not list fields, so
  TASK-345 output is unchanged.
- Showcase: `Customer.internalNote` with `@Update annotate(...)` and `CustomerInternalNoteIntegrationTest`.
- Verified: `OmitFieldTest` (15), full annotation-processor suite (649), `SortRestrictionsTest`, benchmark harness
  tests incl. `RecipeDocumentationTest`/`WorkspaceFactoryTest`, and the showcase tests via `showcase-inmemory` (the
  Docker-based showcase variants need containers that are not available locally; CI runs them).
<!-- SECTION:NOTES:END -->
