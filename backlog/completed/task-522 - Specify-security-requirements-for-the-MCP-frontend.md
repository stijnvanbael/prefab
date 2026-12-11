---
id: TASK-522
title: Specify security requirements for the MCP frontend
status: Done
assignee: []
created_date: '2026-12-09 12:00'
updated_date: '2026-12-11'
labels:
  - security
  - mcp
milestone: m-15
dependencies: []
priority: high
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
TASK-127 exposes aggregate operations as MCP tools. An agent that calls these tools reads stored data, and stored
data can contain prompt injection: text written by one user that tells the agent of another user to call a
destructive tool. The MCP frontend is therefore the most AI-specific attack surface Prefab will have, and its
security must be specified before it is built.

Decide and add to TASK-127's acceptance criteria:
- read-only default: create, update and delete tools only when selected per operation;
- tools act as the end user (delegated token), never as a shared service account, so `@Security`, tenant and owner
  scoping (TASK-519) apply;
- destructive tools are marked as such in the tool annotations, so clients can ask for confirmation;
- tool results keep stored text as data (structured content, not instructions) and never include `@Omit` fields;
- tool calls are rate limited (TASK-520) and logged as security events (TASK-525).
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [x] #1 An ADR records the MCP security model: identity propagation, default exposure, destructive-tool marking, result handling, rate limits and audit
- [x] #2 TASK-127's acceptance criteria and description are updated with the decisions, and TASK-127 depends on this task
- [x] #3 The `backlog/prototypes/task-411` tools prototype is checked against the model, with gaps recorded
<!-- AC:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
- **Outcome:** decision-031 records the model; TASK-127 has the decisions as description text and acceptance criteria #6 to
  #12 and depends on this task (and on TASK-517, TASK-519, TASK-520 and TASK-525); TASK-525 got criterion #5 (tool-call
  event); decision-016 got an amendment for the MCP inheritance rule.
- **Beyond the five bullets of the description:** the threat is indirect prompt injection, which cannot be prevented, so the
  decision bounds its effect instead: one record per call (no bulk or filter-based writes), no tool that reaches outside the
  application (`openWorldHint=false`), a required token scope so a web-UI token cannot call the agent endpoint, token audience
  validation without forwarding, identity per request instead of per session, an `Origin` allow-list, bounded results, fixed
  error messages with no stored values, and no confirmation argument (the agent would fill it in).
- **Decided exceptions to existing rules:** writes need the operation's own `Frontend.MCP` selection (aggregate-level selection
  and `default=all` expose reads only); MCP rate limiting is on by default, unlike REST (decision-030), because the module is
  new and agents call faster than people.
- **Deferred:** withholding owner-bypass authorities (`ROLE_ADMIN`) from MCP callers needs the frontend in the owner scope of
  decision-029; recorded as a residual risk with the advice to issue agent tokens without them. A way to lower the destructive
  marking of a command is not offered. How a stricter write budget fits the single-capacity `RateLimiter` SPI is open for
  TASK-127.
- **Prototype check (AC #3):** table in decision-031 and a pointer in the prototype README. Checked by reading
  `ToolsFrontendPlugin`, `FrontendSelection`, `Access` and the `Todo` fixture; the prototype was not run or changed. Main gaps:
  aggregate-level selection exposes writes, `@Security(enabled = false)` and a missing `prefab-security` give anonymous tools,
  no annotations, results return the aggregate (so `@Omit` fields would leak), unmapped exceptions, no rate limit or audit.
- **Not verified here:** the exact Spring AI MCP server properties (transport, stateless mode) and whether the security context
  reaches the tool-handling thread; TASK-127 criteria #7 require tests for both.
- No public behaviour changed, so no reference docs, cheat sheet, recipe or benchmark change; those come with TASK-127.
<!-- SECTION:NOTES:END -->
