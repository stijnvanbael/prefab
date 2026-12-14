# Testing with generated helpers

**Budget:** 750 tokens. **Verified example:** [Product generated-client integration tests](../../../examples/showcase/src/test/java/be/appify/prefab/example/showcase/catalog/ProductIntegrationTest.java) and [test configuration](../../../examples/showcase/src/main/java/be/appify/prefab/example/showcase/ShowcaseApplication.java).

Add `prefab-test` in test scope and annotate an integration test with `@IntegrationTest`. Prefab generates an `{Aggregate}Client` for HTTP operations; inject it to exercise the generated endpoints without hand-written request code. Tests use in-memory persistence and messaging by default; Prefab Streams topologies run in memory too.

For deterministic wall-clock punctuation tests, use `TopologyTestHarness` and advance the session with `advanceWallClock(Duration)`; this does not advance event time. The in-memory application backend also runs scheduled callbacks, publishing their output via the outbox.

Use [`SchemaRegistrySupport.resolve`](../configuration.md#external-confluent-serializers-and-kafka-streams-serdes) for external Confluent serdes; in-memory tests need no registry URL.

Generated conformance tests cover event round-trips and, with `prefab-rest` on the processor path, public REST endpoint security. Application tests inherit `prefab.test.containers`: unset or `false` uses in-memory infrastructure, and `true` uses containers. Prefab generates only the applicable event test: if no Spring Boot application is visible at compile time, standalone JSON/Avro tests check the format without Spring; unsupported formats are disabled. They compare temporal values at format precision (milliseconds for Avro `Instant`), and generated Mothers produce values at that precision. No custom Mother or comparator is needed. Opt out with `@Aggregate(conformanceTest = false)` or `@Event(conformanceTest = false)`.
To disable generated conformance tests module-wide, pass `-Aprefab.plugin.conformancetest.enabled=false` to the annotation processor, for example through the Maven compiler plugin's `compilerArgs`. Javac can warn that this option is unrecognized; with `-Werror`, prefer the per-type opt-out. An aggregate can still explicitly re-enable the plugin with `@Generate`.

**Rules**
- Use the generated client for endpoint behavior and plain JUnit tests for isolated domain logic.
- Assert observable API results, not generated implementation details.
- Set `containers = true` only when testing behavior that requires a real database or broker.

**Common mistake:** a parallel test controller, Docker for every test, or retry, Flyway and schema-registry lines in `application-test.yml` ([`prefab-test` sets them](../configuration.md#test-defaults)).

Details: [integration tests](../feature-guides.md#720-integration-tests-in-memory-or-containers), [generated test helpers](../generated-artefacts.md#69-generated-test-client), [generated conformance tests](../generated-artefacts.md#614-generated-conformance-tests).
