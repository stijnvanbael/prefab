---
id: decision-038
title: Eject from code generation with a Maven goal
date: '2026-12-15'
status: accepted
related_tasks:
  - TASK-184
---

## Context

Teams fear being trapped by a code generator that cannot handle an edge case. The source-file override covers one class
at a time; nothing let a project leave generation altogether. The goal must work on a real application without manual
steps, and must not make a promise it cannot keep: the generated code calls the Prefab runtime, so the project cannot
run "without any Prefab involvement".

## Decision

- **A goal `eject` of `prefab-maven-plugin`** (`mvn prefab:eject`), forking the lifecycle to `test-compile` first so
  that it moves what the current model generates. It is not bound to a phase: ejecting is a deliberate, one-way act.
- **It moves, never overwrites.** Generated main and test sources go to `src/main/java` and `src/test/java`; the
  copies in `target` are deleted so a build never sees a class twice. A file that exists with other content is kept and
  reported, one with the same content counts as done, which makes a second run a no-op. `-Dprefab.eject.dryRun=true`
  reports without changing anything.
- **It copies the resources the runtime or the database needs, and no bookkeeping:** `db/migration/V{n}__generated.sql`,
  `mongo/migration/V{n}__generated.js`, `META-INF/async-api/asyncapi.json` and `META-INF/prefab/full-text.properties`.
  The generated-code marker stays behind: it would only keep a version check alive for code that no longer has a
  generator.
- **It strips an annotation only when the Prefab runtime cannot read it.** The rule is the retention of the annotation
  type in `be.appify.prefab.core.annotations`: `SOURCE` and `CLASS` annotations are processor input and leave the
  sources; `RUNTIME` ones (`@Aggregate`, `@Event`, `@Versioned`, `@PreviousName`, `@Default`, `@StreamState`) stay as
  inert markers, because removing them would change event versioning and schema evolution. The sources are parsed with
  the compiler tree API, so arguments, nested annotations and the imports they needed go with the annotation.
- **It edits the pom as text,** removing the `prefab-annotation-processor` and `prefab-avro-processor` dependencies and
  `annotationProcessorPaths` entries, so formatting and comments survive. `dependencyManagement` and parent poms are
  not edited; a processor inherited from a parent is reported.
- **The runtime dependencies stay.** Eject ends code generation, not the use of `prefab-core` and its siblings.

## Consequences

- A project that ejects owns the generated code; upgrading Prefab no longer regenerates it, and generated code only
  works with the runtime of the version that generated it.
- The benchmark gained a task whose reference changes the `pom.xml`, so the harness fills the placeholders of a
  reference `pom.xml` like those of the template.
