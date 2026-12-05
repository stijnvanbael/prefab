---
id: m-11
title: "Prefab 1.0"
---

## Description

Release Prefab 1.0: the first version under the full [versioning policy](../../CHANGELOG.md#versioning-policy), so
applications can upgrade within 1.x without source changes. The milestone holds the work that is cheap before 1.0 and
breaking after it: settling module boundaries and the public API surface, removing deprecated contracts, and closing
correctness gaps that a stable release must not carry. New capabilities that can be added compatibly belong in 1.x.

[Decision-020](../decisions/decision-020%20-%20Public-API-boundary-for-1.0.md) defines what "public" means: API,
generated-code support, internal and incubating tiers.

Owner decisions (2026-12-02):

- The Thymeleaf frontend ships **incubating**; its open tasks (milestone "Thymeleaf frontend") are not 1.0 work.
- REST and Avro move out of `prefab-core` in 1.0.
- Decision-020 is accepted.

Scope:

- API boundary: TASK-454 (tier markers), TASK-051 and TASK-367 (plugin API).
- Module layout: TASK-412, TASK-448, TASK-449 (REST); TASK-423 (Avro); TASK-446, TASK-447 (messaging).
- API shape: TASK-450, TASK-451, TASK-452, TASK-453, TASK-061, TASK-429.
- Safety and correctness: TASK-445, TASK-403.
- Release: TASK-024 (at least the BOM).

Added after the pre-1.0 API audit (2026-12-05), when the tasks above were done:

- Configuration contract: TASK-459 (dead-letter and retry properties differ per platform).
- API shape: TASK-460 (implementable versus call-only interfaces), TASK-462 (Streams API tier), TASK-463 (`Binary`
  content), TASK-464 (packages of `prefab-pubsub` and `prefab-security`), TASK-465 (remaining tier corrections).
- Policy: TASK-461 (records, enums, platform baseline, wire and storage contracts, build tooling).

Found in the same audit and compatible to deliver in 1.x: TASK-466 (version mismatch check), TASK-467 (split packages
of `prefab-rest`).

Added while completing the audit tasks: TASK-469 (checks for the record, enum and no-new-migration promises), TASK-470
(open `prefab-test` API classes).

Added after the second pre-1.0 compatibility scan (2026-12-05):

- Storage contract: TASK-472 (Pub/Sub subscriptions and SQS queues are not named after the application).
- Policy: TASK-473 (generated code, HTTP contract, broker names, platform baseline libraries).
- API shape: TASK-474 (`@Security` and `@SortOrder` without `@Target`), TASK-475 (`PrefabPage`,
  `PubSubConnectionDetails`), TASK-477 (encode context of `SerializationFormat`, owner decision).
- Build tooling: TASK-476 (document and check the annotation processor options).

Found in the same scan and compatible to deliver in 1.x: TASK-478 (processor option names), TASK-479 (durations for
time settings).

Release: TASK-481 (release candidate, upgrade trial, acknowledged breaks, then 1.0), added after the final 1.0
assessment of 2026-12-05.

Recommended release approach: ship every breaking change in one last 0.x release (or `1.0.0-rc.1`), so applications
migrate once, then release 1.0 without further breaks.
