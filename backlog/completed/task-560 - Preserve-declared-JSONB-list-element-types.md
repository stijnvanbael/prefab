---
id: TASK-560
title: Preserve declared JSONB list element types
status: Done
assignee: []
created_date: '2026-12-22 15:21'
labels:
  - bug
  - postgres
dependencies: []
priority: high
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Spring Data JDBC supplies PGobject as the binding type for JSONB properties, losing the declared
generic element type. Inferring a polymorphic list's base type from its first item writes incorrect
Jackson name-based IDs when subsequent items implement another version-specific subinterface.
Carry the property's declared type through the persistence write path without changing the JDBC binding.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [x] #1 Saving a mixed List<HistoryEntry> writes entry.v1 and entry.v2 in either order
- [x] #2 Both orders round-trip to the original concrete records without JsonTypeName
- [x] #3 JSONB remains bound as PGobject with JDBCType.OTHER
- [x] #4 Empty, null and ordinary non-document lists preserve their existing behavior
<!-- AC:END -->

## Implementation Plan

<!-- SECTION:PLAN:BEGIN -->
Exercise the actual Spring Data JDBC parameter creation path without a database. Preserve declared
property metadata before Spring reduces it to the column binding class. Keep serialization in
PrefabMappingJdbcConverter, and leave non-document values unchanged. Update the JSONB reference.
Spring's SqlParametersFactory has private population methods and package-private write hooks, so
avoid duplicating that implementation or introducing classes in Spring-owned packages.
<!-- SECTION:PLAN:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
- Reproduced both incorrect second-element IDs through DefaultDataAccessStrategy and Spring's
  SqlParametersFactory, with only JDBC execution mocked.
- PrefabPersistentEntity's accessor supplies a transient, delegating JsonbList view carrying the
  property's TypeInformation. The original aggregate and ordinary list values remain unchanged.
- PrefabMappingJdbcConverter uses that declared generic type for the Jackson writer, while
  getColumnType still returns PGobject and the SQL parameter remains JDBCType.OTHER.
- Preserve nested generic arguments for both serialization and deserialization. Untyped direct
  converter calls keep their existing inference fallback.
- Regressions cover both list orders on insert and update, exact registered IDs, concrete record
  round-trips, null/empty lists, a null first element, nested generic elements and ordinary accessors.
- Focused Maven persistence/converter/mapping/configuration tests pass on Java 25. AgentGuidanceBundleTest
  and WorkspaceFactoryTest pass. RecipeDocumentationTest hits the existing Windows CRLF budget failure
  in untouched testing-with-generated-helpers.md (3021 versus 3000), already tracked as TASK-557.
- No new annotation, generated artefact, application workflow or breaking contract: this restores
  the existing JSONB polymorphism contract. Reference and cheat-sheet guidance are clarified; no
  existing recipe, benchmark intent or upgrade recipe changes are needed.
<!-- SECTION:NOTES:END -->
