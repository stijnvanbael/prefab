---
id: TASK-484
title: Infer service keys from route placeholders
status: In Progress
assignee: []
created_date: '2026-12-07 10:00'
labels:
  - rest
  - ergonomics
milestone: m-11
dependencies: []
priority: medium
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Since TASK-412 every `@Create`/`@Update` parameter that must reach the application service separately from the shared
request needs `@ServiceKey` (decision-022). The migration recipe adds it to every route-derived `String` parameter, so
a typical legacy aggregate gains one annotation per path variable. Most of them are boilerplate: the route already
says the parameter is a key.

Why it is explicit today: HTTP routes are REST-specific (decision-016), and a route placeholder that silently changes
the generated service signature makes the shared application layer depend on a transport detail. The owner now accepts
that trade-off where it is unambiguous, and wants the annotation only where it is required.

Rule (decision-025): a parameter of an `@Create` or `@Update` is a service key without `@ServiceKey` when all hold.

- It is a `String` and its name matches a `{placeholder}` of the effective `@RestEndpoint` path of that operation.
- The name is not reserved (`aggregate`, `request`, the update `id`) and is not the generated parent identifier.
- The operation stands alone: it has no `@RequestGroup`, is not a variant of a polymorphic root, and is not part of an
  `@CreateOrUpdate` pair. There the placeholder is a shared request field, so only the annotation can say otherwise.

`@ServiceKey` stays required for keys the client sends in the body (no placeholder), for non-`String` upsert values and
for every case the rule excludes. It is harmless where it is redundant.

Open consequence to document: changing the path of a standalone operation can change its service signature. Tooling
that cares about stability should keep `@ServiceKey`.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 A standalone `String` parameter named like a placeholder of the operation's `@RestEndpoint` path is a service key without `@ServiceKey`, in the service, request records, controller, test client and mother
- [ ] #2 Polymorphic, grouped, paired, parent, reserved and non-`String` parameters are unchanged: they need `@ServiceKey` to be keys
- [ ] #3 `MigrateServiceKeys` no longer adds `@ServiceKey` where the rule infers the key; it still flags what needs review
- [ ] #4 Reference docs, cheat sheet, recipe, benchmark task, changelog and upgrade guide describe the rule
