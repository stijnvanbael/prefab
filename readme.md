# Prefab

[![Latest Prefab release on Maven Central](https://img.shields.io/maven-central/v/be.appify.prefab/prefab-core?label=Maven%20Central)](https://central.sonatype.com/artifact/be.appify.prefab/prefab-core)

Prefab is a Java annotation processor for Spring Boot. Describe domain aggregates and their operations in Java; at
compile time, Prefab can generate selected application infrastructure such as REST endpoints and contracts,
repositories, migrations, event plumbing, and test helpers. Features are opt-in and depend on the modules you choose.

**Start here: [Prefab Developer Guide](backlog/docs/developer-guide.md)** — setup, module selection, feature guides,
generated artefacts, configuration, and extension points.

Prefab reduces repetitive scaffolding; it does not replace domain design or application architecture. Your team still
owns business rules, integrations that fall outside the supported modules, and production operations.

## What's new in 1.0.0

1.0.0 is the first release under the full [compatibility policy](backlog/docs/compatibility.md): within 1.x, an
upgrade needs no source changes. The [changelog](CHANGELOG.md#100) lists everything; these are the changes that matter
most when you build with Prefab.

- **A stable API you can see.** Every public type is marked `@PrefabApi`, `@Incubating`, `@GeneratedCodeSupport` or
  `@PrefabInternal`, and the build compares the API with the previous release. Depend on the first two only. The
  Thymeleaf frontend is incubating and may still change in a minor release. See
  [compatibility tiers](backlog/docs/extension-points.md#813-compatibility-tiers).
- **Modules you opt into.** REST (`prefab-rest`), Avro (`prefab-avro`) and the Kafka, Pub/Sub and SNS/SQS runtimes
  (`prefab-kafka`, `prefab-pubsub`, `prefab-sns-sqs`) moved out of `prefab-core`, with their packages moved to match.
  Import `prefab-bom` and use `prefab-starter-postgres` or `prefab-starter-mongodb` to get started. See the
  [module overview](backlog/docs/modules.md).
- **One way to do things.** Deprecated APIs are gone: publish events through a bound `EventPublisher<E>`, choose a
  serialization with `@Event(format = ...)`, and declare REST routes with `@RestEndpoint`. Create/update pairs,
  polymorphic requests and service keys are declared explicitly instead of inferred from routes. See the
  [event publishing guide](backlog/docs/feature-guides.md#72-event-publishing).
- **Behaviour changes to check.** Generated delete services throw `NotFoundException` for a missing aggregate,
  `Double` and `Float` fields are generated as `DOUBLE PRECISION` and `REAL`, and Pub/Sub subscriptions and SQS queues
  include the application name. A mismatch between the runtime and generated code now fails at startup with a clear
  report ([troubleshooting](backlog/docs/troubleshooting.md#startup-failure-code-generated-by-another-prefab-version)).
- **New capabilities.** `@Decimal` for exact `BigDecimal` and `BigInteger` columns
  ([reference](backlog/docs/annotation-reference.md#decimal)), `x-prefab-*` metadata in the generated
  [OpenAPI document](backlog/docs/generated-artefacts.md#openapi-vendor-extensions), Micrometer
  [observations](backlog/docs/extension-points.md#89-generated-operation-observations), and generated Thymeleaf screens
  (incubating).
- **Upgrade tooling.** `prefab-rewrite` migrates most breaking changes from 0.13 for you, and `prefab-maven-plugin`
  installs agent guidance that matches your Prefab version. Run the recipe before you edit anything by hand: see
  [Upgrading Prefab](backlog/docs/upgrading.md), which also lists the changes that need a manual step.

## Capabilities in the current source

This inventory describes functionality implemented in this repository, not a promise that every item is included in
every published artifact or enabled by the core dependency. Add only the modules you need, and check the version you
use for the features it contains. Items that appear only in the [backlog](backlog/tasks) are planned, not supported
features.

| Area | What Prefab provides |
|---|---|
| [Domain modeling](backlog/docs/annotation-reference.md#41-aggregate-annotations) | Aggregate-root annotations, typed references, [nested value objects](backlog/docs/feature-guides.md#79-nested-value-objects-and-embedded-types), and compile-time checks. |
| [REST and generated contracts](backlog/docs/feature-guides.md#71-rest-crud-operations) | Opt-in create, update, delete, get-by-ID, list, filters, and generated [request/response types](backlog/docs/generated-artefacts.md#64-requestresponse-records); optional [OpenAPI](backlog/docs/modules.md#prefab-modules). |
| [Persistence, migrations, and indexes](backlog/docs/generated-artefacts.md#66-database-migration-scripts) | PostgreSQL/Spring Data JDBC or MongoDB repositories; opt-in Flyway or MongoDB migration generation and [declared indexes](backlog/docs/annotation-reference.md#indexed). See the [database migration lifecycle](backlog/docs/database-migrations.md), [database annotations](backlog/docs/annotation-reference.md#45-database-annotations), and [persistence modules](backlog/docs/modules.md#prefab-modules). |
| [Messaging and schema evolution](backlog/docs/feature-guides.md#72-event-publishing) | Kafka, Google Pub/Sub, and AWS SNS/SQS event integrations; Kafka JSON/Avro support, generated event handlers, and [event version compatibility and migrations](backlog/docs/annotation-reference.md#event-versioning-and-migrations). Serializer/transport combinations vary by module; optional [AsyncAPI docs](backlog/docs/modules.md#prefab-modules). |
| [Kafka streams](backlog/docs/feature-guides.md#715-streams-dsl-baseline-kafka-sourcesink) | An opt-in source/sink DSL for building Kafka Streams topologies. |
| [Security, tenancy, and audit](backlog/docs/feature-guides.md#75-audit-trail) | Optional [Spring Security module](backlog/docs/modules.md#prefab-modules), [per-operation authorization](backlog/docs/annotation-reference.md#security), tenant-aware aggregate access, and audit fields with replaceable runtime providers. See [multi-tenancy](backlog/docs/feature-guides.md#76-multi-tenancy). |
| [Validation, binary files, and search](backlog/docs/annotation-reference.md#48-validation-annotations) | Bean Validation on domain operations, validated [binary uploads/downloads](backlog/docs/generated-artefacts.md#61-controller), PostgreSQL/MongoDB [full-text filters](backlog/docs/annotation-reference.md#filter), and generated [autocomplete](backlog/docs/feature-guides.md#717-autocomplete-endpoints). |
| [Test helpers](backlog/docs/generated-artefacts.md#69-generated-test-client) | Generated [test clients](backlog/docs/generated-artefacts.md#69-generated-test-client), [object mothers](backlog/docs/generated-artefacts.md#610-generated-object-mothers-test-sources), [assertions](backlog/docs/generated-artefacts.md#68-generated-assertion-classes), [event test helpers](backlog/docs/feature-guides.md#712-unit-testing-domain-events), and optional [Testcontainers support](backlog/docs/modules.md#prefab-modules). |
| [Observability](backlog/docs/configuration.md#annotation-processor-options) | Spring Boot Actuator through `prefab-rest`, with baseline health and info endpoints, and Micrometer [observations](backlog/docs/extension-points.md#89-generated-operation-observations) of generated operations and event consumers that record once you add a handler or meter registry; this is not a full observability platform. |
| [Infrastructure generation](backlog/docs/modules.md#gcp-terraform-infrastructure-generation) | The optional Terraform module generates selected GCP resources from the application model. It does not provision infrastructure or replace infrastructure review and operations. |
| [Extension points](backlog/docs/extension-points.md#81-prefabplugin-interface) | [Repository mixins](backlog/docs/extension-points.md#82-repository-mixins), code-generation plugins, runtime providers/customizers, and a documented [source-file override escape hatch](backlog/docs/extension-points.md#86-source-file-override-escape-hatch). |

## Quick start

Use Java 21 or newer, Spring Boot 4.x, and Maven. Import the Prefab BOM so every Prefab artifact stays on one version
(replace `RELEASE_VERSION` below), then add a persistence starter (`prefab-starter-postgres` or `prefab-starter-mongodb`, which bring `prefab-core`, `prefab-rest` and the persistence module) and the annotation processor; add
messaging or other modules only when needed. The artifacts need no version of their own.

```xml
<dependencyManagement>
    <dependencies>
        <dependency>
            <groupId>be.appify.prefab</groupId>
            <artifactId>prefab-bom</artifactId>
            <version>RELEASE_VERSION</version>
            <type>pom</type>
            <scope>import</scope>
        </dependency>
    </dependencies>
</dependencyManagement>

<dependencies>
    <dependency>
        <groupId>be.appify.prefab</groupId>
        <artifactId>prefab-starter-postgres</artifactId>
    </dependency>
    <dependency>
        <groupId>be.appify.prefab</groupId>
        <artifactId>prefab-annotation-processor</artifactId>
        <scope>provided</scope>
    </dependency>
</dependencies>
```

For MongoDB, use `prefab-starter-mongodb` instead of `prefab-starter-postgres`. Add `@EnablePrefab` to the Spring Boot application and
annotate an aggregate and its operations:

In `Application.java`:

```java
import be.appify.prefab.core.spring.EnablePrefab;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
@EnablePrefab
public class Application {
    public static void main(String[] args) {
        SpringApplication.run(Application.class, args);
    }
}
```

In `Product.java`:

```java
import be.appify.prefab.core.annotations.Aggregate;
import be.appify.prefab.core.annotations.operation.Create;
import be.appify.prefab.core.annotations.operation.GetById;
import be.appify.prefab.core.annotations.operation.GetList;
import be.appify.prefab.core.service.Reference;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;

@Aggregate
@GetById
@GetList
public record Product(
        @Id Reference<Product> id,
        @Version long version,
        String name
) {
    @Create
    public Product(String name) {
        this(Reference.create(), 0L, name);
    }
}
```

See [Getting Started](backlog/docs/getting-started.md) for a complete application setup, and the
[module matrix](backlog/docs/modules.md) for the dependencies required by each feature.

### Guidance for AI coding agents

An agent working in your application never sees Prefab's documentation, only the published jars. One command installs
the cheat sheet, task recipes and reference docs for the Prefab version you use (replace `RELEASE_VERSION` with it),
so Claude Code loads them automatically and other agents are pointed to them from `AGENTS.md`:

```shell
mvn be.appify.prefab:prefab-maven-plugin:RELEASE_VERSION:install-agent-guidance
```

It writes `docs/prefab/` and `.claude/rules/prefab.md`, and adds a marked block to `AGENTS.md` without touching the
rest of that file. Run it again with the new version after upgrading Prefab. See
[Getting Started](backlog/docs/getting-started.md#guidance-for-ai-coding-agents).

## Real-world customization

Prefab keeps generated infrastructure customizable without making generated sources the normal place for application
code. These examples are drawn from working repository examples and supported extension points.

### Build an event-driven projection with a custom query

The [`CustomerOrderHistory` example](examples/showcase/src/main/java/be/appify/prefab/example/showcase/customer/CustomerOrderHistory.java)
combines event handlers, multicast updates, and a generated read model. A handler can ask Prefab to find all
matching projection rows, then update each row as an event arrives:

```java
@EventHandler
@Multicast(queryMethod = "findByCustomer", parameters = "customer")
public CustomerOrderHistory onOrderPlaced(OrderEvent.Placed event) {
    var updated = new ArrayList<>(orders);
    updated.add(new Entry(event.order(), OrderStatus.PLACED));
    return new CustomerOrderHistory(id, version, customer, List.copyOf(updated));
}
```

The matching query stays in an ordinary Spring Data mixin, not the generated repository:

```java
@RepositoryMixin(CustomerOrderHistory.class)
public interface CustomerOrderHistoryRepositoryMixin {
    List<CustomerOrderHistory> findByCustomer(Reference<Customer> customer);
}
```

Prefab includes the mixin in the generated repository; the handler uses `findByCustomer` to select the records it
updates. See the [complete aggregate](examples/showcase/src/main/java/be/appify/prefab/example/showcase/customer/CustomerOrderHistory.java),
[mixin source](examples/showcase/src/main/java/be/appify/prefab/example/showcase/customer/CustomerOrderHistoryRepositoryMixin.java),
and [repository mixin guide](backlog/docs/extension-points.md#82-repository-mixins). Use a custom `@Query` mixin
when a derived method name is not enough.

### Change generated output for one aggregate

When a table is managed outside Prefab, opt that aggregate out of migration generation while leaving other
aggregates unchanged. The common opt-out is `@DbMigration(enabled = false)`; `@Generate` offers direct control over
the responsible built-in plugin:

```java
import be.appify.prefab.core.annotations.Aggregate;
import be.appify.prefab.core.annotations.Generate;
import be.appify.prefab.core.service.Reference;
import be.appify.prefab.processor.dbmigration.DbMigrationPlugin;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;

@Aggregate
@Generate(plugin = DbMigrationPlugin.class, enabled = false)
public record ExternalProduct(
        @Id Reference<ExternalProduct> id,
        @Version long version,
        String sku
) { }
```

This per-aggregate override is described in the
[plugin override guide](backlog/docs/feature-guides.md#716-per-aggregate-plugin-overrides); implement a
[custom `PrefabPlugin`](backlog/docs/extension-points.md#81-prefabplugin-interface) when you need new generated
files or behavior.

### Supply tenant identity and operation security at runtime

With the optional `prefab-security` module and JWT authentication configured, mark tenant-owned data in the
aggregate and provide the current tenant from the authenticated request. Prefab uses the provider while accessing
tenant-scoped aggregates:

```java
@Aggregate
public record Project(
        @Id Reference<Project> id,
        @Version long version,
        @TenantId String organisationId,
        String name
) { }
```

```java
@Component
public class JwtTenantContextProvider implements TenantContextProvider {
    @Override
    public Optional<String> currentTenantId() {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication instanceof JwtAuthenticationToken jwt) {
            return Optional.ofNullable(jwt.getToken().getClaimAsString("organisation_id"));
        }
        return Optional.empty();
    }
}
```

The provider contract treats an empty `Optional` as “disable tenant filtering”; make sure that behavior is appropriate for your
application and handle missing or invalid tenant claims according to your security policy. Likewise, declare
operation-level authorization on the domain method rather than editing a generated controller:

```java
@Create(security = @Security(role = "ADMIN"))
public Product(@NotBlank String name, @NotNull BigDecimal price) {
    this(Reference.create(), 0L, name, price);
}
```

This authorization pattern is used in the
[Product example](examples/showcase/src/main/java/be/appify/prefab/example/showcase/catalog/Product.java).
Provide an [`AuditContextProvider`](backlog/docs/built-in-types.md#auditcontextprovider) bean to populate audit
identities and an [`HttpSecurityCustomizer`](security/src/main/java/be/appify/prefab/security/HttpSecurityCustomizer.java)
bean to extend Prefab's default Spring Security chain. See the guides for [audit](backlog/docs/feature-guides.md#75-audit-trail),
[multi-tenancy](backlog/docs/feature-guides.md#76-multi-tenancy), and [security annotations](backlog/docs/annotation-reference.md#security).

For a last-resort, hand-maintained replacement, see the [generated-class escape hatch](backlog/docs/generated-artefacts.md#611-overriding-a-generated-class-escape-hatch)
and its maintenance trade-offs.

## Scope and trade-offs

Prefab generates infrastructure for supported aggregate shapes and module integrations; it is not a general-purpose
application generator. Put business behavior in your domain methods, use repository mixins for queries beyond the
generated filters, and manage integrations or infrastructure outside the supported modules explicitly. Generated
source overrides require manual synchronization when the domain model changes. Consult the guide for exact behavior
and the [backlog](backlog/tasks) for work that is planned but not yet implemented.

## IDE support

Enable annotation processing in your IDE. IntelliJ IDEA's native **Build Project** has been verified for selected
edits to existing models. When an edit adds, renames or deletes a model, nested record or event, recompile the
module's production sources first; see [Troubleshooting](backlog/docs/troubleshooting.md#intellij-idea-generated-output-is-missing-or-out-of-date-after-build-project)
for the verified workflow and its limits. After editing an `.avsc` file, explicitly recompile the owning `@Avsc`
Java contract, then run **Build Project**; IDEs may not treat the resource as a changed javac input.
Delegating builds to Maven (`Settings > Build, Execution, Deployment > Build Tools > Maven > Runner`) always matches
a command-line build.
