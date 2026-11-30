---
id: TASK-432
title: Renumber duplicate decision-015 and TASK-423 records
status: Done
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
- [x] #1 Every decision and task id in `backlog/` is unique
- [x] #2 Every reference to a renumbered record points at its new id, and references to the record that kept its id are unambiguous
<!-- AC:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
- The serialization-format ADR keeps `decision-015` and the Avro-move task keeps `TASK-423`, because most references
  (source Javadoc, `extension-points.md`, TASK-021/126/275/407/408/409/410) point to them.
- Response-field omission ADR is now `decision-018`; the value-object omission task is now `TASK-434`
  (`TASK-433` was already taken).
- Updated references in TASK-042, TASK-127, TASK-411 (and its prototype README), TASK-412, TASK-413, TASK-415,
  decision-016 and the renumbered records themselves.
- Verified: no duplicate ids remain (only `.NN` subtask files share a prefix).
<!-- SECTION:NOTES:END -->
