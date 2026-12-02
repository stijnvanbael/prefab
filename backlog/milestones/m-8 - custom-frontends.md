---
id: m-8
title: "Custom frontends"
---

## Description

Make REST one of several pluggable frontends instead of the only one. A frontend exposes the generated application
services (create, update, delete, get by id, list with filters, views, streaming) through some protocol or UI, and
reuses Prefab's shared validation, security, tenant scoping and error mapping.

Scope:

- A frontend extension contract (ADR) describing the operation model a frontend plugin receives and how an
  application selects which operations each frontend exposes.
- REST extracted into an optional `prefab-rest` frontend module, fully backward compatible.
- MCP (tools for AI agents) and GraphQL as the first additional frontends.
- An evaluation of a generated, Prefab-aware TypeScript client for hand-written web frontends.

The server-rendered Thymeleaf UI is the largest frontend and has its own milestone, "Thymeleaf frontend", which builds
on the contract defined here.

TASK-412 and TASK-429 moved to the "Prefab 1.0" milestone (m-11): REST leaves `prefab-core` in 1.0.
