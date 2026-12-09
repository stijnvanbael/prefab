---
id: TASK-516
title: Fail closed when generated endpoints have no security
status: To Do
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
- [ ] #1 An application with generated REST endpoints and no Spring Security filter chain logs one startup warning that names the fix (add `prefab-security`, or declare the endpoints public explicitly)
- [ ] #2 A documented property (for example `prefab.security.require-authentication=true`) turns the warning into a startup failure with a `FailureAnalyzer` message; an explicit opt-out property silences both for applications that are public on purpose
- [ ] #3 The lenient default is listed under Deprecations in the changelog, with the 2.0 default flip, and `upgrading.md` lists it
- [ ] #4 Tests cover: no security (warning, and failure in strict mode), `prefab-security` present (silent), explicit opt-out (silent)
- [ ] #5 Configuration reference, feature guide §7.19, cheat sheet and the security recipe describe the property; the benchmark template uses strict mode
<!-- AC:END -->
