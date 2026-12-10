---
id: TASK-517
title: Validate the audience of JWT access tokens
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
`WebSecurityConfiguration` configures `oauth2ResourceServer(rs -> rs.jwt(withDefaults()))`. This validates the
signature, the expiry and, when `issuer-uri` is set, the issuer, but not the audience. A token that the same
identity provider issued for another application is accepted. Many applications share one identity provider, and
attackers who hold a token for one of them try it against the others.

Spring Boot supports `spring.security.oauth2.resourceserver.jwt.audiences`. Prefab should make a missing audience
visible and, in strict mode, refuse to start (decision-027).
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [x] #1 With the JWT resource server active and no audience configured, startup logs a warning naming `spring.security.oauth2.resourceserver.jwt.audiences`
- [x] #2 In strict mode (TASK-516's property or a dedicated one) a missing audience fails startup with a `FailureAnalyzer` message, next to the existing `JwtDecoderFailureAnalyzer`
- [x] #3 Tests show that a token with a foreign audience is rejected with 401 when an audience is configured, and that a valid token is accepted
- [x] #4 The showcase's production profile and the security recipe configure an audience; the changelog lists the lenient default under Deprecations
<!-- AC:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
- `JwtAudienceCheck` (`prefab-security`, package-private) runs while `rootSecurityFilterChain` is built, after the `HttpSecurityCustomizer`s,
  and only when the chain still has an `OAuth2ResourceServerConfigurer`. A customizer that disables the resource server (the showcase's
  `local` profile) therefore stays silent. It is silent too when the audience is set (`spring.security.oauth2.resourceserver.jwt.audiences`,
  bound with `Binder`, so comma-separated and indexed lists both count; blank values do not) or when the application defines its own
  `JwtDecoder` bean (a bean whose definition does not come from a `org.springframework.` configuration), because Boot's property then has
  no effect and the application owns the validation.
- Otherwise one warning naming the property, or with `prefab.security.require-audience=true` a `PrefabConfigurationException`, which core's
  `PrefabConfigurationFailureAnalyzer` already reports as description and action. A second analyzer next to `JwtDecoderFailureAnalyzer`
  would only duplicate it (same approach as TASK-516).
- A decoder configured through the resource server configurer inside a customizer (`jwt(j -> j.decoder(...))`) cannot be detected; such
  an application sets the audience anyway or defines a `JwtDecoder` bean.
- Tests: `JwtAudienceCheckTest` (warning, strict failure, silent with audience, indexed list, blank audience, own decoder, disabled
  resource server) and `JwtAudienceValidationTest`, which sends real RS256 tokens through the default chain: foreign audience and no
  token give 401, the configured audience passes.
- Showcase: new `application-production.yml` with `issuer-uri`, `audiences` and strict mode. Benchmark: the template runs in strict mode
  (`require-audience: true`) and the seven security task starters configure `audiences`, so every benchmark task exercises the
  property; no extra benchmark task needed.
- Docs: configuration reference, feature guide 7.19, cheat sheet, endpoint-security recipe, troubleshooting, benchmark guide, changelog
  (1.1.0 Deprecations, `Not automated`) and `upgrading.md`.
- Checks run: `prefab-security` tests, `WorkspaceFactoryTest`, `RecipeDocumentationTest`, `AgentGuidanceBundleTest`,
  `ConfigurationReferenceTest`.
<!-- SECTION:NOTES:END -->
