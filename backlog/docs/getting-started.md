# Getting Started

**Part of the [Prefab Developer Guide](developer-guide.md)**

---

## Spring Boot Application Setup

1. Add `@EnablePrefab` to your main application class:

```java
@SpringBootApplication
@EnablePrefab
public class MyApplication {
    public static void main(String[] args) {
        SpringApplication.run(MyApplication.class, args);
    }
}
```

`@EnablePrefab` imports `PrefabCoreConfiguration` (component scan for core beans). It is the single opt-in switch: every other Prefab configuration is a Spring Boot auto-configuration that only activates when `PrefabCoreConfiguration` is present, the relevant library is on the classpath and any required beans exist. This includes the test auto-configurations of `prefab-test`.

Auto-configurations (all gated on `PrefabCoreConfiguration`):
- `AuditConfiguration` – registers default `AuditContextProvider`
- `PrefabRegistryConfiguration` – `EventRegistry` populated from `EventRegistryCustomizer` beans
- `TenantConfiguration` – default no-op `TenantContextProvider`
- `OwnerConfiguration` – fallback `OwnerContextProvider`; `prefab-security` registers one based on the Spring Security authentication
- `KafkaConfiguration` – Kafka serializer/deserializer (if Kafka is on classpath)
- `PubSubConfiguration` – Pub/Sub support (if GCP library is on classpath)
- `SnsConfiguration` – SNS/SQS support (if AWS library is on classpath)
- `PrefabJdbcConfiguration`, `PrefabMongoConfiguration`, `OpenApiAutoConfiguration`, `AsyncApiConfiguration`, `WebSecurityConfiguration`, `StreamsConfiguration` – activated by adding the matching module

2. Write your first aggregate:

```java
@Aggregate
@GetById
@GetList
public record Product(
        @Id Reference<Product> id,
        @Version long version,
        String name,
        double price
) {
    @Create
    public Product(String name, double price) {
        this(Reference.create(), 0L, name, price);
    }

    @Update
    public Product update(String name, double price) {
        return new Product(id, version, name, price);
    }

    @Delete
    public void delete() { }
}
```

With `prefab-rest` present, this single class causes Prefab to generate: a Spring MVC controller with four endpoints, a service, a
Spring Data JDBC repository, request/response records, and a Flyway migration script.

REST is an optional frontend. Include `prefab-rest` as an application dependency (and on the annotation processor
classpath) to generate REST controllers, OpenAPI operation metadata, and HTTP test clients. Without it, Prefab still
generates the application services and persistence layer but no REST controllers. Existing REST applications should
add this module; their aggregate source and generated HTTP contract remain unchanged.
Add `prefab-openapi` separately to serve SpringDoc documentation and Swagger UI; `prefab-rest` does not enable them.

---

### Dependency scopes

Import `prefab-bom` in `dependencyManagement` (see the [snippet](modules.md#maven-dependency-snippet)) so that every
Prefab artifact has the same version, then add a persistence starter (`prefab-starter-postgres` or `prefab-starter-mongodb`, bringing `prefab-core`, `prefab-rest` and the
persistence module) and the other modules the application needs (`prefab-kafka`, ...) as ordinary dependencies without a version. Add `prefab-annotation-processor` (and `prefab-avro-processor` for Avro) with `<scope>provided</scope>`:
they only run at compile time, so they and their code generation libraries stay out of the runtime classpath. Messaging
modules do not bring the processor along, and `compile-testing` is test-scoped in every Prefab module. See
[Modules](modules.md#build-time-dependencies-stay-off-the-runtime-classpath).

### Maven build configuration

The dependencies above and one plugin declaration are the whole Maven setup of a Prefab application:

```xml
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

Use the version of the Prefab BOM you import (the BOM does not manage plugins). The `configure` goal runs in the
`initialize` phase, before anything is compiled, and does what a project would otherwise configure by hand:

- It turns annotation processing on (`maven.compiler.proc=full`). Recent JDKs (23 and later) no longer run a processor
  that is only on the class path, so without it Prefab generates nothing and the build fails with missing types.
  `prefab-annotation-processor` with `provided` scope then runs; do not list it in the compiler plugin's
  `annotationProcessors`. A value you set yourself for `maven.compiler.proc` (a property, or `-D` on the command line)
  or a `<proc>` in the compiler plugin's configuration wins.
- It adds `${project.build.directory}/prefab-test-sources` as a test source root, where the processor writes the
  generated test clients, assertions and conformance tests (`{Aggregate}Client`, `{Type}ResponseAssert`, ...). Do not
  add it with `build-helper-maven-plugin`.

The generated test sources follow `project.build.directory`, so a project that builds into another directory keeps its
test helpers. [Generated Artefacts](generated-artefacts.md#69-generated-test-client) describes where the processor
writes them and how to override that.

`prefab-maven-plugin` has other goals: `sbom`, `install-agent-guidance` (below) and `eject`, which turns the generated
code into your own source code and removes the processor from the build ([Ejecting from code
generation](generated-artefacts.md#619-ejecting-from-code-generation)). One `<plugin>` declaration holds as many
`<goal>`s as you want, for example both `configure` and `sbom`.

The older setup keeps working: a `maven-compiler-plugin` with `annotationProcessors` naming
`be.appify.prefab.processor.PrefabProcessor` and a `build-helper-maven-plugin` that adds the test source root.
Remove both when you add the goal.

## Fast Build Feedback

During development, compile the application without starting test contexts:

```bash
mvn -DskipTests compile
```

Then run only the test class for the change (replace the example class with yours):

```bash
mvn -Dtest=ProductIntegrationTest test
```

Run the complete verification before sharing the change:

```bash
mvn verify
```

For multi-module projects with independent modules, `mvn -T 2 verify` can build modules concurrently. It does not
speed up a single-module application; use it only when the project's tests are safe to run across modules in parallel.

---

## Run the application locally without infrastructure

Add `prefab-test` as a test-scoped dependency (as you would for `@IntegrationTest`), then start the application from its
Maven project directory:

```shell
mvn test-compile spring-boot:test-run
```

Spring Boot runs the application with the test classpath. Prefab's in-memory repositories and event bus replace the
database and broker; no Docker, database, broker, generated launcher, or extra configuration is needed. State is
ephemeral and disappears when the process stops. The startup log prints the base URL, available OpenAPI/Swagger and
AsyncAPI URLs, and the active in-memory backends.

The local run does not weaken application security. Use the application's own local authentication setup; the showcase
defaults to its `local` profile, which uses HTTP Basic and Spring Boot's generated development password. Never use a
local profile as a production security configuration. With `prefab-security`, the API documentation URLs in the startup log
require a login too; set `prefab.security.public-docs=true` in `application-local.yml` to read them without one while
developing. To start with example data, add a test-source `ApplicationRunner`
and activate an app-specific profile such as `local-demo`; the showcase variant demonstrates this pattern.

---

## Guidance for AI coding agents

An AI agent building your application sees only the published Prefab jars, not this documentation, and guidance that
describes another Prefab version misleads it. `prefab-maven-plugin` carries the agent guidance of its own release, so
the plugin version you run is the version the guidance describes. Run it once in the project directory, with the
Prefab version the project depends on (no `pom.xml` is needed, so it works for a project that is still empty):

```shell
mvn be.appify.prefab:prefab-maven-plugin:RELEASE_VERSION:install-agent-guidance
```

It installs:

| Path | Purpose |
|---|---|
| `.claude/rules/prefab.md` | The cheat sheet and the recipe index. Claude Code loads it at the start of every session. |
| `AGENTS.md` | A short block between `<!-- prefab-agent-guidance:begin -->` and `<!-- prefab-agent-guidance:end -->` that points to the files below. Codex, Copilot, Cursor and other agents that read `AGENTS.md` follow it. |
| `docs/prefab/` | The cheat sheet, task recipes, the reference docs, and the example sources the recipes link to (`docs/prefab/sources/`). Agents open one recipe for the current task; nothing else is loaded up front. |
| `docs/prefab/guidance-manifest.txt` | The installed version and the files the plugin manages. |

The cheat sheet and `AGENTS.md` block also point agents to `target/prefab/agent-context.md`, the per-project summary of
what Prefab generated that every compile writes.

**Your own instructions are safe.** The plugin only writes the files above. It never edits anything in `AGENTS.md`
outside its markers, never touches `CLAUDE.md`, and skips (with a warning) any file that already exists and was not
installed by an earlier run. It also refuses to write through symbolic links, and installs nothing when
`docs/prefab/guidance-manifest.txt` exists but was not written by the plugin. Keep project rules in `CLAUDE.md`, `AGENTS.md` or your own files; treat the installed files
as generated and commit them with the project so every agent and CI run sees the same guidance.

**Updating.** After raising the Prefab version, run the goal again with the new version. It rewrites the installed
files, removes the ones the new version no longer ships and leaves everything else alone. When the project's Prefab
dependency differs from the plugin version, the goal prints a warning with the version to run.

**Other agents.** `-Dprefab.agent.targets` selects what to prepare; the default is `claude,agents`. Add `copilot`
(`.github/instructions/prefab.instructions.md`) or `cursor` (`.cursor/rules/prefab.mdc`) to give those agents the full
cheat sheet as an always-applied instruction instead of relying on the `AGENTS.md` pointer, for example
`-Dprefab.agent.targets=claude,agents,copilot,cursor`. Dropping a target removes its file (or, for `agents`, only the marked `AGENTS.md` block) on the next run. In a multi-module build the goal runs once, from the directory Maven was started in.
`-Dprefab.agent.directory=<dir>` installs into another directory.

---

## Software bill of materials for your application

A vulnerability scanner, a customer's security review or an audit asks what an application ships. The `sbom` goal of
`prefab-maven-plugin` writes that inventory as a [CycloneDX](https://cyclonedx.org/) 1.6 JSON file. Add the goal to the
declaration of `prefab-maven-plugin` that the [build configuration](#maven-build-configuration) already holds (the
version is the one of the Prefab BOM you import, the BOM does not manage plugins), or declare it alone:

```xml
<plugin>
    <groupId>be.appify.prefab</groupId>
    <artifactId>prefab-maven-plugin</artifactId>
    <version>LATEST_VERSION</version>
    <executions>
        <execution>
            <goals>
                <goal>sbom</goal>
            </goals>
        </execution>
    </executions>
</plugin>
```

`mvn package` then runs it in the `prepare-package` phase. The SBOM lists the dependencies of compile and runtime scope,
with their transitive ones and their versions as the build resolved them. Test and `provided` dependencies, such as the
Prefab annotation processors, are left out because they do not run in production.

| Where | What |
|---|---|
| `target/classes/META-INF/sbom/application.cdx.json` | The file, and so in the jar. Spring Boot Actuator serves it at `/actuator/sbom` when the `sbom` endpoint is exposed (`management.endpoints.web.exposure.include`). |
| `<artifact>-<version>-cyclonedx.json` | The same file attached to the project with the classifier `cyclonedx`, so `install` and `deploy` publish it next to the jar. |

Scan the file for known vulnerabilities with any tool that reads CycloneDX, for example
`osv-scanner scan source -L target/classes/META-INF/sbom/application.cdx.json`, and run that in CI so that a new advisory
is noticed without a code change. The goal downloads the CycloneDX Maven plugin, so it needs network access;
`-Dprefab.sbom.skip=true` skips it. The SBOMs of the Prefab artifacts themselves are described in
[Modules](modules.md#software-bill-of-materials-of-the-prefab-artifacts).

---

## Next Steps

- [Annotation Reference](annotation-reference.md) — full reference for every annotation
- [Built-in Types](built-in-types.md) — `Reference<T>`, `Binary`, `AuditInfo`, and more
- [Generated Artefacts](generated-artefacts.md) — what gets generated and how
- [Feature Guides](feature-guides.md) — hands-on guides for every feature
- [Module Dependency Matrix](modules.md) — which modules to add for each feature
- [Agent Cheat Sheet](agent-cheat-sheet.md) — what the installed agent guidance contains
