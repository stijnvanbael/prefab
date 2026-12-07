---
id: TASK-506
title: Suggest the closest name when an annotation refers to an unknown one
status: To Do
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
- [ ] #1 A shared helper suggests the closest candidate names for an unknown name
- [ ] #2 Every processor diagnostic about an unknown property, method, parameter or schema name uses it
- [ ] #3 A test per annotation asserts the suggestion in the message, and one asserts the message when no candidate is close
- [ ] #4 The troubleshooting guide shows an example
<!-- AC:END -->

## Definition of Done
<!-- DOD:BEGIN -->
- [ ] #1 All acceptance criteria are tested
- [ ] #2 The build is green
- [ ] #3 Code is clean (refactored)
<!-- DOD:END -->
