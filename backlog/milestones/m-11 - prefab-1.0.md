---
id: m-11
title: "Prefab 1.0"
---

## Description

Release Prefab 1.0: the first version under the full [versioning policy](../../CHANGELOG.md#versioning-policy), so
applications can upgrade within 1.x without source changes. The milestone holds the work that is cheap before 1.0 and
breaking after it: settling module boundaries and the public API surface, removing deprecated contracts, and closing
correctness gaps that a stable release must not carry. New capabilities that can be added compatibly belong in 1.x.

[Decision-020](../decisions/decision-020%20-%20Public-API-boundary-for-1.0.md) (proposed) defines what "public" means:
API, generated-code support, internal and, if adopted, incubating tiers.

Scope so far: TASK-445 to TASK-454, from the pre-1.0 API boundary scan of 2026-12-01. Existing backlog tasks join the
milestone once the owner has decided the 1.0 scope.
