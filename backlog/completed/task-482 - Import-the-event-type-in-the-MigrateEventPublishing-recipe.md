---
id: TASK-482
title: Import the event type in the MigrateEventPublishing recipe
status: Done
assignee: []
created_date: '2026-12-07 07:00'
updated_date: '2026-12-07 08:00'
labels:
  - rewrite
  - bug
  - avro
dependencies:
  - TASK-379
priority: high
type: bug
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Reported: running the upgrade recipe on an application with aggregates that use an event generated from an AVSC file
leaves code that no longer compiles: `Compilation failure ... cannot find symbol ... class <GeneratedEvent>`.

### Reproduction

An application on 0.13.2 (`prefab-core`, `prefab-kafka`, `prefab-avro`, `prefab-avro-processor`) with

- `com.example.shipping.ShipmentEvent`: `@Event(topic = "shipments", serialization = Event.Serialization.AVRO)` and
  `@Avsc("avro/shipment-dispatched.avsc")`, which generates `com.example.shipping.ShipmentDispatched`;
- `com.example.shipping.Shipments.dispatched(String)`, a helper that returns the generated event;
- `com.example.retail.Sale`, an aggregate that `implements PublishesEvents` and calls
  `publish(Shipments.dispatched(id.id()))`;
- `com.example.shipping.Tracker`, an aggregate with `@EventHandler static Tracker onDispatched(ShipmentDispatched)`.

`mvn org.openrewrite.maven:rewrite-maven-plugin:run -Drewrite.activeRecipes=be.appify.prefab.rewrite.UpgradePrefab`
succeeds, and the next `mvn compile` fails:

```
Sale.java:[22,41] cannot find symbol
  symbol:   class ShipmentDispatched
  location: class com.example.retail.Sale
```

Before this fix the same application compiled once the event was imported by the aggregate (`new ShipmentDispatched(...)`),
and the showcase, a two-module project (contract in one module, handler in another) and an AVSC-handling aggregate all
upgrade and compile without problems, so the AVSC handling itself is not at fault.

### Analysis

`MigrateEventPublishing` replaces `publish(event)` with a call on a `private static final EventPublisher<E>` field that
it adds to the class, and calls `maybeAddImport` for `EventPublisher` only. The new field and the call mention `E`, which
the file only imports when the old code named it. Whenever the argument's type is not written in the file (the event
comes from a factory, a field, a variable declared with `var`, or a method of another class) the recipe produces a
reference without an import, and the application stops compiling.

An event generated from an AVSC file hits this most: it lives in the package of the `@Avsc` contract, which is rarely the
package of the aggregates that publish it, and applications reach it through helpers instead of constructing it.

Fix: add the import of the event type (the top-level type, for a nested event) whenever the recipe adds a field or inline
`bind` call. `maybeAddImport` skips the file's own package and `java.lang`, and only adds an import that the result uses.

The same applies to the existing `MigrateEventPublishingTest` fixtures, which only use events of the aggregate's own
package and therefore never showed it.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [x] #1 An event of another package that the file does not import is imported after the recipe ran, for a top-level and a nested event
- [x] #2 The inline `EventPublisher.bind(E.class).publish(...)` form (interface or enum) imports the event as well
- [x] #3 An event the file already imports, or that lives in the file's own package, gets no duplicate import
- [x] #4 An application on 0.13.2 with an AVSC-generated event published through a helper compiles after the recipe ran, and a second run changes nothing (checked by hand; the unit tests cover the shape)
<!-- AC:END -->

## Definition of Done
<!-- DOD:BEGIN -->
- [x] #1 All acceptance criteria are tested
- [x] #2 The build is green
- [x] #3 Code is clean (refactored)
<!-- DOD:END -->

## Implementation Notes

- `MigrateEventPublishing` now calls `maybeAddImport(<top-level event type>, false)` wherever it writes a reference to the event
  (the added field and the inline `bind` call). The check for a reference is switched off because it does not find the
  outer type of a nested event; `AddImport` still skips the file's own package and existing imports.
- The template parser imported the nested name (`shipping.ShipmentEvent.Delayed`) while the template writes
  `ShipmentEvent.Delayed`, so a nested event of another package had no type information. It imports the top-level type now;
  `importName` is gone.
- Tests (`MigrateEventPublishingTest`): an event of another package that the file does not import (field form, nested event,
  inline form) and one that it already imports (no duplicate). The fixtures now carry an AVSC-style contract package.
- Checked by hand with a 0.13.2 application (single module) as described above: before the fix `mvn compile` failed with
  `cannot find symbol ... class ShipmentDispatched`; after it, the upgraded application compiles and the recipe is idempotent.
  The showcase, a two-module contract/handler project and an AVSC-handling aggregate upgraded without problems before the fix
  as well: the generated-event handling of the processor is not involved.
- No changelog entry: the recipe is part of the unreleased `MigrateEventPublishing` entry. No public behaviour changed, so no
  cheat sheet, recipe or benchmark update.
