---
id: TASK-557
title: Make recipe character budgets portable across line endings
status: To Do
assignee: []
created_date: '2026-12-15 10:30'
labels:
  - documentation
  - testing
dependencies: []
priority: low
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
During TASK-556 verification on Windows, `RecipeDocumentationTest` failed on the unchanged
`testing-with-generated-helpers.md`: its CRLF checkout contains 3021 characters, exceeding the 3000-character
budget. The committed LF text fits the budget. Make the budget independent of checkout line endings without
weakening the intended content limit.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 Recipe content budgets give the same result for LF and CRLF checkouts
- [ ] #2 The existing 3000-character content limit remains enforced
- [ ] #3 RecipeDocumentationTest passes on Windows and Linux
<!-- AC:END -->
