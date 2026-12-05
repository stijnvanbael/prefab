---
id: TASK-463
title: Decide the content representation of Binary before 1.0
status: To Do
assignee: []
created_date: '2026-12-05 12:00'
labels:
  - api
  - persistence
  - bug
milestone: m-11
dependencies: []
priority: high
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Found in the pre-1.0 API audit of 2026-12-05 (decision-020).

`Binary` is an API record `Binary(String name, String contentType, java.io.File data)`. Two problems:

1. **Shape.** The component type `File` is frozen for all of 1.x once released. Content that is not on the local disk
   (object storage, a stream, a database `bytea` read lazily) can only be offered by copying it to a temporary file.
2. **Leak.** `ByteArrayToFileConverter` writes a new temporary file (`prefab-*.tmp`) for every `Binary` read from the
   database and never deletes it, so a service that reads aggregates with binaries fills the disk over time.

Owner decision needed: keep `File` (and document the temp-file lifecycle and fix the leak, which can also be done in
1.x), or replace it before 1.0 with a content abstraction (for example `Path`, or a type similar to `BinaryUpload`
with `size()` and `openStream()`), with an OpenRewrite recipe. Record the decision as an ADR.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 The representation of `Binary` content is decided and recorded in an ADR
- [ ] #2 Reading an aggregate with a `Binary` from PostgreSQL or MongoDB leaves no temporary file behind after it is no longer used
- [ ] #3 Any change to `Binary` has a changelog entry with a recipe or `Not automated:` reason
<!-- AC:END -->

## Definition of Done
<!-- DOD:BEGIN -->
- [ ] #1 All acceptance criteria are tested
- [ ] #2 The build is green
- [ ] #3 Code is clean (refactored)
<!-- DOD:END -->
