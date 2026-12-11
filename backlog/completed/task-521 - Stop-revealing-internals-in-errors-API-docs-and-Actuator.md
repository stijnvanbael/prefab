---
id: TASK-521
title: Stop revealing internals in errors, API docs and Actuator
status: Done
assignee: []
created_date: '2026-12-09 12:00'
updated_date: '2026-12-11 14:00'
labels:
  - security
  - rest
milestone: m-15
dependencies: []
priority: medium
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Reconnaissance is the first step of an automated attack. Three sources help it today:
- `MultipartExceptionHandler` returns the raw exception message, and `PrefabProblemExceptionHandler` passes
  constraint-violation messages, which can contain internal property paths and values;
- the OpenAPI document (and the Prefab `x-prefab-*` extensions of decision-026) is a complete map of the API and is
  reachable wherever the chain permits it;
- Actuator endpoints depend on the application's configuration.

Error bodies keep their domain messages, but no exception internals. API documentation and Actuator are only reachable
anonymously in an explicitly local or development setup.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [x] #1 Error bodies contain only Prefab-authored or domain messages; exception messages of framework and library exceptions are logged, not returned; tests cover multipart, constraint and unexpected errors
- [x] #2 With `prefab-security`, `/v3/api-docs/**`, Swagger UI and AsyncAPI documents require authentication unless a documented property or profile allows anonymous access
- [x] #3 With `prefab-security` and Actuator present, only `health` (without details) is anonymous by default
- [x] #4 Configuration reference, feature guide §7.19, cheat sheet and recipe describe the defaults; the changelog follows decision-027 for any behaviour change
<!-- AC:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
- **Analysis.** The error handling starter's fallback (`DefaultFallbackApiExceptionHandler`) answers every exception that no
  handler claims with `exception.getMessage()` and a code derived from the class name, so an unexpected `SQLException` or
  `NullPointerException` leaked its message (statements, hosts, paths) in a 500 body. `MultipartExceptionHandler` appended the
  servlet container message, and `ConstraintViolationException#getMessage()` lists property paths such as `place.reference`
  (method and parameter names). The Prefab chain already required authentication for every path (`anyRequest().authenticated()`),
  including the documentation and all of Actuator, so AC #2 and #3 needed explicit, tested rules and one opt-in property rather
  than a closed default; the only relaxation is `health`, which an orchestrator must be able to probe.
- **Errors (`prefab-rest`).** `PrefabFallbackApiExceptionHandler` wraps the starter's default fallback and replaces the message
  by the standard reason phrase of the status, and the code of a `5xx` by `INTERNAL_ERROR`. The message is kept when someone wrote
  it for the client: an application exception annotated with `@ResponseStatus` (outside `org.springframework.`, `jakarta.`,
  `java.`, `javax.`) or a message under `error.handling.messages`. `PrefabErrorFallbackConfiguration` registers it before the
  starter's `ServletErrorHandlingConfiguration`, whose fallback backs off (`@ConditionalOnMissingBean`), so an application
  `FallbackApiExceptionHandler` still wins. `MultipartExceptionHandler` answers "The multipart request could not be read";
  `PrefabProblemExceptionHandler` reports `property: message` for a constraint violation (sorted, de-duplicated; only
  `PROPERTY` path nodes are named), and keeps an explicit message when there are no violations. The starter's facade logs every
  handled exception, so the original message stays in the log. Starter handlers for binding, parameters, type mismatch and
  unreadable bodies build their own structured text and are unchanged.
- **API documentation and Actuator (`prefab-security`).** `AnonymousAccess` computes the permit list that
  `rootSecurityFilterChain` adds after the customizers and before `anyRequest().authenticated()`: `{base-path}/health` and
  `{base-path}/health/**` always, and with `prefab.security.public-docs=true` the SpringDoc paths (following
  `springdoc.api-docs.path` and `springdoc.swagger-ui.path`), `/swagger-ui/**` and `/async-api/**`. It logs a warning when the
  property is on and when `management.endpoint.health.show-details` or `show-components` is `always`. Customizer rules still win,
  as documented; a separate management port is not covered by this chain (documented). No profile detection: the property in
  `application-local.yml` is the documented way for a local setup.
- **Decision-027.** Ships on by default: nothing a correct application relies on is removed. The visible changes are the
  generic 5xx body and code, `property: message` for constraint violations and anonymous `health`; the changelog lists them under
  New Features with no recipe (no breaking change or deprecation).
- **Tests.** `ErrorBodiesDoNotRevealInternalsTest` (HTTP: unexpected, framework, domain, multipart),
  `PrefabFallbackApiExceptionHandlerTest`, `PrefabProblemExceptionHandlerTest` (real validator, method validation),
  `MultipartExceptionHandlerTest`, `AnonymousAccessTest` and `ReconnaissanceSurfaceTest` (the security filter chain: docs 401 by
  default, open with the property, Actuator other than health 401, health open). Benchmark task
  `security-api-docs-local-only`; docs: configuration reference, feature guide §7.19, cheat sheet, endpoint-security recipe,
  getting started, examples README, changelog.
<!-- SECTION:NOTES:END -->
