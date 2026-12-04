---
id: decision-022
title: Explicit shared operation composition
date: '2026-12-02'
status: accepted
related_tasks:
  - TASK-412
  - TASK-449
---

## Context

The shared processor currently infers an upsert when a create and update have matching REST routes. It also
groups polymorphic request types by HTTP method and path. Changing an HTTP route therefore changes shared service
semantics or generated request types, even for applications without REST. That conflicts with decision-016.
Keeping the implicit behavior unchanged and making shared generation independent of routes cannot both be achieved.

## Decision

The owner chose explicit frontend-neutral declarations, with a migration recipe, over retaining route-based shared
semantics. A create declares its paired update and lookup key explicitly. Polymorphic creates and updates declare
their shared request group explicitly. The constructor uses
`@CreateOrUpdate(update = "<method>", lookupKey = "<parameter>")` alongside `@Create`; the lookup key is a
service key regardless of any HTTP route. No matching REST route implies either behavior on its own. REST determines
transport mappings separately, using the service and request bindings declared by the shared operation model.

For a polymorphic root, subtype constructors or update methods opt into a shared request with the same nonblank
`@RequestGroup("name")`. Update groups are scoped to one method name. Ungrouped operations have separate request
bindings even if their routes happen to match. The existing fixed generated type names allow at most one create union
per root and one update union per update name; multiple such groups are rejected instead of colliding on output.
A single declared union can be exposed on multiple routes, each dispatching only that route's exposed variants.

Operation parameters that are independent shared service keys must also be declared explicitly on the domain
parameter, rather than inferred from REST placeholders. The owner selected this approach during TASK-412. The
upsert lookup key remains declared by `@CreateOrUpdate`. For REST, an explicitly declared service key comes from a
matching route placeholder when present; otherwise the client supplies it in the REST request body. Conversely,
a REST placeholder does not by itself change a generated application service signature.

The migration must preserve existing routes and shared signatures where possible. It must not infer uncertain
relationships silently: unsupported or ambiguous cases require a clear diagnostic or manual migration. Update the
upgrade guide, changelog, references and app-developer guidance together with the implementation.

## Consequences

Existing applications using implicit route pairing or route-derived polymorphic unions must migrate their model.
This is a breaking source-level change, accepted by the owner for the 1.0 boundary. Applications that do not use
these patterns do not need new declarations.
