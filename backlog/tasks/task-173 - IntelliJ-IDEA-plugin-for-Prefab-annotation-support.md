---
id: TASK-173
title: IntelliJ IDEA plugin for Prefab annotation support
status: To Do
assignee: []
created_date: '2026-05-08 16:37'
updated_date: '2026-12-07 15:00'
labels: []
dependencies: []
priority: low
ordinal: 154000
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Build an IntelliJ IDEA plugin that understands Prefab annotations. The plugin should provide annotation-aware inspections (flagging invalid combinations), navigation to generated artefacts, and endpoint preview hints — reducing the cognitive overhead of working with annotation-driven code generation.

**Update 2026-12-07 (external review).** A small first slice is worth more than a complete plugin: gutter icons
(`LineMarkerProvider`) on an `@Event` type that jump to every handler of it (`@EventHandler`, `@Multicast`, static and
view handlers), and on a handler that jumps back to the event and to the operations that publish it. That restores the
"Cmd+Click" navigation that a hand-written service facade has, which is the main IDE complaint about event-driven
code. The processor's metadata (or the model endpoint evaluated in TASK-509) could feed it, so the plugin need not
re-implement Prefab's rules.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 An IntelliJ IDEA plugin is published that understands Prefab annotations
- [ ] #2 The plugin provides inspections that flag invalid annotation combinations with quickfix suggestions
- [ ] #3 The plugin provides a 'Go to Generated Artefact' navigation action from an @Aggregate record
- [ ] #4 The plugin highlights which endpoints will be generated (method + path) as an inlay hint or gutter icon
<!-- AC:END -->

## Definition of Done
<!-- DOD:BEGIN -->
- [ ] #1 All acceptance criteria are tested
- [ ] #2 The build is green
- [ ] #3 Code is clean (refactored)
<!-- DOD:END -->
