---
id: m-14
title: "Prefab 1.1"
---

## Description

The first minor release after 1.0. Owner direction (2026-12-07): deliver a **final version of the Thymeleaf frontend**
and **quality-of-life and performance improvements**. Owner direction (2026-12-09): add the highest-priority
**security hardening**. No new large capabilities; everything here must be compatible
under the [versioning policy](../../CHANGELOG.md#versioning-policy), except the Thymeleaf frontend, which is incubating
until TASK-493 and may still break with a changelog entry.

## Thymeleaf frontend: final

1.1 is the last release in which the frontend may change incompatibly, so shape the surface first and graduate last:

1. TASK-489: tier the 60 public types of `prefab-thymeleaf` (API, generated-code support, internal) and add japicmp.
2. TASK-490: pin the template, slot, widget, message-key and design-token names with a snapshot test.
3. TASK-422 (trimmed): a Thymeleaf UI in the showcase and screen test support for applications.
4. TASK-492: forms for keyed operations and scalar view commands, and links to view-command forms.
5. TASK-491: eject templates with a `prefab-maven-plugin` goal instead of `java -cp`.
6. TASK-493: remove `@Incubating`, amend decision-020, update the agent-facing material.

Polymorphic aggregates (TASK-435) stay in milestone m-9 and are not required for the graduation; TASK-492 or TASK-493
documents them as not covered.

## Quality of life

- Configuration that is wrong or repeated: TASK-498 (removed retry key still used by the examples and the benchmark
  template), TASK-499 (configuration metadata and unknown-key warnings), TASK-503 (test defaults in `prefab-test`),
  TASK-504 (full-text language configured once), TASK-478 (option names), TASK-479 (durations), TASK-480 (javac warning
  for plugin options).
- Defaults that can be inferred: TASK-500 (field constraints on create/update parameters, needs an ADR), TASK-501
  (`@TestEventConsumer` topic), TASK-486 (`@AvscInterface` namespace), TASK-505 (observations when Micrometer is present,
  evaluate).
- Diagnostics and logs: TASK-506 (suggest the closest name in "unknown name" compiler errors), TASK-507 (aggregate,
  operation and event in the logging context).
- Build and test setup: TASK-502 (build configuration of an application), TASK-356, TASK-487, TASK-488 (test
  containers), TASK-458 (boundary scan on Windows).

## Performance

- Measure first: TASK-496 (processor timings and a large-model compile benchmark), TASK-497 (JMH benchmarks of runtime
  hot paths).
- Known hot paths: TASK-494 (record reflection in the Postgres converter), TASK-495 (event read plans per message),
  TASK-115 (static manifest caches in the processor).
- Contributor loop: TASK-471 (CI duration).

Findings from TASK-496 and TASK-497 become new tasks in this milestone when they are cheap, or in a later one otherwise.

## Security hardening

Make insecure configurations visible and let applications fail closed (decision-027). Each change is compatible: a
warning by default, a strict mode on request, and the default flip deprecated for 2.0. The rest of the hardening is in
m-15 (Prefab 1.2).

- TASK-516: warn (or, in strict mode, refuse to start) when generated endpoints have no security.
- TASK-517: validate the audience of JWT access tokens.
- TASK-518: report every generated operation's security rule and fail generated tests for undeclared public endpoints.
- TASK-527: a security recipe, cheat-sheet baseline and benchmark task, kept in step with the three tasks above.

## Out of scope

New frontends (GraphQL, MCP), new persistence or messaging platforms, Streams joins, and the provisioning milestone.
