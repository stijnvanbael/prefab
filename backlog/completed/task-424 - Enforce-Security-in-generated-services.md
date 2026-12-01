---
id: TASK-424
title: 'Enforce @Security in generated services'
status: Rejected
assignee: []
created_date: '2026-11-29 20:30'
updated_date: '2026-12-01'
labels:
  - frontend
  - security
milestone: m-8
dependencies: []
priority: high
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Authorization from `@Security` is rendered only as `@PreAuthorize` on generated controller methods (aggregates,
views, view commands, download, stream, autocomplete), so a second frontend or a hand-written adapter calling the
generated service skips it (decision-016, gap G1).

Enforce the same rule in the generated service for operations that are `Exposure.PUBLIC`, as defence in depth.
Method security on the service also applies to in-process callers of public operations (schedulers, hand-written
event handlers), which may have no authentication. Decide and document the compatibility path first: for example a
supported way to run as a system principal, or keeping enforcement in frontends with a conformance check that every
frontend renders `Access`. A generated secured facade was rejected in decision-016 unless this analysis shows the
service cannot be secured compatibly.
<!-- SECTION:DESCRIPTION:END -->

## Resolution

Reject service-level enforcement. Keep authorization at each server-side frontend, using the shared operation `Access`
declaration to generate its checks. Direct calls to generated services are trusted in-process calls; handwritten
adapters must enforce their own authorization. See the amendment to
[decision-016](../decisions/decision-016%20-%20Frontend-extension-contract.md).

No public behavior changes, so no release-note, reference-document, cheat-sheet or recipe update is required.

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
### Investigation (2026-12-01)

Authorization at a server-side frontend is a valid boundary if all other callers are trusted. A shared
application-use-case boundary is also valid when the same rule must protect multiple adapters; it need not put Spring
Security in the domain model. Keep frontend checks for request handling and UI behaviour either way.

Do not implement this task by simply adding the existing operation annotations to the current CRUD service methods:

- The security test fixture `rest.security.Document` requires `READER` for `@GetById`, `ROLE_ATTACHMENT_READ` for
  `@Download`, and `ROLE_STREAM` for `@Streaming`. Both the download and stream controllers currently call the
  same `service.getById(id)`. Securing that method with the read rule would reject a caller who has the download or
  stream permission but not `READER`, changing an existing HTTP contract. Combining the rules would instead expose
  the full aggregate to callers intended to receive only a download or stream.
- `ViewWriter` generates view services that call the aggregate service, and `ViewCommandWriter` generates create-form
  services that call the aggregate create service. Views and forms have their own operation security rules, which can
  differ from the underlying aggregate's rule. Nested service checks must not silently require both rules.
- The list query overload calls the pageable overload on the same instance. Spring proxy method security does not
  intercept self-invocation, so every externally callable overload must have its own check. Calls through a repository,
  a non-proxied instance, or an `INTERNAL` operation are not protected by a service proxy.

Alternatives considered before the task was rejected: add distinct, operation-specific authorized application entry
points, or keep enforcement at each frontend using its shared `Access` rule and treat in-process callers as trusted.
The task owner selected the latter; see the resolution below. Service-level enforcement and a generated facade are not
planned.

Compatibility and verification requirements:

- If this task is reconsidered, `@Security` defaults to enabled, so securing all public service operations also affects existing in-process callers
  without an authentication. Define an explicit least-privileged identity or a separate trusted internal use case for
  legitimate jobs and handlers; never treat a missing authentication as an implicit bypass. Scope and restore any
  system identity, and preserve tenant and audit context.
- If this task is reconsidered, method-security annotations only enforce rules when a Spring proxy and method security are actually enabled.
  Prefab's `@EnableMethodSecurity` currently lives in servlet-only `WebSecurityConfiguration`; classpath presence alone
  is not enough for non-web applications. Clarify the activation contract and test with and without security.
- If this task is reconsidered, `ViewContext` is built from a caller-supplied `Principal`; a shared authorization boundary must define how that
  principal is tied to the authenticated caller rather than assume it is trustworthy.
- If this task is reconsidered, cover independently authorized read, download, stream, view and create-form operations; differing roles; both list
  overloads; unauthenticated, denied and authorized calls; `INTERNAL` operations; in-process callers; and unchanged
  REST status and problem bodies. The existing generated REST conformance test checks anonymous and authorized calls
  but does not check an authenticated caller lacking the required role or authority.
- Role checks do not replace record ownership, tenant scoping or the frontend's CSRF and presentation responsibilities.

### Rejection (2026-12-01)

The task owner rejected service-level enforcement to keep Prefab close to ordinary Spring application conventions.
An operation-specific facade was considered and rejected as an additional entry point developers and adapters would
have to choose correctly. The existing frontend checks remain the authorization boundary. Future generated frontends
must enforce `Access` themselves, and handwritten adapters are responsible for their own checks. In-process service
calls are trusted and do not acquire a system-principal compatibility mechanism.
<!-- SECTION:NOTES:END -->
