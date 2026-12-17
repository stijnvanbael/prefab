# Configuration Reference

**Part of the [Prefab Developer Guide](developer-guide.md)**

---

## Application Properties

| Property                                | Default | Description                                                    |
|-----------------------------------------|---------|----------------------------------------------------------------|
| `prefab.configuration.warn-unknown`      | `true`  | `prefab-core`: logs one warning at startup that lists the `prefab.*` properties that no Prefab module on the class path reads, each with the closest known property ("did you mean …?") or, for a renamed property, its replacement. Set `false` to switch the check off ([unknown properties](#unknown-properties-and-ide-support)) |
| `prefab.lineage.enabled`                | `false` | Enables [message lineage](feature-guides.md#message-lineage) for requests and events |
| `prefab.logging.context.enabled`        | `true`  | Puts the aggregate, operation, event type and topic of a generated service operation or event consumer in the logging MDC for the duration of the call ([logging context](feature-guides.md#logging-context)); `false` leaves the MDC alone |
| `prefab.logging.context.aggregate-id`   | `false` | Also puts the ID of the aggregate that an operation targets in the MDC (`prefab.aggregateId`). Off because an ID can be personal data |
| `prefab.logging.context.tenant`         | `false` | Also puts the tenant that the `TenantContextProvider` resolves in the MDC (`prefab.tenant`). Off because a tenant ID can be personal data |
| `prefab.dlt.topic.name`                 | `<spring.application.name>.dlt` | Dead-letter topic (queue on SNS/SQS) for all event handlers; `@EventHandlerConfig(deadLetterTopic = ...)` overrides it per handler. Read by Kafka, Pub/Sub and SNS/SQS alike |
| `prefab.dlt.retries.limit`              | `5`     | Default max retries before dead-lettering                      |
| `prefab.dlt.retries.minimum-backoff-ms` | `1000`  | Default minimum retry backoff (ms)                             |
| `prefab.dlt.retries.maximum-backoff-ms` | `30000` | Default maximum retry backoff (ms)                             |
| `prefab.dlt.retries.backoff-multiplier` | `1.5`   | Default exponential backoff multiplier                         |
| `prefab.dlt.non-retryable-exceptions`   | —       | Kafka: comma-separated fully qualified exception class names that are dead-lettered without retries, in addition to the built-in ones (`$` for nested classes). An unknown class fails the startup |
| `prefab.kafka.max-payload-size`         | `1MB`   | `prefab-kafka`: largest record value that a consumer decodes (`512KB`, `2MB`). A larger record is rejected before it is decoded, and dead-lettered without retries. Must be positive ([event payload limits](#event-payload-limits)) |
| `prefab.pubsub.max-payload-size`        | `10MB`  | `prefab-pubsub`: largest message data that a subscriber decodes. A larger message is negatively acknowledged without retries, so Pub/Sub dead-letters it after its delivery attempts. Must be positive ([event payload limits](#event-payload-limits)) |
| `prefab.sns-sqs.max-payload-size`       | `1MB`   | `prefab-sns-sqs`: largest SQS message body, SNS envelope included, that a subscriber reads. A larger message stays on the queue without retries, so SQS dead-letters it after its receive attempts. Must be positive ([event payload limits](#event-payload-limits)) |
| `prefab.list.max-page-size`             | `spring.data.web.pageable.max-page-size`, `2000` | Largest page size of a generated list (`getList` of an aggregate or view, for every frontend). A larger request gets a page of this size, an unpaged request gets the first page of this size; REST clients meet the same limit as before. Must be at least 1 ([list rules](annotation-reference.md#getlist)) |
| `prefab.input.max-search-length`         | `256`   | Largest number of characters of a search, filter or autocomplete text in a generated service, for every frontend. A longer text answers `400 Bad Request` (`BadRequestException`). Covers every text parameter of `@GetList` (full-text, type-ahead and filters on text or reference fields) and the `query` of `@Autocomplete`. Must be at least 1 ([request limits](#request-limits)) |
| `prefab.rate-limit.enabled`             | `false` | `prefab-rest`: `true` limits the requests per client to the REST endpoints of the application. A client is the authenticated principal, or the remote address of an anonymous request. Off by default in 1.x, planned to be on in 2.0 ([request limits](#request-limits)) |
| `prefab.rate-limit.capacity`            | `100`   | `prefab-rest`: the burst size of a client, and the requests it may make per refill period. Must be at least 1 |
| `prefab.rate-limit.refill-period`       | `1m`    | `prefab-rest`: the time in which an empty bucket fills up again (`30s`, `1m`, `PT1M`). Must be positive |
| `prefab.request.max-body-size`          | `10MB`  | `prefab-rest`: largest request body, other than multipart, that the application reads (`512KB`, `10MB`). A larger `Content-Length` answers `413 Content Too Large`. Spring has no limit for a JSON body. Must be positive ([request limits](#request-limits)) |
| `prefab.full-text.language`             | language of the generated indexes (`simple`) | Optional override of the language of full-text queries. Without it the queries use the language of the generated indexes, which is set once with the annotation processor option `-Aprefab.fullText.language` ([compiler options](#annotation-processor-options)); a value that differs from it logs a startup warning on PostgreSQL, because the queries then do not use the indexes. The name of a built-in PostgreSQL text search configuration (`english`, `french`, …) |
| `prefab.streams.processing-guarantee`   | `at_least_once` | Kafka Streams: `at_least_once` or `exactly_once_v2` ([exactly-once processing](feature-guides.md#exactly-once-processing-and-event-deduplication)) |
| `spring.kafka.streams.properties[processing.exception.handler.global.enabled]` | `true` | Use Kafka Streams' configured processing exception handler for global stores, matching the Kafka Streams 5.0 default. Set to `false` to retain the Kafka Streams 4.x behavior. |
| `prefab.streams.tracing.enabled`        | `false` | Prefab Streams: carry message and correlation IDs through topologies (all streams backends) |
| `prefab.streams.tracing.max-correlation-ids` | `100` | Prefab Streams: maximum number of correlation IDs kept per message |
| `prefab.streams.inbox-retention`        | `7d`    | Prefab Streams on Pub/Sub and SNS/SQS: how long processed message IDs are remembered for deduplication |
| `prefab.streams.state.initialize-schema` | `always` | Prefab Streams on Postgres and MongoDB: `always` creates the state tables or collections on start, `never` leaves them to the application |
| `prefab.streams.sns-sqs.visibility-timeout` | `2m` | Prefab Streams on SNS/SQS: visibility timeout of the source queues; between 1 second and 12 hours |
| `prefab.security.require-authentication` | `false` | `prefab-rest`: `true` fails the startup when the application has REST endpoints and no `SecurityFilterChain`; `false` only logs a warning. Strict mode is the default in 2.0 ([security guide](feature-guides.md#719-security-and-api-documentation)) |
| `prefab.security.public-api`            | `false` | `prefab-rest`: `true` declares that the endpoints are anonymously reachable on purpose or secured outside the application, and silences the warning and the strict-mode failure |
| `prefab.security.require-audience`      | `false` | `prefab-security`: `true` fails the startup when the JWT resource server uses Spring Boot's decoder and `spring.security.oauth2.resourceserver.jwt.audiences` is empty; `false` only logs a warning. Strict mode is the default in 2.0 ([security guide](feature-guides.md#719-security-and-api-documentation)) |
| `prefab.security.public-docs`           | `false` | `prefab-security`: `true` serves the OpenAPI document, Swagger UI and AsyncAPI document without authentication, for a local or development profile only; `false` requires authentication for them ([security guide](feature-guides.md#719-security-and-api-documentation)) |
| `prefab.security.cors.allowed-origins`  | none | `prefab-security`: comma-separated origins (for example `https://app.example.com`) that may call the API and the Thymeleaf pages from a browser. Without one, every cross-origin request and preflight answers `403`; same-origin requests are unaffected. A wildcard `*` is allowed only without credentials ([security guide](feature-guides.md#719-security-and-api-documentation)) |
| `prefab.security.cors.allowed-methods`  | `GET,HEAD,POST,PUT,PATCH,DELETE` | `prefab-security`: HTTP methods that an allowed origin may use; list only what the browser application needs |
| `prefab.security.cors.allowed-headers`  | `Authorization,Content-Type,Accept` | `prefab-security`: request headers that an allowed origin may send |
| `prefab.security.cors.exposed-headers`  | none | `prefab-security`: response headers that a script of an allowed origin may read, for example `Location` |
| `prefab.security.cors.allow-credentials` | `false` | `prefab-security`: `true` lets an allowed origin send cookies; it cannot be combined with the wildcard origin, and the startup fails when it is |
| `prefab.security.cors.max-age`          | `1h` | `prefab-security`: how long a browser may cache a preflight answer |
| `prefab.security.events.enabled`        | `true`  | `prefab-core`: `false` stops recording rejected requests and MCP tool calls as security events (log and counter) ([security events](feature-guides.md#719-security-and-api-documentation)) |
| `prefab.security.events.pseudonym-key`  | random per start | `prefab-core`: secret of the keyed hash that turns the principal of a security event into a pseudonym. Without it the key is generated at startup, so pseudonyms change on restart and differ between instances; set it from a secret to follow a principal across both. Never commit it |
| `prefab.security.owner.bypass-authorities` | none | `prefab-security`: comma-separated authorities (for example `ROLE_ADMIN`) that see the records of every owner of an `@Owner` aggregate, in addition to `@Owner(bypassAuthorities)`; anyone else only sees their own records ([feature guide](feature-guides.md#owner-scoped-records)) |
| `prefab.openapi.title`                  | `API Documentation` | `prefab-openapi`: title of the generated OpenAPI document |
| `prefab.openapi.description`            | empty   | `prefab-openapi`: description of the generated OpenAPI document |
| `prefab.openapi.version`                | `1.0.0` | `prefab-openapi`: API version of the generated OpenAPI document |
| `prefab.flyway.auto-clean-on-mismatch`  | `true` for a Prefab test container, else `false` | `prefab-test`: `true` drops the schema and migrates again when the last applied migration changed; without a value it is on only for a database that `prefab-test` started ([test defaults](#test-defaults), [database migrations](database-migrations.md)) |
| `prefab.mock-schema-registry.enabled`   | `false` | Kafka with Avro, tests only: use Confluent's in-memory schema registry; set it as `spring.kafka.properties.prefab.mock-schema-registry.enabled` ([Kafka configuration](#kafka-configuration)) |
| `prefab.test.containers`                | `false` | `prefab-test`: run `@IntegrationTest` on Testcontainers instead of in memory ([test infrastructure mode](#test-infrastructure-mode)) |
| `prefab.test.<postgres,mongodb,kafka,localstack,pubsub,schema-registry>.container-name`, `prefab.test.kafka.network-name`, `prefab.test.schema-registry.enabled` | — | `prefab-test`: names of the test containers and the Kafka network; the schema registry is on by default when Avro and Kafka are present ([test container configuration](#test-container-configuration)) |
| `prefab.streams.test.backend`           | —       | System property (`-Dprefab.streams.test.backend=in-process`): backend a `TopologyTestExtension` uses when several are on the classpath |
| `prefab.thymeleaf.title`                | `Application` | Thymeleaf frontend: the name in the header, a link to the landing page |
| `prefab.thymeleaf.home-path`            | `/ui`   | Thymeleaf frontend: the landing page and the first breadcrumb  |
| `prefab.thymeleaf.theme`                | `default` | Thymeleaf frontend: id of the theme; unknown or duplicate ids fail the startup ([themes](feature-guides.md#themes)) |
| `prefab.thymeleaf.stylesheets`          | —       | Thymeleaf frontend: paths of the application's own stylesheets (`/css/brand.css`), linked after the theme's |
| `prefab.thymeleaf.landing`              | `true`  | Thymeleaf frontend: serve the landing page; `false` to map an own page at `home-path` |
| `prefab.thymeleaf.navigation.groups`    | —       | Thymeleaf frontend: headings of the navigation in order; others follow alphabetically |
| `prefab.thymeleaf.navigation.items.<key>.{group,order,label,hidden}` | — | Thymeleaf frontend: group, position (default 100), link text or visibility of one entry; `<key>` is the last segment of its path (`products`) or the key of a `NavigationEntry` |
| `management.endpoints.web.exposure.include` | `health,info` | Exposes baseline actuator web endpoints for generated applications |
| `management.endpoint.health.probes.enabled` | `true` | Enables liveness/readiness health probes |

The `prefab.dlt.*` properties have one name on every messaging platform, with or without `@EventHandlerConfig`.
Listing every `prefab.*` property that a runtime artifact reads is a rule: `ConfigurationReferenceTest` fails when one
is missing from this page.

Prefab includes Spring Boot Actuator by default through `prefab-core`.
If you need to expose more or fewer endpoints, override these with your own application properties.

With `prefab-security`, only the Actuator `health` endpoint (and its probe groups, `/actuator/health/**`) is reachable
without authentication, so that a load balancer or orchestrator can probe the application; every other Actuator
endpoint, the OpenAPI document, Swagger UI and the AsyncAPI document require authentication. Keep
`management.endpoint.health.show-details` and `show-components` at `never` (the Spring Boot default) or
`when-authorized`: with `always`, anyone can read the details of the health checks, and `prefab-security` logs a
warning. To read the API documentation without a token while developing, set `prefab.security.public-docs=true` in a
profile file such as `application-local.yml`, never in `application.yml`. Rules added with an `HttpSecurityCustomizer`
take precedence over these defaults.

Both `prefab-security` chains send `Content-Security-Policy`, `Referrer-Policy`, `Permissions-Policy` (camera, microphone,
geolocation, payment and other powerful features disabled) and `Strict-Transport-Security` (one year, including
subdomains). Spring Security writes `Strict-Transport-Security` only on requests that the server sees as secure, so
behind a TLS-terminating proxy or load balancer set `server.forward-headers-strategy=framework` (or `native` when the
server handles the headers itself) and let the proxy send `X-Forwarded-Proto: https` and `X-Forwarded-Host`; otherwise the
header is missing, and a same-origin request can look cross-origin and be rejected. Cross-origin requests are rejected
unless `prefab.security.cors.*` lists the origin; an application `CorsConfigurationSource` bean replaces these properties,
and an `HttpSecurityCustomizer` that calls `http.cors(...)` takes full control.

With `prefab-thymeleaf`, the session cookie is `Secure`, `HttpOnly` and `SameSite=Lax` unless you set
`server.servlet.session.cookie.secure`, `.http-only` or `.same-site` yourself. A browser drops a `Secure` cookie on plain
HTTP (except on `localhost`), so a local setup without TLS on another host name needs
`server.servlet.session.cookie.secure=false` in `application-local.yml`.

On Pub/Sub and SNS/SQS, a message whose retries are exhausted is logged at error level and handed back to the broker
(nack on Pub/Sub; on SQS the message stays on the queue until its visibility timeout expires). The broker then
redelivers it or moves it to the dead-letter topic or queue. Nothing is thrown on the subscriber thread, so such a
failure never surfaces as an uncaught exception in an unrelated thread or test. The Pub/Sub emulator does not
dead-letter: an event that can never succeed is redelivered for as long as the context runs.

---

### Unknown properties and IDE support

Every Prefab runtime artifact publishes Spring Boot configuration metadata (`META-INF/spring-configuration-metadata.json`
and `META-INF/additional-spring-configuration-metadata.json`) with a description and the default of each property in the
table above, so that an IDE offers completion and documentation for the `prefab.*` keys. A property that Prefab renamed is
declared as deprecated with its replacement, so that the IDE and `spring-boot-properties-migrator` report it.

Spring ignores a property that nothing binds, so a typo in a key silently does nothing. At startup Prefab compares the
`prefab.*` properties of the application with this metadata and logs one warning that lists the unknown ones:

```
These prefab.* properties are not read by any Prefab module on the class path, so they have no effect:
  prefab.dlt.retries.limitt (did you mean prefab.dlt.retries.limit?)
  prefab.dlt.retries.initial-interval-ms (renamed: use prefab.dlt.retries.minimum-backoff-ms)
Fix the key, or set prefab.configuration.warn-unknown=false to switch this check off.
```

Only the modules on the class path count, so a `prefab.kafka.*` key in an application without `prefab-kafka` is
listed too. Environment variables are not checked. An application that defines its own `prefab.*` keys avoids the
warning by declaring them in its own configuration metadata (`@ConfigurationProperties` with the configuration
processor, or `META-INF/additional-spring-configuration-metadata.json`), or by setting
`prefab.configuration.warn-unknown=false`. `ConfigurationReferenceTest` keeps the metadata and this page in line.

### Error bodies

Error responses carry the code and message of Prefab and domain exceptions (`NotFoundException`, `ConflictException`,
`BadRequestException`, an application exception annotated with `@ResponseStatus`, or a message configured under
`error.handling.messages`). The message of any other exception, such as a database, framework or library exception, is
logged and not returned: the client gets the status and its standard reason phrase (`Internal Server Error`), with the
code `INTERNAL_ERROR` for a `5xx`. A constraint violation answers with the property names and violation messages, not
the internal path of the validated method. Replace the behaviour of the unexpected-exception fallback by defining your own
`FallbackApiExceptionHandler` bean.

### Event payload limits

Event consumers treat the payload as untrusted: a compromised producer, or a topic that more parties can write to than
intended, can send oversized or malicious messages. Prefab applies these rules on Kafka, Pub/Sub and SNS/SQS alike:

| Rule | What Prefab does |
|---|---|
| Size | The raw payload is measured before anything is parsed. Above `prefab.kafka.max-payload-size`, `prefab.pubsub.max-payload-size` or `prefab.sns-sqs.max-payload-size` the message is rejected with a `PayloadTooLargeException` and never decoded. The defaults equal the largest message of each platform (Kafka's default broker limit of 1 MB, 10 MB for Pub/Sub, 1 MB for SQS), so they only change behaviour for an application whose Kafka brokers accept larger records. Lower them to the largest event you expect |
| Types (JSON) | Event mappers never enable default typing. A payload only instantiates the event type of its topic, or a subtype that the event hierarchy declares (`@JsonSubTypes`, and the sealed hierarchy registered for the topic). A discriminator that names an undeclared type or any other class is rejected before the class is instantiated |
| Schema (Avro) | A record is resolved to the reader schema registered for the event type, whatever schema the producer wrote it with; a record whose schema names no registered event type is ignored as an unknown event type |
| Dead letters | A rejected message is dead-lettered without retries: Kafka sends the record to the dead-letter topic at once; Pub/Sub and SQS hand it back to the broker, which dead-letters it after the delivery or receive attempts of its policy (`prefab.dlt.*`) |
| Logging | Logs name the topic or queue, the message ID or offset and the type of the failure. The payload, key and the messages of decoding exceptions, which can quote the payload, are never logged: they can contain personal data. The dead-letter message keeps the original payload |

On SNS/SQS the limit applies to the SQS message body, which includes the SNS notification envelope and its attributes.
`prefab-test` applies the same limits to the in-memory bus, so a test sees the behaviour of production.

### Request limits

Prefab bounds what one client can ask of a generated application. Which limit applies depends on what is limited:

| What | Limit | Default | Answer when exceeded |
|---|---|---|---|
| Requests per client | `prefab.rate-limit.enabled`, `capacity`, `refill-period` | off; with `enabled=true` 100 per minute | `429 Too Many Requests` with `Retry-After` (seconds) |
| Search, filter and autocomplete text | `prefab.input.max-search-length` | 256 characters | `400 Bad Request` |
| Page size of a list | `prefab.list.max-page-size` | `2000` | the page is cut back to the maximum |
| Body of a request (JSON and other non-multipart) | `prefab.request.max-body-size` | 10 MB | `413 Content Too Large` (`400` for a body without `Content-Length` that grows past the limit) |
| One uploaded file | `spring.servlet.multipart.max-file-size` | 1 MB (Spring Boot) | `413` |
| A whole multipart request | `spring.servlet.multipart.max-request-size` | 10 MB (Spring Boot) | `413` |
| A form post | `server.tomcat.max-http-form-post-size` | 2 MB (Tomcat) | the form is not parsed |
| Request headers | `server.max-http-request-header-size` | 8 KB (Spring Boot) | `431` |
| Size of one `@Binary` field | `@FileSize` on the field | none | `400` (validation) |

The first four rows are Prefab's: Spring has no equivalent, or none that every frontend shares. The rest is Spring's, listed so
that the limits of an application are in one place; raise `spring.servlet.multipart.*` before you accept larger uploads.
Jackson's own limits stay in force for JSON: strings up to 20 million characters and nesting up to 500 levels.

**Rate limit.** With `prefab.rate-limit.enabled=true`, every request to a REST controller of the application (generated or
hand-written; not Actuator, OpenAPI or error endpoints) takes one token from the bucket of its client. A bucket holds
`capacity` tokens and gets `capacity` tokens back per `refill-period`, so a client can burst and then sustain
`capacity / refill-period`. The client is the authenticated principal (`user:<name>`) or, for an anonymous request, the
remote address (`ip:<address>`). The limit applies after the security filter chain, so it counts requests that reached
an endpoint: a request that fails authentication never gets there, and brute-force protection of a login or token
endpoint belongs in the identity provider or a gateway. Behind a proxy or load balancer set
`server.forward-headers-strategy` so that the remote address is the address of the client.

The default limiter counts in the memory of one instance (`InMemoryRateLimiter`): with N instances a client may make N times
the capacity. To share the count, register a `RateLimiter` bean (for example one backed by Bucket4j and Redis), which
replaces the in-memory limiter; `prefab.rate-limit.capacity` and `refill-period` are then yours to read. The limiter is
off by default because a default that rejects legitimate traffic breaks a running application; 2.0 turns it on (decision-030).

## Annotation Processor Options

These are Java annotation-processor options, not application properties: they change the code Prefab generates.
Pass them as `-A<option>=<value>` compiler arguments.

| Option | Default | Description |
|--------|---------|-------------|
| `prefab.builder.setterPrefix` | empty | Prefix of the setters of generated builders: `with` produces `withName(...)` instead of `name(...)` ([copying generated records](generated-artefacts.md#copying-generated-records)) |
| `prefab.diagnostics.stacktrace` | `false` | `true` appends the full stack trace of an unexpected internal processor failure to its diagnostic ([compiler diagnostics](extension-points.md#88-compiler-diagnostics-and-failure-handling)) |
| `prefab.events.baselineDir` | `src/main/resources` | Directory that holds the event contract baselines, instead of `prefab/event-baseline/` on the resources ([compatibility and baselines](annotation-reference.md#compatibility-and-baselines)) |
| `prefab.events.compatibility` | `BACKWARD` | Compatibility mode of every `@Event` that does not set one: `BACKWARD`, `FORWARD`, `FULL` or `NONE` ([compatibility and baselines](annotation-reference.md#compatibility-and-baselines)) |
| `prefab.events.format` | `JsonFormat` | Fully qualified class name of the serialization format of every `@Event` in the module that does not set one ([event formats](annotation-reference.md#event)) |
| `prefab.frontend.<id>.default` | `all` (built-in frontends) | Default policy of a frontend (`rest`, `mcp`, `graphql`, `thymeleaf` or a third-party id): `all` exposes every public operation, `explicit` only the operations that select it ([frontend selection](annotation-reference.md#frontend-selection)) |
| `prefab.fullText.language` | `simple` | Default language of full-text `@Filter`s: the language of the generated PostgreSQL index and, through `META-INF/prefab/full-text.properties`, of the queries at runtime, so it is the only setting needed; the application property `prefab.full-text.language` only overrides the queries ([`@Filter`](annotation-reference.md#filter)) |
| `prefab.handwritten.severity` | per check | `error` or `warning` reports every finding of the hand-written code checks with that severity ([hand-written code checks](generated-artefacts.md#613-hand-written-code-checks)) |
| `prefab.testSources.dir` | `prefab-test-sources` in the build directory | Directory that receives the generated test sources (test clients, assertions, conformance tests), absolute or relative to the module directory. The build directory is the parent of the class output (`target`, or the `project.build.directory` of a Maven build) ([test source directory](generated-artefacts.md#test-source-directory)) |
| `prefab.timings.enabled` | `false` | `true` reports, as one compiler note at the end of the compilation, the time the processor spent per round, phase and plugin and on its slowest aggregates; `false` costs nothing ([slow compilation](troubleshooting.md#slow-compilation-where-does-the-time-go)) |
| `prefab.validation.inheritFieldConstraints` | `true` | `false` stops `@Create` and `@Update` parameters from inheriting the Jakarta constraints and `@Decimal` of the field of the same name ([inherited field constraints](annotation-reference.md#inherited-field-constraints)) |
| `prefab.observations.enabled` | on when Micrometer's `ObservationRegistry` is on the compile classpath | Generates Micrometer observations around aggregate service operations and event-consumer invocations; `false` turns them off (below) |
| `prefab.plugin.<id>.enabled` | `true` | `false` turns a processor plugin off for the whole project; `@Generate` on an aggregate overrides it ([`@Generate`](annotation-reference.md#generate)) |

Listing every option the annotation processor supports is a rule: `ProcessorOptionsReferenceTest` fails when one is
missing from this table.

Observations are on by default: `prefab-core` brings `micrometer-observation`, so a Spring Boot application gets
them without any setup. Without a handler or a meter registry an observation records nothing and costs next to
nothing; Prefab ships no registry. To see the observations, add one that you already use, such as
`micrometer-registry-prometheus` or a tracing bridge, or an `ObservationHandler` bean.

Turn them off in the application's compiler configuration:

```xml
<plugin>
    <artifactId>maven-compiler-plugin</artifactId>
    <configuration>
        <compilerArgs>
            <arg>-Aprefab.observations.enabled=false</arg>
        </compilerArgs>
    </configuration>
</plugin>
```

The option has three states: absent (on when `io.micrometer.observation.ObservationRegistry` is on the compile
classpath, off otherwise), `true` (always on) and `false` (always off). Generated code uses Spring Boot's
`ObservationRegistry`; `prefab-core` registers an empty one when the application has none (an application without
Actuator). Spring's regular `ObservationHandler` and `ObservationFilter` beans are applied without a Prefab-specific
SPI. Observation names and tags are listed in the [extension-point guide](extension-points.md#89-generated-operation-observations).
The [logging context](feature-guides.md#logging-context) is carried by these observations, so it needs them too.
With the option off, generated sources do not reference Micrometer's observation API. A generated service takes the
`ObservationRegistry` as a constructor argument when observations are on, so a test that builds one by hand passes
`ObservationRegistry.NOOP`.

---

## Kafka Configuration

Prefab uses standard Spring Kafka properties (`spring.kafka.*`). The `KafkaConfiguration` class provides
`DynamicSerializer` and `DynamicDeserializer`, which look up the `SerializationFormat` of each topic in the
`EventRegistry` and delegate the payload to it.

When any Kafka topic is registered with `@Event(format = AvroFormat.class)`, a real
schema registry URL is required at startup. Configure `schema.registry.url` through the standard Spring
Kafka property path that matches your client:

- `spring.kafka.properties.schema.registry.url`
- `spring.kafka.producer.properties.schema.registry.url`
- `spring.kafka.consumer.properties.schema.registry.url`
- `spring.kafka.streams.properties.schema.registry.url`

If AVRO is used on Kafka and no schema registry URL is configured, Prefab now fails fast at startup with
an error that names the missing property and the affected topic registrations instead of silently using
Confluent's in-memory mock registry.

For tests only, you may explicitly opt into the in-memory mock registry by setting
`spring.kafka.properties.prefab.mock-schema-registry.enabled=true` (or the producer/consumer/streams-scoped
equivalent). Prefab's Kafka schema-registry testcontainer support remains the preferred path because it
automatically provides a real `schema.registry.url`.

### External Confluent serializers and Kafka Streams serdes

Libraries configuring a Confluent serde should use the stable
`be.appify.prefab.avro.format.SchemaRegistrySupport` API from
`be.appify.prefab:prefab-avro:1.0.0-SNAPSHOT`. This version uses
`io.confluent:kafka-streams-avro-serde:8.4.1`; align the library's dependency with Prefab's managed version.
Use a rebuilt snapshot containing `resolve`; older `1.0.0-SNAPSHOT` builds do not expose this API.
No `prefab-avro-processor` dependency is needed just to resolve settings.

```java
var settings = SchemaRegistrySupport.resolve(
        kafkaProperties.getProperties(), KafkaConfigBuilder.of(kafkaProperties).streams().build());
var serde = new GenericAvroSerde();
serde.configure(settings, false); // true for an Avro key
```

Imports: `be.appify.prefab.avro.format.SchemaRegistrySupport`,
`io.confluent.kafka.streams.serdes.avro.GenericAvroSerde` and Spring Boot's
`org.springframework.boot.kafka.autoconfigure.KafkaConfigBuilder`. `kafkaProperties` is Spring Boot's
`org.springframework.boot.kafka.autoconfigure.KafkaProperties`; its `buildStreamsProperties()` is deprecated for
removal, so build the client configuration with `KafkaConfigBuilder`. Use `getStreams().getProperties()` instead of
`KafkaConfigBuilder.of(kafkaProperties).streams().build()` when only custom serde options are needed. Producer and consumer clients use their
respective maps. `resolve(clientProperties)` accepts an already merged configuration.

The resolver and Prefab's `AvroFormat` share this precedence contract:

| Situation | Effective settings |
|---|---|
| Normal operation | Scoped settings override common settings, including an explicit `schema.registry.url`; unrelated options such as subject naming, authentication, `normalize.schemas` and `auto.register.schemas` are preserved. Explicit `mock://…` URLs are also preserved without Prefab mock opt-in. |
| Mock opt-in | Boolean `true` or case-insensitive string `"true"` for `prefab.mock-schema-registry.enabled` in **either** input wins over every URL (real or mock) and a scoped false flag. The result uses `mock://schema-url` and an enabled mock flag. |
| In-memory test mode | `prefab-test` applies the canonical mock URL and enabled flag to shared, producer, consumer and Streams maps after property binding, before dependent serde beans are created. An application-testdriver URL such as `mock://mocked` is intentionally replaced, not retained as another registry scope. No application registry URL is required. |
| Missing configuration | Without mock opt-in, an absent or blank effective URL throws `PrefabConfigurationException` with configuration guidance. A blank scoped override does not fall back to a common URL. |

Resolution returns an independent mutable map and never changes either input or the shared `KafkaProperties`.
In-memory auto-configuration deliberately normalizes `KafkaProperties`; this is separate from resolution.
Pass the common map as the first argument when resolving scoped settings so a common mock opt-in cannot be lost
during a client-specific merge. Configure both sides with these effective settings: Confluent's mock registry is
JVM-local and scope-based, and using another mock URL prevents Prefab and external serdes from exchanging schema IDs.
Close externally owned serdes when no longer needed.

By default, Prefab sets `auto.offset.reset=earliest` for production consumers when no explicit value is provided.

In test mode, generated Kafka listeners (those backing `@EventHandler` methods) default to `latest`
via the `testLatestOffsetResetCustomizer` bean provided by `KafkaTestAutoConfiguration`. This prevents
listeners from replaying historical events on each test run. The test infrastructure consumer
(`testConsumerFactory` — used by `@TestEventConsumer`) retains `earliest` so it reliably catches
any event published during a test, regardless of partition-assignment timing.

You can override the global consumer setting with `spring.kafka.consumer.auto-offset-reset`.
For generated Kafka listeners, `@EventHandlerConfig(autoOffsetReset = "...")` applies a
listener-level `@KafkaListener(properties = "auto.offset.reset=...")` override that takes precedence.

---

## Pub/Sub Configuration

Configure via `spring.cloud.gcp.pubsub.*` (standard Spring Cloud GCP properties). Prefab's
`PubSubConfiguration` auto-configures subscription and publishing beans.

### Subscription names

Generated subscribers create one subscription per topic, named
`{application}-{handler-class}-on-{event-type}-{topic}`, with the application name as `spring.application.name`, the
class names in kebab case and the topic as is, e.g. `shop-user-exporter-on-user-created-user` for `UserExporter`
handling `UserCreated` from topic `user` in application `shop`. A Pub/Sub subscription is bound to a single topic,
so the topic is part of the name. This also holds for topics that are `${...}` placeholders or `#{...}`
SpEL expressions resolving to several topics: every resolved topic gets its own subscription. The application name
keeps two services in one GCP project from sharing a subscription: without it they would be competing consumers
and each would see only part of the messages. Generic events (`@Event(typeArguments = ...)`) use
`{application}-prefab-{digest}`, a deterministic SHA-256 digest of handler, event type and topic.

The naming rule is the same on every platform, as far as the broker allows it:

| Platform | Name |
|----------|------|
| Kafka consumer group | `{application}.{handler}-on-{event}` |
| Pub/Sub subscription | `{application}-{handler}-on-{event}-{topic}` |
| SNS/SQS queue | `{application}-{handler}-on-{event}` |

SQS does not allow a dot in a queue name, so the application is separated by a hyphen there and on Pub/Sub. A Pub/Sub
subscription or SQS queue name is at most 80 characters (the SQS limit, applied to both): when
`{application}-{name}` is longer, the name becomes `prefab-{digest}` of the application and the name.

### Message processing

A received message is processed on the subscription's executor. On consumer success it is acknowledged once; on
failure the retry policy is applied, then the message is negatively acknowledged for redelivery and, after the
configured attempts, dead-lettering (see retry/dead-letter properties above). Nothing is rethrown on the subscriber
thread and a poison message can neither terminate nor starve the subscriber; a consumer is never re-invoked after it
has succeeded. Missing projections keep this fail-and-retry behavior — they are not silently dropped.

### Test isolation

On real Pub/Sub infrastructure (`prefab.test.containers=true`), `prefab-test`'s `PubSubTestExecutionListener`
runs before persistence cleanup before every test: it stops delivery, lets in-flight messages settle, discards any
unprocessed backlog, and recreates every subscription empty and re-subscribed. Events from earlier tests cannot leak
into later ones once their targets have been removed; production retry and dead-letter policy is unchanged. No-op in
in-memory mode. (`PubSubTestCleaner.resetSubscriptions()` in `prefab-test` performs the reset.)

On real SNS/SQS infrastructure (LocalStack), `SnsTestExecutionListener` does the same before persistence cleanup:
it interrupts any handler that is retrying a message, waits until it is done and purges each subscribed queue.
Polling is never stopped, because cancelling a pending long poll does not cancel it on the broker and the abandoned
request would still swallow the next message. Queues and their topic subscriptions are kept, and production retry,
redelivery and dead-letter behavior is unchanged. (`SnsTestCleaner.resetSubscriptions()` in `prefab-test` performs the reset.)

**Migrating from 0.13.x and earlier:** subscriptions used to be named `{handler-class}-on-{event-type}-{topic}`,
without the application name. After upgrading, the new subscriptions are created on startup and only receive
messages published after they exist. Follow the same steps as below (run both versions, drain, delete the old
subscriptions), and for SNS/SQS the same with the old `{handler-class}-on-{event-type}` queues. Not automated: broker resources.

**Migrating from 0.11.9 and earlier:** subscriptions used to be named `{handler-class}-on-{event-type}`,
without the topic. After upgrading, the new subscriptions are created on startup. They only receive messages
published after they exist; anything still unacknowledged on an old subscription stays there. To avoid losing
messages:

1. Start the new version alongside the old one, so both subscriptions receive messages for a while.
   Handlers must be idempotent, because messages published in that window are processed twice.
2. Stop the old version once its `{handler-class}-on-{event-type}` subscriptions are drained.
3. Delete the old subscriptions once they are empty.

---

## SNS/SQS Configuration

Configure via `spring.cloud.aws.*` (standard Spring Cloud AWS properties). Prefab's `SnsConfiguration`
auto-configures SNS publisher and SQS listener beans.

SNS topics and SQS queues only allow letters, digits, hyphens and underscores (plus the `.fifo` suffix of FIFO ones).
Event topics such as `shop.order` are therefore created as `shop-order`: Prefab replaces any other character with a
hyphen. The mapping is stable, so existing deployments keep their resources; it is logged once per name at `DEBUG`
only, because the dots come from Prefab's own naming convention. Producers, consumers and streams share this naming, so they agree on the resource.

With `prefab-streams-sns-sqs` and a `StreamStateRepository` (`prefab-streams-postgres` or `prefab-streams-mongodb`), the Streams DSL
runs on SNS/SQS. Its properties (`prefab.streams.sns-sqs.visibility-timeout`, `prefab.streams.inbox-retention`,
`prefab.streams.tracing.*`) are described in the
[feature guide](feature-guides.md#streams-on-snssqs-prefab-streams-sns-sqs).

---

## `@EnablePrefab`

Add to your main application class. Imports all Prefab core beans. No attributes.

`@EnablePrefab` imports `PrefabCoreConfiguration` (component scan for core beans). It is the single opt-in switch: every other Prefab configuration is a Spring Boot auto-configuration that only activates when `PrefabCoreConfiguration` is present, the relevant library is on the classpath and any required beans exist. This includes the test auto-configurations of `prefab-test`.

Auto-configurations (all gated on `PrefabCoreConfiguration`):
- `AuditConfiguration` – registers default `AuditContextProvider`
- `PrefabRegistryConfiguration` – `EventRegistry` populated from `EventRegistryCustomizer` beans
- `TenantConfiguration` – default no-op `TenantContextProvider`
- `OwnerConfiguration` – fallback `OwnerContextProvider` that resolves no owner; `prefab-security` registers one based on the Spring Security authentication
- `KafkaConfiguration` – Kafka serializer/deserializer (if Kafka is on classpath)
- `PubSubConfiguration` – Pub/Sub support (if GCP library is on classpath)
- `SnsConfiguration` – SNS/SQS support (if AWS library is on classpath)
- `PrefabJdbcConfiguration`, `PrefabMongoConfiguration`, `OpenApiAutoConfiguration`, `AsyncApiConfiguration`, `WebSecurityConfiguration`, `StreamsConfiguration`, `SnsSqsStreamsConfiguration` – activated by adding the matching module

---

## Test Infrastructure Mode

`prefab.test.containers` switches `@IntegrationTest`, including generated application conformance tests, between real
infrastructure (Testcontainers) and the in-memory backend.

| Property | Default | Description |
|----------|---------|-------------|
| `prefab.test.containers` | `false` | `true` starts Testcontainers; `false` (the default) runs in memory: drops the store and broker auto-configurations (DataSource, JDBC, Flyway, Data JDBC, MongoDB, Kafka, Pub/Sub, SNS/SQS and their Prefab counterparts) and registers a resource-less transaction manager. It also drops `StreamsConfiguration` (Kafka Streams) and runs Prefab Streams topologies on the in-process engine supplied by `prefab-test` over the in-memory bus (see [Feature Guides, 7.20](feature-guides.md#prefab-streams-in-memory)). |

In-memory is the default: without the property, `@IntegrationTest` needs no Docker. Set `prefab.test.containers: true` in `src/test/resources/application-test.yml` to run every test of a module on Testcontainers (the examples in this repository do this to keep real-infrastructure coverage).

Generated tests do not override the property. In a handwritten test, an explicit
`@TestPropertySource(properties = "prefab.test.containers=false")` takes precedence over module configuration (for
example, `application-test.yml`). `@IntegrationTest(containers = true)` takes precedence over both and uses a
separate cached application context; omitting the attribute or setting it to `false` defers to the property.
In memory mode a configured Kafka `schema.registry.url` is ignored in favour of the mock registry.
See [Feature Guides, 7.20](feature-guides.md#720-integration-tests-in-memory-or-containers).

## Test Defaults

`prefab-test` contributes these defaults to every test, so an application needs no `application-test.yml` lines for
them. Each is a low-precedence default: a value in `application.yml`, `application-test.yml`, a system property, an
environment variable or `@TestPropertySource` replaces it.

| Property | Default in tests | Applies |
|----------|------------------|---------|
| `prefab.dlt.retries.minimum-backoff-ms` | `10` | Always, so failing handlers and dead-letter tests do not wait a second per retry |
| `prefab.test.schema-registry.enabled` | `true` | When `prefab-avro` and `prefab-kafka` are on the classpath; the registry container starts only in containers mode |
| `spring.flyway.clean-disabled` | `false` | Only when the datasource is the PostgreSQL container that `prefab-test` started |
| `prefab.flyway.auto-clean-on-mismatch` | `true` | Only when the datasource is the PostgreSQL container that `prefab-test` started |

The Flyway defaults never apply to a datasource that Prefab did not start: with `prefab.test.containers=false`, or
when a test points at another database, `spring.flyway.clean-disabled` keeps its Flyway default (`true`) and a checksum
mismatch fails normally. Setting `prefab.flyway.auto-clean-on-mismatch=true` explicitly still enables the reset for any
database; set it to `false` to turn the reset off for the container too.

## Test Container Configuration

Prefab test infrastructure automatically provisions Docker containers for Postgres, Kafka, LocalStack (SNS/SQS), and Pub/Sub when running integration tests annotated with `@IntegrationTest`. By default, each container is assigned a stable, predictable Docker name and may be reused across test runs on the same machine.

### Container Names and Reuse

All testcontainers use a default Docker name pattern: **`<type>_<appName>`**, where `appName` is derived from `spring.application.name` with dots and dashes replaced by underscores. For example, with `spring.application.name=my-chat-app`, the Kafka container is named `kafka_my_chat_app`.

Kafka also uses a reusable Docker network with the same default naming pattern so repeated test runs attach to the same network instead of creating a fresh one each time.

| Container | Default name | Reuse | Notes |
|-----------|--------------|-------|-------|
| PostgreSQL | `postgres_<appName>` | ✅ | Programmatic `PostgreSQLContainer` bean with `.withReuse(true)` |
| Kafka | `kafka_<appName>` | ✅ | Configured with `.withReuse(true)` and a reusable named Docker network |
| Schema Registry | `schema_registry_<appName>` | ✅ | Enabled when `prefab.test.schema-registry.enabled=true`, which `prefab-test` sets by default when `prefab-avro` and `prefab-kafka` are on the classpath; off otherwise |
| LocalStack (SNS/SQS) | `localstack_<appName>` | ✅ | Configured with `.withReuse(true)` |
| Pub/Sub Emulator | `pubsub_<appName>_<random suffix>` | ❌ | **Reuse disabled** to prevent state corruption; every Spring context gets its own emulator, which is destroyed with the context |

Reuse across test runs needs `TESTCONTAINERS_REUSE_ENABLE=true` (or `testcontainers.reuse.enable=true` in
`~/.testcontainers.properties`). Sharing a container between the Spring contexts of **one** test run does not: the
Postgres, Kafka, Schema Registry, LocalStack and MongoDB containers are registered per container name in the JVM, so
every cached context gets the container that is already running. Such a shared container is not stopped when one
context is closed; Testcontainers' resource reaper removes it when the JVM ends (unless reuse is enabled).

Every shared container also carries the label `prefab.test.container-name=<name>`. Testcontainers decides whether it
can reuse a running container from a hash of its configuration, which ignores the Docker name. The label makes the name
part of that hash, so builds that configure different names (two projects, two worktrees or parallel CI jobs on one
Docker daemon) never reuse, or remove, each other's containers.

### Configuration Properties

Each container name can be customized via a `prefab.test.*` property. If not set, the default name is used.

| Property                               | Default | Description |
|----------------------------------------|---------|-------------|
| `prefab.test.postgres.container-name` | `postgres_<appName>` | Override Postgres container name |
| `prefab.test.mongodb.container-name` | `mongodb_<appName>` | Override MongoDB container name |
| `prefab.test.kafka.container-name` | `kafka_<appName>` | Override Kafka container name |
| `prefab.test.kafka.network-name` | `kafka_<appName>` | Override the reusable Kafka Docker network name |
| `prefab.test.schema-registry.container-name` | `schema_registry_<appName>` | Override Schema Registry container name |
| `prefab.test.localstack.container-name` | `localstack_<appName>` | Override LocalStack container name |
| `prefab.test.pubsub.container-name` | `pubsub_<appName>` | Override the base name of the Pub/Sub Emulator container; a random suffix is always appended |

### Example: Override Postgres Container Name

In `application-test.yml`:

```yaml
spring:
  application:
    name: my-service

prefab:
  test:
    postgres:
      container-name: my_postgres_test
```

With this configuration, the Postgres container will be named `my_postgres_test` instead of the default `postgres_my_service`.

### Pub/Sub Emulator per Context

Topics and subscriptions of the Pub/Sub emulator are not shared between Spring contexts: when one JVM holds several
cached test contexts (for example two `@IntegrationTest` configurations), each context starts its own emulator with a
unique container name. Starting a context therefore never removes the emulator of another context.

Publishing in a test fails instead of blocking when the emulator stops answering. Unless one of
`spring.cloud.gcp.pubsub.publisher.retry.total-timeout-seconds`, `...initial-rpc-timeout-seconds` or
`...max-rpc-timeout-seconds` is set, the test support defaults them to 20, 5 and 20 seconds. Set all three yourself to
choose another bound (the Pub/Sub client requires a total timeout of at least 10 seconds and a maximum RPC timeout
that is not shorter than the initial one).

### Benefits of Fixed Container Names

1. **Debugging**: Use `docker ps` to easily identify which container belongs to which application.
2. **Log Inspection**: Tail container logs by a human-readable name instead of a random ID.
3. **Container Reuse**: Testcontainers reuses containers across test runs when the reuse flag is enabled and the configuration, including the container name, matches.
4. **Multi-app Testing**: Run multiple applications' test suites on the same machine and clearly distinguish their containers.

### Programmatic Container Access

In integration tests, containers are managed as Spring beans. For custom assertions or configuration:

```java
@IntegrationTest
class MyTest {
    @Autowired
    PostgreSQLContainer<?> postgresContainer;

    @Autowired
    KafkaContainer kafkaContainer;

    @Test
    void testWithCustomContainerAccess() {
        var jdbcUrl = postgresContainer.getJdbcUrl();
        var bootstrapServers = kafkaContainer.getBootstrapServers();
        // ... use in test
    }
}
```
