---
id: decision-015
title: Response field omission as a frontend-neutral contract
date: '2026-11-29'
status: accepted
related_tasks:
  - TASK-042
  - TASK-411
  - TASK-412
  - TASK-127
  - TASK-413
  - TASK-415
  - TASK-322
  - TASK-225
---

## Context

Some aggregate fields must never leave the server: password hashes, internal scores, embeddings. The workaround was a
`@ViewOf` view without the field, which needs an extra record and endpoint and leaves the full response available.

Prefab is moving to several frontends on one generated application layer (TASK-411: REST today; MCP, GraphQL and
Thymeleaf next). If "hide this field" were implemented inside the REST response writer, each new frontend would have to
rediscover the rule, and the first one that forgot it would leak the field.

## Decision

1. **`@Omit` on an aggregate field** (core, `RUNTIME` retention so that reflective frontends can read it). `writeOnly`
   (default `false`) lets clients still supply the value.
2. **The omission is a manifest fact, not a REST concern.** `VariableManifest.omittedFromResponses()` and
   `ClassManifest.responseFields()` are the single place a frontend asks which fields it may expose. `fields()` keeps
   returning every field for persistence, events and domain logic. A frontend that lists `fields()` for output is a
   bug. The accessors belong to the provisional plugin contract of decision-009.
3. **Rules that stop a client from observing or setting the value indirectly are shared, not per frontend.**
   They run in the processor for every aggregate (`OmittedFields`, `ViewWriter`) or in the generated service:
   - compile errors: `@Filter`, `@Autocomplete`, `@Id`, a default `@GetList` sort property and a `@ViewOf` component
     on an omitted field, a `@Create`/`@Update` parameter named like a non-`writeOnly` omitted field, and `@Omit` on a
     component of a value object or event;
   - runtime: the generated list service rejects a client-chosen sort on an omitted field with `BadRequestException`
     (`SortRestrictions`), so every frontend that passes paging on gets the same behaviour and problem mapping.
4. **Request side by name.** A request parameter carries a field when it has the field's name. A differently named
   parameter (`password` for `passwordHash`) is an explicit transformation by the aggregate and is always allowed.

## Rejected alternatives

- **`@JsonIgnore`-style serialization annotation.** Only covers REST, and the same value object and aggregate
  serialization is used for persistence documents, so it would silently drop the value from storage.
- **An `omit` attribute on `@GetById`/`@GetList`.** Per operation and per frontend, so every new operation or frontend
  has to repeat it.
- **Omission on value-object components and events.** Those records are shared with persistence and messaging, where
  the field must stay visible; a response-only omission needs separate response types for value objects. Not needed for
  the motivating cases; rejected at compile time instead of silently ignored.
- **Principal-dependent visibility.** Different problem (policies, redaction, input rules): TASK-322.

## Consequences

- TASK-412 (REST extraction): the request-parameter and omission rules stay in the shared processor layer; only the
  REST response record writer moves.
- TASK-127, TASK-413, TASK-415: build output types from `ClassManifest.responseFields()`, honour
  `SortRestrictions`, and never read `fields()` to describe an aggregate to a client.
- TASK-225: embedding fields use `@Omit` by default.
- A hand-written controller that returns the aggregate itself bypasses `@Omit`; the generated response is the
  protection, not Jackson.
- A hand-written `@Streaming` source sends whatever its items are; omission does not apply to it.
