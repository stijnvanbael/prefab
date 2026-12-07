---
id: TASK-509
title: Evaluate a local development console
status: To Do
assignee: []
created_date: '2026-12-07 15:00'
labels:
  - developer-experience
  - evaluation
dependencies:
  - TASK-185
priority: low
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
An external review (2026-12-07) suggested a Spring Boot DevTools-style "dev UI": an opt-in, dev-profile-only console
that shows the application's aggregates and event flow, lets a developer publish a test event and inspect what Prefab
generated, so newcomers see what Prefab does under the hood.

Much of it exists in pieces: the Thymeleaf screens browse and edit aggregates, running locally without infrastructure
(feature guide 7.21) gives an in-memory app, Swagger UI shows the REST contract, the MCP frontend (TASK-127) exposes
operations to agents, and TASK-185 plans a generated architecture diagram. What is missing is a view of the *running*
model: which events were published and handled, by which handler, with which payload and outcome, and a way to inject an
event without a broker.

Evaluate, and record the outcome as an ADR before any implementation task:

1. a read-only model endpoint (for example an actuator endpoint `prefab`) listing aggregates, operations, events,
   topics and handlers, generated from the processor's metadata, as the base for a console, the diagram and agents;
2. a recent-events log of the in-memory bus and the real platforms (bounded, dev profile only, no payloads by default
   because they may contain personal data);
3. publishing a test event in local runs;
4. where the console lives: a page of the Thymeleaf frontend, a separate `prefab-dev-console` module, or none.

Security is part of the evaluation: none of this may be reachable in production by accident.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 An ADR compares the options and decides what to build, if anything
- [ ] #2 Follow-up tasks exist for the chosen parts, each with its own acceptance criteria
<!-- AC:END -->

## Definition of Done
<!-- DOD:BEGIN -->
- [ ] #1 All acceptance criteria are tested
- [ ] #2 The build is green
- [ ] #3 Code is clean (refactored)
<!-- DOD:END -->
