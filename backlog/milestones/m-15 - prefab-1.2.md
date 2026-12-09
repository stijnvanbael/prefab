---
id: m-15
title: "Prefab 1.2"
---

## Description

The second minor release after 1.0. Everything here must be compatible under the
[versioning policy](../../CHANGELOG.md#versioning-policy).

## Security hardening

Owner direction (2026-12-09): harden Prefab applications by default, especially against AI-assisted attacks, which
make reconnaissance, enumeration and high-volume probing cheap. 1.1 (m-14) makes insecure configurations visible and
fails closed on request (decision-027). 1.2 closes the attack surface that automated attackers exploit most:

1. TASK-519: owner-scoped record access, the first slice of TASK-322 (broken object-level authorization).
2. TASK-520, TASK-427: rate limits, request and search-text limits, and page-size caps in generated services.
3. TASK-521: error bodies, the OpenAPI document and Actuator stop revealing internals by default.
4. TASK-425: generated services validate requests for every frontend, not only REST.
5. TASK-522: security requirements for the MCP frontend, a prerequisite of TASK-127.
6. Defence in depth: TASK-523 (headers, CORS, session cookies), TASK-524 (incoming event limits), TASK-525
   (security events in logs and metrics), TASK-526 (dependency inventory and vulnerability scanning).

TASK-110 (outgoing webhooks) now requires SSRF protection, and TASK-332 already specifies incoming
webhook security. Neither webhook feature is in this milestone.

## Out of scope

New frontends (GraphQL, MCP), general policy languages and database-native row-level security (TASK-322 remains the
umbrella task for these).
