---
id: TASK-427
title: Apply list defaults and page-size limits in generated services
status: Done
assignee: []
created_date: '2026-11-29 20:30'
updated_date: '2026-12-11 12:00'
labels:
  - frontend
  - rest
milestone: m-15
dependencies: []
priority: medium
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
`getList(Pageable, ...)` relies on the REST controller for `@GetList(sorted)` (`@SortDefault`) and on Spring Data
web's `max-page-size` for an upper bound; only the `getList(<Aggregate>Query)` overload applies the default sort
(decision-016, gap G4). Views have the same split. Another frontend gets unsorted, unbounded pages.

TASK-042 added `SortRestrictions`, which rejects a client sort on an `@Omit` field in the generated list service. The
general rule of which properties a client may sort and filter by still lives in controller conventions; make it a
service rule here too.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [x] #1 Generated list services apply `@GetList(sorted)` when the requested sort is empty, for aggregates and views
- [x] #2 Generated list services cap the page size with a documented `prefab.*` property defaulting to today's effective REST limit
- [x] #3 Generated list services reject sorting by a property that is not a sortable response field, building on `SortRestrictions`
- [x] #4 REST behaviour is unchanged; tests cover both service overloads
- [x] #5 Configuration reference documents the property
<!-- AC:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
- `ListPaging` (`prefab-core`, generated-code support) resolves the requested `Pageable`: it rejects a sort outside the
  sortable properties (`SortRestrictions.requireSortableBy`, which replaces `rejectSortBy`; nested paths such as
  `address.city` pass when the first segment is sortable), replaces an empty sort by the default sort and caps the page
  size. A larger page size is cut back rather than rejected, like Spring Data web, and an unpaged request gets the first
  page of the maximum size.
- The cap is `prefab.list.max-page-size`, registered by `ListPagingConfiguration`; it defaults to
  `spring.data.web.pageable.max-page-size`, then `2000` (Spring Data web's default), so REST clients see no change and an
  application that already lowered the Spring Data limit keeps it.
- The generated `getList(Pageable requested, ...)` of aggregates and polymorphic aggregates, and the `getList` of
  `@ViewOf` view services, start with `var pageable = listPaging.resolve(requested, <default sort>, Set.of(<response
  fields>))`. The parameter is renamed `requested` because the resolved paging is a new variable. The `getList(<Aggregate>Query)`
  overload only builds a page request and delegates, so both overloads get the rules once.
- Sortable properties are the response fields (`responseFields()`, so `@Omit` and `@Computed` are excluded); a view
  sorts by the view fields that the aggregate has too. This replaces the blacklist of omitted fields from TASK-042: a
  sort on an unknown property is now `400` instead of a database error.
- A list with a full-text `@Filter` also accepts the synthetic sort property `relevance` (`FullTextCondition.RELEVANCE`),
  which is not a field; CI caught this in `ProductListIntegrationTest`.
- The REST controllers keep their `@SortDefault`, so the OpenAPI document and REST behaviour are unchanged. Behaviour
  change: a view without `@GetList(sorted)` now gets the default sort of its aggregate.
- `ListPaging` is a constructor dependency of the services, so `OwnerScreenTest` passes one where it builds a service by
  hand. Autocomplete lists are not covered; they have their own `limit`.
- Verified locally: `core`, `api-boundary`, `annotation-processor`, `rest`, `thymeleaf`, `maven-plugin` and `benchmark`
  tests, and `ListServiceRulesTest` (in-memory showcase) calling both overloads of the generated `CategoryService`.
  Docker-based tests (showcase integration tests, `benchmark/run.sh validate`) were not run here; CI covers the showcase.
  The new benchmark task `list-page-size-limit` is unvalidated for lack of Docker.
<!-- SECTION:NOTES:END -->
