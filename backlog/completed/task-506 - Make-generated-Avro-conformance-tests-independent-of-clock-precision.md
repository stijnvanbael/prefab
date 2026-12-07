---
id: TASK-506
title: Make generated Avro conformance tests independent of clock precision
status: Done
assignee: []
created_date: '2026-12-07 14:00'
labels:
  - testing
  - events
  - avro
dependencies:
  - TASK-485
priority: high
type: bug
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Generated conformance tests of an event with an `Instant` field fail whenever the host clock is finer than a
millisecond. The Avro converters write `Instant` with `toEpochMilli()` (`timestamp-millis`), the generated Mother fills
`Instant` fields with `Instant.now()` (microsecond or 100 ns precision on JDK 17+), and the generated test compares
`decode(encode(x))` with `x` by `equals`: `expected 2026-12-07T13:50:14.292514800Z, actual 2026-12-07T13:50:14.292Z`.
Consumers had to hand-write Mother overrides. Fix it in Prefab: the Mother only creates values that survive the wire,
and the test compares at the precision the format guarantees, without changing production serialization.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [x] #1 A format declares the precision of the temporal values it carries (`SerializationFormat#temporalPrecision()`, default `NANOS`; Avro `MILLIS`), and its plugin declares the same at compile time.
- [x] #2 The generated Mother truncates `Instant` and `LocalDateTime` values to the coarsest precision of the module's formats; lossless modules keep `Instant.now()`.
- [x] #3 Both generated conformance tests compare temporal values at exactly the declared precision (not looser), keep the `BigDecimal` comparator, and compare exactly for lossless formats.
- [x] #4 Processor tests assert the generated Mother and conformance tests; an example-module test fails before the fix independently of the host clock.
- [x] #5 Documentation, cheat sheet, recipe, benchmark task and changelog describe that Avro `Instant` is `timestamp-millis` and what that means for round trips.
- [x] #6 Production serialization behaviour is unchanged.
<!-- AC:END -->

## Implementation Plan
<!-- SECTION:PLAN:BEGIN -->
1. `temporalPrecision()` on `SerializationFormat` (`@Implementable`, so a `default` method is a compatible addition) and on
   `SerializationFormatPlugin`. The processor cannot instantiate a runtime format (Spring bean with dependencies), so the
   plugin declares the unit as well; `AvroFormat.TEMPORAL_PRECISION` is the single constant both return.
2. `FormatPrecisions` resolves a format's precision from its plugin; with no readable plugin it falls back to
   `MILLIS`, the coarsest precision of any shipped format.
3. `MotherWriter` takes the module's precision, `ConformanceTestPlugin` the precision of each event's format.
4. `TemporalComparators` in `prefab-test` carries the comparison used by the generated code.
<!-- SECTION:PLAN:END -->

## Implementation Notes
<!-- SECTION:NOTES:BEGIN -->
**Root cause.** Exactly as in the description; nothing else is lossy. Verified before the fix in
`avro/integration-tests/event-only`: after adding an Avro event with an `Instant`, only its generated
`TimestampedEventEventFormatConformanceTest` failed (`expected ...374427200Z`, actual `...292Z`); the other generated
tests (events without a temporal field) passed. That is the most likely reason that two of ten tests passed in the
consumer that reported it: the events without an `Instant` (or with `@Example` literals, which are whole milliseconds)
passed, those with one failed. I could not inspect that consumer. Both variants (`{Event}EventConformanceTest` with the
application's codec and `{Event}EventFormatConformanceTest` standalone) share the Mother factory and one
`addComparison`, so they behave the same; there is no second Mother path or encoding to align. Prefab generates no
conformance test and no Mother for `@StreamState` types, so there is no state variant to cover.

**Temporal types.** The Mother only populates `Instant`, `LocalDate`, `LocalDateTime` and `Duration` (`OffsetDateTime`,
`ZonedDateTime` and `LocalTime` get `null`, and Avro rejects `LocalDateTime`). `Instant` and `LocalDateTime` are
truncated; `LocalDate` has no time part. The conformance comparators nevertheless cover all six types so a field of
an application's own extension format, or a future Mother default, is compared at the declared precision too.

**One precision per module for the Mother.** A Mother is written once per type and shared by every event that
contains it, so a per-event precision would depend on which event the processor reaches first. The Mother therefore
uses the coarsest precision of all event and `@StreamState` formats of the compilation (`FormatPrecisions.coarsestOfModule`).
A mixed JSON and Avro module gets millisecond values in both; a JSON-only module is unchanged. The comparison is per
event and exact for that event's format.

**Central helper.** The Mother inlines `Instant.now().truncatedTo(ChronoUnit.MILLIS)` instead of calling a helper in
`prefab-test`, because a Mother may be generated without `prefab-test` on the classpath. The central place is the
single `MotherWriter.nowTruncated` method plus `FormatPrecisions`. The comparison is in `prefab-test`
(`TemporalComparators`), which the generated tests already depend on.

**Tests.** `AvroTemporalPrecisionTest` (avro-processor), `ConformanceTestPluginTest` (a test plugin declaring
`MILLIS`, and a default plugin), `TemporalComparatorsTest` (fixed nanosecond values, including "not looser than
declared"), and `AvroInstantPrecisionTest` in `avro/integration-tests/event-only`, which also runs the real generated
`TimestampedEvent` conformance tests. With the generator changes reverted, that module fails
(`theGeneratedMotherTruncatesWhateverTheClockPrecision` reads the generated Mother and fails on every host; the
generated conformance test fails on hosts with a finer clock).

**Version.** The repository is at `1.0.0-SNAPSHOT`; versions are set by `release.sh`, so no version was edited.
Downstream builds pick the fix up with the next snapshot or release.
<!-- SECTION:NOTES:END -->
