---
id: decision-016
title: Frontend extension contract
date: '2026-11-29'
status: accepted
related_tasks:
  - TASK-411
  - TASK-042
  - TASK-412
  - TASK-127
  - TASK-413
  - TASK-414
  - TASK-345
  - TASK-367
  - TASK-322
---

## Context

REST is the only way into a Prefab application. For every `@Create`, `@Update`, `@Delete`, `@GetById`, `@GetList`,
`@Download`, `@Streaming` and `@Autocomplete` one plugin in `processor.rest` writes the controller method, the
service method, the request record and the test-client method together, and `ViewWriter` / `ViewCommandWriter` do
the same for `@ViewOf` and `ViewCommands` outside the plugin model. MCP (TASK-127), GraphQL (TASK-413) and Thymeleaf
(TASK-414) need the same operations, and REST itself should become an optional module (TASK-412).

The spike (TASK-411 analysis) found that the generated service is already the natural seam: tenant scoping, audit
fields, transactions, events, the `<Aggregate>Query` overload and `Optional`-based lookup live there, and
`Exposure.INTERNAL` already means "service without controller". It also found logic that lives only in the
controllers (gaps G1 to G9 below), so a second frontend calling the service today would skip authorization,
validation and parent scoping.

## Decision

### 1. The shared application layer is the contract

A frontend is a module that contributes a `PrefabPlugin` (like `kafka` or `avro-processor` today) and generates
adapters that call the generated `<Aggregate>Service` and `<View>Service`. Frontends never generate or change service
methods, request records or query objects; those belong to the annotation processor and are the same whichever
frontends are present. Frontends never call each other's generated code.

### 2. The operation model

The processor derives the operations of each aggregate and view once and hands them to every frontend as an
immutable, sealed model (`AggregateOperations.of(manifest)` in the prototype). Each operation states:

| Element | Content |
|---|---|
| Kind | create, async create, update (command name), async update, delete, get by id, list, download (field), stream (push or pull), autocomplete (field), view query, view command |
| Service binding | service method name and its parameters by role: `ID`, `PARENT_ID`, `KEY` (today's path variables), `REQUEST`, `QUERY`, `PAGE`, `FILTER` |
| Input | the generated request record or `<Aggregate>Query`, with field types, constraints, `@Doc` and `@Example` |
| Result | id, aggregate (`Optional` = not found), view, page, binary, stream of events, autocomplete page, accepted (async), none; with the result fields: `ClassManifest.responseFields()` (never `fields()`, so `@Omit` fields never reach a frontend, decision-018 on response field omission) and `@Computed` values, with `@Doc` / `@Example` |
| Access | `Access` from `@Security` (secured, authority, role) |
| Exposure | resolved `PUBLIC` / `INTERNAL`, and the frontends declared on the operation and on the aggregate |
| Documentation | aggregate `@Doc`, a default description per kind, an operation description once TASK-431 allows one |
| Context | parent aggregate, tenant field, polymorphic subtypes, filters with their match strategy, default sort |

HTTP method and path are REST-specific and are not part of the shared operation annotations. A repeatable
`@RestEndpoint(operation = GetList.class, ...)` annotation in `be.appify.prefab.core.annotations.rest` supplies REST
overrides and identifies the operation it configures, including when several type-level operations are declared.
When no matching override is present, `prefab-rest` uses the existing method and path defaults for that operation
kind. The shared processor may inspect only its path placeholders when deriving the existing service-key bindings;
only the REST frontend uses method/path values to generate transport routes. Other frontends put protocol-specific
options on annotations in their own module (for example an MCP tool name), never in `prefab-core`.

The model, the frontend hook and `Frontend` ids are added to the plugin API of decision-009 (stable since TASK-367) and are
checked by TASK-367 like the rest of it.

### 3. Exposure selection

`Exposure` keeps its values and becomes "reachable through a frontend" instead of "reachable over HTTP".
A new `frontends` attribute (`String[]`, default `{}`) on `@Aggregate` and on every operation annotation (and on
`@ViewOf`) selects frontends by id. Ids are constants in `be.appify.prefab.core.annotations.Frontend` (`REST`,
`MCP`, `GRAPHQL`, `THYMELEAF`); third-party frontends declare their own id.

A frontend exposes an operation when:

1. the operation resolves to `Exposure.PUBLIC` (`INTERNAL` always wins);
2. the frontends declared on the operation, or else on the aggregate, contain the frontend's id; or
3. nothing is declared and the frontend's default policy is `ALL_PUBLIC`.

Default policies: REST, GraphQL and Thymeleaf expose every public operation (`ALL_PUBLIC`); MCP exposes only what
selects it (`EXPLICIT`), because every tool is offered to an agent that acts on its own, and long tool lists lower
the quality of tool selection. An application overrides a frontend's policy with `-Aprefab.frontend.<id>.default=
all|explicit`.

Consequences for the defaults:

- **One frontend** (every application today, REST): every public operation is exposed, exactly as now.
- **Several frontends**: each applies its own policy, so adding `prefab-graphql` mirrors the REST API and adding
  `prefab-mcp` exposes nothing until operations select `Frontend.MCP`.

An id that no frontend on the processor path declares is a compile error naming the module to add, so a typo or a
missing dependency never silently hides an operation. `@Generate(plugin = ..., enabled = false)` keeps working as the
coarse per-aggregate switch.

### 4. Shared versus frontend-specific concerns

| Concern | Owner |
|---|---|
| Authorization from `@Security` | Shared declaration (`Access`); each server-side frontend enforces it. Direct service calls are trusted; handwritten adapters enforce their own rules |
| Bean validation of requests and binary constraints | Service (TASK-425) |
| Tenant scoping, audit fields, events, transactions | Service (already) |
| Parent scoping of child aggregates | Service (TASK-426) |
| Default sort, paging limits, which properties a client may sort and filter by (`SortRestrictions` already rejects omitted fields) | Service (TASK-427) |
| Error vocabulary: `Optional.empty()` = not found, `NotFoundException`, `ConflictException`, `BadRequestException`, `ConstraintViolationException`, `AccessDeniedException` | Service raises (TASK-429) |
| Mapping that vocabulary to the protocol (problem JSON, MCP tool error, GraphQL error) | Frontend |
| Names, paths, HTTP methods, tool and field names | Frontend |
| Wire representation of results (`<Aggregate>Response`, GraphQL types, tool output) | Frontend, from the model's result fields |
| Request decoding (JSON body, multipart, form posts, GraphQL input) | Frontend |
| Streaming transport (SSE, GraphQL subscription) | Frontend, subscribing to a transport-neutral stream (TASK-428) |
| API documentation (OpenAPI, GraphQL schema, MCP tool list) | Frontend |
| Test clients | Frontend; the service stays callable directly from tests |
| Agent context | Shared operations section plus one section per frontend (below) |

Security, in detail: `Access` is the shared declaration, and each server-side frontend renders and tests it at its
entry point. Generated application services remain callable by trusted in-process code without authorization. A
handwritten adapter is responsible for enforcing its own authorization; frontend checks do not make a direct service
call safe for untrusted callers. This keeps authorization at the server adapter boundary, as in ordinary Spring
applications, without imposing a generated facade or changing the contract of existing service methods.

### 5. Documentation and agent context

- OpenAPI belongs to the REST frontend (`prefab-rest` with springdoc); nothing else contributes to it.
- AsyncAPI documents events and is unaffected: frontends are not message channels. A future frontend that is (for
  example GraphQL subscriptions) documents itself in its own schema.
- GraphQL publishes its generated schema; MCP is self-describing through the protocol's tool listing.
- The per-project agent context (TASK-345, `generated-artefacts.md` §6.12) lists each aggregate's operations once,
  with their access rule and the frontends that expose them, then one section per present frontend contributed by
  that frontend: "REST endpoints" (today's `AggregateEndpoints`), "MCP tools", "GraphQL fields", "Screens". An
  application with only REST gets the same content as today under a frontend heading.

### 6. Rollout

1. In parallel, with REST unchanged: close the shared service gaps (TASK-425 to TASK-429, TASK-431), and introduce
   the operation model, the frontend hook and `frontends` selection, moving the REST-only consumers onto it
   (TASK-430).
2. Extract REST into `prefab-rest` (TASK-412, after TASK-428 and TASK-430). The dependency applications use today
   keeps pulling it in.
3. Add MCP (TASK-127), GraphQL (TASK-413) and Thymeleaf (TASK-414 and its follow-ups) once the gaps they rely on are
   closed.

## Gaps in the generated service layer

| # | Gap | Follow-up |
|---|---|---|
| G1 | Authorization is frontend-owned: each server-side frontend enforces operation `Access`; direct service calls are trusted and handwritten adapters authorize themselves | Resolved by this decision; TASK-424 rejected |
| G2 | `@Valid` on service parameters is inert (service not `@Validated`); `@ContentType` / `@FileSize` checked by Spring MVC only | TASK-425 |
| G3 | `belongsToParent` guard runs in controllers before get by id, update, delete, download and stream | Resolved by TASK-426: the service has parent-scoped overloads of get by id, update and delete (download and stream use the scoped get by id); controllers pass the parent id |
| G4 | Default sort of `getList(Pageable, ...)` comes from `@SortDefault` on the controller; page size capped by Spring Data web only | Resolved by TASK-427: the service applies the default sort, the `prefab.list.max-page-size` cap and the sortable response fields |
| G5 | `<Aggregate>Response` and the aggregate-to-response mapping generated in `infrastructure.http` | Decided here: representation is frontend-owned; the model carries the result fields from `responseFields()` (TASK-430) |
| G6 | Request records hold `MultipartFile` for `Binary` parameters; the service stores them | TASK-428 |
| G7 | Push streaming writes to the `SseEmitter` registry from the service | TASK-428 |
| G8 | Problem exceptions carry `@ResponseStatus`; `delete` is silent when the aggregate is absent | TASK-429 |
| G9 | Agent context, hand-written controller check, conformance tests and view writers only know REST | TASK-430, TASK-412 |
| G10 | `@Doc` cannot describe an operation (targets types, fields, parameters only) | TASK-431 |

## Options considered

| Option | Verdict |
|---|---|
| `endpoints = {REST, MCP}` enum attribute (TASK-127 proposal) | Rejected: a closed enum in `prefab-core` cannot name third-party frontends and needs a core release per frontend |
| New `Exposure` values (`REST_ONLY`, `MCP`, ...) | Rejected: mixes visibility with transport and explodes combinatorially |
| Only `@Generate(plugin = ..., enabled = false)` per frontend plugin | Rejected as the main mechanism: per aggregate only, references processor classes, cannot express "MCP for this one command". Kept as a coarse switch |
| Only configuration (`-Aprefab.frontend.<id>.include=...` patterns) | Rejected: selection belongs next to the operation it exposes, where agents and reviewers see it. Kept for the default policy |
| Every frontend exposes every public operation | Rejected for MCP (see default policies) |
| A generated secured facade between frontends and the service | Rejected: it adds a second entry point that agents and adapters must choose correctly; frontend adapters enforce their operation `Access` instead |
| Frontends call the REST controllers | Rejected: couples every frontend to HTTP types and REST being present |

## Prototype evidence

`backlog/prototypes/task-411` (non-reactor, `mvn -f backlog/prototypes/task-411/pom.xml test`) adds a minimal
"tools" frontend plugin that uses only the operation model and the generated service. In one compilation of a `Todo`
aggregate the unchanged processor generates `TodoController` and the prototype generates `TodoTools`; the tools
compile against `TodoService`, both render the same `@PreAuthorize` rules from one `@Security`, an operation selected
for `rest` only and an `INTERNAL` one are absent from the tools, and an aggregate without selection gets a REST
controller but no tools (MCP-style `EXPLICIT` policy). The test also pins G1, G2 and G4. Out of scope: parents, path
variables, binary parts, views, streaming and polymorphic aggregates.

## Consequences

- Existing applications keep their API, generated types and packages; `Exposure` documentation changes from "HTTP"
  to "frontend".
- Frontend adapters enforce their operation `Access`; in-process service calls remain trusted. Validation and parent
  scoping become shared service responsibilities as TASK-425 and TASK-426 land.
- The plugin API grows (model, frontend hook, ids); TASK-367 marked it `@PrefabApi` and checks it for binary compatibility.
- Each frontend owns its representation types, so a field added to an aggregate appears in every frontend without
  shared DTOs, and frontend-specific annotations stay out of the shared records.

## Amendment: reusable operation annotations

For the 1.0 boundary (TASK-449), frontend-neutral operation annotations move to
`be.appify.prefab.core.annotations.operation`. REST-specific `HttpMethod` and the optional `@RestEndpoint(method, path)`
remain in `be.appify.prefab.core.annotations.rest`. The REST annotation is an opt-in override; leaving it off preserves
the existing REST method/path defaults. The shared processor may read only path placeholders to preserve service-key
bindings, while route generation remains REST-owned. This intentionally replaces the earlier placement of `method` and
`path` on shared annotations, keeping transport details out of declarations reused by other frontends.

## Amendment (2026-12-01): Authorization remains frontend-owned

TASK-424 was rejected after considering the consequences of enforcing per-operation rules on shared service methods.
Operations such as aggregate reads, downloads, streams, views and forms can have different access rules while sharing
service methods; enforcing the rule for one operation at that shared method would change the authorization contract of
the others. A generated secured facade would add a second application entry point and require callers to select it
consistently. Neither approach is adopted.

Each generated server-side frontend must enforce `Access` at its own adapter entry point and test denied as well as
authorized callers. This protects calls through that frontend, not direct service calls. Applications that add a
handwritten adapter are responsible for its authorization; calls from trusted in-process code remain unrestricted by
`@Security`. This is not a claim that frontend checks secure arbitrary Java callers.

## Amendment (2026-12-11): MCP exposes writes only per operation

Decision-031 (TASK-522) adds one rule to the default policy of the MCP frontend. A selection on the aggregate, and
`-Aprefab.frontend.mcp.default=all`, expose only read operations (`@GetById`, `@GetList`). A mutating operation
(`@Create`, `@Update`, `@Delete`) becomes a tool only when the operation itself selects `Frontend.MCP`. The operation
model carries a `mutating` trait for it. REST, GraphQL and Thymeleaf keep the inheritance rule above.
