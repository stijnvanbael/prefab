---
id: TASK-555
title: Reject annotation names that match nothing instead of ignoring them
status: To Do
assignee: []
created_date: '2026-12-14 12:00'
labels:
  - annotation-processor
  - developer-experience
milestone: m-14
dependencies:
  - TASK-506
priority: low
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
TASK-506 adds "did you mean" suggestions to every processor diagnostic about an unknown name, but found names that the
processor never checks:

- `@AvscInterface(name, namespace)` that matches no schema of the contract is silently ignored: the interface is simply
  not implemented by the generated record. TASK-486 reports it as a compiler warning (naming the annotation, `name` and
  `namespace`, with a suggestion); this task makes it an error (`AvscInterfaceResolver`).
- `@Multicast(queryMethod)` is not checked; javac reports `cannot find symbol` on the generated handler, away from the
  annotation.

Add the missing validations, reporting on the annotation's element and using `NameSuggestions` for the candidates (the
schema names of the contract, the query methods of the aggregate's repository).
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 An `@AvscInterface` that matches no schema fails the compilation and suggests the closest schema name
- [ ] #2 A `@Multicast` `queryMethod` that the repository does not declare fails on the annotation and suggests the closest method
- [ ] #3 A test per validation covers the suggestion and the case without a close name
<!-- AC:END -->

## Definition of Done
<!-- DOD:BEGIN -->
- [ ] #1 All acceptance criteria are tested
- [ ] #2 The build is green
- [ ] #3 Code is clean (refactored)
<!-- DOD:END -->
