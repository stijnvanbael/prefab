---
id: TASK-520
title: Limit request rates and input sizes by default
status: Done
assignee: []
created_date: '2026-12-09 12:00'
updated_date: '2026-12-11 13:00'
labels:
  - security
  - rest
  - configuration
milestone: m-15
dependencies:
  - TASK-427
priority: high
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
AI-assisted attacks are cheap at volume: credential stuffing, enumeration and expensive queries. Prefab applies no
rate limit, no limit on search or filter text, and relies on Spring defaults for request sizes.
`TypeaheadQuery.initialsRegex` builds a pattern that grows with the input, so long search text costs more on
MongoDB. TASK-427 caps page sizes in services.

Add Prefab-managed limits with sensible defaults:
- a rate limit per principal (or per client IP for anonymous requests) on generated endpoints, answering 429 with
  `Retry-After`;
- a maximum length for full-text, typeahead and filter parameters;
- documented request-body and upload limits.

The rate limiter must work for one instance in memory and allow a distributed store; evaluate Bucket4j against a
small in-house limiter (minimal dependencies). A default limit that rejects legitimate traffic is a compatibility
break, so pick generous defaults, or make the limiter opt-in in 1.x and record the 2.0 default (decision-027).
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [x] #1 Generated endpoints are rate limited per principal or anonymous client with `prefab.*` properties (enabled, capacity, refill period); exceeding the limit answers 429 with `Retry-After`
- [x] #2 Search, typeahead and filter text longer than a configurable maximum is rejected with 400 in generated services, for every frontend
- [x] #3 Request-body and multipart limits are documented, with secure defaults where Spring has none
- [x] #4 Tests cover the limits, and a benchmark of typeahead with maximum-length input shows bounded cost
- [x] #5 Configuration reference, feature guide, cheat sheet and recipe are updated; the changelog follows decision-027
<!-- AC:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
- **Decision (decision-030):** text length ships on (256 characters is far above what a person types, like the page-size cap of
  TASK-427); the rate limiter is opt-in in 1.x (`prefab.rate-limit.enabled=false`) and planned to be on in 2.0, listed under
  Deprecations as `Not automated` and in `upgrading.md`; the body limit ships on at 10 MB (Spring has none for JSON).
- **Bucket4j vs in-house:** a token bucket is about 100 lines, and the `RateLimiter` SPI lives in `prefab-core`, which must not
  get a dependency for it. The default is `InMemoryRateLimiter` (`prefab-core`, `be.appify.prefab.core.ratelimit`): a bucket
  per client in a `ConcurrentHashMap`, a `ReentrantLock` per bucket, `capacity` tokens refilled over `refill-period`. A bucket
  idle for a whole period is full, so it is dropped (purged every 1024 requests); memory follows the clients active in one
  period. An application that wants Bucket4j or Redis registers its own `RateLimiter` bean (`@Implementable`), which replaces
  the default (`@ConditionalOnMissingBean`); `RateLimiter` and `RateLimitDecision` are API in the japicmp include list.
- **Where it applies:** `RateLimitInterceptor` (`prefab-rest`, registered by `RateLimitWebConfiguration` when a `RateLimiter`
  bean exists) counts handler methods of `@RestController` beans of the application (hand-written ones too; framework packages
  such as Actuator, springdoc and error handling are excluded with `EndpointSecurityCheck.isFrameworkType`). Client key is
  `user:<principal name>`, else `ip:<remoteAddr>`; `X-Forwarded-For` is deliberately not read (set
  `server.forward-headers-strategy`). The interceptor runs after the security chain, so requests that fail authentication are
  not counted: documented, throttling logins belongs to the identity provider or a gateway. The 429 body mimics the error
  handling starter (`{"code":"TOO_MANY_REQUESTS","message":...}`). Thymeleaf screens are not limited.
- **Text length:** `InputLimits` (`prefab-core`, `@GeneratedCodeSupport`, `prefab.input.max-search-length`, default 256) is a
  constructor dependency of generated services that have a text filter (`GetListUtil.textFiltersOf`: every filter whose service
  parameter is `String`: full-text, type-ahead, text and reference-id filters; ranges are not text) or an `@Autocomplete` field.
  The checks are the first statements of `getList(Pageable, ...)` and `autocompleteBy<Field>(query, page, limit)`; views and
  `getList(<Aggregate>Query)` delegate. One property for every kind of text keeps the surface small.
- **Body limit:** `RequestBodyLimitFilter` (`prefab.request.max-body-size`, 10 MB = Spring's default for a whole multipart
  request) answers 413 on a larger `Content-Length` before reading, and cuts a chunked body off with an `IOException` while it is
  read (the client sees 400). Multipart requests are skipped; Spring's `spring.servlet.multipart.*` governs them. The
  limits of Spring and Tomcat are listed in the configuration reference next to Prefab's.
- **Typeahead cost (AC #4):** `TypeaheadQueryCostTest` builds the regex for maximum-length texts (one word, 128 one-letter words,
  85 short words) and matches it against adversarial 2,000-character values: the regex stays below 20 characters per input
  character and matching takes about 0.2 s in total (4 values, worst text); it is run with a 5 s preemptive timeout.
  Matching an unlimited text would grow with its length, which is what the limit bounds.
- **Tests:** `InMemoryRateLimiterTest`, `RateLimitConfigurationTest`, `InputLimitsTest`, `InputLimitsConfigurationTest`,
  `TypeaheadQueryCostTest` (core); `RateLimitHttpIntegrationTest`, `RateLimitDisabledIntegrationTest`,
  `RequestBodyLimitFilterTest`, `RequestBodyLimitHttpIntegrationTest` (rest); `FullTextFilterTest`, `AutocompletePluginTest`
  (generated code); `ListServiceRulesTest` calls the generated `ProductService` and `CategoryService` of the in-memory
  showcase; `ProductListIntegrationTest` has the HTTP 400.
- **Agent material:** cheat sheet row, new recipe `limit-request-rates-and-input-sizes` (index, `maven-plugin/pom.xml` and
  `benchmark/contexts/recipes/context.yml` include `ListServiceRulesTest`), configuration reference "Request limits",
  feature guide 7.19 and 7.17, `@GetList` reference, changelog, `upgrading.md`. Benchmark task `search-text-length-limit`
  (hidden test over HTTP and the service); it is unvalidated here because `benchmark/run.sh validate` needs Docker.
- **Generated agent context:** the per-project context file does not describe service constructors, so it needs no change.
- Verified locally: `core`, `rest`, `annotation-processor`, `thymeleaf` tests, `ListServiceRulesTest`, `api-boundary`,
  `benchmark` (`RecipeDocumentationTest`, `WorkspaceFactoryTest`, `TaskCatalogTest`) and `maven-plugin`
  (`AgentGuidanceBundleTest`); the whole reactor compiles. Docker-based tests (showcase integration tests, benchmark validate)
  were not run here; CI covers the showcase.
<!-- SECTION:NOTES:END -->
