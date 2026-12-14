---
id: TASK-506
title: Suggest the closest name when an annotation refers to an unknown one
status: Done
assignee: []
created_date: '2026-12-07 15:00'
labels:
  - annotation-processor
  - developer-experience
milestone: m-14
dependencies: []
priority: medium
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Many annotations refer to other elements by name: `@Multicast(queryMethod, parameters)`, `@GetList(sorted =
@SortOrder(property))`, `@DisplayField`, `@Filter(parameter)`, `@CreateOrUpdate(update, lookupKey)`, `@AvscInterface(name)`,
`@EventMigration(from, to)` and others. When a name is wrong, the processor says so but stops there, for example
`Cannot find property '%s' on event %s` (`MulticastEventHandlerWriter`) or `[@GetList] sorted: unknown property '%s' on
%s` (`RestGetList`). Nothing in the processor suggests the intended name. TASK-172 made errors point at the element and
name the rule, but never added suggestions.

Add one shared helper that ranks candidates by edit distance (and case-insensitive or prefix matches, such as `customer`
for `customerId`), and use it in every "unknown name" diagnostic: "did you mean `customerId`?", or the list of valid
names when there are few and none is close. Collect the places with a search for the existing unknown-name messages.

Suggested by an external review (2026-12-07). The suggestion must never be applied automatically.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [x] #1 A shared helper suggests the closest candidate names for an unknown name
- [x] #2 Every processor diagnostic about an unknown property, method, parameter or schema name uses it
- [x] #3 A test per annotation asserts the suggestion in the message, and one asserts the message when no candidate is close
- [x] #4 The troubleshooting guide shows an example
<!-- AC:END -->

## Implementation Notes
<!-- SECTION:NOTES:BEGIN -->
**Helper.** `NameSuggestions` (`be.appify.prefab.processor.error`, annotation-processor) ranks candidates by Levenshtein
distance (commons-text, already on the processor classpath) on the lower-cased names. A candidate that differs only in
case, or that starts with the unknown name or the other way around (`customer` for `customerId`, minimum three
characters), counts as one edit. The tolerance is `max(2, length / 3)`. `hint` answers `Did you mean 'x'?`, else
`Valid names: 'a', 'b'.` when there are at most eight candidates, else nothing; `withHint` appends it to a message.
Ties break alphabetically so the output is deterministic. The processor only prints the text; it never applies it.

**Diagnostics covered** (each with a close-name test and a no-close-name test, or a list test):
`@Multicast` parameters, `@GetList(sorted)` (both the class-based and the operation-model path in `rest`),
`@Streaming(terminal)`, `@CreateOrUpdate(update, lookupKey)`, `@DisplayField` (thymeleaf), `@ViewOf` fields that have
no aggregate counterpart, `@Filter` full-text `language` (new `FullTextLanguages.names()`), the AVSC fields behind
`@Avsc(keyProperty)`, `@PartitioningKey` and the shared contract methods (`AvscPlugin` and the equal copy in
`KafkaPlugin`), and unknown frontend ids (`Frontends.unknownIdMessage`, which already listed the available ids; it now
adds the closest one). A side fix: `@GetList` sort property names were collected in a `HashSet`, so the list of valid
names would have varied; they are kept in declaration order.

**Not covered, and why.**
- `@Multicast(queryMethod)` (follow-up TASK-555): the processor does not check it. The method is looked up on the generated repository by
  javac, which reports its own `cannot find symbol`. A check needs the repository's declared methods and is a new
  validation rather than a suggestion on an existing one.
- `@AvscInterface(name)` (follow-up TASK-555) and `@EventMigration(from, to)`: a name that matches no schema is silently ignored today, and
  `from`/`to` are versions, not names. Adding the missing check is separate work.
- `@Filter(parameter)` is a free name and `RestBinary` download fields were already resolved by the operation model.
- The `KafkaPlugin` copy of the AVSC messages has no test of its own (the kafka module has no AVSC fixtures); it shares
  the message code with `AvscPlugin`, which is tested.

**Docs.** `troubleshooting.md` entry (replaces the stale `Cannot map event property to query parameter` heading with the
real message) and a changelog line. No public annotation, generated artefact or configuration changed, so the cheat
sheet, recipes and benchmark need no update; `FullTextLanguages.names()` is an additive public method.

**Note.** The id TASK-506 is also used by a completed task (`backlog/completed/`, Avro conformance tests); the files
differ by name, so nothing was renamed.
<!-- SECTION:NOTES:END -->

## Definition of Done
<!-- DOD:BEGIN -->
- [x] #1 All acceptance criteria are tested
- [x] #2 The build is green
- [x] #3 Code is clean (refactored)
<!-- DOD:END -->
