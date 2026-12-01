---
id: TASK-411
title: 'Spike: frontend extension contract'
status: Done
assignee: []
created_date: '2026-11-29 12:00'
updated_date: '2026-11-29 20:30'
labels:
  - spike
  - architecture
  - frontend
milestone: m-8
dependencies: []
priority: high
type: spike
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
REST is hard-wired today: the annotation processor writes controllers, request records, OpenAPI metadata and HTTP
test clients next to the services. MCP, GraphQL and Thymeleaf frontends need the same operations without duplicating
business logic, validation, security or tenant handling.

Define the contract between the generated application layer and a frontend plugin:

- The operation model a frontend receives: aggregates, `@Create`/`@Update`/`@Delete`/`@GetById`/`@GetList`, filters,
  sorting and paging, `@ViewOf` views and `ViewCommands`, `@Download`, `@Streaming`, `@Autocomplete`, parents,
  `@Security`, `@Doc` and `@Example`.
- How an application chooses which operations each frontend exposes (TASK-127 proposed an `endpoints` attribute; the
  existing `Exposure` setting is a candidate to extend), and the default when several frontends are present.
- Which concerns stay in the shared service layer (validation, authorization, tenant scoping, error/problem mapping,
  transactions) and which are frontend-specific (naming, paths, protocol errors, test clients).
- How the per-project agent context (TASK-345) and AsyncAPI/OpenAPI documentation describe several frontends.
<!-- SECTION:DESCRIPTION:END -->

## Analysis
<!-- SECTION:ANALYSIS:BEGIN -->
Code read on 2026-11-29 (`main` at dd15ada). How a REST operation is generated today:

- **One plugin per operation writes every layer.** `CreatePlugin`, `UpdatePlugin`, `DeletePlugin`, `GetByIdPlugin`,
  `GetListPlugin`, `BinaryPlugin`, `StreamPlugin` and `AutocompletePlugin` (package `processor.rest`) each implement
  `writeController`, `writeService`, `writeTestClient` and `writeAdditionalFiles` from the same annotation. The
  controller shell (`HttpWriter`), the service shell (`ApplicationWriter`) and the test client shell
  (`TestClientWriter`) are always written by `PrefabProcessor.writeAggregates`. There is no model of "the operations
  of an aggregate" between the annotations and the writers; `AggregateEndpoints` is a read-only REST view of it,
  used by the agent context and the hand-written controller check.
- **`Exposure` is already a frontend gate.** `ExposureResolver.isPublic` is consulted only in `writeController` /
  `writeTestClient`; `writeService` always runs. So `Exposure.INTERNAL` already means "service, no frontend".
- **`@ViewOf` / `ViewCommands` bypass the plugin model.** `ViewWriter` and `ViewCommandWriter` are hard-wired in the
  processor and write both the service and a `@RestController`.
- **Optional modules already contribute plugins.** `kafka`, `pubsub`, `sns-sqs`, `avro-processor` and `terraform`
  register `PrefabPlugin`s through `META-INF/services`; a frontend module can follow the same pattern.

Logic that lives **only in generated controllers** today, so a second frontend (or a hand-written adapter) calling
the service would silently skip it:

| # | Concern | Where it lives now | Effect for another frontend |
|---|---|---|---|
| G1 | Authorization (`@Security`) | `ControllerUtil.securedAnnotation` puts `@PreAuthorize` on controller methods (aggregates, views, view commands, download, stream, autocomplete) | Service methods are unsecured |
| G2 | Bean validation of requests | `@Valid @RequestBody` on controller parameters; services declare `@Valid` but are not `@Validated`, so it is inert. `@ContentType`/`@FileSize` on binary parts are validated by Spring MVC only | No validation |
| G3 | Parent scoping of child aggregates | `ControllerUtil.guardParent` calls `service.belongsToParent(parentId, id)` before getById, update, delete, download and stream | A child is reachable through any parent |
| G4 | Default sort and page-size cap of `getList(Pageable, ...)` | `@SortDefault` on the controller `Pageable`, Spring Data web `max-page-size`; only the `getList(<Aggregate>Query)` overload applies `@GetList(sorted)` | Unsorted, unbounded pages |
| G5 | Response representation | `<Aggregate>Response` + `toResponse` generated in `infrastructure.http` with Jackson/OpenAPI annotations | No shared result type |
| G6 | Binary upload binding | Request records hold `MultipartFile` (`BinaryPlugin.requestBodyParameter`); the service calls `storageService.store(request.x())` | Service signature depends on Spring MVC |
| G7 | Streaming push | `StreamServiceWriter` writes push events straight to the `SseEmitter` registry in `infrastructure.http` | Service depends on SSE; no transport-neutral stream |
| G8 | Error semantics | `core.problem.*Exception` carry Spring MVC `@ResponseStatus`; `Optional.empty()` is turned into 404 by controllers; `delete` is silent when absent | Each frontend must re-derive not-found / conflict mapping |
| G9 | REST-only consumers of the model | `AggregateEndpoints` (agent context), `HandWrittenControllerCheck`/`HttpMappings`, `ConformanceTestPlugin`, view writers | Agent context and checks only know REST |

Tenant scoping, audit fields, transactions, events and `Optional`-based lookup already live in the service and need
no change. Views take a `Principal` parameter supplied by the controller; that is an explicit service argument,
not hidden logic, and stays.

Options for exposure selection that were weighed (detail in decision-016): a closed `endpoints = {REST, MCP}` enum
(TASK-127), new `Exposure` values, per-frontend `@Generate(plugin = ...)` toggles, and an open `frontends` attribute
validated against the frontends on the processor path. The first two cannot name third-party frontends; toggles
only work per aggregate and per plugin class.
<!-- SECTION:ANALYSIS:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [x] #1 The contract is recorded as an ADR, including exposure selection and defaults for one and for several frontends
- [x] #2 A prototype shows two frontends (REST and a minimal second one) generated from the same aggregate, sharing one service and its security
- [x] #3 Gaps in the current generated service layer (logic that lives only in controllers today) are listed with follow-up tasks
- [x] #4 TASK-412, TASK-127, TASK-413 and TASK-414 are updated to match the decision
<!-- AC:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
- **ADR**: [decision-016](../decisions/decision-016%20-%20Frontend-extension-contract.md) records the contract: the
  generated application layer (services, request records, query objects) is shared and owned by the processor;
  frontends are plugin modules that read an immutable operation model and call the services. Exposure selection is
  an open `frontends` attribute on `@Aggregate`, the operation annotations and `@ViewOf`, with `Frontend` id
  constants; `INTERNAL` always wins, an operation's selection replaces the aggregate's, and without a selection each
  frontend applies its default policy (REST, GraphQL, Thymeleaf: all public operations; MCP: explicit only), which an
  application can override with `-Aprefab.frontend.<id>.default`. One frontend therefore behaves exactly as today.
  Rejected: the closed `endpoints` enum, new `Exposure` values, `@Generate` toggles as the main mechanism,
  configuration-only selection, a generated secured facade, frontends calling REST controllers.
- **Prototype**: `backlog/prototypes/task-411` (non-reactor; `mvn -f backlog/prototypes/task-411/pom.xml test`
  after installing the processor). A `ToolsFrontendPlugin` uses only the prototype `AggregateOperations` model and
  `FrontendSelection` to generate `<Aggregate>Tools` next to the unchanged REST controller. 14 tests pass: the tools
  compile against the generated service, both frontends render identical `@PreAuthorize` rules from one
  `@Security`, selection and `INTERNAL` behave as decided, and the gaps G1, G2 and G4 are pinned. Security is shared
  as a declaration rendered by every frontend. TASK-424 later proposed service-level enforcement, but was rejected
  after investigating its effects on in-process callers.
- **Gaps and follow-ups** (AC #3): G1 authorization (resolved as frontend-owned by decision-016; TASK-424 rejected),
  G2 validation (TASK-425), G3 parent scoping
  (TASK-426), G4 list defaults and page limit (TASK-427), G6/G7 `MultipartFile` and `SseEmitter` in the application
  layer (TASK-428), G8 error vocabulary (TASK-429), G9 REST-only consumers plus the model, hook and selection
  (TASK-430), G10 operation-level `@Doc` (TASK-431). G5 (response records) is decided in the ADR: representation is
  frontend-owned.
- **Related tasks** (AC #4): TASK-412, TASK-127, TASK-413 and TASK-414 now reference the decision, their frontend id
  and default policy, and depend on the gap tasks they need.
- `annotation-reference.md` no longer points app developers at the abandoned `endpoints` attribute. No public
  behaviour changed, so no cheat sheet, recipe or benchmark update is needed.

Input from TASK-042 (decision-018, response field omission), recorded before the ADR and absorbed by it:

- **Response model**: a frontend builds its output from `ClassManifest.responseFields()`, never `fields()`; `@Omit`
  fields are excluded. The check lives in the manifest, so it holds for every frontend.
- **Gap found, now closed for sorting**: client-provided `Pageable` sort reached the repository unchecked, so a
  frontend could sort by any property. The generated list service now rejects sorting by an omitted field
  (`SortRestrictions`). The general rule "which properties may a client sort and filter by" still lives only in
  controller conventions and should be a shared service-layer rule.
- **Gap, open**: the mapping from aggregate to response (`toResponse`/`from`) is generated inside the REST
  controller package (`infrastructure.http`), so a second frontend has no shared output model to start from.

How the ADR absorbs this input: the operation model's result fields are `ClassManifest.responseFields()`; the
`SortRestrictions` check and the general "which properties may a client sort and filter by" rule belong with the
list defaults in the service (TASK-427); the `toResponse` gap is G5.
<!-- SECTION:NOTES:END -->
