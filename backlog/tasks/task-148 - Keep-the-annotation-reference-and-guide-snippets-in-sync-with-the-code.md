---
id: TASK-148
title: Keep the annotation reference and guide snippets in sync with the code
status: To Do
assignee: []
created_date: '2026-04-30 06:41'
updated_date: '2026-11-29 12:00'
labels:
  - documentation
  - agents
  - dx
dependencies: []
priority: medium
ordinal: 146000
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
The developer guide exists (`backlog/docs/developer-guide.md`) with an annotation reference, module matrix, generated
artefacts, extension points and troubleshooting, and the living-document rule is in AGENTS.md. Recipes are compiled
against the showcase (TASK-346). Two original goals remain open: the annotation attribute tables are maintained by hand
and drift from the annotations, and most Java snippets in the reference docs are not compiled.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 A build check compares every annotation's attributes, types and defaults with the annotation reference tables and fails on drift (or the tables are generated)
- [ ] #2 Java snippets in the reference docs are compiled by the build or replaced by links to compiled examples, reusing the recipe mechanism
- [ ] #3 The check runs in CI and its fix is documented for contributors
<!-- AC:END -->
