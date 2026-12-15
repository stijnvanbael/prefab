# Module Dependency Matrix

**Part of the [Prefab Developer Guide](developer-guide.md)**

---

## Prefab Modules

| Module                 | Artifact ID                   | Required?          | Description                                    |
|------------------------|-------------------------------|--------------------|------------------------------------------------|
| `bom`                  | `prefab-bom`                  | Recommended        | Bill of materials: imports the version of every Prefab artifact, see [Maven Dependency Snippet](#maven-dependency-snippet) |
| `core`                 | `prefab-core`                 | **Always**         | Framework types, annotations, interfaces and the platform-neutral messaging registry (`core.messaging`); no Kafka, Pub/Sub or SNS/SQS runtime |
| `starter-postgres`     | `prefab-starter-postgres`     | Recommended        | Starter without code: brings `prefab-core`, `prefab-rest` and `prefab-postgres` |
| `starter-mongodb`      | `prefab-starter-mongodb`      | Recommended        | Starter without code: brings `prefab-core`, `prefab-rest` and `prefab-mongodb` |
| `streams`              | `prefab-streams`              | Streams DSL        | Backend-neutral stream DSL and test API        |
| `streams-engine`       | `prefab-streams-engine`       | Streams without Kafka | In-process streams engine and in-memory test harness; also runs the topologies of `@IntegrationTest` in memory |
| `streams-postgres`     | `prefab-streams-postgres`     | Streams state on Postgres | Postgres state, inbox, outbox and relay lease for the in-process engine |
| `streams-mongodb`      | `prefab-streams-mongodb`      | Streams state on MongoDB | MongoDB state, inbox, outbox and relay lease for the in-process engine (replica set required) |
| `streams-pubsub`       | `prefab-streams-pubsub`       | Streams on Pub/Sub | Pub/Sub source and sink for the in-process engine |
| `streams-sns-sqs`      | `prefab-streams-sns-sqs`      | Streams on SNS/SQS | SNS/SQS source and sink, backend `sns-sqs` and auto-configuration for the in-process engine |
| `streams-kafka`        | `prefab-streams-kafka`        | Streams on Kafka   | Kafka Streams backend for the streams DSL      |
| `annotation-processor` | `prefab-annotation-processor` | **Always**         | Compile-time code generator (APT)              |
| `rest`                 | `prefab-rest`                  | REST endpoints     | Optional REST frontend: Spring MVC controllers, OpenAPI annotations and generated HTTP test clients |
| `postgres`             | `prefab-postgres`             | PostgreSQL         | Spring Data JDBC + Flyway + PostgreSQL support |
| `mongodb`              | `prefab-mongodb`              | MongoDB            | Spring Data MongoDB support                    |
| `kafka`                | `prefab-kafka`                | Kafka events       | Kafka runtime (producer/consumer configuration, serializers, topic provisioning, startup diagnostics) and the Kafka plugin of the annotation processor |
| `pubsub`               | `prefab-pubsub`               | GCP Pub/Sub        | Google Cloud Pub/Sub runtime (publisher, subscriptions, topic provisioning, startup diagnostics) and the Pub/Sub plugin of the annotation processor |
| `sns-sqs`              | `prefab-sns-sqs`              | AWS SNS/SQS        | AWS SNS publisher + SQS consumer runtime (topic provisioning, startup diagnostics) and the SNS/SQS plugin of the annotation processor |
| `avro`                 | `prefab-avro`                 | Avro serialization | Optional Avro runtime support; required by applications using `AvroFormat`; stable `SchemaRegistrySupport.resolve` API for external Confluent serdes ([configuration](configuration.md#external-confluent-serializers-and-kafka-streams-serdes)) |
| `avro-processor`       | `prefab-avro-processor`       | Avro events        | Avro serialization generation and AVSC schema → Java record generation |
| `security`             | `prefab-security`             | Security           | Spring Security + OAuth2; session login and CSRF for `/ui/**` when Thymeleaf is present, stateless bearer-token API |
| `openapi`              | `prefab-openapi`              | OpenAPI docs       | SpringDoc OpenAPI / Swagger UI                 |
| `thymeleaf`            | `prefab-thymeleaf`            | Thymeleaf screens  | **Incubating** (may change in any minor release). Server-rendered list, detail and create/update/delete form screens with a shared shell (navigation, breadcrumbs, landing page) for aggregates and views (frontend `thymeleaf`); see [Feature Guides 7.22](feature-guides.md#722-thymeleaf-screens) |
| `async-api`            | `prefab-async-api`            | AsyncAPI docs      | AsyncAPI specification generation              |
| `maven-plugin`         | `prefab-maven-plugin`         | Build and AI agent guidance | Maven plugin, not a dependency: `configure` turns annotation processing on and adds the generated test sources as a test source root, so an application needs no compiler or build-helper configuration (see [Getting Started](getting-started.md#maven-build-configuration)); `install-agent-guidance` writes the version-matched cheat sheet, recipes and reference docs for AI coding agents into the project (see [Getting Started](getting-started.md#guidance-for-ai-coding-agents)); `sbom` writes the CycloneDX SBOM of the application (see [Getting Started](getting-started.md#software-bill-of-materials-for-your-application)); `eject` moves the generated code into `src` and removes the annotation processor, a one-way exit from code generation (see [Generated Artefacts](generated-artefacts.md#619-ejecting-from-code-generation)) |
| `rewrite`              | `prefab-rewrite`              | Upgrading (never a dependency) | OpenRewrite recipes that upgrade an application from the previous minor version; run through the OpenRewrite Maven plugin, see [Upgrading Prefab](upgrading.md) |
| `test`                 | `prefab-test`                 | Testing            | `@IntegrationTest` on an in-memory backend (default; persistence, event bus and Prefab Streams topologies) or Testcontainers, test event consumers and assertions; see [Feature Guides 7.20](feature-guides.md#720-integration-tests-in-memory-or-containers) |

Every public type of a runtime artifact belongs to one compatibility tier (API, generated-code support, incubating or
internal; see [Compatibility tiers](extension-points.md#813-compatibility-tiers)). Keep all Prefab artifacts of an
application on one version, preferably through the BOM, because generated code may call generated-code support types
that change in any minor release.

---

## Feature → Module Mapping

| Feature                 | Minimum Required Modules                                          |
|-------------------------|-------------------------------------------------------------------|
| REST CRUD (PostgreSQL)  | `core`, `annotation-processor`, `prefab-rest`, `postgres`          |
| REST CRUD (MongoDB)     | `core`, `annotation-processor`, `prefab-rest`, `mongodb`           |
| Kafka JSON events       | `core`, `annotation-processor`, `kafka`                           |
| Kafka Avro events       | `core`, `annotation-processor`, `kafka`, `avro`, `avro-processor` |
| Kafka AVSC-first events | `core`, `annotation-processor`, `kafka`, `avro`, `avro-processor` |
| Kafka Streams source/sink DSL | `core`, `annotation-processor`, `kafka`, `streams`, `streams-kafka` |
| In-process Streams engine | `core`, `streams`, `streams-engine` |
| Pub/Sub Streams         | `core`, `annotation-processor`, `pubsub`, `streams-pubsub`, `streams-postgres` or `streams-mongodb` |
| SNS/SQS Streams         | `core`, `annotation-processor`, `sns-sqs`, `streams-sns-sqs`, `streams-postgres` or `streams-mongodb` |
| GCP Pub/Sub events      | `core`, `annotation-processor`, `pubsub`                          |
| AWS SNS/SQS events      | `core`, `annotation-processor`, `sns-sqs`                         |
| Audit trail             | `core` (no extra module needed)                                   |
| Multi-tenancy           | `core` (no extra module needed)                                   |
| Endpoint security       | `core`, `annotation-processor`, `security`                         |
| Binary uploads          | `core`, `annotation-processor`, `prefab-rest`, persistence module |
| OpenAPI documentation   | `core`, `annotation-processor`, `openapi`                         |
| Browser screens (Thymeleaf) | `core`, `annotation-processor`, persistence module, `thymeleaf`   |
| AsyncAPI documentation  | `core`, `annotation-processor`, `async-api`                       |
| Integration testing     | `test` (in memory by default; Docker only with `containers = true`), plus the persistence and messaging modules of the application |

`prefab-thymeleaf` supplies its own Spring MVC web runtime and does not require `prefab-rest`; add the REST module
only when the application also exposes REST endpoints. Core alone does not bring in a servlet container.
REST does not enable SpringDoc or Swagger UI by itself. Add `prefab-openapi` when OpenAPI documentation is wanted;
the REST frontend then supplies generated request descriptions and examples to SpringDoc.

---

## Infrastructure Generation

Prefab does not currently generate infrastructure-as-code. The legacy `prefab-terraform` module and compile-time
plugin were removed in TASK-444 after confirmation they were unused. Removal requires no migration or compatibility
shim, and no replacement provider is included. Any future provisioning adapter remains a separate, explicit opt-in
design as described in [ADR-019](../decisions/decision-019%20-%20Provider-native-explicit-infrastructure-provisioning.md).

---

## Repository Example Modules

| Module Path                         | Purpose                                                                                  |
|-------------------------------------|------------------------------------------------------------------------------------------|
| `examples/showcase`                 | Shop showcase on the reference stack (Postgres + Kafka, JSON), including order-stream analytics and Avro events |
| `examples/showcase-variant-parent`  | Shared build that recompiles the showcase sources and tests per variant (decision-007)   |
| `examples/showcase-mongodb`         | Showcase variant on MongoDB + Kafka (configuration only)                                 |
| `examples/showcase-pubsub`          | Showcase variant on Postgres + Google Pub/Sub, with the common streams slice (configuration only) |
| `examples/showcase-sns-sqs`         | Showcase variant on Postgres + AWS SNS/SQS, with streams on SNS/SQS (configuration only)  |
| `examples/showcase-inmemory`        | Showcase variant on the in-memory test backend: no Docker needed (configuration only)    |

---

## Maven Dependency Snippet

Import the BOM once and declare the artifacts without a version. Replace `LATEST_VERSION` with the current release
version; it is the only place a Prefab version appears. All Prefab artifacts of an application must share one version,
because generated code may call generated-code support types that change in any minor release.

```xml
<dependencyManagement>
    <dependencies>
        <dependency>
            <groupId>be.appify.prefab</groupId>
            <artifactId>prefab-bom</artifactId>
            <version>LATEST_VERSION</version>
            <type>pom</type>
            <scope>import</scope>
        </dependency>
    </dependencies>
</dependencyManagement>

<dependencies>
    <!-- Starter: prefab-core, prefab-rest and PostgreSQL persistence (prefab-starter-mongodb for MongoDB) -->
    <dependency>
        <groupId>be.appify.prefab</groupId>
        <artifactId>prefab-starter-postgres</artifactId>
    </dependency>
    <!-- Always required; a processor needs provided scope, so it cannot travel through a starter -->
    <dependency>
        <groupId>be.appify.prefab</groupId>
        <artifactId>prefab-annotation-processor</artifactId>
        <scope>provided</scope>
    </dependency>

    <!-- Add for Avro serialization at compile time and runtime; pair with prefab-avro-processor on the processor path -->
    <dependency>
        <groupId>be.appify.prefab</groupId>
        <artifactId>prefab-avro</artifactId>
    </dependency>

    <!-- Kafka events -->
    <dependency>
        <groupId>be.appify.prefab</groupId>
        <artifactId>prefab-kafka</artifactId>
    </dependency>

    <!-- Integration tests -->
    <dependency>
        <groupId>be.appify.prefab</groupId>
        <artifactId>prefab-test</artifactId>
        <scope>test</scope>
    </dependency>
</dependencies>

<!-- The whole build configuration: no maven-compiler-plugin annotationProcessors, no build-helper-maven-plugin -->
<build>
    <plugins>
        <plugin>
            <groupId>be.appify.prefab</groupId>
            <artifactId>prefab-maven-plugin</artifactId>
            <version>LATEST_VERSION</version>
            <executions>
                <execution>
                    <goals>
                        <goal>configure</goal>
                    </goals>
                </execution>
            </executions>
        </plugin>
    </plugins>
</build>
```

The `configure` goal turns annotation processing on and adds the generated test sources
(`target/prefab-test-sources`) as a test source root; see
[Getting Started](getting-started.md#maven-build-configuration). The module `maven-plugin/integration-tests/minimal-application`
builds an application with exactly this configuration (CI builds it whenever the plugin is verified), so it cannot drift from what is documented.

A starter groups dependencies and holds no code. `prefab-starter-postgres` and `prefab-starter-mongodb` bring
`prefab-core`, `prefab-rest` and the persistence module. An application without HTTP endpoints declares `prefab-core`
and the persistence module (`prefab-postgres`, `prefab-mongodb`) itself instead of a starter. Messaging modules
(`prefab-kafka`, `prefab-pubsub`, `prefab-sns-sqs`) are single artifacts that bring `prefab-core` and need no starter.
Processors need `provided` scope and `prefab-test` needs `test` scope, which a starter cannot carry, so declare those
yourself.

The BOM manages every Prefab dependency artifact. It does not manage the `prefab-maven-plugin` (declare the plugin with
the same version) or `prefab-rewrite` (a recipe artifact, never a dependency). Without a BOM, give each artifact the
same `${prefab.version}` property instead. A parent that already manages Spring Boot (such as
`spring-boot-starter-parent`) works unchanged; the BOM manages only `be.appify.prefab` artifacts.

### Software bill of materials of the Prefab artifacts

Every release publishes a [CycloneDX](https://cyclonedx.org/) 1.6 SBOM (JSON) next to each artifact it publishes, the
parent and the BOM included: the same coordinates with the classifier `cyclonedx` and the type `json`, for example
`be/appify/prefab/prefab-rest/1.1.0/prefab-rest-1.1.0-cyclonedx.json`. It lists the dependencies the artifact brings
into an application (compile and runtime scope, transitively) with their versions and package URLs, and is signed
(`.asc`) and checksummed like the jar. Test and `provided` dependencies, such as the annotation processors' own
libraries, are not part of it, because an application does not ship them. The SBOM of the BOM and of the parent has no
components, because they bring no code.

Fetch the SBOM of an artifact with the Maven Dependency Plugin, and hand it to the vulnerability scanner or the
compliance tool of your organization:

```shell
mvn dependency:get -Dartifact=be.appify.prefab:prefab-rest:RELEASE_VERSION:json:cyclonedx -Dtransitive=false
```

That inventory describes Prefab. The one of your own application, which also lists the versions your build resolved
for Spring Boot and every other library, comes from the `sbom` goal of `prefab-maven-plugin`
([Getting Started](getting-started.md#software-bill-of-materials-for-your-application)).

### Build-time dependencies stay off the runtime classpath

`prefab-annotation-processor` and `prefab-avro-processor` generate code while the application compiles. Declare each
with `<scope>provided</scope>` (as in the snippet above); they bring JavaPoet, JSqlParser and other generator
libraries that must not ship with the application. The messaging modules (`prefab-kafka`, `prefab-pubsub`,
`prefab-sns-sqs`) hold the runtime of their platform, each registered by its own auto-configuration, and contribute
their generator as a plugin of the processor without bringing the processor along:
the application always declares `prefab-annotation-processor` itself, and `prefab-avro-processor` when it uses Avro.
Test libraries such as `compile-testing` are test-scoped in every Prefab module.

The Prefab showcase and its variants enforce this with the Maven Enforcer `bannedDependencies` rule, which fails
the build when a Prefab processor, JavaPoet, JSqlParser, JavaLite or `compile-testing` reaches the compile or
runtime classpath. Copy the rule (`no-processor-on-runtime-classpath` in the root `pom.xml`) into an application
that needs the same guarantee. Check an application yourself with
`mvn dependency:tree -Dscope=runtime`.
