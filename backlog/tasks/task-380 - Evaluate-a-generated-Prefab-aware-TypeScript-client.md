---
id: TASK-380
title: Evaluate a generated Prefab-aware TypeScript client
status: To Do
assignee: []
created_date: '2026-11-24 10:00'
updated_date: '2026-11-29 12:00'
labels:
  - frontend
  - productivity
  - spike
milestone: m-8
dependencies:
  - TASK-411
priority: low
type: spike
ordinal: 209000
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
For applications with a hand-written web or mobile frontend, most remaining effort is calling the API: paging and
filtering lists, forms mirroring request records and their validation, handling 400 responses, binary fields and
autocomplete. Generic OpenAPI generators know nothing about Prefab's conventions. Prefab knows all of this at compile
time, so a typed TypeScript client (with validation schemas and list/filter/paging helpers) could be generated and
versioned with the application.

The admin-UI candidate of the original task moved to the "Thymeleaf frontend" milestone (TASK-414). Related: TASK-320
(backend-for-frontend spike), TASK-382 (local run as the backend for frontend development), TASK-411 (frontend
contract).
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 Compare a Prefab-aware generated client with a standard OpenAPI generator on the showcase: hand-written code, type safety for filters and paging, and the effort for an agent to build a list-and-form screen
- [ ] #2 Decide whether the client is a frontend on the TASK-411 contract, an OpenAPI post-processor or a separate build plugin
- [ ] #3 Recommend build, defer or reject in an ADR, with follow-up tasks for what is accepted
<!-- AC:END -->
