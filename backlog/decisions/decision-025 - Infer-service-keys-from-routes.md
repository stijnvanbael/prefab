---
id: decision-025
title: Infer service keys from route placeholders
date: '2026-12-07'
status: accepted
related_tasks:
  - TASK-484
  - TASK-412
---

## Context

Decision-022 made service keys explicit (`@ServiceKey`) so that no HTTP route changes a generated service signature.
For the common standalone case that costs one annotation per path variable, and the migration recipe adds them all.
The owner prefers less boilerplate and keeps the explicit annotation for the cases where it is required.

## Decision

Amends decision-022 for standalone operations only. A `String` parameter of an `@Create` or `@Update` is a service key
without `@ServiceKey` when its name matches a placeholder of the operation's effective `@RestEndpoint` path (method
override, else the type-level one for the same operation). The processor reads the annotation from `core`, so the
result is the same whether or not `prefab-rest` is present.

Not inferred, and still explicit: keys the client sends in the body, parameters of operations with `@RequestGroup`,
variants of a polymorphic root, `@CreateOrUpdate` pairs (the lookup key is declared there), parent identifiers,
reserved names (`aggregate`, `request`, the update `id`) and non-`String` parameters. In those cases a placeholder is
a shared request field, or there is nothing safe to infer.

## Consequences

A route change on a standalone operation can change its service signature; keep `@ServiceKey` where that matters.
`@ServiceKey` on an inferable parameter stays valid. `MigrateServiceKeys` stops adding it for inferable parameters.
