---
id: TASK-523
title: Harden default headers, CORS and session cookies
status: To Do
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
- [ ] #1 Both chains send the headers above; tests assert them on REST and `/ui/**`
- [ ] #2 Cross-origin requests are rejected by default and allowed origins are configurable; tests cover preflight requests
- [ ] #3 The Thymeleaf session cookie has the flags above; behind a TLS-terminating proxy the docs describe forwarded-header configuration
- [ ] #4 Feature guide §7.19, configuration reference and cheat sheet are updated
<!-- AC:END -->
