---
id: TASK-525
title: Record security events in logs and metrics
status: To Do
assignee: []
created_date: '2026-12-09 12:00'
updated_date: '2026-12-11'
labels:
  - security
  - observability
milestone: m-15
dependencies: []
priority: medium
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Automated attacks show up as patterns: a burst of 401s, 403s, 404s on identifiers, 429s or validation failures from
one principal. Prefab does not record them, so applications cannot detect or alert on them. Emit structured
security events using the logging context of TASK-507 and Micrometer counters when Micrometer is present (TASK-505),
without logging personal data, tokens or request bodies.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 Authentication failures, access denials, owner/tenant misses, rate-limit rejections and validation failures produce a structured log event with operation, aggregate and a pseudonymous principal identifier
- [ ] #2 A Micrometer counter per event type and operation exists when Micrometer is on the classpath
- [ ] #3 Tests verify that no token, password, request body or personal data field appears in the events
- [ ] #4 The feature guide documents the events and an example alert
- [ ] #5 The event model has a tool-call event for the MCP frontend (decision-031 §5): tool, aggregate, operation, kind, outcome (`ok`, `not-found`, `denied`, `invalid`, `rate-limited`, `error`), pseudonymous principal and the OAuth client id of the token; arguments, results and self-declared client names never appear
<!-- AC:END -->
