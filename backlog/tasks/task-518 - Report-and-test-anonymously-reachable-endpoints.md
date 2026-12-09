---
id: TASK-518
title: Report and test anonymously reachable endpoints
status: To Do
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
- [ ] #1 The processor writes a deterministic report of every generated operation's path, HTTP method and security rule; operations without authorization are marked
- [ ] #2 Generated endpoint-security tests (with `prefab-rest` and `prefab-test`) fail for an anonymously reachable endpoint that is not declared public, with a message naming the endpoint and the fix
- [ ] #3 Declaring an endpoint public is explicit in source; `@Security(enabled = false)` alone keeps compiling but warns that it does not declare the endpoint public
- [ ] #4 Annotation reference, feature guide, cheat sheet, security recipe and a benchmark task (an agent must expose one read endpoint publicly and keep the rest protected) are updated
- [ ] #5 The generated agent context mentions the report
<!-- AC:END -->
