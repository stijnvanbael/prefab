---
id: TASK-475
title: Fix PrefabPage and mark PubSubConnectionDetails implementable
status: Done
assignee: []
updated_date: '2026-12-05 18:30'
created_date: '2026-12-05 16:30'
labels:
  - api
  - rest
  - pubsub
milestone: m-11
dependencies: []
priority: medium
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Found in the second pre-1.0 compatibility scan of 2026-12-05 (decision-020).

Two API types do not keep the promises of their tier:

**`be.appify.prefab.core.spring.PrefabPage`** (an API record that implements Spring Data `Page`):

- Its component type `PageInfo` is package-private, so `page()` cannot be used and applications cannot construct a
  `PrefabPage`, although the compatibility policy says an API record is a value you read *and construct*. Make it
  public (and decide its name now: it freezes once public; Spring's own JSON calls it `page`, `PagedModel.PageMetadata`).
- `getTotalPages()` ignores the `totalPages` component and recomputes it from `size`, which is wrong when `size` is 0.
- `getSort()` always returns `Sort.unsorted()` and `nextPageable()`/`previousPageable()` always `Pageable.unpaged()`,
  which breaks the `Page` contract (`hasNext()` can be true while `nextPageable()` is unpaged).

**`be.appify.prefab.pubsub.PubSubConnectionDetails`** is marked `@CallOnly`, but it is a Spring Boot
`ConnectionDetails` bean created `@ConditionalOnMissingBean`: supplying your own is its purpose, and `prefab-test`
(`PubSubContainerConnectionDetailsFactory`) implements it. Mark it `@Implementable` (or internal, if applications
should not supply it).

Both fixes are compatible in a minor release, but are cheapest now while the policy pages are fresh.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [x] #1 `PrefabPage` can be constructed and its page metadata read through public API types
- [x] #2 `getTotalPages()`, `getSort()`, `nextPageable()` and `previousPageable()` follow the `Page` contract, with tests including an empty page of size 0
- [x] #3 `PubSubConnectionDetails` is classified to match how it is used, and `extension-points.md` agrees
<!-- AC:END -->

## Definition of Done
<!-- DOD:BEGIN -->
- [x] #1 All acceptance criteria are tested
- [x] #2 The build is green
- [x] #3 Code is clean (refactored)
<!-- DOD:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
**Analysis.** `PrefabPage` mirrors the JSON of Spring Data's `PagedModel` (content plus a `page` object), which is what
generated list endpoints return. That JSON carries no sort, and the server may apply a `@SortDefault` the client never
sees, so a sort component would be a guess. `PubSubConnectionDetails` turned out to be read by nothing: Prefab and
Spring Cloud GCP connect through `spring.cloud.gcp.pubsub.*`, and the `prefab-test` emulator support sets
`spring.cloud.gcp.pubsub.emulator-host`. A bean an application supplied (or a `@ServiceConnection` on a
`PubSubEmulatorContainer`) never changed the connection, so `@Implementable` would have promised a no-op extension point.

**Decisions.**
- The metadata type is the public nested record `PrefabPage.PageMetadata`, named after `PagedModel.PageMetadata`; the
  component stays `page` so the JSON shape is unchanged. Its compact constructor rejects negative values, as Spring's does.
- `getSort()` stays `Sort.unsorted()` (documented: the JSON has no sort); derived pageables are unsorted page requests,
  and the docs tell callers to call `next()` on their own requested `Pageable` to keep a sort.
- Owner decision (2026-12-05): remove `PubSubConnectionDetails`, `PropertiesPubSubConnectionDetails` and
  `PubSubContainerConnectionDetailsFactory` now, as a breaking change marked `Not automated`.

**Changes.**
- `PrefabPage`: `getTotalPages()` returns the metadata's `totalPages`; `getPageable()`, `nextPageable()` and
  `previousPageable()` return `PageRequest`s (unpaged when there is no such page or the size is 0, which also keeps the
  inherited `nextOrLastPageable()`/`previousOrFirstPageable()` from throwing); content is an unmodifiable copy; `map`
  no longer needs an unchecked cast. `PrefabPageTest` covers the contract, a size-0 page and reading `PagedModel` JSON.
- `prefab-pubsub` has no API types left, so its `japicmp-maven-plugin` configuration is removed
  (`RuntimeApiCompatibilityTest` requires that); the `ConnectionDetailsFactory` entry is gone from `prefab-test`'s
  `spring.factories`.
- Showcase `ProductListIntegrationTest` pages with `nextPageable()` end to end and checks an empty result. Note: the
  generated test client sends no `page`/`size` for `Pageable.unpaged()`, so the server's default page size applies and
  an empty result has 0 pages; a size-0 page never arrives from a generated endpoint.
- Docs: `built-in-types.md` (`PrefabPage`), `extension-points.md` (binary-compatibility module list), `upgrading.md`
  ("Changes without a recipe"), `CHANGELOG.md`, and the `MoveMessagingRuntimePackages` description.
- No cheat sheet, recipe or benchmark change: neither names `PrefabPage` or the Pub/Sub connection details, the
  paged-lists recipe still matches its example, and benchmark acceptance tests check the unchanged HTTP contract.
<!-- SECTION:NOTES:END -->
