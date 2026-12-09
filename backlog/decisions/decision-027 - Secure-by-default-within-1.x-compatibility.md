---
id: decision-027
title: Harden security defaults within 1.x compatibility
date: '2026-12-09'
status: accepted
related_tasks:
  - TASK-516
  - TASK-517
  - TASK-518
  - TASK-519
  - TASK-520
  - TASK-521
  - TASK-522
  - TASK-523
  - TASK-524
  - TASK-525
  - TASK-526
  - TASK-527
---

## Context

AI-assisted attacks make reconnaissance and probing cheap: an attacker reads the OpenAPI document, then tries every
endpoint, identifier and parameter at machine speed. At the same time, AI agents build applications with Prefab and
copy whatever defaults and guidance they find. A gap in Prefab's defaults therefore spreads to every generated
application, and a closed default protects every application at once.

A security review (2026-12-09) found that Prefab's defaults fail open in places:

- Without `prefab-security`, every generated REST endpoint is anonymously reachable.
- The default JWT resource server validates the issuer but not the audience.
- There is no inventory of anonymously reachable endpoints, no rate limiting, and no per-record authorization.

The versioning policy forbids incompatible behaviour changes in a minor release, and 1.1 (m-14) is a compatible
release.

## Decision

- **Fail closed is the target.** Prefab treats a configuration that leaves generated endpoints unprotected, accepts
  tokens meant for another application or exposes internals as a defect of the defaults, not of the application.
- **Within 1.x, hardening that could break a running application ships as a warning plus an opt-in strict mode.**
  Each such default gets one documented `prefab.security.*` property. In strict mode, a startup failure explains
  what is missing and how to fix it. The lenient default is listed under **Deprecations**, and the default flips to
  strict in 2.0. That change carries a changelog entry with a `prefab-rewrite` recipe or a `Not automated` reason.
- **Hardening that cannot break a correct application ships on by default in a minor release.** Examples are
  additional response headers, generated security tests that pass for correctly configured applications, and
  removing exception internals from error bodies.
- **An application must declare an anonymously reachable endpoint explicitly.** The compile-time report and the
  generated tests check that declaration.
- **Agent-facing material comes with the change.** The cheat sheet, recipes and the benchmark show the secure
  setup and never show an insecure shortcut without a production warning.

## Consequences

- 1.1 delivers the fail-closed checks (TASK-516 to TASK-518) and the agent guidance (TASK-527). 1.2 (m-15) delivers the
  remaining hardening.
- Applications see new warnings after upgrading to 1.1. Strict mode lets them adopt the 2.0 behaviour early.
- Security-relevant defaults become a release-review item: the 2.0 milestone must flip every deprecated lenient
  default listed under this decision.
