# Prefab Cheat Sheet for AI Agents

This guidance is installed into the project for the Prefab version it uses (`docs/prefab/`); do not copy it by hand
and do not edit it. Prefab is a Spring Boot code generator: you write annotated Java records, the annotation
processor writes the rest at compile time. Do not use plain Spring Boot habits here.

## Mental model

**You write** (in `src/main/java`, `src/test/java`):

- Aggregate records: `@Aggregate` + `@Id Reference<Self> id` + `@Version long version` + fields.
- Operations as annotated constructors and methods on the record: `@Create`, `@Update`, `@Delete`.
- `@Event` records, `@EventHandler` methods, `@RepositoryMixin` interfaces, tests.

**Prefab generates** (in `target/generated-sources`, never edit): with `prefab-rest`, `{Aggregate}Controller`, `Service`,
`Repository`, `Create…Request`/`Update…Request`/`{Aggregate}Response` records, event producers and consumers,
Flyway migrations (`V…__*.sql`), and `{Aggregate}Client` test helpers (`target/prefab-test-sources`).

After a compile, read `target/prefab/agent-context.md` first: it lists this project's aggregates, endpoints,
events, tables and test helpers, so you need not browse generated sources.

Business rules live in the record's methods. Change behaviour by changing annotations or the record, then use a
focused build loop:

1. `mvn -DskipTests compile` checks the model and generated production code without starting test contexts.
2. `mvn -Dtest=ProductIntegrationTest test` runs only the relevant test class (substitute its actual name).
3. Run `mvn verify` before finishing so the complete test suite is checked.

For a multi-module reactor with independent modules and concurrency-safe tests, `mvn -T 2 verify` can shorten the
full build. It reduced the measured in-memory showcase median by 25%; it does not speed up single-module builds.

Read compiler output when a build fails: Prefab diagnostics say what to fix.

## Minimal aggregate

```java
package com.example.catalog;

import be.appify.prefab.core.annotations.Aggregate;
import be.appify.prefab.core.annotations.operation.Create;
import be.appify.prefab.core.annotations.operation.Delete;
import be.appify.prefab.core.annotations.operation.Filter;
import be.appify.prefab.core.annotations.operation.GetById;
import be.appify.prefab.core.annotations.operation.GetList;
import be.appify.prefab.core.annotations.operation.Update;
import be.appify.prefab.core.service.Reference;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;

@Aggregate
@GetById
@GetList
public record Product(
        @Id Reference<Product> id,
        @Version long version,
        @NotBlank @Size(max = 100) @Filter String name,
        @NotNull BigDecimal price
) {
    @Create  // parameters without constraints inherit the ones of the field with the same name
    public Product(String name, BigDecimal price) {
        this(Reference.create(), 0L, name, price);
    }

    @Update
    public Product rename(String name) {  // inherits @NotBlank @Size(max = 100); returns the new state
        return new Product(id, version, name, price);
    }

    @Delete
    public void delete() { }
}
```

Packages (all under `be.appify.prefab`; `Reference` is not generated):

| Package | Types |
|---|---|
| `core.annotations` | `@Aggregate`, `@Event`, `@EventHandler`, `@ByReference`, `@Multicast`, `@RepositoryMixin`, `@Computed`, `@Omit`, `@TenantId`, `@Owner`, `Exposure` |
| `core.annotations.operation` | `@Create`, `@Update`, `@Delete`, `@GetById`, `@GetList`, `@Filter`, `@Parent`, `@Security`, `@Autocomplete`, `@SortOrder`, `@Download`, `@Streaming`, `@ViewOf` |
| `core.annotations.rest` | `@RestEndpoint` and `HttpMethod` for REST-specific route overrides |
| `core.service` | `Reference` |
| `core.domain` | `EventPublisher`, `Binary` |
| `core.audit` | `AuditInfo` |
| `core.spring` | `@EnablePrefab` |
| `test` | `@IntegrationTest` |
| `test.domain` | `PublishedEventsExtension`, `CapturingDomainEventPublisher` |

Setup: `@EnablePrefab` on the `@SpringBootApplication` class. Import `prefab-bom` (`<type>pom</type>`,
`<scope>import</scope>`) in `dependencyManagement` and declare the Prefab artifacts without a `<version>`. Add the
starter for your database (`prefab-starter-postgres` or `prefab-starter-mongodb`: brings `prefab-core`, `prefab-rest` and the persistence module) and only the other
modules you need (`prefab-annotation-processor`, `prefab-kafka`, `prefab-pubsub` or
`prefab-sns-sqs` for the messaging platform, `prefab-security`, `prefab-test`). Declare `prefab-annotation-processor` and `prefab-avro-processor` with
`<scope>provided</scope>` and `prefab-test` with `<scope>test</scope>`; each messaging module holds the runtime of its platform and does not bring the processor.

## Intent → what to use

| I want to… | Use |
|---|---|
| Create / read one / list / update / delete over HTTP | `@Create`, `@GetById`, `@GetList`, `@Update`, `@Delete` |
| Create polymorphic variants through one request | Add the same `@RequestGroup("create")` to their `@Create` constructors; use a shared group on same-named `@Update` methods for update unions. Routes alone do not group requests |
| Pass a separate operation key to a service | Name a `String` parameter of a standalone `@Create`/`@Update` like a `{placeholder}` of its `@RestEndpoint` path: it becomes a key without annotation. Add `@ServiceKey` for a key sent in the body, and in polymorphic, `@RequestGroup` and `@CreateOrUpdate` operations, where a placeholder is a shared request field |
| Filter a list by a field | `@Filter` on the field (`operator = EQUAL`, `STARTS_WITH`, range operators, `FULL_TEXT`) |
| Search text in a language other than `simple` (stemming, stop words) | `@Filter(operator = FULL_TEXT, language = "english")`, or once for the application the compiler option `-Aprefab.fullText.language=english`; do not also set `prefab.full-text.language` |
| Default sort order of a list | `@GetList(sorted = @SortOrder(property = "name"))` |
| Limit how many rows a list page returns | Nothing to write: set `prefab.list.max-page-size` (default `2000`). The generated service cuts a larger request back to it, for every frontend; do not add `@PageableDefault` or a check to a controller |
| Autocomplete / type-ahead | `@Autocomplete` |
| A read-only derived value in responses | `@Computed` on a public no-arg method |
| Keep a stored field (password hash, internal score) out of every response | `@Omit` on the field; clients can't filter, sort or send it either (`@Omit(writeOnly = true)` lets clients send it) |
| A custom action (e.g. `POST /invoices/{id}/pay`) | `@Update` on a method that returns the new state and `@RestEndpoint(path = "/pay", method = "POST")` |
| Nested resource (`/orders/{id}/lines`) | `@Parent Reference<Order>` field on the child. From code, call the parent-scoped service overloads (`service.getById(orderId, id)`, `service.delete(orderId, id)`): a child of another parent is not found. `service.getById(id)` accepts any parent |
| Reject invalid input | Jakarta validation (`@NotBlank`, `@NotNull`, `@Size`, …) once, on the aggregate field: a `@Create` / `@Update` parameter with the same name and type and no constraint of its own inherits it, and the request answers `400`. A parameter that declares any constraint keeps only its own (use it to differ, e.g. a `@Text` field with an API limit). A `@Nullable` parameter does not inherit `@NotNull`/`@NotBlank`. The record component alone is not applied to the aggregate |
| Describe an HTTP request field | Add `prefab-openapi` for SpringDoc; use `@Doc` and `@Example` on operation parameters. `prefab-rest` supplies them without adding Swagger annotations to the shared request |
| Tell a client generator which fields are searched or sorted, the default sort and the title field | Nothing to write: with `prefab-openapi` the document carries `x-prefab-*` extensions derived from `@Filter(operator = FULL_TEXT)`, `@GetList(sorted = …)` and `@DisplayField`. Read them from `/v3/api-docs`; do not add them by hand |
| Reference another aggregate | `Reference<Other>` field, never a JPA relation |
| Publish an event | `@Event(topic = "…")` record + `private static final EventPublisher<E> P = EventPublisher.bind(E.class)`, then `P.publish(event)` in a constructor or update method |
| Publish an event as Avro (or another format) | `@Event(topic = "…", format = AvroFormat.class)`; add `prefab-avro` to application dependencies and `prefab-avro-processor` with `provided` scope; JSON is the default, `-Aprefab.events.format` changes the default of a module |
| Read Avro events written with an older schema on Pub/Sub or SNS/SQS | Nothing for the current schema: the payload names its writer schema by fingerprint. Register each older version that can still be in flight with `AvroFormat.registerWriterSchema(schema)` from an `AvroFormatCustomizer` bean; an unknown fingerprint fails the message. Upgrade consumers before publishers, since earlier versions published bare datums |
| Configure an external Confluent Avro serde | `SchemaRegistrySupport.resolve(kafka.getProperties(), KafkaConfigBuilder.of(kafka).streams().build())` (`prefab-avro`; `KafkaConfigBuilder` is Spring Boot's `org.springframework.boot.kafka.autoconfigure` class, `KafkaProperties.buildStreamsProperties()` is deprecated for removal) preserves options without mutation; mock opt-in wins over scoped URLs/false flags and shares Prefab's `mock://schema-url` scope; in-memory tests need no registry URL |
| Keep Prefab Streams state in another format than JSON | `@StreamState(format = …)` on the state type (it must decode without transport metadata); stores rebuilt from a topic use the topic's format, changing the format needs a store reset |
| Set up the Maven build of a Prefab application | Import `prefab-bom`, add the dependencies (`prefab-annotation-processor` with `provided` scope, `prefab-test` with `test` scope) and declare `prefab-maven-plugin` (same version as the BOM) with `<goal>configure</goal>` in an `<execution>`. That is the whole build section: do **not** add `annotationProcessors` to `maven-compiler-plugin` and do **not** add `build-helper-maven-plugin` for `target/prefab-test-sources`; the goal turns annotation processing on and adds that directory as a test source root. The generated test sources follow `project.build.directory` |
| Produce a software bill of materials (SBOM) of the application, for a vulnerability scan or an audit | Declare `prefab-maven-plugin` (same version as the BOM) with `<goal>sbom</goal>` in an `<execution>`: `mvn package` writes CycloneDX JSON to `target/classes/META-INF/sbom/application.cdx.json` (in the jar, served by Actuator `/actuator/sbom`) and attaches it with classifier `cyclonedx`. Do not add `cyclonedx-maven-plugin` yourself next to it, and do not list test or processor dependencies by hand |
| Show the aggregate, operation or event in every log line of a generated operation or consumer | Nothing to write: add `%X{prefab.aggregate}`, `%X{prefab.operation}`, `%X{prefab.event}`, `%X{prefab.topic}` to the log pattern (MDC is set for the call and restored afterwards; do not put them in the MDC by hand). The aggregate ID and tenant are opt-in: `prefab.logging.context.aggregate-id=true`, `prefab.logging.context.tenant=true`. See [logging context](feature-guides.md#logging-context). |
| Follow a request through the events it publishes and their consumers in one distributed trace | Nothing to write: add a Micrometer tracing bridge (`micrometer-tracing-bridge-otel` or `-brave`) and, if the sample rate is below 1, `management.tracing.sampling.probability`. Prefab writes the trace context into Kafka headers, Pub/Sub attributes and SNS attributes (`prefab.event.publish` span) and the generated consumer (`prefab.event.consume`) continues it; do not copy trace headers by hand or wrap publishers and consumers. Messages without trace context start a new trace. Lineage (`prefab.lineage.enabled`) stays the business correlation. See [distributed tracing](feature-guides.md#distributed-tracing-across-brokers). |
| Trace event causes | Enable `prefab.lineage.enabled=true`; inject `MessageLineage` to inspect the current message and correlation IDs. See [message lineage](feature-guides.md#message-lineage). |
| Compare or round-trip an `Instant` in an Avro event | Avro stores `Instant` as `timestamp-millis`: decoding returns the value truncated to milliseconds. Compare at that precision (`truncatedTo(ChronoUnit.MILLIS)`); the generated Mother and conformance tests already do, so never hand-write a Mother override for it |
| Set a code-first Avro namespace | Defaults to the Java package; use `@AvroSchema(namespace = "…")` to override |
| React to an event: create an aggregate | `@EventHandler public static Agg on(Event e)`; missing `static` is a compile error (instance updates need `@ByReference` or `@Multicast`) |
| React to an event: update one aggregate | `@EventHandler @ByReference(property = "ref")` instance method |
| React to an event: update many aggregates | `@EventHandler @Multicast(queryMethod = "findByX", parameters = "x")` + `@RepositoryMixin` with `findByX`; set `failWhenEmpty = false` when no matches is normal (default fails/retries) |
| Run a periodic stream-processor callback | `StreamProcessorContext.schedule(interval, task)`; on Pub/Sub/SNS-SQS it runs once across live replicas, over shared state (not once per key partition) |
| A custom query | `@RepositoryMixin(Agg.class)` interface with a Spring Data derived method or `@Query` |
| Keep an application secure while changing it (baseline) | Add `prefab-security`; set `prefab.security.require-authentication=true`, `prefab.security.require-audience=true` and the JWT `audiences`; put `security = @Security(role = "...")` on every operation that needs more than a login; make an endpoint public only with `publicAccess = true` plus a permit rule for that route and check `target/prefab/security-report.md`. When a test gets `401`/`403`, fix the test user's role, never the rule. Never weaken security to make a test or a tool work: no `@Security(enabled = false)`, no `anyRequest().permitAll()` or `"/**"` permit rule, no `prefab.security.public-api=true` or `require-authentication=false` in production settings (`public-api` only for an API that is public on purpose or secured by a gateway), no skipped authentication in tests. Recipe: `secure-default-setup` |
| Require login, role or authority | `security = @Security(role = "ADMIN")` on the operation annotation; exposed polymorphic variants sharing a REST endpoint must use the same security rule and cannot all have empty request bodies |
| Fail the startup when endpoints are unprotected | Add `prefab-security` and set `prefab.security.require-authentication=true`: without any `SecurityFilterChain` the application then refuses to start (the default only logs a warning). Declare an intentionally public API, or one secured by a gateway, with `prefab.security.public-api=true`; never add it to silence the warning of an API that should be protected |
| Throttle clients and bound input sizes of the API | Nothing to write: set `prefab.rate-limit.enabled=true` (429 with `Retry-After`; tune `prefab.rate-limit.capacity` and `refill-period`; a `RateLimiter` bean shares counts between instances). Generated services already reject search, filter and autocomplete text over `prefab.input.max-search-length` (256) with 400, for every frontend; do not add a length check to a controller or a servlet filter. Bodies over `prefab.request.max-body-size` (10MB) answer 413; uploads follow `spring.servlet.multipart.*` |
| Find or check a Prefab application property | Nothing to write: every `prefab.*` key has IDE metadata (description, default) and is listed in `configuration.md`. A key that no Prefab module on the classpath reads (a typo, or a renamed key such as `prefab.dlt.retries.initial-interval-ms`) is logged once at startup with the closest known key; do not invent keys, copy them from `configuration.md` |
| See and alert on rejected requests (401, 403, 404, 429, 400) | Nothing to write: `prefab-rest` and `prefab-security` log each one at `prefab.security.events` (type, aggregate, operation, pseudonymous principal) and count them in the Micrometer counter `prefab.security.events` when a `MeterRegistry` exists. Set `prefab.security.events.pseudonym-key` from a secret so one principal keeps one pseudonym across instances and restarts; never log user names, tokens or request bodies yourself to get this, and never add a servlet filter or a `@ControllerAdvice` for it. Owner and tenant misses show as `not-found`. `prefab.security.events.enabled=false` turns it off |
| Read the API documentation without a token while developing | Set `prefab.security.public-docs=true` in `application-local.yml` only, never in `application.yml`. By default `/v3/api-docs`, Swagger UI and `/async-api` require authentication, and only `/actuator/health` is anonymous; never permit `/**`, `/actuator/**` or the docs paths in an `HttpSecurityCustomizer` to make a tool work, and keep `management.endpoint.health.show-details` at `never` or `when-authorized` |
| Answer an error with a domain message | Throw `NotFoundException`, `ConflictException` or `BadRequestException` (or an exception annotated `@ResponseStatus`); its message is returned. The message of any other exception (database, framework, library) is logged, not returned: do not catch one just to copy `getMessage()` into a response |
| Reject JWTs issued for another application | Set `spring.security.oauth2.resourceserver.jwt.audiences` to the application's audience (the `aud` claim) and `prefab.security.require-audience=true` so a missing audience fails the startup (the default only logs a warning). An application with its own `JwtDecoder` bean validates the audience there |
| Refuse oversized events on a topic that others can write to | Nothing to write: set `prefab.kafka.max-payload-size`, `prefab.pubsub.max-payload-size` or `prefab.sns-sqs.max-payload-size` (`2KB`, `512KB`; defaults 1MB, 10MB, 1MB) to the largest event you expect. A larger message is rejected before it is decoded and dead-lettered without retries, with no payload in the log. Do not add a size check, a payload-logging `catch` or a custom deserializer to a handler; event mappers never use default typing, so do not enable it |
| Let a browser application on another origin call the API | Set `prefab.security.cors.allowed-origins` to the exact origin (plus `allowed-methods` and `allowed-headers` to what it needs) in `application.yml`. Cross-origin requests and preflights answer `403` by default; never allow `*` for an authenticated API, never disable the chain or add a permit rule for `OPTIONS` to make a browser work, and only combine `allow-credentials=true` with exact origins. Behind a TLS-terminating proxy set `server.forward-headers-strategy=framework` so HSTS and same-origin checks see `https`; for a Thymeleaf app on plain HTTP in development set `server.servlet.session.cookie.secure=false` in `application-local.yml` only (the cookie is `Secure`, `HttpOnly`, `SameSite=Lax` by default) |
| Make one endpoint public | `security = @Security(publicAccess = true)` on that operation annotation plus a permit rule in an `HttpSecurityCustomizer` bean; `enabled = false` alone does not declare it public and the generated security conformance test fails once a permit rule opens it. `target/prefab/security-report.md` lists every endpoint with its rule and marks the anonymous ones; check it. Never make an endpoint public only to get a failing test green |
| Customize or replace HTTP security | Use an `HttpSecurityCustomizer` bean for route rules. Reserve `rootSecurityFilterChain` for a full replacement of Prefab's default API chain; give supplemental path-scoped chains distinct names |
| Audit who/when | `AuditInfo audit` field (or `@CreatedAt`, `@CreatedBy`, `@LastModifiedAt`, `@LastModifiedBy`) |
| Multi-tenancy | `@TenantId` field plus a `TenantContextProvider` bean whose `currentTenantId()` returns `Optional<String>` |
| Records only their owner can see | `@Owner` field (`String` or `Reference`, non-null, never in `@Create`/`@Update` parameters); with `prefab-security` the owner is the authenticated principal. Others get `404`; `@Owner(bypassAuthorities = "ROLE_ADMIN")` lets administrators through. Without a resolvable owner nothing is visible |
| Store a file | `Binary` field, `@Download` for the endpoint. Call services with `BinaryUpload.of(name, type, bytes)`, not `MultipartFile`; read content with `binary.openStream()`, build one with `Binary.of(name, type, bytes)`. Grouped create/update uploads use a multipart `body` with subtype discriminator; same-named file parts need identical constraints |
| Push live updates to clients | `@EventHandler @ByReference @Streaming` instance method; subscribe other consumers to the generated `{Aggregate}StreamPublisher` |
| Store money or another exact number, or a whole number beyond `long` | `BigDecimal` with `@Decimal(precision = 12, scale = 2)` (default `DECIMAL (19, 4)`), or `BigInteger` (default `DECIMAL (38, 0)`); put `@Decimal` on the field only: `@Create`/`@Update` parameters without a constraint inherit it. A value with more digits is rejected with `400`, never rounded. Never `double`/`float` for money (`DOUBLE PRECISION`/`REAL`) |
| Large text, index, JSON column | `@Text`, `@Indexed`, `@DbDocument`. For a polymorphic JSONB list, declare `List<Base>` and register every Jackson subtype name on `Base`; IDs use that declared type, not the first item |
| Rename a column, set a default | `@DbRename`, `@DbDefaultValue` |
| Hide an aggregate's HTTP endpoints | `@Aggregate(exposure = Exposure.INTERNAL)` |
| Browse and customize aggregate screens | Add `prefab-thymeleaf` (incubating: it may change in any minor release); screens are `/ui/{plural}` and `/ui/{plural}/{id}`. With `prefab-security`, `@Security` governs handlers and hides unavailable links/actions/navigation; tenant scope stays in generated services. Use `@ScreenField(order = n, hidden = true)` for presentation-only order/visibility and `@DisplayField("field")` when the aggregate has no unique `name`, `title` or `label` field. Localize with `prefab.<fully.qualified.Type>.<field>.label` / `.help`, `prefab.<fully.qualified.Type>.title`, `prefab.enum.<fully.qualified.Enum>.<CONSTANT>.label`, and `prefab.boolean.true` / `.false`; date/number display uses the request locale. With Spring Boot, include base `messages.properties` for message-source auto-configuration. Check coverage with `ScreenMessages.missingTranslations(manifest, messageSource, locale)`. Replace a page at `templates/prefab/screens/{type}/{kind}.html`, a named slot at `templates/prefab/fragments/screens/{type}/{kind}/{slot}.html`, or a display widget at `templates/prefab/widgets/fields/{type}/{field}.html` / `widgets/types/{fully.qualified.JavaType}.html`. Form inputs use the equivalent `prefab/inputs/` paths. Resolution is application > selected theme > Prefab defaults; field-specific wins within each layer. Startup reports stale paths. To eject a default page, run `java -cp <path-to-prefab-thymeleaf.jar> be.appify.prefab.thymeleaf.TemplateEjector <fully.qualified.Type> detail src/main/resources` |
| Get consistent service errors | Missing IDs use `Optional.empty()` for lookups or `NotFoundException` for failing operations (including delete); optimistic-lock conflicts use `ConflictException`, invalid requests use `BadRequestException` or `ConstraintViolationException`, and security failures use `AccessDeniedException`. `prefab-rest` maps these to HTTP errors. |
| Expose some operations through only some frontends | Add `prefab-rest` for HTTP endpoints. `frontends = Frontend.REST` (or `Frontend.MCP`, …) on `@Aggregate` or on one operation annotation; an operation's own list replaces the aggregate's. With its module present and nothing selected, REST exposes every public operation; MCP exposes only what selects it. `Exposure.INTERNAL` always wins. For a paired `@CreateOrUpdate`, both its create and named update must select REST or the endpoint is omitted. An unknown id is a compile error naming the module to add |
| Create, edit and delete aggregates in a browser (forms) | With `prefab-thymeleaf`, `@Create` becomes `/ui/{plural}/new`, `@Update` with parameters `/ui/{plural}/{id}/{command}` (prefilled), `@Update` without parameters a button on the detail screen, `@Delete` a confirmation page. Constraints on the parameters (`@NotBlank`, `@Size`, `@Min`, …) become input attributes and per-field errors; success redirects with a message. `prefab-security` uses session login and CSRF tokens for browser forms; the JWT API remains stateless. Do not write controllers, HTML or `@Valid` handling |
| Add an own page or menu links to the browser screens | With `prefab-thymeleaf`, a `@Controller` renders a template that starts with `th:replace="~{prefab/fragments/layout :: page(~{::title}, ~{::main})}"` (content in `<main id="main">`, template under `templates/prefab/`), and a bean implementing `NavigationContributor` returns `NavigationEntry.of(key, label, path)` for the menu. Generated aggregates and views with a list are in the menu and on the landing page `/ui` already; breadcrumbs follow the URL. Arrange with `prefab.thymeleaf.navigation.groups` and `prefab.thymeleaf.navigation.items.<plural>.{group,order,label,hidden}`. Never copy the header or the menu markup |
| Change colors, fonts or the look of the browser screens | With `prefab-thymeleaf`, redefine `--prefab-*` CSS tokens (`--prefab-color-accent`, `--prefab-font-size`, `--prefab-gap`, …) in a stylesheet under `src/main/resources/static/` and list it in `prefab.thymeleaf.stylesheets`; add dark values inside `@media (prefers-color-scheme: dark)`. For a reusable theme jar use `META-INF/prefab/themes/<id>/{theme.properties,static/**,templates/prefab/**}` and `prefab.thymeleaf.theme=<id>`. Never edit templates, copy `components.css` or add inline `<style>`/`style=`; keep contrast at 4.5:1 (3:1 for borders and focus) |
| Upgrade to a newer Prefab version | Run the recipe first, before reading the changelog or editing code: `mvn org.openrewrite.maven:rewrite-maven-plugin:run -Drewrite.recipeArtifactCoordinates=be.appify.prefab:prefab-rewrite:RELEASE_VERSION -Drewrite.activeRecipes=be.appify.prefab.rewrite.UpgradePrefab`. Run it while `pom.xml` still names the previous version: it sets every `be.appify.prefab` version itself and rewrites deprecated code; then fix what is left from the changelog entries marked `Not automated:`. Upgrade one minor version at a time |
| Stop generating code and own the generated classes (leave Prefab's generator) | Run `mvn prefab:eject -Dprefab.eject.dryRun=true`, read the list, then `mvn prefab:eject`, then `mvn clean verify`. Never copy files out of `target/generated-sources` or edit the pom by hand for this: the goal moves sources, migrations and the runtime-read resources into `src`, removes the processor-only annotations and the `prefab-annotation-processor` dependency, never overwrites a file that exists, and a second run changes nothing. It is one-way: afterwards nothing regenerates, so edit the classes directly. The runtime dependencies stay |
| Run the app locally without Docker | Add `prefab-test` in test scope; run `mvn test-compile spring-boot:test-run`, then use the logged base URL/docs URLs to check behaviour |
| Test one aggregate's logic and events | Plain JUnit; `@ExtendWith(PublishedEventsExtension.class)` + `CapturingDomainEventPublisher` parameter |
| Configure retries, Flyway reset or the schema registry for tests | Nothing: `prefab-test` defaults `prefab.dlt.retries.minimum-backoff-ms` to `10`, starts the schema registry when `prefab-avro` and `prefab-kafka` are present, and for its own PostgreSQL container sets `spring.flyway.clean-disabled=false` and `prefab.flyway.auto-clean-on-mismatch=true`. Do not copy those lines into `application-test.yml`; set a property only to override a default |
| Test through HTTP | `@IntegrationTest` (prefab-test) and `@Autowired {Aggregate}Client`. Runs in memory, no Docker; Prefab Streams topologies run in memory too. Add `containers = true` only for a test that needs real database or broker behaviour |
| Assert on published events in a test | `@TestEventConsumer EventConsumer<E> events;` in an `@IntegrationTest` class, then `EventConsumerAssert.assertThat(events)…`. Leave out `topic`: it is the topic of the `@Event` of `E` (also of its sealed parent or generic binding). Set `topic` only to read another topic; a type with no topic or several fails the test context. Works in memory and on Kafka, Pub/Sub and SNS/SQS |
| Check generated wiring | With `prefab-test`, Prefab generates only the event test that applies at compile time: the application test uses the active platform codec and honors `prefab.test.containers`; without a visible Spring Boot application, the standalone JSON/Avro test checks the format, not wiring. With `prefab-rest`, endpoint-security tests also run. Opt out with `@Aggregate(conformanceTest = false)` or `@Event(conformanceTest = false)`; the module-wide option `-Aprefab.plugin.conformancetest.enabled=false` can produce a javac unrecognized-option warning |

## Do not

- Do **not** write `@RestController`, `@Service` or `@Repository` classes for an aggregate. Annotate the record.
- Do **not** write JPA `@Entity`, `@Table`, `@OneToMany` or Lombok. Aggregates are records; use `Reference<T>`.
- Do **not** write `@KafkaListener` or `KafkaTemplate` code. Use `@Event` and `@EventHandler`.
- Do **not** write Flyway migrations by hand. Prefab generates `V…__*.sql` from the record. Never edit an
  applied migration; to change the schema, change the record (use `@DbRename` for renames). Prefab replays inline
  and table-level `REFERENCES` clauses from versioned SQL when deriving later migration deltas. Versioned schema
  changes are checked at compile time for duplicate and missing objects, occupied rename targets, and supported
  index/key references; use PostgreSQL `IF EXISTS` / `IF NOT EXISTS` only when an operation should be a no-op.
  Unsupported schema-changing SQL is reported with the migration and statement instead of being silently modeled.
- Do **not** edit anything under `target/` (`target/generated-sources`, `target/prefab-test-sources`): it is
  overwritten on every build. Do not copy generated classes into `src/` to "fix" them.
- Do **not** put `@Create` on the `@Aggregate` record itself; annotate the constructor (a public static factory
  method for `@AsyncCommit`). On the type it is a compile error.
- Do **not** hand-write request/response DTOs. Use the generated `Create…Request` and `…Response` records.
- Do **not** hide a field by writing a second record or a `@ViewOf` view without it. Put `@Omit` on the field.
- Do **not** upgrade Prefab by editing versions and fixing errors by hand. Run the `prefab-rewrite` recipe first.
- Do **not** import a type marked `@GeneratedCodeSupport` or `@PrefabInternal`, or one in an `internal` package, even when
  the IDE offers it; only `@PrefabApi` and `@Incubating` types are meant for application code. Generated code uses the
  rest, so keep every Prefab artifact on one version (the BOM); the application refuses to start next to code generated
  by another version.
- Do **not** implement or extend a type marked `@CallOnly` (`Store`, `PrefabStream`, `PrefabStreams`, `BinaryUpload`,
  `TopologyTestHarness`, ...), not even as a test double or decorator: Prefab may add abstract methods in a minor release.
  Implement only `@Implementable` types (`TenantContextProvider`, `OwnerContextProvider`, `AuditContextProvider`, `StreamProcessor`, ...).
- Do **not** add setters, `getX()` accessors or mutable fields. Records are immutable; accessors are `name()`.
- Do **not** add `@SuppressWarnings("prefab.handwritten")` or `-- prefab:manual` to make a warning go away.
  Prefab reports hand-written controllers, entities, repositories and migrations that duplicate an aggregate at
  compile time; those opt-outs are for human decisions.
- Do **not** silence a Prefab compiler error by deleting the annotation. Read the message and fix the cause.
- Do **not** assume an endpoint is public in a local run; security remains enabled and local credentials/profile are
  application-specific. Never enable a permissive local setup in production.

## When Prefab can't express it

Try these in order and stop at the first that works:

1. **Annotation attributes** on the existing annotation (`exposure`, `frontends`, `security`, `sorted`); use
   `@RestEndpoint` for REST-specific method and path overrides.
2. **`@RepositoryMixin`**: custom queries, SQL, joins, aggregations.
3. **Domain logic in the record's methods** and **events** for side effects. Put business rules there, not
   in a controller.
4. **A documented hook**: `AuditContextProvider`, `TenantContextProvider`, `HttpSecurityCustomizer` bean,
   `EventRegistryCustomizer`, a `@Component` with an `@EventHandler` method for side effects (email,
   external calls), an `ObservationHandler` bean or a Micrometer registry for metrics and traces (generated
   operations and event consumers are observed already; do not wrap them yourself).
5. **Generated test client** missing a call: place your own `{Aggregate}Client` under `src/test/java` or use
   `MockMvc`.

**Stop and escalate** (say so in your answer, or hand the task to a stronger model or a human) when:

- the requirement needs a custom `PrefabPlugin`, or taking over a generated class by copying it into
  `src/main/java` (the whole-class override; you then maintain it by hand);
- you would have to change the shape of generated controllers or services, or the identity or version fields;
- the build fails with an internal Prefab error (not a clear diagnostic) or the same error survives two
  attempts at a fix;
- you are tempted to hand-write a controller, an entity or a migration.

A clearly reported limitation beats a workaround that breaks on the next build.

## Where to read more

Read only what the task needs. First choose one recipe from `docs/prefab/recipes/index.md`; do not load the whole
recipe set. Each recipe links to a complete example source under `docs/prefab/sources/` that is compiled or exercised
by the Prefab build. For reference details, see `docs/prefab/`:

- `recipes/index.md`: intent lookup; open only the matching task recipe
- `annotation-reference.md`: every annotation, its attributes and rules (look up one section, don't read it all)
- `feature-guides.md`: events, handlers, Avro, audit, tenancy, files, mixins, testing, security
- `generated-artefacts.md`: what gets generated, and the test client
- `database-migrations.md`: migration lifecycle and manual `V{n}__*.sql`
- `extension-points.md`: plugins, providers, whole-class override
- `configuration.md`, `modules.md`, `troubleshooting.md`: properties, which modules to add, common errors
