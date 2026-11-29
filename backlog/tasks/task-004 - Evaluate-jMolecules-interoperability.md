---
id: task-004
title: Evaluate jMolecules interoperability
status: To Do
assignee: []
created_date: '2025-10-10 13:32'
updated_date: '2026-11-29 12:00'
labels:
  - spike
  - architecture
dependencies: []
priority: low
type: spike
ordinal: 2000
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
jMolecules expresses DDD concepts (`@AggregateRoot`, `@Identity`, `@ValueObject`, `@DomainEvent`, `Association`) as
annotations and types that tools such as ArchUnit and Spring Modulith verify. Prefab applications express the same
concepts with Prefab annotations. Evaluate whether Prefab should interoperate, and in which direction:

- generated or documented jMolecules annotations on Prefab aggregates and events, so jMolecules-based architecture
  tests and documentation work on Prefab applications, and/or
- accepting jMolecules stereotypes as an alternative way to declare Prefab aggregates and events.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 The two directions are compared on a showcase aggregate, including what jMolecules verification adds over Prefab's own compile-time checks
- [ ] #2 A recommendation (adopt one direction, both, or neither) is recorded with follow-up tasks if accepted
<!-- AC:END -->
