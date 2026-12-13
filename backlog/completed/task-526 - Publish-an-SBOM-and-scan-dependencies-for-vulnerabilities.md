---
id: TASK-526
title: Publish an SBOM and scan dependencies for vulnerabilities
status: Done
updated_date: '2026-12-13 18:00'
assignee: []
created_date: '2026-12-09 12:00'
labels:
  - security
  - build
  - ci
milestone: m-15
dependencies: []
priority: medium
references:
  - backlog/decisions/decision-033 - SBOM-and-dependency-vulnerability-gate.md
  - .github/workflows/dependency-scan.yml
  - osv-scanner.toml
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
AI tooling shortens the time between a published CVE and a working exploit. Prefab has Dependabot, but no
inventory of what it ships and no vulnerability gate. Applications built with Prefab inherit its dependencies and
need the same.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [x] #1 The release publishes a CycloneDX SBOM for every module
- [x] #2 CI scans dependencies (for example OSV-Scanner) and fails on known high or critical vulnerabilities with a documented suppression file
- [x] #3 `prefab-maven-plugin` offers application projects the same SBOM generation with minimal configuration (aligned with TASK-502)
- [x] #4 `backlog/docs` describe the release artefacts and the application setup
<!-- AC:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
**Already on GitHub** (checked with the API before starting): Dependabot alerts and security updates, secret scanning with
push protection, CodeQL (default setup) and the automatic Maven dependency submission. Open Dependabot alerts: none (TASK-551
patched the transitive libraries). None of these produces a file a customer can scan or fails a build, so they stay as they
are and this task adds the SBOM and the gate. Design and trade-offs: decision-033.

1. **Release SBOMs.** `cyclonedx-maven-plugin` 2.9.3 in the parent pom and in the BOM pom (no parent), execution `sbom` at
   `package`, JSON only, attached with classifier `cyclonedx`. `ReleaseBundle` requires `<artifact>-<version>-cyclonedx.json`
   (with signature and checksums) for every manifest entry, `check_release_artifacts.py` checks each `target/bom.json`. A real
   `release.sh --dry-run` verifies 548 files, 28 of them SBOMs; the examples are not in the bundle.
2. **Pitfalls found while testing.** Declaring the plugin activates the execution that `spring-boot-starter-parent` manages for
   it (an embedded "application" SBOM plus a second attachment with the same classifier: `already attached`); the parent turns
   it off with `<phase>none</phase>`. The plugin skips modules that skip deploy, so `skipNotDeployed=false` is needed to scan the
   examples. The development profile skips the goal (it needs network access) with our own `prefab.sbom.skip`, not
   `cyclonedx.skip`, which would also disable Spring Boot's execution in an application that inherits from this pom.
   `provided` dependencies (processors) are left out as well as test ones. `check_release_artifacts.py` ignored the root pom
   (`reactor()` drops it), so it registers the parent explicitly.
3. **Scan.** `dependency-scan.yml`: builds with `-Dprefab.sbom.skip=false`, pinned and checksum-verified OSV-Scanner v2.7.1 over
   all 38 `target/bom.json`, then `osv_gate.py` (CVSS >= 7.0, severity label as fallback, unscored only warns, validates that
   every suppression has an id, a reason and an end date at most a year ahead). Separate workflow on purpose: runs on pom
   changes, on `main` and daily, so a new advisory does not block unrelated pull requests; consequently not a required check.
   Verified locally with the real binary: a synthetic SBOM (log4j-core 2.14.1, guava 32.0.1) fails with the fixed versions,
   a suppression hides its advisory, an expired suppression does not, and the real reactor passes. The sandbox cannot reach
   `api.osv.dev`, so the local runs used OSV-Scanner's offline database (same data); the first run on GitHub is the first one
   against the API.
4. **Applications.** New goal `prefab:sbom` (default phase `prepare-package`) runs the same CycloneDX plugin and version
   through `BuildPluginManager` and writes `META-INF/sbom/application.cdx.json` (Actuator's location) plus the attachment. Running
   it for real against a throwaway project found what the mocked unit test could not: a delegated goal needs the descriptor's
   default configuration merged in, or it finds no project. `BuildToolingContractTest` pins the goal, phase and property.
5. **Docs.** `modules.md` (release artefacts), `getting-started.md` (application setup), cheat sheet row, `compatibility.md`,
   `CONTRIBUTING.md` (release bundle, scan policy, local reproduction), CHANGELOG. `ci_plan.py` leaves the scan workflow and
   `osv-scanner.toml` to the scan itself.

Deliberately not done, to be stated in the pull request: no recipe (the recipe rules demand a build-verified Java example and
this is build configuration only; the cheat sheet row carries the instruction) and no benchmark task (the benchmark scores
generated application behaviour with hidden Docker-backed acceptance tests; the goal changes none).
Environment cache key updated to `poms=a4b2a7912f9d` with `update_environment`.
<!-- SECTION:NOTES:END -->
