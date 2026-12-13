---
id: TASK-525
title: Record security events in logs and metrics
status: Done
assignee: []
created_date: '2026-12-09 12:00'
updated_date: '2026-12-13'
labels:
  - security
  - observability
milestone: m-15
dependencies: []
priority: medium
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Automated attacks show up as patterns: a burst of 401s, 403s, 404s on identifiers, 429s or validation failures from
one principal. Prefab does not record them, so applications cannot detect or alert on them. Emit structured
security events using the logging context of TASK-507 and Micrometer counters when Micrometer is present (TASK-505),
without logging personal data, tokens or request bodies.
<!-- SECTION:DESCRIPTION:END -->

## Analysis

- TASK-507 (MDC keys for aggregate and operation) is not done, and the generated services have no hook that knows the
  request. The events therefore carry `aggregate` and `operation` as explicit key-value pairs (SLF4J fluent API, repeated
  in the message so plain-text logs show them) instead of relying on the MDC. When TASK-507 lands, nothing here has to
  change: the keys use the same names.
- The signal worth recording is the rejected request, and every rejection ends as an HTTP status. One
  `HandlerInterceptor` that looks at the final status (after exception handling) therefore sees a `NotFoundException`,
  an empty `Optional` and an owner or tenant miss the same way. Generated code needed no change, so no golden output of
  any processor moved. Owner and tenant misses deliberately answer like an absent record (decision-029); the event
  type for them is `not-found`, and the documentation says so.
- `401` and `403` from the security filter chain never reach Spring MVC, so `prefab-security` wraps the bearer-token
  entry point and access-denied handler (same answers as Spring's) and asks a `RequestTargetResolver` (provided by
  `prefab-rest`, which owns the controllers) which controller method the request is aimed at.
- Principal: HMAC-SHA-256 truncated to 12 hex characters, keyed with `prefab.security.events.pseudonym-key`. Without a
  key a random one is generated and an INFO line says pseudonyms are then not stable. An anonymous client is its remote
  address, hashed the same way. The pseudonym is a log field, never a metric tag.
- Counter `prefab.security.events` with the same four tags on every event (`type`, `aggregate`, `operation`,
  `outcome`), because Prometheus rejects a meter name whose tag keys differ. `micrometer-core` is an optional
  dependency of `prefab-core`; the counter bean sits in a nested configuration guarded by `@ConditionalOnClass`.
- The tool-call event of the MCP frontend (AC #5) has no producer until TASK-127: `SecurityEvents.toolCall(ToolCall)`
  with the record, `ToolKind` and `ToolOutcome` are in place and tested, so the frontend only has to call it. Text values
  (tool, client id, request id) are stripped of control characters and cut to 64 characters.

## Acceptance Criteria
<!-- AC:BEGIN -->
- [x] #1 Authentication failures, access denials, owner/tenant misses, rate-limit rejections and validation failures produce a structured log event with operation, aggregate and a pseudonymous principal identifier
- [x] #2 A Micrometer counter per event type and operation exists when Micrometer is on the classpath
- [x] #3 Tests verify that no token, password, request body or personal data field appears in the events
- [x] #4 The feature guide documents the events and an example alert
- [x] #5 The event model has a tool-call event for the MCP frontend (decision-031 §5): tool, aggregate, operation, kind, outcome (`ok`, `not-found`, `denied`, `invalid`, `rate-limited`, `error`), pseudonymous principal and the OAuth client id of the token; arguments, results and self-declared client names never appear
<!-- AC:END -->

## Definition of Done
<!-- DOD:BEGIN -->
- [x] #1 All acceptance criteria are tested
- [x] #2 The build is green
- [x] #3 Code is clean (refactored)
<!-- DOD:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
- `prefab-core`, package `be.appify.prefab.core.security`: `SecurityEvents` (`@Implementable`, `rejected` and
  `toolCall`), `SecurityEventType`, `RequestTarget`, `RequestTargetResolver`, `ClientIdentity`, `ToolCall`, `ToolKind`,
  `ToolOutcome` (API, listed in the japicmp includes), and the internals `DefaultSecurityEvents`,
  `PrincipalPseudonymizer`, `LogValue`, `MicrometerSecurityEventMetrics`. `SecurityEventsConfiguration` registers them
  (`prefab.security.events.enabled`, default on; a `SecurityEvents` bean of the application wins).
- `prefab-rest`: `SecurityEventInterceptor` (ordered first, so it also sees the `429` of the rate limiter and the `4xx`
  of controllers), `HandlerMappingRequestTargetResolver`, `ApplicationEndpoints` (shared with the rate limiter),
  `SecurityEventWebConfiguration`. Requests to a path without endpoint and to Actuator, OpenAPI and error endpoints are
  not recorded (unbounded or not ours).
- `prefab-security`: `SecurityEventRecording` wraps the entry point and access-denied handler of the default API chain;
  `jakarta.servlet-api` moves from test to provided scope. The Thymeleaf form-login chain is not covered.
- Tests: `DefaultSecurityEventsTest` (fields, levels, counter tags, no principal text, control characters, no meter
  registry), `PrincipalPseudonymizerTest`, `LogValueTest`, `ToolCallTest`, `SecurityEventsConfigurationTest`,
  `SecurityEventHttpIntegrationTest` (404, 400, 403, 401, 429, success, no endpoint, secret id, parameter and bearer token
  never in the event), `SecurityEventRecordingTest` (filter chain `401`/`403`, the token never in the event, same answers as before).
- Docs: feature guide §7.19 (events, example alert), configuration reference, extension-point guide §8.9, cheat sheet row,
  line in the `limit-request-rates-and-input-sizes` recipe, changelog. No new recipe: the feature needs no code from an
  application developer, and the recipe checks only accept examples from modules that the guidance bundle ships. Benchmark
  task `security-events-pseudonym-key` added (stable pseudonyms through an environment variable, key not committed).
- Not verified locally: the benchmark task (needs Docker and the agent harness); CI and a scheduled benchmark run cover it.
- Environment cache: `core/pom.xml` and `security/pom.xml` changed, so the cache key of the setup script needs a new hash.
<!-- SECTION:NOTES:END -->
