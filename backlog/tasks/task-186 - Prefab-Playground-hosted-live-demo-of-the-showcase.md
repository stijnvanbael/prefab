---
id: TASK-186
title: 'Prefab Playground: hosted live demo of the showcase'
status: To Do
assignee: []
created_date: '2026-05-08'
updated_date: '2026-11-29 12:00'
labels:
  - dx
  - documentation
dependencies: []
priority: low
ordinal: 150000
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Prospective adopters still need Java 25, Maven and a clone to see Prefab work. Host a public, read-mostly demo of the
showcase so the generated API can be explored in a browser. The in-memory backend (TASK-175, `showcase-inmemory`) and
local run (TASK-382) remove the need for managed infrastructure, so the demo needs no credentials.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 The showcase runs publicly on a free-tier host from the `showcase-inmemory` variant, resetting its data periodically
- [ ] #2 Swagger UI and the AsyncAPI documentation are reachable; once available, the Thymeleaf frontend (milestone m-9) is the landing UI
- [ ] #3 A landing page maps visible endpoints and screens back to the annotations that generated them
- [ ] #4 A workflow redeploys on every release tag; the URL is linked from the readme and developer guide
- [ ] #5 Abuse limits (rate limiting, payload size) protect the demo
<!-- AC:END -->
