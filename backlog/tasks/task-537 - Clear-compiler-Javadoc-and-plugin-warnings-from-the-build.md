---
id: TASK-537
title: Clear compiler, Javadoc and plugin warnings from the build
status: To Do
assignee: []
created_date: '2026-12-10 12:00'
labels:
  - build
  - technical-debt
milestone: m-14
dependencies: []
references:
  - backlog/completed/task-530 - Spike-CI-and-release-build-duration-and-log-noise.md
priority: medium
type: chore
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Found by the spike TASK-530. A full build prints 547 Maven `[WARNING]` lines. AGENTS.md requires zero compiler
warnings, and several of these will become errors with the next Spring Boot or JDK update.

1. **APIs deprecated for removal** (about 15 distinct warnings, repeated in every Maven invocation):
   `KafkaProperties.buildProducerProperties()`, `buildConsumerProperties()` and `buildStreamsProperties()` in
   `kafka` (`KafkaConfiguration`, `DynamicSerializer`, `DynamicDeserializer`), `streams-kafka` (`StreamsConfiguration`,
   `KafkaTopologyTestHarness`) and `test` (`KafkaTestAutoConfiguration` and two tests);
   `org.springframework.web.client.RestTemplate` in `core` (`MessageLineageHttpConfiguration`);
   `RelationalPersistentEntity.getIdColumn()` and `findAll(Query, …)` in `postgres`
   (`PrefabPersistentEntity`, `JdbcRangeQueryExecutor`). Move each to its replacement in the Spring Boot 4.2 /
   Spring Framework 7.1 documentation; check that applications relying on the current behaviour are not broken
   (`RestTemplate` is part of a public configuration if users inject it).
2. **Javadoc**: `warning: reference not found: be.appify.prefab.core.api` for the `{@link be.appify.prefab.core.api}`
   in the tier comment of `package-info.java` in about 19 modules (130 warnings per full run, `annotation-processor` and
   `test` alone 78). The package is not on the Javadoc path of those modules. Use `{@code}` or a form that resolves,
   keeping the tier documentation readable in the published Javadoc.
3. **Maven plugins**: `JAR will be empty - no content was marked for inclusion!` (3 modules; confirm which and whether
   an empty JAR is intended or the plugin should be skipped, bearing TASK-529 in mind), `I/O error reading dependency
   state: …/api-boundary/target/classes` followed by a needless recompile, japicmp "Please provide at least one
   resolvable old version" and "Ignoring missing old artifact" for modules without an earlier release (skip the
   comparison explicitly for them until their first release, and make the plugin fail when a module that has a release
   loses its baseline).
4. **JVM and Mockito**: "A Java agent has been loaded dynamically (byte-buddy-agent)" and "Sharing is only supported
   for boot loader classes because bootstrap classpath has been appended" in 16 forks. Attach Mockito with
   `-javaagent` through Surefire's `argLine` (the JDK will disallow dynamic loading by default in a future release) and
   check whether the second warning disappears with it.
5. **Workflows**: update `actions/create-github-app-token@v2` and any other action that still targets Node.js 20.

Add a guard so warnings do not return: for example compile with `-Werror` for the modules that are clean (or a CI
step that fails on new `[WARNING]` lines against a recorded allow-list).
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 No deprecation-for-removal warning remains in the build; behaviour is unchanged and covered by the existing tests
- [ ] #2 Javadoc builds without `reference not found` warnings and the tier text still reads well in the generated Javadoc
- [ ] #3 The plugin warnings of item 3 are fixed or explained in a comment next to the configuration
- [ ] #4 Mockito is attached as an agent in Surefire; the dynamic agent warning is gone in every module
- [ ] #5 A guard fails the build or CI when a new compiler warning appears; its allow-list, if any, is empty or justified entry by entry
- [ ] #6 Workflow actions no longer print the Node.js 20 deprecation warning
- [ ] #7 A full CI run prints fewer than 50 Maven `[WARNING]` lines, recorded in the notes
<!-- AC:END -->
