---
id: TASK-424
title: 'Enforce @Security in generated services'
status: To Do
assignee: []
created_date: '2026-11-29 20:30'
updated_date: '2026-11-29 20:30'
labels:
  - frontend
  - security
milestone: m-8
dependencies: []
priority: high
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Authorization from `@Security` is rendered only as `@PreAuthorize` on generated controller methods (aggregates,
views, view commands, download, stream, autocomplete), so a second frontend or a hand-written adapter calling the
generated service skips it (decision-016, gap G1).

Enforce the same rule in the generated service for operations that are `Exposure.PUBLIC`, as defence in depth.
Method security on the service also applies to in-process callers of public operations (schedulers, hand-written
event handlers), which may have no authentication. Decide and document the compatibility path first: for example a
supported way to run as a system principal, or keeping enforcement in frontends with a conformance check that every
frontend renders `Access`. A generated secured facade was rejected in decision-016 unless this analysis shows the
service cannot be secured compatibly.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 Public operations of generated aggregate and view services enforce the operation's `@Security` rule when Spring Security is present; `INTERNAL` operations stay unsecured
- [ ] #2 In-process callers have a documented, tested way to call secured operations; the behaviour change is in the release notes
- [ ] #3 REST responses for denied calls are unchanged (status and problem body)
- [ ] #4 Reference docs, cheat sheet and the affected recipe describe where authorization is enforced
<!-- AC:END -->
