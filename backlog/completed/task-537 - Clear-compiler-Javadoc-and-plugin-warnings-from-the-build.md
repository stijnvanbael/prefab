---
id: TASK-537
title: Clear compiler, Javadoc and plugin warnings from the build
status: Done
updated_date: '2026-12-10 19:30'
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
- [x] #1 No deprecation-for-removal warning remains in the build; behaviour is unchanged and covered by the existing tests
- [x] #2 Javadoc builds without `reference not found` warnings and the tier text still reads well in the generated Javadoc
- [x] #3 The plugin warnings of item 3 are fixed or explained in a comment next to the configuration
- [x] #4 Mockito is attached as an agent in Surefire; the dynamic agent warning is gone in every module
- [x] #5 A guard fails the build or CI when a new compiler warning appears; its allow-list, if any, is empty or justified entry by entry
- [x] #6 Workflow actions no longer print the Node.js 20 deprecation warning
- [x] #7 A full CI run prints fewer than 50 Maven `[WARNING]` lines, recorded in the notes
<!-- AC:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
### Measured

Local full-reactor builds on JDK 25 before the change printed 12 Maven `[WARNING]` lines for `install -DskipTests`
(10 removal warnings, the empty JAR and the dependency-state I/O error of `api-boundary`). After the change
`clean install -DskipTests` and `clean verify -DskipTests -P '!development'` (Javadoc, sources, japicmp, release
profile) print **0** `[WARNING]` lines, and the Surefire forks of `core`, `kafka` and `streams-kafka` print neither the
dynamic-agent nor the class-data-sharing warning. The 547 lines of the spike came from repeating the build three times
plus the test run; the CI run of the pull request (all 14 jobs, run 48620921463) printed **24** `[WARNING]` lines in total (AC #7): 21 are OpenRewrite's
"Changes have been made …" report in the upgrade-recipe job, which is the check's intended output, and 3 are Surefire
lines for the intentionally skipped `CapabilityGapsTest`. No compiler, Javadoc, plugin, JVM or Mockito warning remains.

### 1. Deprecated for removal

- `KafkaProperties.build{Producer,Consumer,Streams}Properties()` (deprecated since Spring Boot 4.2.0) are replaced by
  `KafkaConfigBuilder.of(properties).producer()/consumer()/streams().build()`, which is what the deprecated methods
  delegate to, so the resulting map is identical. Changed in `kafka`, `streams-kafka`, `test` and their tests. The same
  call is what the cheat sheet (external Confluent Avro serde), `configuration.md` and the `avro-external-serde`
  benchmark reference now show; a deprecated way never stays in application-facing guidance.
- `RestTemplate` (`MessageLineageHttpConfiguration`): applications still inject it and lineage must keep flowing, so
  support stays. The deprecated type is now confined to one private method with `@SuppressWarnings("removal")` and a
  comment naming when to delete it, and `@ConditionalOnClass` only needs `RestClient`.
- `JdbcAggregateOperations.findAll(Query, Class, Pageable)` (deprecated for removal since Spring Data 4.0, with the
  advice to use `findAll(Query, Class)` plus `count`): `JdbcRangeQueryExecutor` builds the page with
  `query.with(pageable)` and `PageableExecutionUtils.getPage` over a lazy count of the unpaged query, exactly what the
  template did internally. `JdbcRangeQueryExecutorTest` (sorting, paging, total count) passes against a local
  PostgreSQL 16 (no Docker here; the test file was pointed at it temporarily and restored).
- `RelationalPersistentEntity.getIdColumn()` is abstract in the interface, so `PrefabPersistentEntity` has to keep
  implementing it; the override is suppressed and documented. Spring's replacement (`AggregatePath` id column info)
  supports composite ids, which Prefab aggregates do not have.

### 2. Javadoc

88 `package-info.java` files used `{@link be.appify.prefab.core.api}`; the package is not on the Javadoc path of the
other modules. They now use `{@code be.appify.prefab.core.api}`, so the tier line reads the same in the generated
Javadoc.

### 3. Maven plugins

- `api-boundary` has tests only, so it had no `target/classes` (the "I/O error reading dependency state" and the forced
  recompile) and an empty JAR. It now has a small `src/main/resources/README.txt` that explains it; the JAR is never
  deployed (`maven.deploy.skip`). The other two empty modules named by the spike no longer warn.
- japicmp: every module that opts in (`core`, `streams`, `streams-engine`, `streams-kafka`, `test`, `avro`, `security`,
  `annotation-processor`) has a 1.0.0 baseline on Maven Central, so the "no resolvable old version" warnings of the
  spike (taken before 1.0.0 existed) are gone. The parent now sets `ignoreMissingOldVersion=false`: a module that has a
  release and loses its baseline fails the build. A module published for the first time overrides it to `true` in its
  own pom until its first release (documented in `extension-points.md`, "Binary compatibility").

### 4. JVM and Mockito

The parent adds `mockito-core` (test scope, version managed by Spring Boot) to every module, binds
`maven-dependency-plugin:properties`, and Surefire runs with `-javaagent:${org.mockito:mockito-core:jar} -Xshare:off`.
Every module needs the dependency because 27 of 38 already use Mockito and the agent jar is located through it.
`-Xshare:off` is needed in addition: the Mockito agent appends to the boot class path, which is what triggers
"Sharing is only supported for boot loader classes" (the agent alone did not remove that warning).

### 5. Workflows

Nothing to change: `actions/create-github-app-token` is already `@v3` and every action in the workflows
(`checkout@v7`, `setup-java@v6`, `setup-node@v7`, `upload-artifact@v7`, `cache@v5`) declares `using: node24`.

### Guard

The switch is the property `maven.compiler.failOnWarning` rather than fixed plugin configuration: `rewrite/verify-showcase-upgrade.sh`
compiles the showcase of the previous release against the parent under development, its sources trigger a processor
diagnostic and its pom cannot opt out, so the script turns the property off for that one compile.

The parent POM compiles with `failOnWarning` and `-Xlint:removal` (default lint categories otherwise), for main, test and
generated sources of every module, with no allow-list. Checked by temporarily reintroducing
`buildProducerProperties()`: the build fails with "warnings found and -Werror specified". `-Xlint:all` is not usable
yet: it reports 400+ warnings, 270 of them raw types and unchecked calls in generated controllers of the showcase and
`Cannot find annotation method` notes about missing optional annotation classes. Plain `-Xlint:deprecation` has ~20
findings of its own; both are in TASK-542.

### Verification

`clean install -DskipTests`, `clean verify -DskipTests -P '!development'`, `core` (196 tests), `kafka` (94),
`streams-kafka` (147), `JdbcRangeQueryExecutorTest` (12, local PostgreSQL), `KafkaTestAutoConfigurationTest`,
`InMemoryMessagingAutoConfigurationTest`, `RecipeDocumentationTest`, `WorkspaceFactoryTest`, `AgentGuidanceBundleTest`
and `AgentGuidanceInstallerTest`. Container-backed tests were left to CI.
<!-- SECTION:NOTES:END -->
