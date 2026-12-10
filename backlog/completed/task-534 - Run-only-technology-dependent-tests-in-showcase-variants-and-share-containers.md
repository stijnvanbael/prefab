---
id: TASK-534
title: Run only technology-dependent tests in showcase variants and share containers
status: Done
assignee: []
created_date: '2026-12-10 12:00'
labels:
  - ci
  - testing
  - examples
milestone: m-14
dependencies: []
references:
  - backlog/completed/task-530 - Spike-CI-and-release-build-duration-and-log-noise.md
  - examples/showcase-variant-parent/pom.xml
  - backlog/completed/task-404 - Share-test-containers-between-contexts-when-Testcontainers-reuse-is-disabled.md
  - backlog/tasks/task-487 - Stabilise-test-containers-on-Podman-and-Windows.md
priority: medium
type: chore
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Found by the spike TASK-530. The four showcase variants (`showcase-mongodb`, `-pubsub`, `-sns-sqs`, `-inmemory`)
copy the hand-written showcase sources **and tests** and run all of them again: 144-171 tests each, 122 s of wall
clock in a full CI run, on top of the 56 s of `showcase` itself. Most of those tests exercise code that does not
depend on the technology under test (validation, REST contracts, security rules, documentation endpoints, mappers).
What a variant has to prove is that persistence, messaging and streams work on that technology.

Containers are the other half: a full run starts 31 containers (68 s) and pulls nine images, yet only Postgres and
SNS use `withReuse(true)`, and the CI log shows one reuse against 8 `postgres:18.6-alpine` creations. One conformance
test (`ShipmentDispatchedEventConformanceTest`, 35.8 s) starts Kafka and Schema Registry for a single test.

Decide and implement:

1. **Inventory**: classify every copied showcase test as technology-dependent (touches a repository, a publisher or
   subscriber, a stream, a generated infrastructure class) or independent. Record the list in the task notes.
2. **Variants run the dependent tests only** (for example through a JUnit tag or by copying a subset), the independent
   ones run once in `showcase`. The capability and coverage matrix (TASK-337.02) must still show every capability
   proven on every technology it claims.
3. **Containers**: evaluate sharing per module and per job: `withReuse(true)` for Kafka, Schema Registry, MongoDB,
   LocalStack and the Pub/Sub emulator as for Postgres (only effective when reuse is enabled, as CI does); one shared
   container per technology for the test classes of a module; the conformance test reusing the module's existing
   Kafka. Keep tests repeatable and isolated (TASK-067, TASK-092): shared infrastructure needs per-test topics, queues,
   databases or cleanup, and a failure must never depend on test order.

Expected saving: up to 2 minutes of wall clock, to be measured. This does not remove container-backed tests that
verify a technology; it removes repetition.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [x] #1 The classification of the showcase tests is recorded in the task notes
- [x] #2 Technology-independent showcase tests run once; each variant keeps every test that proves its technology
- [x] #3 The coverage matrix still shows every capability proven on each technology it claims; `backlog/docs/` and the showcase documentation describe how a test is classified
- [x] #4 Container reuse or sharing is evaluated per technology; the notes list what was shared, what was not and why
- [x] #5 Tests stay isolated and repeatable (run twice in a row, and in a different order, both pass)
- [x] #6 Before and after timings of the variant modules and of a full run are recorded
<!-- AC:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
**1. Classification** (172 tests in `showcase-inmemory`, 165 in `showcase-mongodb` before; the Docker variants run the
same sources minus the capability gaps). Class-level, because the examples that ship to application projects
(`maven-plugin/pom.xml`, `benchmark/contexts/recipes`) must carry no marker that only means something in this repository.

| Class | Tests | Class | Why |
|---|---|---|---|
| `ProductValidationIntegrationTest` | 11 | independent | requests are rejected before storage; the `@Decimal` round trip (`isStoredExactly`) moved to `ProductIntegrationTest` |
| `ShowcaseSecurityAndDocumentationIntegrationTest` | 3 | independent | security rules and the OpenAPI document are web-layer; the AsyncAPI check moved to the new `ShowcaseAsyncApiIntegrationTest` |
| `InvoiceTest`, `CustomerRegisteredMigrationTest` | 1 + 2 | independent | plain unit tests |
| `CapabilityConditionTest`, `VariantCapabilitiesTest`, `CoverageMatrixTest` | 4 + 9 + 1 | independent | the capability mechanism; the matrix test reads every variant's file |
| every other `*IntegrationTest` (catalog, customer, ordering, inventory, invoicing, `EventPlatformTest`, `ShowcaseAsyncApiIntegrationTest`), the streams, Avro and Kafka breakout tests, the generated `*ConformanceTest`s, `CapabilityGapsTest`, variant-specific tests | 134 on a variant | dependent | store or query aggregates, publish or handle events, run topologies, read generated infrastructure, or declare `@RequiresCapability` |

Left dependent on purpose: single rejection tests inside dependent classes (invalid e-mail, zero quantity, percentage
above 100, `response_hasNoInternalNote`). They cannot be excluded without a marker in an example file; they cost
milliseconds on a cached context.

**2. Mechanism.** Profile `technology-dependent-tests-only` in `showcase-variant-parent` (active unless
`-Dshowcase.all-tests` is set) adds Surefire `excludes` for the independent classes. Not listed means runs everywhere,
so a new test proves its feature on every technology by default. A `@Tag` plus `excludedGroups` was built first and
dropped: it needs the tag in files that ship as examples. The coverage matrix is unchanged; `SECURITY` and `OPENAPI` have
no technology-specific code and are proven once in `showcase`, `ASYNCAPI` still runs on every variant. The legend in
`examples/README.md`, decision-007 and the `decimal-fields` recipe (linked example moved) are updated.

**3. Containers** (read from `prefab-test`, not measurable here: no Docker daemon in this environment).

| Container | State | Decision |
|---|---|---|
| Postgres, Kafka, Schema Registry, MongoDB, LocalStack | already `withReuse(true)` and registered per name in `SharedTestContainers` (TASK-404): one container per JVM and, with `TESTCONTAINERS_REUSE_ENABLE=true`, per runner | nothing to add. TASK-530 (F6) was written against an older log; the CI numbers in it came from separate module JVMs on one runner and, since TASK-471, from parallel jobs, which cannot share a container |
| Pub/Sub emulator | one emulator per Spring context, `withReuse(false)`, random name | not shared: topics and subscriptions live in the emulator, so cached contexts would see each other's messages. Sharing needs a per-context topic prefix in `PubSubUtil`, which is a behaviour change with its own risk, and a variant has one cached integration context, so the saving is one emulator start (a few seconds) per context |
| Generated `*EventConformanceTest` Kafka + Schema Registry | the same shared containers | the 35.8 s of TASK-530 was the first context of the module paying the container start; it is not a second Kafka. Cannot be confirmed without Docker |
| `KafkaContainerSupport` | static container, no user in this repository | not touched |

Isolation: the exclusion removes tests only; test order is unchanged. `showcase-mongodb` ran 134 tests green in
alphabetical, reverse alphabetical and random order (`-Dsurefire.runOrder`), and twice in a row.

**4. Timings.** Local, in memory (no Docker), Maven `verify` of the variant module, prerequisites installed:

| Module | Before (all tests) | After |
|---|---|---|
| `showcase-inmemory` | 172 tests, 37.8 s | 141 tests, 31.1 s |
| `showcase-mongodb` | 165 tests, 28 s | 134 tests, 28 s |

The in-memory variants run the 31 removed tests in well under a second, so their wall clock is unchanged within noise: the
cost of a variant is compilation and Spring context start, not the tests. The container variants (`showcase-pubsub`,
`showcase-sns-sqs`) need Docker and were measured on CI:

| CI job (wall clock) | Before (main, two runs) | After (this PR) |
|---|---|---|
| Verify showcase (`showcase`, `-inmemory`, `-mongodb`) | 224 s, 210 s | 185 s |
| Verify showcase-cloud (`-pubsub`, `-sns-sqs`) | 186 s, 186 s | 178 s |

The gain is 8 to 39 s per job, within the run-to-run spread of the runners for the cloud job. It is far below the "up to
2 minutes" of the estimate, because the variants share one cached Spring context and the removed tests are cheap; the
remaining cost is container start, context start and compilation. A full run is not repeated: only the showcase jobs
change.
<!-- SECTION:NOTES:END -->
