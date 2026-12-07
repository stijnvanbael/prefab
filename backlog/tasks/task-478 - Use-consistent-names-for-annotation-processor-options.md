---
id: TASK-478
title: Use consistent names for annotation processor options
status: To Do
assignee: []
created_date: '2026-12-05 16:30'
updated_date: '2026-12-07 12:00'
labels:
  - configuration
milestone: m-14
dependencies:
  - TASK-476
priority: low
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Found in the second pre-1.0 compatibility scan of 2026-12-05 (decision-020).

Annotation processor options mix spellings: `prefab.fullText.language`, `prefab.events.baselineDir` and
`prefab.builder.setterPrefix` are camelCase, while the other options (`prefab.handwritten.severity`,
`prefab.plugin.*.enabled`, `prefab.observations.enabled`) are lowercase. `-Aprefab.fullText.language` must equal the
runtime property `prefab.full-text.language`, yet the two are spelled differently.

Accept the kebab-case names (`prefab.full-text.language`, `prefab.events.baseline-dir`, `prefab.builder.setter-prefix`)
next to the old ones, warn when an old name is used, and migrate them with a `prefab-rewrite` recipe in compiler
arguments of `pom.xml`. The compatibility policy allows this in a minor release (old names keep working until the next
major version).
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 Each processor option has a kebab-case name; the old name keeps working with a deprecation warning
- [ ] #2 A `prefab-rewrite` recipe renames the options in Maven compiler arguments, and the changelog lists the deprecation
<!-- AC:END -->

## Definition of Done
<!-- DOD:BEGIN -->
- [ ] #1 All acceptance criteria are tested
- [ ] #2 The build is green
- [ ] #3 Code is clean (refactored)
<!-- DOD:END -->
