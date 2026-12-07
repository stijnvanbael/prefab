---
id: TASK-504
title: Configure the full-text language once
status: To Do
assignee: []
created_date: '2026-12-07 12:00'
labels:
  - configuration
  - postgres
milestone: m-14
dependencies: []
priority: low
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
A non-default full-text language is configured twice: the compiler option `-Aprefab.fullText.language` decides the
language of the generated PostgreSQL index, and the application property `prefab.full-text.language` the language of the
queries. The configuration reference says the two must be equal; when they differ, queries do not use the index and
results differ from what the index would return, without any error. TASK-478 aligns the spelling but not the duplication.

Let the processor record the compile-time language in generated metadata and make it the runtime default, so only the
compiler option is needed. Warn at startup when an explicit runtime value differs from the language the indexes were
generated with.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 An application that sets only the compiler option queries with the same language
- [ ] #2 A runtime value that differs from the generated indexes' language produces a startup warning
- [ ] #3 The configuration reference and full-text documentation describe one setting
<!-- AC:END -->

## Definition of Done
<!-- DOD:BEGIN -->
- [ ] #1 All acceptance criteria are tested
- [ ] #2 The build is green
- [ ] #3 Code is clean (refactored)
<!-- DOD:END -->
