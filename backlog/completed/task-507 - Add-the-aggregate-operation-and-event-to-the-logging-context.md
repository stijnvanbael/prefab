---
id: TASK-507
title: Add the aggregate, operation and event to the logging context
status: Done
assignee: []
created_date: '2026-12-07 15:00'
labels:
  - observability
  - developer-experience
milestone: m-14
dependencies: []
priority: medium
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
With `prefab.lineage.enabled=true`, `MessageLineage` puts `prefab.messageId` and `prefab.correlationIds` in the SLF4J
MDC. That is the only MDC Prefab sets. A log line written inside a generated service operation or event consumer
therefore does not say which aggregate, operation or event it belongs to, unless the application adds it by hand in
every handler.

Generated services and consumers know these values. Put them in the MDC for the duration of the call:
`prefab.aggregate`, `prefab.operation`, and for consumers `prefab.event` and `prefab.topic`. Also consider
`prefab.aggregateId`, when an operation targets one aggregate, and `prefab.tenant` for tenant-scoped aggregates
(`@TenantId`). Restore the previous values afterwards so nested calls behave. Keep the keys aligned with the
observation tags (`aggregate`, `operation`, `event.type`, `topic`, extension-point guide 8.9).

Decide whether this is on by default (cheap, and names are not personal data) or needs an option, and treat identifiers
with care: an aggregate ID or tenant ID can be personal data in some applications, so those two need an explicit opt-in.

Suggested by an external review (2026-12-07).
<!-- SECTION:DESCRIPTION:END -->

## Analysis

Decision recorded in decision-036. The generated observations (TASK-505) already carry `aggregate`, `operation`,
`event.type` and `topic` and are started and stopped around every generated call, so a handler writes the MDC instead
of new generated code.

## Implementation Notes

- `LoggingContextObservationHandler` (`prefab-core`, `internal`) writes `prefab.aggregate`, `prefab.operation`,
  `prefab.event` and `prefab.topic` in `onStart` and restores the previous values in `onStop` (also on exceptions,
  nested calls restore LIFO). `ObservationConfiguration` registers it
  (`prefab.logging.context.enabled`, default `true`) and now also applies `ObservationHandler` beans to its fallback
  registry; Boot's registry picks the bean up itself.
- Opt-in identifiers: `prefab.logging.context.aggregate-id` and `prefab.logging.context.tenant`. The generated
  `ObservationCodeWriter` puts the `String id` parameter on the observation context (`prefab.aggregateId`), never as a
  key value, so traces and metrics never see it. Consumers have no aggregate ID.
- Tests: `LoggingContextObservationHandlerTest` (keys, opt-ins, restore on return and throw, nesting, other
  observations, off switch), `RestWriterTest` (generated hook, no tag), `LoggingContextIntegrationTest` in
  `showcase-inmemory` (real service and consumer log lines).
- Docs: feature guide "Logging context", configuration reference, extension-point guide 8.9, cheat sheet, changelog,
  property metadata, `ConfigurationReferenceTest` allow-list for the MDC keys.
- No recipe or benchmark task: like TASK-505 it needs no code from an application developer (the cheat sheet line tells
  an agent not to set these keys by hand).
- Found, not fixed: `PluginApiBoundaryTest.exceptionsAreStillNeeded` already fails on `main` (stale exception for
  `be.appify.prefab.processor.error.NameSuggestions`).

## Acceptance Criteria
<!-- AC:BEGIN -->
- [x] #1 Log lines written during a generated service operation carry the aggregate and operation in the MDC
- [x] #2 Log lines written during a generated event consumer carry the aggregate, event type and topic
- [x] #3 Previous MDC values are restored after the call, also when it throws
- [x] #4 Aggregate and tenant IDs are added only when the application opts in
- [x] #5 The feature guide and configuration reference document the keys and the option
<!-- AC:END -->

## Definition of Done
<!-- DOD:BEGIN -->
- [x] #1 All acceptance criteria are tested
- [x] #2 The build is green
- [x] #3 Code is clean (refactored)
<!-- DOD:END -->
