---
id: TASK-481
title: Release Prefab 1.0
status: To Do
assignee: []
created_date: '2026-12-05 21:30'
labels:
  - release
milestone: m-11
dependencies: []
priority: high
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Every other task of milestone m-11 is done (last: TASK-477, #348). The final 1.0 assessment of 2026-12-05 found the
goals of the milestone met; what remains is the release itself and three release-process gaps it found.

**Release plan** (milestone m-11, "Recommended release approach"): ship every breaking change in one last release, so
applications migrate once, then release 1.0 without further breaks.

1. Release `1.0.0-rc.1` with `release.sh` from `main` (now `0.13.3-SNAPSHOT`, with 37 breaking changes under
   Unreleased, so a patch number is not an option). Rename the Unreleased section of `CHANGELOG.md` to the release;
   `release.sh` refuses a breaking entry without `Recipe:` or `Not automated:`.
2. Upgrade a real application from `0.13.2` with `UpgradePrefab` of the release candidate, following
   `upgrading.md` only: at least the showcase variants and one benchmark brownfield project. Every compile error or
   behaviour change left after the recipe must be covered by a `Not automated` row; fix the recipe or the guide
   where it is not.
3. Release `1.0.0` from the candidate with no breaking change against it.

**Acknowledged breaks.** The modules' `japicmp-maven-plugin` configurations hold 55 `<exclude>` entries under
"Acknowledged breaks" (core 35, annotation-processor 6, streams 6, test 4, avro, security, streams-engine and
streams-kafka 1 each). The extension point guide says to remove each entry once the release containing the break is
the baseline, but nothing enforces it. Left in place after 1.0 they would hide a later break of the same type or
member, which defeats the binary compatibility check for 1.x. Remove them all once `1.0.0-rc.1` is the baseline, and
add a check (in `release.sh` or `api-boundary`) so an acknowledged break cannot outlive the release that baselines it,
for example by requiring every exclude to name the version that introduced it and failing when that version is
released.

**TASK-275** (Avro payloads on Pub/Sub and SNS/SQS without writer-schema identity) is 1.x work, but its fix must not
become a breaking change of the payload format: record in that task that the new encoding must be distinguishable
from today's bare datum and that consumers keep reading the bare datum throughout 1.x.

**Afterwards:** stop the 6-hourly 1.0 readiness check (scheduled task "Prefab 1.0 readiness check"), mark the
milestone done, and announce the compatibility policy (`backlog/docs/compatibility.md`) with the release notes.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 `1.0.0-rc.1` is published to Maven Central with a changelog section that passes `release.sh`
- [ ] #2 An application on `0.13.2` upgrades to the release candidate with `UpgradePrefab` plus the `Not automated` rows of `upgrading.md` alone, and gaps found are fixed in the recipe or the guide
- [ ] #3 No acknowledged japicmp break remains once `1.0.0-rc.1` is the baseline, and a check fails when an acknowledged break outlives the release that baselines it
- [ ] #4 TASK-275 states that its encoding is distinguishable from the bare datum and that bare payloads stay readable in 1.x
- [ ] #5 `1.0.0` is published with no breaking change against `1.0.0-rc.1`
<!-- AC:END -->

## Definition of Done
<!-- DOD:BEGIN -->
- [ ] #1 All acceptance criteria are tested
- [ ] #2 The build is green
- [ ] #3 Code is clean (refactored)
<!-- DOD:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
Upgrade trial findings (AC #2):

- 2026-12-06, first owner trial: `rewrite-maven-plugin:run` failed with `package be.appify.prefab.core.kafka does not
  exist` because the Prefab version in `pom.xml` had been raised before the recipe ran. The `run` goal compiles the
  application first, against the version in `pom.xml`. Reproduced in a sample application: from a `pom.xml` on
  0.13.2 the same command upgrades the version and moves the `core.kafka`, `core.pubsub` and `core.sns` imports.
  `upgrading.md`, the `upgrade-prefab` recipe and the cheat sheet now say to run the recipe while `pom.xml` still
  names the previous version. `runNoFork` skips the compilation, but recipes that match by type still find nothing
  on the new version, so it is not documented as a fix.
- Applications that followed the 0.13.2 setup declare `prefab-kafka`, `prefab-pubsub` or `prefab-sns-sqs` already,
  so the moved runtime arrives with the upgrade. An application that only declared `prefab-core` must add the
  platform artifact by hand (`upgrading.md`, "Changes without a recipe"); `prefab-rest`, which did not exist in
  0.13.2, likewise.
- Second owner trial, run from 0.13.2: the imports moved, then `catalog-reporter` failed on
  `package be.appify.prefab.pubsub does not exist` and `be.appify.prefab.sns`: the module names `PubSubUtil` and
  `SqsUtil` (platform detection) without declaring `prefab-pubsub` or `prefab-sns-sqs`. In 0.13.2 an application that
  ran on a platform declared its artifact, so the recipe does not add one: that would turn on the platform's
  auto-configuration. `upgrading.md` now lists the case with both remedies (add the artifact, or detect the platform
  by class name).
- Owner report, 2026-12-06: event publication through `publish` had no recipe and was the largest manual step of
  the upgrade. `MigrateEventPublishing` (run by `UpgradePrefab`) now binds an `EventPublisher` field per event type
  and drops `implements PublishesEvents`. `DomainEventDispatcher.publish`, injected publishers and events of a
  generic or unknown static type stay in the `Not automated` row of `upgrading.md`. Verify on the next trial.
- Release notes for developers: `readme.md` has a short "What's new in 1.0.0" section (the most important changes,
  each linking to the matching reference doc, plus the upgrade guide). The changelog stays the complete list. Replace
  the section with the next release's highlights when 1.1 ships, and keep older notes in the changelog.
<!-- SECTION:NOTES:END -->
