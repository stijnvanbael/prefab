---
id: TASK-125
title: Complete Javadoc and package documentation of the public API
status: To Do
assignee: []
created_date: '2026-04-18 08:55'
updated_date: '2026-11-29 12:00'
labels:
  - documentation
  - agents
  - dx
dependencies: []
priority: medium
ordinal: 139000
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Agents working in an application project see Prefab through its jars: Javadoc and sources are the guidance that always
matches the version in use, even without the delivered agent guidance (TASK-350). The cheat sheet (TASK-344), recipes
(TASK-346) and the per-project agent context (TASK-345) now cover the learning path itself; what remains is complete
in-jar documentation.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 Every public annotation in `prefab-core` documents purpose, attributes and defaults, and links to the matching annotation reference section or recipe
- [ ] #2 Public types (`Reference`, `Binary`, `AuditInfo`, providers, view and streams APIs) carry Javadoc with usage
- [ ] #3 Every public-API package has a `package-info.java`
- [ ] #4 The plugin API surface of decision-009 is documented in Javadoc (coordinated with TASK-367)
- [ ] #5 The build fails on missing Javadoc for public API types (doclint or an equivalent check)
<!-- AC:END -->
