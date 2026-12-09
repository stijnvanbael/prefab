---
id: TASK-522
title: Specify security requirements for the MCP frontend
status: To Do
assignee: []
created_date: '2026-12-09 12:00'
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
- [ ] #1 An ADR records the MCP security model: identity propagation, default exposure, destructive-tool marking, result handling, rate limits and audit
- [ ] #2 TASK-127's acceptance criteria and description are updated with the decisions, and TASK-127 depends on this task
- [ ] #3 The `backlog/prototypes/task-411` tools prototype is checked against the model, with gaps recorded
<!-- AC:END -->
