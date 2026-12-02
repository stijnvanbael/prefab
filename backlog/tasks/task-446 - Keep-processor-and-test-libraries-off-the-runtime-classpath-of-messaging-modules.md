---
id: TASK-446
title: Keep processor and test libraries off the runtime classpath of messaging modules
status: To Do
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
- [ ] #1 A runtime dependency tree of the showcase and each showcase variant contains no annotation processor, processor plugin, javapoet, jsqlparser or `compile-testing`
- [ ] #2 `compile-testing` is test-scoped in every module
- [ ] #3 The processor plugins still run for applications set up as documented, and the showcase and its variants build unchanged or with documented POM changes
- [ ] #4 A build check (for example the Maven Enforcer `bannedDependencies` rule on the examples) fails if a processor or test library reaches an application's runtime classpath again
- [ ] #5 `modules.md`, getting-started, the cheat sheet and the affected recipes show the resulting dependency setup
<!-- AC:END -->

## Definition of Done
<!-- DOD:BEGIN -->
- [ ] #1 All acceptance criteria are tested
- [ ] #2 The build is green
- [ ] #3 Code is clean (refactored)
<!-- DOD:END -->
