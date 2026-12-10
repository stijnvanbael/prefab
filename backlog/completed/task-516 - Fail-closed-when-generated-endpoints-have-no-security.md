---
id: TASK-516
title: Fail closed when generated endpoints have no security
status: Done
assignee: []
created_date: '2026-12-09 12:00'
labels:
  - security
  - configuration
milestone: m-14
dependencies: []
priority: high
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Without `prefab-security`, every generated REST endpoint is anonymously reachable. Forgetting one dependency, which
AI agents building applications do, ships an open API. Decision-027 makes failing closed the target. Within 1.x the
change must stay compatible, so 1.1 warns by default and offers a strict mode.

Detection: `prefab-rest` contributes endpoints and no `SecurityFilterChain` protects them. A missing
`prefab-security` and an application that builds its own security setup without Spring Security are different
cases; distinguish them, and do not warn an application that secures its endpoints another way.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [x] #1 An application with generated REST endpoints and no Spring Security filter chain logs one startup warning that names the fix (add `prefab-security`, or declare the endpoints public explicitly)
- [x] #2 A documented property (for example `prefab.security.require-authentication=true`) turns the warning into a startup failure with a `FailureAnalyzer` message; an explicit opt-out property silences both for applications that are public on purpose
- [x] #3 The lenient default is listed under Deprecations in the changelog, with the 2.0 default flip, and `upgrading.md` lists it
- [x] #4 Tests cover: no security (warning, and failure in strict mode), `prefab-security` present (silent), explicit opt-out (silent)
- [x] #5 Configuration reference, feature guide §7.19, cheat sheet and the security recipe describe the property; the benchmark template uses strict mode
<!-- AC:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
- `EndpointSecurityCheck` (`prefab-rest`, internal) is a `SmartInitializingSingleton` registered by `PrefabRestAutoConfiguration` for servlet
  applications. After all beans exist it looks for `@RestController` beans of the application (Spring, springdoc, the error-handling
  library and the AsyncAPI document controller do not count) and for any `SecurityFilterChain` bean. `prefab-security`, Spring Boot's
  own default chain and an application chain all count; the check does not inspect which paths a chain matches.
- No endpoints, a chain, or `prefab.security.public-api=true`: silent. Otherwise one warning; with
  `prefab.security.require-authentication=true` a `PrefabConfigurationException`, which core's `PrefabConfigurationFailureAnalyzer`
  already turns into a description-and-action report, so no new analyzer is needed.
- The message distinguishes "Spring Security is not on the classpath" from "Spring Security is on the classpath but there is no
  `SecurityFilterChain`" (for example the auto-configuration is excluded). An application secured another way (gateway, own servlet
  filter) cannot be detected and uses `prefab.security.public-api=true`.
- The benchmark template ships `config/application.yml` (merged with, and not replaceable by, a task's own `application.yml`) with strict
  mode. `WorkspaceFactory` renders `public-api` as `true` only for tasks without the `security` module.
- Docs: configuration reference, feature guide 7.19, cheat sheet, endpoint-security recipe, troubleshooting, benchmark guide, changelog
  (1.1.0 Deprecations, `Not automated`) and `upgrading.md`. No new benchmark task: the template change exercises strict mode for every
  task, and `WorkspaceFactoryTest` covers it.
- Tests: `EndpointSecurityCheckTest` (warning, strict failure, chain present, opt-out, no endpoints, non-servlet),
  `WorkspaceFactoryTest`, `ConfigurationReferenceTest`, `RecipeDocumentationTest`, `AgentGuidanceBundleTest`.
<!-- SECTION:NOTES:END -->
