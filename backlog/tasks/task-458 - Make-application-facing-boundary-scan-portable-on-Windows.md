---
id: TASK-458
title: Make application-facing boundary scan portable on Windows
status: To Do
assignee: []
created_date: '2026-12-04 10:40'
updated_date: '2026-12-07 12:00'
labels:
  - testing
  - portability
milestone: m-14
dependencies: []
priority: medium
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
The application-facing API boundary scan excludes generated files using the literal `/target/` in path strings.
On Windows, paths use backslashes, so locally built example output is scanned as handwritten application material
and produces false positives for generated-code support types.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 Generated files beneath a `target` path segment are excluded on Windows and Unix without excluding similarly named directories
- [ ] #2 Handwritten example and benchmark sources remain subject to the application-facing API boundary check
- [ ] #3 Regression coverage demonstrates the path filtering behavior
<!-- AC:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
Observed while validating TASK-412: `ApplicationFacingMaterialTest.exampleApplicationsDependOnlyOnApplicationFacingTypes`
failed on generated sources in `examples/*/target`, while the targeted benchmark scan passed. Inspect
`ApplicationFacingMaterialTest.javaFiles` and use path segments rather than platform-specific string separators.
<!-- SECTION:NOTES:END -->
