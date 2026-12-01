---
id: TASK-413
title: GraphQL frontend
status: To Do
assignee: []
created_date: '2026-11-29 12:00'
updated_date: '2026-12-01'
labels:
  - frontend
  - feature
  - new-module
milestone: m-8
dependencies:
  - TASK-411
  - TASK-425
  - TASK-426
  - TASK-427
  - TASK-429
  - TASK-430
  - TASK-431
priority: medium
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Add an optional `prefab-graphql` frontend that exposes aggregates through Spring for GraphQL: a generated schema,
queries from `@GetById`/`@GetList` (with Prefab filters, sorting and paging as arguments), mutations from
`@Create`/`@Update`/`@Delete`, and `Reference<T>` fields resolvable to the referenced type with batched loading.
Subscriptions from `@Streaming` are optional and decided in the analysis.

Decision-016: GraphQL is the frontend `Frontend.GRAPHQL` with default policy `ALL_PUBLIC`, so it mirrors the public
REST operations unless `frontends` narrows it. Its types are generated from the operation model's result fields (no
reuse of REST's `<Aggregate>Response`), descriptions come from `@Doc` (TASK-431), list defaults and page limits from
the service (TASK-427), and errors map the service vocabulary of TASK-429. Subscriptions from `@Streaming` would
subscribe to the transport-neutral stream of TASK-428.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 A generated GraphQL schema and controllers delegate to the shared services; the GraphQL adapter enforces each operation's `Access`, and validation errors and authorization failures map to GraphQL errors
- [ ] #2 Filters, sorting and cursor or offset paging follow one documented convention
- [ ] #3 Reference fields resolve with a constant number of queries per request (data loader), respecting tenant and security rules
- [ ] #4 A GraphQL test client is generated, and the showcase exposes at least two aggregates over GraphQL with integration tests
- [ ] #5 Annotation reference, feature guide, cheat sheet entry, recipe and a benchmark task are added
<!-- AC:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
Note from TASK-042: build the GraphQL types from `ClassManifest.responseFields()` and sort through the service, which rejects sorting by `@Omit` fields. See decision-018.
<!-- SECTION:NOTES:END -->
