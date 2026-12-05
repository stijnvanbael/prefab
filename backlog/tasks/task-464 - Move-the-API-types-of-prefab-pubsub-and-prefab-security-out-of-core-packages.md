---
id: TASK-464
title: Move the API types of prefab-pubsub and prefab-security out of core packages
status: To Do
assignee: []
created_date: '2026-12-05 12:00'
labels:
  - api
  - pubsub
  - security
milestone: m-11
dependencies: []
priority: medium
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Found in the pre-1.0 API audit of 2026-12-05 (decision-020).

`prefab-kafka`, `prefab-pubsub`, `prefab-sns-sqs` and `prefab-security` still use packages under
`be.appify.prefab.core` (`core.kafka`, `core.pubsub`, `core.sns`, `core.security`), a leftover from when they were part
of `prefab-core`. Every other artifact uses `be.appify.prefab.<module>` (`avro`, `postgres`, `mongodb`, `streams.*`,
`test`). Two of these types are API: `be.appify.prefab.core.pubsub.PubSubConnectionDetails` and
`be.appify.prefab.core.security.HttpSecurityCustomizer`. After 1.0 moving them needs a deprecation cycle that lasts until
2.0.

Move the packages to `be.appify.prefab.kafka`, `.pubsub`, `.sns` (or `.snssqs`) and `.security`, with an OpenRewrite
recipe (`ChangePackage`) added to `UpgradePrefab` for application code that imports the API types. Internal and
generated-code support types move along; generated code follows automatically.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 No runtime artifact other than `prefab-core` has classes in `be.appify.prefab.core` packages, except where TASK-467 tracks the REST leftovers
- [ ] #2 An OpenRewrite recipe with before/after tests migrates imports of `PubSubConnectionDetails` and `HttpSecurityCustomizer`
- [ ] #3 The japicmp lists, `RuntimeApiCompatibilityTest`, docs, cheat sheet and recipes use the new packages
<!-- AC:END -->

## Definition of Done
<!-- DOD:BEGIN -->
- [ ] #1 All acceptance criteria are tested
- [ ] #2 The build is green
- [ ] #3 Code is clean (refactored)
<!-- DOD:END -->
