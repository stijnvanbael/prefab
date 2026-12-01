---
id: TASK-421
title: Security, CSRF and tenant scoping in the Thymeleaf frontend
status: Done
assignee: []
created_date: '2026-11-29 12:00'
updated_date: '2026-12-01 12:00'
labels:
  - frontend
  - thymeleaf
  - security
milestone: m-9
dependencies:
  - TASK-414
  - TASK-415
  - TASK-416
priority: high
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
The Thymeleaf frontend uses session-based browser authentication rather than bearer tokens. Make sure the generated
screens are as secure as the REST endpoints they mirror.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [x] #1 Every screen and action enforces the `@Security` of its operation in its generated screen adapter; tests cover a denied user
- [x] #2 Actions, links and navigation entries the current user may not use are not rendered
- [x] #3 All forms carry CSRF tokens, and the frontend works with Spring Security form login and OAuth2 login
- [x] #4 Tenant scoping applies to every list, detail, picker and count
- [x] #5 Output is escaped by default; any unescaped rendering in widgets is reviewed and documented
<!-- AC:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
Follow [decision-017](../decisions/decision-017%20-%20Thymeleaf-generated-frontend.md): screen adapters call the generated application service directly and enforce operation `Access`; do not loop through REST or add an unscoped lookup service. Authorization is enforced by each frontend adapter, not by the shared service (decision-016; TASK-424 was rejected). Parent scoping (TASK-426) and validation (TASK-425) are planned service responsibilities. Integrate Spring Security's CSRF token support for every unsafe form. Reference pickers, counts and navigation must enforce access and use the same tenant-scoped service methods as screens. Keep Thymeleaf's escaped output path as the default.

### Analysis

- Enforce frontend authorization at the generated screen adapter and ensure every screen/picker/navigation call uses the operation-derived service method; do not add a direct repository lookup.
- Integrate UI-session CSRF without weakening the existing stateless bearer-token API security chain; verify behavior for form login and OAuth2 login and ensure each unsafe generated form renders the token.
- Check generated screens, references, navigation and count/list paths against operation access and tenant scoping; retain Thymeleaf's escaped expressions as the default and inspect any unescaped widgets.
- Add focused generator and template/security tests in `thymeleaf`; update frontend guidance only for externally visible behavior.

### Implementation notes

- Added a session-based `/ui/**` browser security chain with CSRF, form login, and conditional OAuth2 login while retaining the stateless, CSRF-disabled JWT API chain.
- Generated screen handlers enforce operation access, and navigation and screen operations evaluate access before rendering controls and links. Handlers call generated application services, which preserve tenant scoping for lists, details, pickers, and counts; the services do not enforce operation authorization.
- Unsafe generated forms use `th:action` so Spring Security injects CSRF tokens. Reviewed built-in templates; they use escaped output by default and contain no `th:utext`.
- Updated security, generated-artefact and feature guidance, the relevant recipes, and the `thymeleaf-forms` benchmark task with role-visibility and CSRF assertions.
- Focused security, controller-generation, authorization, tenant, and documentation checks passed. The broader selected run had two `FormScreenTest` message assertions fail because validation messages were rendered in Dutch while the assertions expect English. The benchmark acceptance test was not run locally because it starts a Testcontainers image outside the allowed registry policy.
<!-- SECTION:NOTES:END -->
