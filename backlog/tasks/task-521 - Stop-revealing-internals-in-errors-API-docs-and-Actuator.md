---
id: TASK-521
title: Stop revealing internals in errors, API docs and Actuator
status: To Do
assignee: []
created_date: '2026-12-09 12:00'
labels:
  - security
  - rest
milestone: m-15
dependencies: []
priority: medium
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Reconnaissance is the first step of an automated attack. Three sources help it today:
- `MultipartExceptionHandler` returns the raw exception message, and `PrefabProblemExceptionHandler` passes
  constraint-violation messages, which can contain internal property paths and values;
- the OpenAPI document (and the Prefab `x-prefab-*` extensions of decision-026) is a complete map of the API and is
  reachable wherever the chain permits it;
- Actuator endpoints depend on the application's configuration.

Error bodies keep their domain messages, but no exception internals. API documentation and Actuator are only reachable
anonymously in an explicitly local or development setup.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 Error bodies contain only Prefab-authored or domain messages; exception messages of framework and library exceptions are logged, not returned; tests cover multipart, constraint and unexpected errors
- [ ] #2 With `prefab-security`, `/v3/api-docs/**`, Swagger UI and AsyncAPI documents require authentication unless a documented property or profile allows anonymous access
- [ ] #3 With `prefab-security` and Actuator present, only `health` (without details) is anonymous by default
- [ ] #4 Configuration reference, feature guide §7.19, cheat sheet and recipe describe the defaults; the changelog follows decision-027 for any behaviour change
<!-- AC:END -->
