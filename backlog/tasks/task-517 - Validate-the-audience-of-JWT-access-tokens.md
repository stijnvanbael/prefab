---
id: TASK-517
title: Validate the audience of JWT access tokens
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
`WebSecurityConfiguration` configures `oauth2ResourceServer(rs -> rs.jwt(withDefaults()))`. This validates the
signature, the expiry and, when `issuer-uri` is set, the issuer, but not the audience. A token that the same
identity provider issued for another application is accepted. Many applications share one identity provider, and
attackers who hold a token for one of them try it against the others.

Spring Boot supports `spring.security.oauth2.resourceserver.jwt.audiences`. Prefab should make a missing audience
visible and, in strict mode, refuse to start (decision-027).
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 With the JWT resource server active and no audience configured, startup logs a warning naming `spring.security.oauth2.resourceserver.jwt.audiences`
- [ ] #2 In strict mode (TASK-516's property or a dedicated one) a missing audience fails startup with a `FailureAnalyzer` message, next to the existing `JwtDecoderFailureAnalyzer`
- [ ] #3 Tests show that a token with a foreign audience is rejected with 401 when an audience is configured, and that a valid token is accepted
- [ ] #4 The showcase's production profile and the security recipe configure an audience; the changelog lists the lenient default under Deprecations
<!-- AC:END -->
