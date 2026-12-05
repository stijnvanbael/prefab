---
id: TASK-475
title: Fix PrefabPage and mark PubSubConnectionDetails implementable
status: To Do
assignee: []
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
- [ ] #1 `PrefabPage` can be constructed and its page metadata read through public API types
- [ ] #2 `getTotalPages()`, `getSort()`, `nextPageable()` and `previousPageable()` follow the `Page` contract, with tests including an empty page of size 0
- [ ] #3 `PubSubConnectionDetails` is classified to match how it is used, and `extension-points.md` agrees
<!-- AC:END -->

## Definition of Done
<!-- DOD:BEGIN -->
- [ ] #1 All acceptance criteria are tested
- [ ] #2 The build is green
- [ ] #3 Code is clean (refactored)
<!-- DOD:END -->
