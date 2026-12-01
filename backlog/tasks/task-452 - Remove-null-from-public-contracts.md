---
id: TASK-452
title: Remove null from public contracts
status: To Do
assignee: []
created_date: '2026-12-01 12:00'
labels:
  - api
  - breaking-change
  - tenant
  - api-boundary
milestone: m-11
dependencies: []
priority: medium
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Found in the pre-1.0 API boundary scan (decision-020, rule 5).

- `core.tenant.TenantContextProvider#currentTenantId()` returns `null` to disable tenant filtering. Applications
  implement this interface, so changing it after 1.0 breaks every implementation. Generated services compare against
  `null` (`GetListServiceWriter`, `GetByIdServiceWriter`, `UpdateServiceWriter`, ...). Change it to
  `Optional<String>` (or an explicit "no tenant" value) and update the generated code.
- `core.util.Objects#mapIfNotNull` returns `null`, shadows `java.util.Objects`, and has no callers outside its own
  test: delete it.
- Review the remaining `return null` sites in public methods of `prefab-core` (`AvroFormat`, `AvroKeyRecordMapper`,
  `DynamicDeserializer`, `PubSubUtil`, `SqsUtil`) and fix those reachable through the API tier; Spring failure-analyzer
  contracts that require `null` are exempt.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 `TenantContextProvider` exposes the absence of a tenant without `null`; generated services, Thymeleaf screens and test support use the new contract
- [ ] #2 `core.util.Objects` is removed
- [ ] #3 No API-tier method of a published artifact returns `null`, except documented framework contracts
- [ ] #4 The multi-tenancy feature guide, cheat sheet entry, recipe and `CHANGELOG.md` show the new `TenantContextProvider` signature
<!-- AC:END -->

## Definition of Done
<!-- DOD:BEGIN -->
- [ ] #1 All acceptance criteria are tested
- [ ] #2 The build is green
- [ ] #3 Code is clean (refactored)
<!-- DOD:END -->
