---
id: decision-029
title: Fail-closed owner scoping for aggregates
date: '2026-12-11'
status: accepted
related_tasks:
  - TASK-519
  - TASK-322
  - TASK-106
---

## Context

`@Security` checks roles only, so any authenticated user can request another user's record by id (broken object-level
authorization). Tenant scoping (TASK-106) exists, but it is fail-open: an empty tenant means no filter. For records
that belong to one user that default is wrong: an unresolved principal must see nothing.

## Decision

- **`@Owner`** marks one non-null `String` or `Reference` component that holds the owner. It is not part of `@Create`
  constructors or `@Update` methods, so a client cannot choose it. One per aggregate; not on polymorphic aggregates.
- **`OwnerContextProvider`** (`@Implementable`) names the current owner. `prefab-security` provides one that reads the
  name of the authenticated, non-anonymous principal. Without a provider `prefab-core` registers one that resolves no
  owner, so nothing is visible and the application starts with a warning.
- **`OwnerScope`** is `all`, `only(id)` or `none`. It is fail-closed: no owner and no bypass authority means `none`.
- **Bypass** is an authority list, per annotation (`@Owner(bypassAuthorities)`) and global
  (`prefab.security.owner.bypass-authorities`). A bypass skips only the owner predicate, never the tenant predicate.
  The generated service also treats `ROLE_ADMIN` as a bypass authority.
- **A foreign record answers 404, never 403**, so existence is not revealed. `@Security` role checks still answer 403
  first, because authorization stays in the frontend adapters (decision-016) and services only scope data.
- **The scope applies in the generated service** to get, list (before paging and counting, also for filter, range and
  full-text), update, delete, create-or-update and autocomplete. Views, Thymeleaf screens, downloads and streams call the
  same service and inherit it.
- **Autocomplete carries scope parameters** for tenant and owner. This also closes a tenant leak: autocomplete values
  were not tenant-scoped before.
- **Event handlers and scheduled work use the repository and are not scoped.** An aggregate that a handler creates must
  take its owner from the event. This is the first slice; a system scope is a possible later addition (TASK-322).

## Consequences

- Application code that reads aggregates through repositories directly bypasses owner scoping, as for tenants.
- `AggregateParameterPlugin` loads aggregates passed by id without the owner scope (backlog task).
- Database-native row level security is not part of this decision; application predicates are not RLS (TASK-322).
