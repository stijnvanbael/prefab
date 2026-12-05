---
id: TASK-467
title: Move prefab-rest classes out of packages owned by other artifacts
status: To Do
assignee: []
created_date: '2026-12-05 12:00'
labels:
  - rest
  - refactoring
dependencies: []
priority: low
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Found in the pre-1.0 API audit of 2026-12-05 (decision-020).

`prefab-rest` puts classes in packages owned by `prefab-core` (`core.stream.SseStreams`, `core.binary.BinaryControllerUtil`
and `MultipartBinaryUpload`, `core.annotations.validation.MultipartFile*Validator`) and by the annotation processor
(`be.appify.prefab.processor` and `processor.rest.*`, `processor.handwritten`). These split packages block JPMS module
names, make tiers resolve through another artifact's `package-info`, and hide 22 classes without an explicit tier from
the `api-boundary` checks (which skip processor packages).

All of them are internal or generated-code support, so they can move in a minor release: move them to
`be.appify.prefab.rest` and `be.appify.prefab.rest.processor` (or similar), and mark their packages explicitly.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 No package is shared between `prefab-rest` and another published artifact
- [ ] #2 Every public type of `prefab-rest` carries an explicit tier marker on its package or type
<!-- AC:END -->

## Definition of Done
<!-- DOD:BEGIN -->
- [ ] #1 All acceptance criteria are tested
- [ ] #2 The build is green
- [ ] #3 Code is clean (refactored)
<!-- DOD:END -->
