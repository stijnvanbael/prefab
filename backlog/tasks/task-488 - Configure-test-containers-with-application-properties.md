---
id: TASK-488
title: Configure test containers with application properties
status: To Do
assignee: []
created_date: '2026-12-07 09:00'
updated_date: '2026-12-07 12:00'
labels:
  - test
  - configuration
milestone: m-14
dependencies: []
priority: medium
type: feature
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
`prefab-test` starts Postgres, MongoDB, Kafka, Schema Registry, LocalStack and the Pub/Sub emulator, but only the
container names (and the Kafka network name) can be configured. Everything else is hard-coded in the
`*TestAutoConfiguration` classes. Make the settings that developers and CI actually need configurable through
application properties (`prefab.test.*`), first of all **reuse** and the **container name**, and look at the other
candidates.

## Analysis

- **Names are already configurable, but the documentation is out of step.** Every container resolves its name through
  `TestContainerNameResolver` from `prefab.test.<type>.container-name`. The reference (`backlog/docs/configuration.md`,
  "Test Container Configuration") says the default is `<type>_<appName>`, but the shared containers (Postgres, MongoDB,
  Kafka, Schema Registry, LocalStack) use `resolveSharedContainerName`, whose default is `prefab_<type>` (the same for all
  applications, TASK-404). Only Pub/Sub still derives the name from the application and appends a random suffix. Correct
  the reference and say which containers are shared across applications.
- **`PrefabTestContainerProperties` is dead code.** The `@ConfigurationProperties(prefix = "prefab.test")` record is
  never bound or read; the auto-configurations read raw properties through a `PropertyResolver`. It also lacks MongoDB.
  Either make it the single typed source of the settings below (bound once, with metadata so IDEs complete
  `prefab.test.*`) or delete it. Prefer one typed properties class; it is the natural place to validate values.
- **Reuse is hard-coded.** `withReuse(true)` is set on five containers and `withReuse(false)` on Pub/Sub, and
  `KafkaContainerSupport` sets it on a static field. Whether containers survive the run today depends only on the
  Testcontainers switch (`TESTCONTAINERS_REUSE_ENABLE` / `~/.testcontainers.properties`), which cannot be set per project or per
  container. The benchmark has to disable reuse through an environment variable for the same reason
  (`BenchmarkRunner`, TASK-356). Proposed: `prefab.test.reuse` (default `true`, the current behaviour) as the global
  default and `prefab.test.<type>.reuse` per container. Pub/Sub keeps `false`, unless there is a reason to allow it.
  Setting `reuse=false` must give a container that Testcontainers (Ryuk) cleans up at the end of the run, and must not
  stop sharing it between the Spring contexts of one JVM (`SharedTestContainers`).
- **Other candidates found in the code**, to be judged one by one on usefulness and risk:
  - `prefab.test.<type>.image`: images and tags are constants (`postgres:18.6-alpine`, `mongo:9`, `apache/kafka:4.4.0`,
    `confluentinc/cp-schema-registry:8.4.0`, `localstack/localstack:4`, the Pub/Sub emulator). Needed for
    registry mirrors, air-gapped CI, Podman (which needs fully qualified image names unless unqualified search registries are
    configured) and for testing against the production version. `removeStaleContainer` compares the running image with the
    expected one, so it must use the configured image.
  - `prefab.test.<type>.startup-timeout`: Testcontainers' default is too short for a cold pull or a slow Windows/Podman
    machine; relates to TASK-487.
  - `prefab.test.kafka.network-name` and `prefab.test.schema-registry.enabled` already exist; keep them in the same class and table.
  - `prefab.test.postgres.database` / `username` / `password`: probably not (every application gets its own database
    named after `spring.application.name`); decide and say why in the reference.
  - `prefab.test.<type>.labels` (or a fixed Prefab label set): lets TASK-356 and TASK-487 find and isolate containers;
    decide whether it is a setting or an internal detail.
  - `prefab.test.<type>.enabled` for opting a single container out (use your own `@Bean`), only if the existing
    `@ConditionalOnMissingBean` override is not enough.
- **Precedence and naming.** Spring property, then the Testcontainers environment, then the default. Keep kebab-case, in
  line with TASK-478, and durations as `Duration` (TASK-479), so `startup-timeout: 2m`, not `startup-timeout-seconds`.
- **Interaction with TASK-356.** Reuse finds a container by a hash of its configuration, and the name is not part of that
  hash, so two builds with different names still reuse one container. Making name and reuse configurable makes that bug
  easier to hit; design the label (or other hash-relevant setting) together with this task, or land TASK-356 first.
- **Backwards compatible.** Defaults equal today's behaviour, so no changelog breaking entry and no rewrite recipe. A
  changed default would be breaking; do not change defaults here.

## Documentation to update (public behaviour changes)

`backlog/docs/configuration.md` (the property summary row at the top and "Test Container Configuration"),
`backlog/docs/troubleshooting.md` for the image and timeout settings, the module description in `backlog/docs/modules.md`,
and the cheat sheet and the testing recipe if they mention container configuration. Add or adapt a benchmark task if
the benchmark relies on reuse being switched off by environment variable.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 `prefab.test.reuse` and `prefab.test.<type>.reuse` switch reuse on or off for every container type that can be reused; Pub/Sub stays isolated per context
- [ ] #2 With reuse off, the container is not left running after the test run, and the Spring contexts of one JVM still share it
- [ ] #3 Container names remain configurable through `prefab.test.<type>.container-name` for every container type, including MongoDB, and the reference states the real defaults (`prefab_<type>` for shared containers)
- [ ] #4 The other candidate settings (image, startup timeout, labels, others found while implementing) are each either added with tests and documentation, or rejected with a reason recorded in this task
- [ ] #5 `PrefabTestContainerProperties` is either the single bound, validated source of these properties with configuration metadata, or removed; no unused configuration class remains
- [ ] #6 Configuration reference, troubleshooting guide, module description and (if affected) cheat sheet, recipe and benchmark task are updated; defaults are unchanged
- [ ] #7 Tests cover property binding, precedence and the default for each new property, without needing Docker
<!-- AC:END -->

## Definition of Done
<!-- DOD:BEGIN -->
- [ ] #1 All acceptance criteria are tested
- [ ] #2 The build is green
- [ ] #3 Code is clean (refactored)
<!-- DOD:END -->
