---
id: TASK-448
title: Move REST runtime and web-stack dependencies out of prefab-core
status: Done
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

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
The standalone no-REST PostgreSQL fixture now packages successfully. Its executable JAR contains `prefab-core` and
`prefab-postgres` without `prefab-rest`, Spring Web MVC, the servlet API or an embedded servlet container (the
`tomcat-embed-el` validation dependency is not a servlet container). Its PostgreSQL-backed runtime check remains
unrun locally under the container-image policy; the in-memory showcase HTTP smoke test is verified separately below.
Owner-approved scope includes this task together with TASK-412, TASK-449, and prerequisite TASK-429. Keep web/actuator and REST error mapping dependencies in `prefab-rest`; preserve servlet-free startup without it. The binary upload, SSE, multipart exception/validator runtime and REST problem mapping have moved to `prefab-rest`; core's web and servlet references are provided-scope only. A filtered Maven dependency-tree check found no compile dependencies on the web starter, actuator, or error-handling starter. A generated service and core configuration start with the REST configuration package, web and servlet classes hidden and a mocked repository; runtime behavior and showcase compatibility still need end-to-end verification. Thymeleaf declares its own web starter and adapts screen uploads and downloads within that frontend, avoiding both an implicit REST dependency and an additional published module.

The standalone fixture at `rest/integration-tests/no-rest-application` is a separate Maven application project, not a Maven source set. It is packaged without `prefab-rest` and uses the supported `prefab-postgres` module against PostgreSQL. H2 was previously used here, which was incompatible with Prefab's supported persistence backends; it has been removed. The fixture creates and reads a record through the generated service and asserts the packaged runtime has no Spring Web, servlet API, or REST auto-configuration. CI provides PostgreSQL and runs it after installing the current reactor prerequisites when the `rest` reactor module is selected. The container-free `showcase-inmemory` `LocalApplicationSmokeTest` now verifies an actual HTTP create request and OpenAPI/AsyncAPI endpoints. Database-backed showcase variants and the packaged PostgreSQL fixture remain CI-only under the local image policy. Local verification covers the no-REST generated application context with web/servlet classes hidden, the in-memory HTTP/OpenAPI/AsyncAPI smoke test, REST problem dispatch, the focused processor/REST suite, and the API-boundary suite.
<!-- SECTION:NOTES:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [x] #1 `prefab-core` has no compile dependency on `spring-boot-starter-web`, actuator or `error-handling-spring-boot-starter` unless a documented core feature needs it
- [x] #2 Binary upload, SSE streaming and multipart error handling runtime lives in the REST frontend module
- [x] #3 An application with `prefab-rest` keeps identical HTTP behaviour; an application without it starts without a servlet container
- [x] #4 `CHANGELOG.md`, `modules.md`, the cheat sheet and recipes describe the dependency change
<!-- AC:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->

TASK-454 marked the tiers of the types this task moves (`package-info.java` per package, or a marker per type). Carry the markers along: a moved package needs its own `package-info.java`, otherwise the `api-boundary` test fails.
<!-- SECTION:NOTES:END -->

## Definition of Done
<!-- DOD:BEGIN -->
- [x] #1 Acceptance criteria are covered by dependency, API-boundary, no-REST context, HTTP smoke, and REST integration tests; container-backed PostgreSQL checks are reserved for CI under local image policy
- [x] #2 Focused build and tests are green
- [x] #3 Code is clean (refactored)
<!-- DOD:END -->
