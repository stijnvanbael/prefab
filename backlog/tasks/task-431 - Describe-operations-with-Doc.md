---
id: TASK-431
title: 'Describe operations with @Doc'
status: To Do
assignee: []
created_date: '2026-11-29 20:30'
updated_date: '2026-11-29 20:30'
labels:
  - frontend
  - docs
  - feature
milestone: m-8
dependencies: []
priority: medium
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
`@Doc` targets types, fields and parameters only, so an operation (a `@Create` constructor or an `@Update` /
`@Delete` method) cannot carry a description (decision-016, gap G10). MCP tool descriptions (TASK-127) and GraphQL
field descriptions (TASK-413) need one; OpenAPI uses a generated summary today.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 `@Doc` is allowed on constructors and methods that carry an operation annotation, and on view records' operations
- [ ] #2 The description reaches the operation model and the OpenAPI operation description; without it the generated summary is unchanged
- [ ] #3 Annotation reference, cheat sheet entry and recipe are updated; a benchmark task covers it
<!-- AC:END -->
