---
id: TASK-227
title: Configurable processor defaults via annotation processor options
status: To Do
assignee: []
created_date: '2026-05-21 12:13'
updated_date: '2026-11-29 12:00'
labels:
  - feature
  - annotation-processor
dependencies: []
priority: low
ordinal: 170000
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Plugin activation is configurable since TASK-324: `PrefabConfiguration` reads `-Aprefab.plugin.<id>.enabled` and
`@Generate` overrides it per aggregate. The second goal of this task remains: let an application set defaults that it
would otherwise repeat on every annotation, through `-Aprefab.defaults.<key>` options read by `PrefabConfiguration`.

Candidates: the default event platform and serialization format (coordinate with TASK-407), default `@EventHandlerConfig`
values, default security role for generated endpoints, and default page size.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 The supported default keys are chosen and each one is read through `PrefabConfiguration` and declared in `@SupportedOptions`
- [ ] #2 An explicit annotation attribute always wins over a default; tests cover both
- [ ] #3 Invalid values fail the compilation with an error naming the option
- [ ] #4 configuration.md lists every option with its default and a Maven snippet
<!-- AC:END -->
