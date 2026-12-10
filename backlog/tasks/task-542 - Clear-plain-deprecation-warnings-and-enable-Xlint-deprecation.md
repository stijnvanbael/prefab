---
id: TASK-542
title: Clear plain deprecation warnings and enable -Xlint:deprecation
status: To Do
assignee: []
created_date: '2026-12-10 19:00'
labels:
  - build
  - technical-debt
milestone: m-14
dependencies:
  - TASK-537
references:
  - backlog/tasks/task-537 - Clear-compiler-Javadoc-and-plugin-warnings-from-the-build.md
priority: low
type: chore
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Found while doing TASK-537. That task makes the build fail on APIs that are deprecated *for removal* (the `removal`
lint category). `-Xlint:deprecation` still finds plain deprecations, which javac only summarises as a note by default.
About 20 remain; clear them and turn the lint on so AGENTS.md's "zero compiler warnings" holds for them too:

- `org.testcontainers.containers.localstack.LocalStackContainer` in `test` (`SnsTestAutoConfiguration`) and
  `streams-sns-sqs` (`SnsSqsStreamsIntegrationTest`): use the Testcontainers 2 `org.testcontainers.localstack` class.
- `JsonNode.asText()` in `sns-sqs` (`SqsDeserializer`) and `test` (`SnsMessageCodec`).
- `SpringFactoriesLoader.loadFactoryNames`, `RepositoryFactorySupport.getEntityInformation` and the `QueryMethod`
  constructor in `test` (in-memory persistence and its test).
- `J.printTrimmed()` in `rewrite` (`MigrateBinaryContent`).

Enabling `-Xlint:deprecation` in the parent POM must go together with these fixes, otherwise the guard of TASK-537
(`failOnWarning`) fails the build.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 No plain deprecation warning remains in main, test or generated code
- [ ] #2 The parent POM compiles with `-Xlint:deprecation` and `failOnWarning`, and the comment next to it no longer mentions this task as pending
<!-- AC:END -->
