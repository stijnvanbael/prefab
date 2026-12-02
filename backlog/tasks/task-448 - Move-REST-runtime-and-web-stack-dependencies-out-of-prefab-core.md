---
id: TASK-448
title: Move REST runtime and web-stack dependencies out of prefab-core
status: To Do
assignee: []
created_date: '2026-12-01 12:00'
labels:
  - refactoring
  - breaking-change
  - rest
  - frontend
  - api-boundary
milestone: m-11
dependencies:
  - TASK-412
  - TASK-429
priority: high
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Found in the pre-1.0 API boundary scan (decision-020, rule 3). Complements TASK-412, which moves REST *generation*
into `prefab-rest`.

`prefab-core` depends at compile scope on `spring-boot-starter-web`, `spring-boot-starter-actuator` and
`error-handling-spring-boot-starter`, so every application, including Streams-only and Thymeleaf-only ones, gets the
servlet web stack, actuator and the REST error-handling starter. It also contains REST/servlet runtime:
`core.binary.BinaryControllerUtil`, `core.binary.MultipartBinaryUpload`, `core.stream.SseStreams`,
`core.spring.MultipartExceptionHandler`, the `MultipartFile*Validator` classes in `core.annotations.validation`, and
`@ResponseStatus` on the `core.problem` exceptions (which TASK-429 makes a REST concern).

Move this runtime into `prefab-rest` (or the frontend-shared module TASK-412 settles on), and make core's web and
actuator dependencies match what core itself needs. `MessageLineageFilter` / `MessageLineageHttpConfiguration` stay
conditional on the servlet API being present.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 `prefab-core` has no compile dependency on `spring-boot-starter-web`, actuator or `error-handling-spring-boot-starter` unless a documented core feature needs it
- [ ] #2 Binary upload, SSE streaming and multipart error handling runtime lives in the REST frontend module
- [ ] #3 An application with `prefab-rest` keeps identical HTTP behaviour; an application without it starts without a servlet container
- [ ] #4 `CHANGELOG.md`, `modules.md`, the cheat sheet and recipes describe the dependency change
<!-- AC:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->

TASK-454 marked the tiers of the types this task moves (`package-info.java` per package, or a marker per type). Carry the markers along: a moved package needs its own `package-info.java`, otherwise the `api-boundary` test fails.
<!-- SECTION:NOTES:END -->

## Definition of Done
<!-- DOD:BEGIN -->
- [ ] #1 All acceptance criteria are tested
- [ ] #2 The build is green
- [ ] #3 Code is clean (refactored)
<!-- DOD:END -->
