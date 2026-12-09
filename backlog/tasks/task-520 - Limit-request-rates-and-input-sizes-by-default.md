---
id: TASK-520
title: Limit request rates and input sizes by default
status: To Do
assignee: []
created_date: '2026-12-09 12:00'
labels:
  - security
  - rest
  - configuration
milestone: m-15
dependencies:
  - TASK-427
priority: high
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
AI-assisted attacks are cheap at volume: credential stuffing, enumeration and expensive queries. Prefab applies no
rate limit, no limit on search or filter text, and relies on Spring defaults for request sizes.
`TypeaheadQuery.initialsRegex` builds a pattern that grows with the input, so long search text costs more on
MongoDB. TASK-427 caps page sizes in services.

Add Prefab-managed limits with sensible defaults:
- a rate limit per principal (or per client IP for anonymous requests) on generated endpoints, answering 429 with
  `Retry-After`;
- a maximum length for full-text, typeahead and filter parameters;
- documented request-body and upload limits.

The rate limiter must work for one instance in memory and allow a distributed store; evaluate Bucket4j against a
small in-house limiter (minimal dependencies). A default limit that rejects legitimate traffic is a compatibility
break, so pick generous defaults, or make the limiter opt-in in 1.x and record the 2.0 default (decision-027).
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 Generated endpoints are rate limited per principal or anonymous client with `prefab.*` properties (enabled, capacity, refill period); exceeding the limit answers 429 with `Retry-After`
- [ ] #2 Search, typeahead and filter text longer than a configurable maximum is rejected with 400 in generated services, for every frontend
- [ ] #3 Request-body and multipart limits are documented, with secure defaults where Spring has none
- [ ] #4 Tests cover the limits, and a benchmark of typeahead with maximum-length input shows bounded cost
- [ ] #5 Configuration reference, feature guide, cheat sheet and recipe are updated; the changelog follows decision-027
<!-- AC:END -->
