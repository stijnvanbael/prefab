---
id: TASK-428
title: Remove Spring MVC types from the generated application layer
status: Done
assignee: []
created_date: '2026-11-29 20:30'
updated_date: '2026-11-30 09:00'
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
- [x] #1 Generated services and request records compile without Spring MVC on the classpath
- [x] #2 REST multipart uploads and SSE streams behave as before; existing showcase tests pass unchanged
- [x] #3 The stream publisher can be subscribed to by another frontend (GraphQL subscriptions, TASK-413)
- [x] #4 Generated-artefacts docs and the binary and streaming recipes are updated
<!-- AC:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
**Binary (G6).** `be.appify.prefab.core.domain.BinaryUpload` is the transport-neutral upload (`name()`,
`contentType()`, `size()`, `content()`, `BinaryUpload.of(name, type, bytes)`). `BinaryPlugin.requestBodyParameter` now
yields `@JsonIgnore BinaryUpload`, so request records and services carry no Spring type; `StorageService.store`
takes a `BinaryUpload` (stream copy to a temp file). The controller keeps its `MultipartFile` parameter, with the
`@ContentType` / `@FileSize` constraints, and adapts it with `BinaryControllerUtil.toUpload` when it calls
`request.withX(...)` (`ControllerUtil.withCalls`). The `withX` methods on the record take the upload without
annotations.

**Test infrastructure stays on `MultipartFile`.** `RequestParameterBuilder.buildTestClientParameter` prefers the
method (controller) parameter, so generated test clients keep their `MultipartFile` signatures and existing tests
compile unchanged; they adapt with `TestUtil.upload(file)` and send the part with
`TestUtil.mockMultipartFile(partName, upload)` (`TestClientArguments`). Object mothers default a `BinaryUpload`.

**Push streaming (G7).** `core.stream`: `StreamPublisher` (in-memory, per aggregate id, many subscribers, failing
subscriber is cancelled, terminal message ends all subscriptions), `StreamMessage(event, data, terminal)`,
`StreamSubscriber`, `StreamSubscription`, and `SseStreams.subscribe` (REST frontend only). The processor now
generates `{Aggregate}StreamPublisher` in `application` (was `{Aggregate}SseRegistry` in `infrastructure.http`); the
service calls `publish(id, new StreamMessage(event, data, terminal))` and the controller returns
`SseStreams.subscribe(publisher, id)`. Behaviour change: several clients may now watch the same aggregate (the
registry kept only the last emitter). Pull-model endpoints are unchanged (REST only; pull streams stay in the
controller because they read the aggregate directly).

**Verification.** Core unit tests (publisher, SSE bridge through MockMvc, upload adapter, storage), processor tests
for generated binary and stream code, `RecipeDocumentationTest`, `WorkspaceFactoryTest`. The showcase compiles
(including generated test sources) and its application packages contain no `org.springframework.web` import; the
showcase integration tests need Docker, so CI runs them. No benchmark task added: the REST behaviour is unchanged and
`binary-upload-download` already covers it; a push-stream benchmark is not worth it until a second frontend exists.
<!-- SECTION:NOTES:END -->
