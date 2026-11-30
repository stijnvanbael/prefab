---
id: task-023
title: Support Azure Event Hubs as an event platform
status: To Do
assignee: []
created_date: '2025-10-10 13:38'
updated_date: '2026-11-30 19:30'
labels:
  - events
  - azure
dependencies: []
priority: low
ordinal: 18000
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Azure Event Hubs is a candidate Azure event service. Its Kafka endpoint needs a documented and tested configuration
of the existing Kafka platform (SASL/OAuth authentication, topic and consumer-group mapping, limits such as message
size and retention, and Kafka Streams tier/version support). A native Event Hubs platform is only worth building if
the Kafka route proves insufficient. This remains a compatibility prerequisite before TASK-442 advertises Kafka
support or provisions Event Hubs for a Kafka application; TASK-119 is a historical Terraform proposal closed as
superseded by TASK-437/TASK-442, not an implemented provider.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 Publishing and consuming Prefab events over Event Hubs' Kafka endpoint is documented and verified with a test or a reproducible manual check
- [ ] #2 Known differences with Kafka (dead-lettering, partitions, consumer groups, schema registry) are documented
- [ ] #3 A recommendation on whether a native Event Hubs platform is needed is recorded
<!-- AC:END -->
