---
id: task-023
title: Support Azure Event Hubs as an event platform
status: To Do
assignee: []
created_date: '2025-10-10 13:38'
updated_date: '2026-11-29 12:00'
labels:
  - events
  - azure
dependencies: []
priority: low
ordinal: 18000
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Azure Event Hubs is the default broker on Azure. It speaks the Kafka protocol, so the first step is a documented and
tested configuration of the existing Kafka platform against Event Hubs (SASL/OAuth authentication, topic and consumer
group mapping, limits such as message size and retention). A native Event Hubs platform is only worth building if the
Kafka route proves insufficient. Prerequisite for the Event Hubs resources of the Azure infrastructure task (TASK-119).
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 Publishing and consuming Prefab events over Event Hubs' Kafka endpoint is documented and verified with a test or a reproducible manual check
- [ ] #2 Known differences with Kafka (dead-lettering, partitions, consumer groups, schema registry) are documented
- [ ] #3 A recommendation on whether a native Event Hubs platform is needed is recorded
<!-- AC:END -->
