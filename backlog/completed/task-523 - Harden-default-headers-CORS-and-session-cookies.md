---
id: TASK-523
title: Harden default headers, CORS and session cookies
status: Done
assignee: []
created_date: '2026-12-09 12:00'
labels:
  - security
milestone: m-15
dependencies: []
priority: medium
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
`WebSecurityConfiguration` sets a Content-Security-Policy and Referrer-Policy. Complete the baseline so applications
do not depend on Spring's implicit defaults or their own configuration:
- `Permissions-Policy` that disables powerful browser features;
- explicit HSTS (Spring writes it only on secure requests; document the reverse-proxy setup);
- CORS that denies cross-origin requests unless configured through `prefab.*` or Spring properties;
- `Secure`, `HttpOnly` and `SameSite=Lax` session cookies for the Thymeleaf chain.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [x] #1 Both chains send the headers above; tests assert them on REST and `/ui/**`
- [x] #2 Cross-origin requests are rejected by default and allowed origins are configurable; tests cover preflight requests
- [x] #3 The Thymeleaf session cookie has the flags above; behind a TLS-terminating proxy the docs describe forwarded-header configuration
- [x] #4 Feature guide §7.19, configuration reference and cheat sheet are updated
<!-- AC:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
- `BrowserHeaders` applies the shared baseline (CSP, Referrer-Policy, Permissions-Policy, explicit HSTS) to both chains in `WebSecurityConfiguration`. HSTS stays limited to secure requests (Spring Security's behaviour); the docs describe `server.forward-headers-strategy` for TLS-terminating proxies.
- `CrossOriginSettings` builds a `CorsConfigurationSource` from `prefab.security.cors.*`. With no allowed origin the configuration is empty, so `CorsFilter` answers 403 for cross-origin requests and preflights. An application `CorsConfigurationSource` bean wins; a customizer that configures `http.cors(...)` is never overridden, because the default is applied after the customizers only when no `CorsConfigurer` exists (keeps decision-027's "cannot break a correct application").
- Spring Boot has no generic CORS properties, so "Spring properties" is covered by the `CorsConfigurationSource` bean and customizer routes. MVC CORS mappings are not consulted by the default chains (documented).
- The session cookie is hardened in `prefab-thymeleaf` (`SessionCookieDefaults`, a `WebServerFactoryCustomizer`), because the `security` module has no web-server classes on its classpath. It binds `server.servlet.session.*`, fills only unset cookie attributes and runs last. Verified against a real Tomcat in `SessionCookieHeaderTest`.
- Tests: `BrowserHardeningTest` (both chains: headers, HSTS on secure requests only, default rejection, preflight, configured origins, credentials, wildcard failure, bean and customizer precedence), `SessionCookieDefaultsTest`, `SessionCookieHeaderTest`.
- Docs: feature guide §7.19, configuration reference, cheat sheet, `endpoint-security` recipe (kept within the 3,000-character limit), troubleshooting, changelog. Benchmark task `security-cors-allowed-origin` added; it could not be validated locally (no Docker), CI covers it.
- No upgrade recipe needed: additional headers and a cookie default are not a breaking change; the CORS caveat is in the changelog entry.
<!-- SECTION:NOTES:END -->
