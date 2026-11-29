---
id: TASK-432
title: Renumber duplicate decision-015 and TASK-423 records
status: To Do
assignee: []
created_date: '2026-11-30 06:30'
updated_date: '2026-11-30 06:30'
labels:
  - backlog
milestone: m-8
dependencies: []
priority: medium
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Two pull requests merged on 2026-11-29 picked the same next free ids, so `main` holds two records each:

- `backlog/decisions/decision-015 - Pluggable-serialization-format-contract.md` (TASK-407) and
  `backlog/decisions/decision-015 - Response-field-omission-as-a-frontend-neutral-contract.md` (TASK-042);
- `backlog/tasks/task-423 - Move-the-Avro-format-from-prefab-core-to-prefab-avro.md` and
  `backlog/tasks/task-423 - Omit-fields-of-value-objects-from-generated-responses.md`.

References such as "see decision-015" in TASK-127, TASK-411, TASK-412, TASK-413 and TASK-415 are ambiguous, and
Backlog.md tooling keys records by id. Give one record of each pair the next free id and update every reference to
it. TASK-411's records already use decision-016 and TASK-424 to TASK-431, so the renumbered records must take ids
after those.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 Every decision and task id in `backlog/` is unique
- [ ] #2 Every reference to a renumbered record points at its new id, and references to the record that kept its id are unambiguous
<!-- AC:END -->
