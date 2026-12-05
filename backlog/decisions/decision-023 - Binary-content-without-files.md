---
id: decision-023
title: Binary content without files
date: '2026-12-05'
status: accepted
related_tasks:
  - TASK-463
---

## Context

`Binary` was the API record `Binary(String name, String contentType, java.io.File data)`. The pre-1.0 API audit
(TASK-463) found that the `File` bought nothing and cost a lot:

- uploads were copied to a temporary file kept until the JVM exited (`deleteOnExit`, which also keeps every path in
  memory);
- the PostgreSQL and MongoDB converters read the whole file into memory to store it, and wrote a new temporary file
  for every `Binary` they read back, which was never deleted, so a service listing aggregates with binaries filled the
  disk;
- a generated response serialized the `File` as the server's temporary path;
- as a record component, `File` would have frozen this design for all of 1.x and blocked lazy loading or storage
  outside the aggregate row without a major release.

## Decision

- `Binary` stays a record with the components `name`, `contentType` and `data`, so its storage layout
  (`<field>_name`, `<field>_content_type`, `<field>_data`), the processor's record handling (migrations, MongoDB
  indexes, object mothers, assertions, Thymeleaf forms) and record patterns keep working. Turning it into a class
  (the first proposal) would have needed special cases in about fifteen places and a different storage layout.
- `data` is a `BinaryContent`: a final API class that applications call but never implement or subclass, with
  `size()`, `openStream()` and `bytes()`. How it holds the bytes is private, so a 1.x release can add lazy or external
  storage without an API change.
- `Binary.of(name, contentType, byte[])` and `Binary.of(name, contentType, Path)` create one; `Binary.size()` and
  `Binary.openStream()` delegate to the content.
- Prefab keeps uploaded and loaded content in memory and writes no temporary files. This matches what the converters
  did before (they always read the whole content into memory) and makes the size limit of `@FileSize` the bound on
  memory per binary.
- In JSON a `Binary` is `{name, contentType, size}`. The content is never part of it: `@Download` serves it. A `Binary`
  read from JSON knows its size, and opening its content throws `IllegalStateException`.
- Equality of `BinaryContent` compares bytes, so two aggregates with the same file are equal whichever way their
  content is held.

## Consequences

- Breaking change for code that used the `File` (`MigrateBinaryContent` rewrites the constructor, `data().length()`
  and `new FileInputStream(binary.data())`), and for HTTP clients that read `data` from a JSON `Binary`.
- Very large files are bounded by memory, as before. Streaming storage (lazy loading, object storage) is a compatible
  1.x addition behind `BinaryContent`.
- `@DbDocument` (JSONB) values that contain a `Binary` keep only its metadata, as with every other JSON form; store
  binaries as fields of the aggregate instead.
