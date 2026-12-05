---
id: TASK-463
title: Decide the content representation of Binary before 1.0
status: Done
assignee:
  - '@claude'
created_date: '2026-12-05 12:00'
labels:
  - api
  - persistence
  - bug
milestone: m-11
updated_date: '2026-12-05 12:00'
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
- [x] #1 The representation of `Binary` content is decided and recorded in an ADR
- [x] #2 Reading an aggregate with a `Binary` from PostgreSQL or MongoDB leaves no temporary file behind after it is no longer used
- [x] #3 Any change to `Binary` has a changelog entry with a recipe or `Not automated:` reason
<!-- AC:END -->

## Definition of Done
<!-- DOD:BEGIN -->
- [x] #1 All acceptance criteria are tested
- [x] #2 The build is green
- [x] #3 Code is clean (refactored)
<!-- DOD:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
**Decision** (owner, 2026-12-05): replace `File` before 1.0; recorded in decision-023. The proposal was a final class
`Binary`; analysis showed that the processor, PostgreSQL embedding, MongoDB, object mothers, assertions, in-memory
persistence and Thymeleaf forms all rely on `Binary` being a record, and that a class would change the storage layout.
`Binary` therefore stays a record and only its `data` component changes, from `File` to the final API class
`BinaryContent` (`size()`, `openStream()`, `bytes()`), whose storage is private.

**Changes.**
- `core`: `BinaryContent` (in memory, caller-owned file, or detached when read from JSON); `Binary.of(...)`, `size()`,
  `openStream()`; JSON form `{name, contentType, size}`; `StorageService` reads uploads into memory (no temp file);
  `FileSizeValidator` uses `size()`; `BinaryContentToByteArrayConverter` and `ByteArrayToBinaryContentConverter`
  replace the `File` converters, so loading a `Binary` writes no file.
- `postgres`, `mongodb`: register the new converters (`BsonBinaryToBinaryContentConverter` for BSON). Columns and
  fields are unchanged (`image_name`, `image_content_type`, `image_data BYTEA`, checked against a generated migration).
- `annotation-processor`: `BinaryContent` maps to `BYTEA`.
- `rest`, `thymeleaf`: downloads stream `binary.openStream()` with a `Content-Length`.
- `rewrite`: `MigrateBinaryContent` (constructor, `data().length()`, `new FileInputStream(binary.data())`), added to
  `UpgradePrefab`. `prefab-core` japicmp acknowledges the break (verified that it fails without the excludes).
- Docs: built-in types, feature guide 7.7, generated artefacts 6.1, binary recipe, cheat sheet, upgrading, changelog.
  Benchmark `binary-upload-download` now checks the JSON metadata (`name`, `contentType`, `size`, no `data`).

**Found on the way.** Generated responses embed the domain `Binary`, so its JSON form is a public contract; with `File`
it leaked the server's temporary path. `@DbDocument` JSONB values containing a `Binary` never kept the content (they
stored the path) and now keep only metadata; documented in decision-023.

**Verification.** Unit tests for `BinaryContent`, JSON, converters, validators and storage; PostgreSQL converter
mapping without a database; MongoDB mapping; processor binary/mother/operation tests; REST and Thymeleaf binary
tests; the in-memory showcase's product integration tests (upload, store, download); the rewrite suite. PostgreSQL
container tests and the benchmark reference run in CI (no Docker in this environment).
<!-- SECTION:NOTES:END -->

