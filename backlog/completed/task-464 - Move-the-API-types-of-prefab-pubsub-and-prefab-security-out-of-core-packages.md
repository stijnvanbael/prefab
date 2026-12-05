---
id: TASK-464
title: Move the API types of prefab-pubsub and prefab-security out of core packages
status: Done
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
- [x] #1 No runtime artifact other than `prefab-core` has classes in `be.appify.prefab.core` packages, except where TASK-467 tracks the REST leftovers
- [x] #2 An OpenRewrite recipe with before/after tests migrates imports of `PubSubConnectionDetails` and `HttpSecurityCustomizer`
- [x] #3 The japicmp lists, `RuntimeApiCompatibilityTest`, docs, cheat sheet and recipes use the new packages
<!-- AC:END -->

## Definition of Done
<!-- DOD:BEGIN -->
- [x] #1 All acceptance criteria are tested
- [x] #2 The build is green
- [x] #3 Code is clean (refactored)
<!-- DOD:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
- Packages moved to the module that ships them: `core.kafka` -> `be.appify.prefab.kafka`, `core.pubsub` -> `pubsub`,
  `core.sns` -> `sns` (kept short, like the `processor.event.sns` package; `streams.snssqs` is a different artifact),
  `core.security` (incl. `diagnostics`) -> `security`. Auto-configuration imports, `spring.factories`, the japicmp
  `<include>` lists, test-module class-presence checks and `InMemoryAutoConfigurationFilter` follow. Generated code
  needed no change: it only refers to these types through the moved classes' own names.
- Recipe `MoveMessagingRuntimePackages` (`ChangePackage`, recursive) is part of `UpgradePrefab`, after `MoveEventRegistry`
  so the registry leaves `core.kafka` first. Tested in `MoveMessagingRuntimePackagesTest`. Class names in strings (for
  example `afterName`) are not rewritten; the changelog and `upgrading.md` say so.
- `ApiBoundaryTest.onlyCoreOwnsTheCorePackages` enforces that only `prefab-core` and `prefab-rest` (TASK-467) hold
  `be.appify.prefab.core` packages.
- japicmp stays green: the old types are no longer in the `<include>` lists, so the move is reported by the recipe, not
  as an unacknowledged break.
- Verified: build of affected modules, rewrite, api-boundary (`ApiBoundaryTest`, `RuntimeApiCompatibilityTest`), kafka,
  pubsub, sns-sqs, security, thymeleaf, streams-sns-sqs, benchmark and maven-plugin guidance tests. Docker-based tests
  (Postgres/Pub/Sub containers) could not run in this environment and are left to CI.
<!-- SECTION:NOTES:END -->
