---
id: TASK-428
title: Remove Spring MVC types from the generated application layer
status: To Do
assignee: []
created_date: '2026-11-29 20:30'
updated_date: '2026-11-29 20:30'
labels:
  - frontend
  - refactoring
milestone: m-8
dependencies: []
priority: high
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Two generated application-layer artefacts depend on Spring MVC (decision-016, gaps G6 and G7):

- request records hold `MultipartFile` for `Binary` parameters (`BinaryPlugin.requestBodyParameter`) and the
  service stores them with `StorageService`;
- push streaming (`StreamServiceWriter`) writes events straight into the `SseEmitter` registry generated in
  `infrastructure.http`.

An application without REST (TASK-412) must compile, and other frontends need a binary input and a stream they can
use. Introduce transport-neutral types (for example a `Binary` upload value in request records and a per-aggregate
stream publisher that SSE subscribes to) without changing the REST API.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 Generated services and request records compile without Spring MVC on the classpath
- [ ] #2 REST multipart uploads and SSE streams behave as before; existing showcase tests pass unchanged
- [ ] #3 The stream publisher can be subscribed to by another frontend (GraphQL subscriptions, TASK-413)
- [ ] #4 Generated-artefacts docs and the binary and streaming recipes are updated
<!-- AC:END -->
