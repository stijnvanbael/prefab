---
id: TASK-411
title: 'Spike: frontend extension contract'
status: To Do
assignee: []
created_date: '2026-11-29 12:00'
updated_date: '2026-11-29 12:00'
labels:
  - spike
  - architecture
  - frontend
milestone: m-8
dependencies: []
priority: high
type: spike
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
REST is hard-wired today: the annotation processor writes controllers, request records, OpenAPI metadata and HTTP
test clients next to the services. MCP, GraphQL and Thymeleaf frontends need the same operations without duplicating
business logic, validation, security or tenant handling.

Define the contract between the generated application layer and a frontend plugin:

- The operation model a frontend receives: aggregates, `@Create`/`@Update`/`@Delete`/`@GetById`/`@GetList`, filters,
  sorting and paging, `@ViewOf` views and `ViewCommands`, `@Download`, `@Streaming`, `@Autocomplete`, parents,
  `@Security`, `@Doc` and `@Example`.
- How an application chooses which operations each frontend exposes (TASK-127 proposed an `endpoints` attribute; the
  existing `Exposure` setting is a candidate to extend), and the default when several frontends are present.
- Which concerns stay in the shared service layer (validation, authorization, tenant scoping, error/problem mapping,
  transactions) and which are frontend-specific (naming, paths, protocol errors, test clients).
- How the per-project agent context (TASK-345) and AsyncAPI/OpenAPI documentation describe several frontends.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 The contract is recorded as an ADR, including exposure selection and defaults for one and for several frontends
- [ ] #2 A prototype shows two frontends (REST and a minimal second one) generated from the same aggregate, sharing one service and its security
- [ ] #3 Gaps in the current generated service layer (logic that lives only in controllers today) are listed with follow-up tasks
- [ ] #4 TASK-412, TASK-127, TASK-413 and TASK-414 are updated to match the decision
<!-- AC:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
Input from TASK-042 (decision-015), to take into account in the contract:

- **Response model**: a frontend builds its output from `ClassManifest.responseFields()`, never `fields()`; `@Omit`
  fields are excluded. The check lives in the manifest, so it holds for every frontend.
- **Gap found, now closed for sorting**: client-provided `Pageable` sort reached the repository unchecked, so a
  frontend could sort by any property. The generated list service now rejects sorting by an omitted field
  (`SortRestrictions`). The general rule "which properties may a client sort and filter by" still lives only in
  controller conventions and should be a shared service-layer rule.
- **Gap, open**: the mapping from aggregate to response (`toResponse`/`from`) is generated inside the REST
  controller package (`infrastructure.http`), so a second frontend has no shared output model to start from.
<!-- SECTION:NOTES:END -->
