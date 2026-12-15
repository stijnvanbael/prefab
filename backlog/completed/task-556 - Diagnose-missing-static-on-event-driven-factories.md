---
id: TASK-556
title: Diagnose missing static on event-driven factories
status: Done
assignee: []
created_date: '2026-12-15 10:00'
labels:
  - annotation-processor
  - developer-experience
dependencies: []
priority: medium
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
An aggregate's event-driven factory without `static` is ignored by service generation, while a generated consumer
still calls it. Report the unsupported handler on its source method and explain the static factory fix.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [x] #1 An aggregate `@EventHandler` without `static`, `@ByReference` or `@Multicast` fails with an actionable diagnostic on the handwritten method before generation
- [x] #2 The message names the method and explains adding `static` for event-driven creation
- [x] #3 Static factories, Optional-returning factories, reference/multicast updates and merged component handlers retain their supported behaviour
- [x] #4 Regression tests and event-handling guidance cover the diagnostic and fix
<!-- AC:END -->

## Implementation Plan

Validate aggregate handler placement before generating services or consumers, using the processor's existing
early handler-validation gate. Instance handlers with routing annotations are supported updates, not factories;
component handlers must not be rejected. Test direct and Optional factory returns against local and platform events,
asserting the error's source location and that no cascading generated-code errors occur. Existing handler compilation fixtures
cover the supported variants. No generated API, runtime behaviour or migration recipe changes are needed.

## Implementation Notes

The new regression reproduces the silent omission for a non-static factory. Early validation now reports exactly
one source-located error, with the missing modifier and both creation/update fixes. Compile-testing does not expose
generated files on failed compilations, so regression coverage asserts the diagnostic count instead.

Focused verification passes: EventHandlerFactoryValidationTest, EventHandlerWriterTest, GenericEventBindingTest
and StreamPluginTest (66 cases), plus AgentGuidanceBundleTest (5 cases) and WorkspaceFactoryTest (6 cases).
The updated event-create recipe is within budget. The shared RecipeDocumentationTest fails on an unchanged
CRLF recipe; tracked separately in TASK-557. The existing events-create-from-event benchmark already exercises
the required static creation path; its title now makes that requirement explicit. Generated context and upgrade
recipes are unchanged because no supported generated API or runtime contract changed.
