---
id: TASK-127
title: 'MCP frontend: expose aggregate operations as MCP tools'
status: To Do
assignee: []
created_date: '2026-04-18 09:07'
updated_date: '2026-12-11'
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
  - TASK-517
  - TASK-519
  - TASK-520
  - TASK-522
  - TASK-525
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

The security model is decision-031 (TASK-522). In short: MCP is **read-only by default** (a selection on the aggregate
exposes only `@GetById` and `@GetList`; create, update and delete need the operation's own selection); tools **act as the
end user** with a bearer token validated for this application's audience, so `@Security`, tenant and owner scope apply
and a foreign record is "not found"; update and delete tools are **marked destructive** in the tool annotations; results
are **structured data** from `responseFields()` with fixed error messages and no prose around stored values; calls are
**rate limited** and **logged as security events** without arguments or results. The check of the TASK-411 prototype
against that model lists the gaps this task closes.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 `@Create`, `@Update`, `@Delete`, `@GetById` and `@GetList` operations selected with `frontends = Frontend.MCP` (decision-016) become MCP tools with JSON schemas derived from request records, delegating to the shared services
- [ ] #2 Tool names and descriptions derive from the aggregate and operation and can be overridden with `@Doc`; `@Example` values appear in the schemas
- [ ] #3 Validation errors and authorization failures are returned as MCP tool errors with fixed messages that never contain a stored or submitted value; the MCP adapter enforces each tool's `@Security` rule and tenant scoping applies to the MCP caller
- [ ] #4 The showcase exposes at least two aggregates over MCP, covered by tests with an MCP client
- [ ] #5 Annotation reference, feature guide, cheat sheet entry, recipe and a benchmark task are added
- [ ] #6 Read-only default (decision-031 §1): a selection on the aggregate or `prefab.frontend.mcp.default=all` exposes only `@GetById` and `@GetList`; create, update and delete become tools only when the operation itself selects `Frontend.MCP`; the operation model has a `mutating` trait; one record per call; `@Security(enabled = false)` or an unsupported operation kind that selects MCP is a compile error; `prefab-mcp` requires `prefab-security`
- [ ] #7 Tools act as the end user (§2): Streamable HTTP with a bearer token whose audience is validated and that is never forwarded; identity from every request, not from a session; no service account, no stdio; required scope `SCOPE_mcp` (`prefab.mcp.required-authority`); `Origin` allow-list; the request body limit applies. Tests with an MCP client use two principals and an administrator, and show that another principal's record answers like an absent one
- [ ] #8 Every tool carries `readOnlyHint`, `destructiveHint`, `idempotentHint` and `openWorldHint` per the table of decision-031 §3 (update and delete are destructive); a test asserts them for each operation kind
- [ ] #9 Results are `structuredContent` with an `outputSchema` from `ClassManifest.responseFields()`; a test with an `@Omit` field shows it in neither; the text content block is the JSON of the same structure; no message embeds a stored value; results over `prefab.mcp.max-result-bytes` are a tool error; list tools use a lower default page size
- [ ] #10 `tools/call` and `resources/read` are rate limited over the `RateLimiter` SPI with budgets separate from REST and a stricter budget for mutating calls, on by default and answered as a tool error with the retry delay (§5)
- [ ] #11 Every tool call produces a TASK-525 security event (tool, aggregate, operation, kind, outcome, pseudonymous principal, token client id, request id) and a counter; a test shows that arguments and results are not logged
- [ ] #12 The feature guide and recipe state the residual prompt-injection risk, the advice to issue agent tokens without bypass authorities, and the example alert; the agent context describes the MCP tools with their destructive marking
<!-- AC:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
Note from TASK-042: build tool output schemas from `ClassManifest.responseFields()` so `@Omit` fields never appear in MCP results. See decision-018.
<!-- SECTION:NOTES:END -->
