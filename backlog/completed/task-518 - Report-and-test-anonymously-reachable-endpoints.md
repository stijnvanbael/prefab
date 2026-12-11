---
id: TASK-518
title: Report and test anonymously reachable endpoints
status: Done
assignee: []
created_date: '2026-12-09 12:00'
labels:
  - security
  - annotation-processor
  - testing
milestone: m-14
dependencies: []
priority: high
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
An endpoint becomes public through `@Security(enabled = false)` together with an `HttpSecurityCustomizer` permit
rule. Nothing lists these endpoints, and an agent can make an endpoint public while fixing a failing test without
anyone noticing. Automated attackers find every anonymous endpoint, so reviewers need to see the list as well.

Two parts:
- the annotation processor writes a security report of each generated operation (path, method, rule, frontends);
- the generated endpoint-security test fails when an endpoint is reachable anonymously without being declared
  public.

The public declaration must be explicit and reviewable, for example an `@Security(publicAccess = true)` attribute or
a listed allow rule. Decide its shape in the technical analysis; prefer reusing `@Security`.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [x] #1 The processor writes a deterministic report of every generated operation's path, HTTP method and security rule; operations without authorization are marked
- [x] #2 Generated endpoint-security tests (with `prefab-rest` and `prefab-test`) fail for an anonymously reachable endpoint that is not declared public, with a message naming the endpoint and the fix
- [x] #3 Declaring an endpoint public is explicit in source; `@Security(enabled = false)` alone keeps compiling but warns that it does not declare the endpoint public
- [x] #4 Annotation reference, feature guide, cheat sheet, security recipe and a benchmark task (an agent must expose one read endpoint publicly and keep the rest protected) are updated
- [x] #5 The generated agent context mentions the report
<!-- AC:END -->

## Technical analysis

<!-- SECTION:PLAN:BEGIN -->
- **Declaration.** `@Security(publicAccess = true)` (reuses `@Security`, as the task prefers). It implies "no authorization
  rule", so `Access` derives `secured = enabled && !publicAccess` and carries a new `declaredPublic` component (the
  three-argument constructor stays, per the record rules in the compatibility policy). `publicAccess` with `role` or
  `authority` is a compile error. `enabled = false` alone keeps its generated behaviour (`permitAll()`), and the processor
  warns that it does not declare the endpoint public. Making `enabled = false` generate something stricter would change
  runtime behaviour in 1.x.
- **Test.** The conformance test asserts per endpoint: declared public means an anonymous request must not be 401/403;
  anything else (secured, or `enabled = false` alone) must answer an anonymous request with 401/403. So a permit rule
  that opens an endpoint nobody declared public fails the test, with a message that names the endpoint and offers both fixes.
  A secured endpoint is still rejected by method security when a permit rule opens its route, so the realistic hole
  is `enabled = false` plus a permit rule, which is exactly what an agent does to make a failing test pass.
- **Report.** A new `SecurityReportPlugin` (annotation processor, frontend neutral) walks the operation model like the
  agent context does. HTTP method and path are frontend-specific, so `FrontendPlugin` gains a default
  `routes(List<ExposedOperations>)` returning `ExposedRoute` records, which the REST frontend implements from `RestEndpoints`.
  The file writing moved from `AgentContextPlugin` into `TargetReportFile` and is shared.
- **Scope.** Aggregate operations only. View operations are not visible to a plugin's `writeGlobalFiles`; follow-up TASK-545.
  Polymorphic aggregates are listed with the access rules of their operations but without a route (REST describes them by base path).
<!-- SECTION:PLAN:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
- Code: `Security.publicAccess`, `Access.declaredPublic`/`anonymous()`, `ControllerUtil` (permitAll and mock user via `Access`),
  `PrefabProcessor.validateSecurityConfiguration` (error and warning), `RestSecurityConformanceWriter` (new
  `declaredPublic` argument and fix-naming messages), `FrontendPlugin.routes` + `ExposedRoute`, `RestFrontendPlugin.routes`,
  `SecurityReportPlugin`/`SecurityReportRenderer` (registered in the plugin services file, switch
  `-Aprefab.plugin.securityreport.enabled=false`), `AgentContextRenderer` ("Security report" section).
- The repository builds with `failOnWarning`, so every fixture, example and benchmark reference that used `enabled = false`
  now uses `publicAccess = true`.
- Verified end to end in `showcase-inmemory`: the declared public `GET /categories` passes the generated test; with
  `enabled = false` alone, the same test fails with "Endpoint GET /categories is reachable anonymously but is not declared
  public ... Fix: ...". The Docker based showcase tests were not run locally (no Docker); CI covers them.
- Benchmark: new task `security-declare-public-endpoint` (one public read, list and create stay protected, the hidden test
  also parses the security report); `security-public-endpoints` and `feature-ticket-sales` references use `publicAccess`.
  `benchmark/run.sh validate` passes for all affected tasks.
- Docs: annotation reference, feature guide §7.19 and the customizer section, generated artefacts §6.12/§6.14, extension
  points, cheat sheet, endpoint-security recipe (within the 3,000 character budget), examples README, changelog
  (1.1.0 Deprecations with `Not automated`, New Features) and `upgrading.md`.
- Tests: `SecurityReportPluginTest`, `SecurityGenerationTest` (public access, warning, conflict error),
  `AgentContextPluginTest`, `RestChecksIntegrationTest` (declared, undeclared and secured endpoints).
<!-- SECTION:NOTES:END -->
