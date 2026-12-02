---
id: TASK-446
title: Keep processor and test libraries off the runtime classpath of messaging modules
status: Done
updated_date: '2026-12-02 19:00'
assignee: []
created_date: '2026-12-01 12:00'
labels:
  - build
  - kafka
  - pubsub
  - sns-sqs
  - dependencies
  - api-boundary
milestone: m-11
dependencies: []
priority: high
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Found in the pre-1.0 API boundary scan (decision-020, rule 4).

`kafka/pom.xml`, `pubsub/pom.xml` and `sns-sqs/pom.xml` declare `prefab-annotation-processor` (Kafka also
`prefab-avro-processor`) and `com.google.testing.compile:compile-testing` at compile scope. These modules are what
applications add as ordinary dependencies (`modules.md`, `examples/showcase/pom.xml`), so judging by the POMs every
messaging application ships javapoet, jsqlparser, javalite, commons-text, `compile-testing` and its transitive Guava,
Truth and JUnit 4 at runtime. Confirm with `mvn dependency:tree -pl examples/showcase -Dscope=runtime` first.

Separate what the application needs at runtime from the processor plugin. Options: a separate
`prefab-<platform>-processor` artifact that applications put on the annotation processor path, or keeping one artifact
whose processor dependencies are `provided`/`optional`. Choose with TASK-447, which moves the runtime classes into these
modules, and with the starter/BOM of TASK-024.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [x] #1 A runtime dependency tree of the showcase and each showcase variant contains no annotation processor, processor plugin, javapoet, jsqlparser or `compile-testing`
- [x] #2 `compile-testing` is test-scoped in every module
- [x] #3 The processor plugins still run for applications set up as documented, and the showcase and its variants build unchanged or with documented POM changes
- [x] #4 A build check (for example the Maven Enforcer `bannedDependencies` rule on the examples) fails if a processor or test library reaches an application's runtime classpath again
- [x] #5 `modules.md`, getting-started, the cheat sheet and the affected recipes show the resulting dependency setup
<!-- AC:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
**Confirmed first.** `mvn dependency:tree -pl examples/showcase -Dscope=runtime` showed `compile-testing` with JUnit 4,
Truth and Guava at compile scope through `prefab-kafka`. The showcase already declared both processors `provided`, but
the enforcer rule (which inspects the unmediated graph) also found `prefab-async-api` pulling in
`prefab-annotation-processor`. `prefab-thymeleaf` did the same.

**Decision: `provided`, not a separate artifact.** The processor plugins are already discovered by `ServiceLoader` on the
compile classpath of an application that declares `prefab-annotation-processor`, so one artifact per platform with
`provided` processor dependencies needs no new coordinates, no change to the documented setup and no extra processor
path entry. A separate `prefab-<platform>-processor` artifact stays an option for TASK-447 / TASK-024 if the runtime
classes move in and a plugin-only jar is wanted; it would not change this task's guarantees.

**Changes.**
- `kafka`, `pubsub`, `sns-sqs`: `prefab-annotation-processor` (and `prefab-avro-processor`) are `provided`;
  `compile-testing` is `test`.
- `async-api`: the processor dependency was unused; replaced by `prefab-core`, which it needs and previously got
  transitively.
- `thymeleaf`: processor `provided`, `prefab-core` declared explicitly.
- Root `pom.xml`: `maven-enforcer-plugin` execution `no-processor-on-runtime-classpath` (`bannedDependencies`) in
  `pluginManagement`; activated in `examples/showcase` and `examples/showcase-variant-parent`, so every variant is
  covered. It bans the two processors, JavaPoet, JSqlParser, JavaLite and `compile-testing` at compile and runtime scope.
  Verified that it fails against the old POMs and passes now.
- Docs: `modules.md` (new section), `getting-started.md`, cheat sheet setup line and Avro row, `publishing-events.md`,
  `upgrading.md` (change without recipe), `CHANGELOG.md` (breaking change, Not automated).

**Verification.** Showcase and the four variants build (processors still generate code, e.g. the Pub/Sub subscribers);
unit tests of `kafka`, `pubsub`, `sns-sqs`, `async-api`, `thymeleaf`, `api-boundary`, plus `RecipeDocumentationTest`,
`WorkspaceFactoryTest`, `AgentGuidanceBundleTest`, `AgentGuidanceInstallerTest`. Container-based showcase tests were not run.

**No benchmark task.** No annotation, generated artefact or API changed; the benchmark template already declares the
processor `provided`.
<!-- SECTION:NOTES:END -->

## Definition of Done
<!-- DOD:BEGIN -->
- [x] #1 All acceptance criteria are tested
- [x] #2 The build is green
- [x] #3 Code is clean (refactored)
<!-- DOD:END -->
