---
id: TASK-127
title: 'MCP frontend: expose aggregate operations as MCP tools'
status: To Do
assignee: []
created_date: '2026-04-18 09:07'
updated_date: '2026-12-09'
labels:
  - mcp
  - frontend
  - feature
  - new-module
milestone: m-8
dependencies:
  - TASK-411
  - TASK-425
  - TASK-426
  - TASK-429
  - TASK-430
  - TASK-431
  - TASK-522
priority: medium
ordinal: 142000
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
AI agents increasingly drive business applications through the Model Context Protocol. Add an optional `prefab-mcp`
frontend on the contract of TASK-411 that exposes aggregate operations as MCP tools (and, where useful, read
operations as MCP resources) on the Spring AI MCP server, so an application can serve agents without hand-written
tool classes.

The original proposal (an `endpoints = {REST, MCP}` attribute and extracting REST into `prefab-rest`) is now split:
exposure selection is decided in TASK-411 and the REST extraction is TASK-412.

Not to be confused with TASK-401's candidate "Prefab MCP server", which helps agents *build* Prefab applications.

Decision-016 settles exposure selection: MCP is the frontend `Frontend.MCP` with default policy `EXPLICIT`, so
nothing is exposed until `@Aggregate(frontends = Frontend.MCP)` or an operation's `frontends` selects it (an
application can switch the default with `-Aprefab.frontend.mcp.default=all`). Tool descriptions come from
operation-level `@Doc` (TASK-431). The MCP tool-name override, if needed, is an annotation in `prefab-mcp`, not in
`prefab-core`. The MCP adapter enforces each tool's `Access` rule from the shared operation model (decision-016;
TASK-424 was rejected because service calls remain trusted in-process calls). Validation and parent scoping come from
the shared service (TASK-425 and TASK-426); MCP maps the service error vocabulary of TASK-429 to tool errors. The
`backlog/prototypes/task-411` tools frontend is a starting point.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 `@Create`, `@Update`, `@Delete`, `@GetById` and `@GetList` operations selected with `frontends = Frontend.MCP` (decision-016) become MCP tools with JSON schemas derived from request records, delegating to the shared services
- [ ] #2 Tool names and descriptions derive from the aggregate and operation and can be overridden with `@Doc`; `@Example` values appear in the schemas
- [ ] #3 Validation errors and authorization failures are returned as MCP tool errors; the MCP adapter enforces each tool's `@Security` rule and tenant scoping applies to the MCP caller
- [ ] #4 The showcase exposes at least two aggregates over MCP, covered by tests with an MCP client
- [ ] #5 Annotation reference, feature guide, cheat sheet entry, recipe and a benchmark task are added
<!-- AC:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
Note from TASK-042: build tool output schemas from `ClassManifest.responseFields()` so `@Omit` fields never appear in MCP results. See decision-018.
<!-- SECTION:NOTES:END -->
