# Contributing to Prefab

Thank you for taking an interest in Prefab! This guide covers everything you need to become an
effective contributor: the repository layout, how to build and test the project, and how to write
your own code-generation plugin.

---

## Table of Contents

- [Project Structure](#project-structure)
- [Building the Project](#building-the-project)
- [Running the Tests](#running-the-tests)
- [Writing a PrefabPlugin](#writing-a-prefabplugin)
- [Coding Standards](#coding-standards)
- [Submitting Changes](#submitting-changes)

---

## Project Structure

The repository is a multi-module Maven project. Every module produces a separate artifact under the
`be.appify.prefab` group ID.

```
prefab/
├── core/               # Framework types, annotations (@Aggregate, @Event, …), interfaces
├── annotation-processor/  # Compile-time code generator — PrefabProcessor + all plugins
├── postgres/           # Spring Data JDBC + Flyway + PostgreSQL persistence support
├── mongodb/            # Spring Data MongoDB persistence support
├── kafka/              # Apache Kafka producer/consumer configuration
├── avro/               # Avro serialization/deserialization runtime support
├── avro-processor/     # AVSC schema → Java record code generation (annotation processor)
├── pubsub/             # Google Cloud Pub/Sub support
├── sns-sqs/            # AWS SNS publisher + SQS consumer support
├── streams/            # Backend-neutral Streams DSL and topology test API
├── streams-kafka/      # Kafka Streams backend for the Streams DSL
├── security/           # Spring Security + OAuth2 integration
├── openapi/            # SpringDoc OpenAPI / Swagger UI
├── async-api/          # AsyncAPI specification generation
├── test/               # Testcontainers-based integration test support + test utilities
├── maven-plugin/       # prefab-maven-plugin: installs version-matched agent guidance into application projects
├── examples/           # Shop showcase and its technology variants (see examples/README.md)
├── benchmark/          # Agent benchmark: how well AI agents build Prefab apps (backlog/docs/benchmark.md)
├── processor-timings/  # Compiles a synthetic model and records where the processor spends its time (backlog/docs/processor-timings.md)
└── backlog/            # Project backlog, decisions, and developer guide
    └── docs/           # Developer Guide (index: backlog/docs/developer-guide.md)
```

### Key source directories in `annotation-processor`

```
annotation-processor/src/main/java/be/appify/prefab/processor/
├── PrefabProcessor.java      # Main annotation processor entry point
├── JavaFileWriter.java       # Writes generated main-source files via the APT Filer
├── TestJavaFileWriter.java   # Writes generated test-support files to prefab-test-sources/ in the build directory (target/)
├── PrefabPlugin.java         # Plugin interface (ServiceLoader-based extension point)
├── PrefabContext.java        # Processing context passed to every plugin
├── ClassManifest.java        # Rich model of a single @Aggregate class
├── rest/                     # HTTP layer plugins (Create, Update, Delete, GetById, GetList, …)
├── event/                    # Event consumer and schema plugins
├── dbmigration/              # Flyway / MongoDB migration plugins
├── audit/                    # Audit field population plugin
├── tenant/                   # Multi-tenancy plugin
└── mother/                   # Test object-mother generation plugin
```

---

## Building the Project

**Prerequisites:** Java 21+, Maven 3.9+, Docker (required only for integration tests). CI builds on JDK 25 with
`maven.compiler.release=21`, so any JDK from 21 up works locally and the output stays Java 21 compatible. The supported
JDK range and what CI verifies on which JDK are in `backlog/decisions/decision-028`.

```bash
# Full build — skips integration tests
mvn install -DskipTests

# Full build including all tests (only for cross-cutting changes or explicit full verification)
mvn verify
```

### Test logs

The test log is meant to show failures, so expected output is kept out of it. One shared configuration,
`.mvn/test-logging/logback-test.xml`, lowers a few named loggers for every module (Kafka and Avro configuration dumps,
start-up warnings about defaults a test does not care about). The root logger stays on INFO, so an unexpected exception
still prints with its stack trace. Set a logger back from the command line when you need it, for example
`mvn test -Dlogging.level.org.apache.kafka.common.config.AbstractConfig=INFO`.

A test that makes the code under test log an error on purpose captures that logger with `LogCapture` (the test-jar of
`prefab-core`), asserts the message where it carries meaning and keeps the output out of the build log. Silence one
logger for one test, never a whole module. The showcase configures `error.handling` so that a client error (4xx) is one
warning line and only a server error (5xx) writes a stack trace, so tests that send invalid requests stay quiet.

### Preparing a Maven Central release

The Release workflow uses a dedicated GitHub App installation token, not `GITHUB_TOKEN`, for its pushes and
GitHub Release. Install a release-only App on this repository with **Contents: read and write**, store its App ID
in the repository variable `RELEASE_APP_ID` and its private key in the repository secret `RELEASE_APP_PRIVATE_KEY`.
Configure the App as a bypass actor for every ruleset protecting `main`, including required status checks and
pull-request requirements. A classic branch-protection rule may not offer the needed App bypass for all checks;
use an appropriate ruleset instead. Keep the normal checks enforced for other actors. Repository administrators
must configure and verify the installation and rules: workflow permissions alone do not grant bypass access.
The workflow refreshes the installation token before GitHub operations because the full release build or Central
publication can outlast an installation token's one-hour lifetime.

The Release workflow runs `release.sh` on `main`. It builds the full reactor, including showcase variants and the
benchmark, and stages a signed Central bundle without uploading it. `release/central-artifacts.txt` is the explicit
allowlist of published coordinates and classifiers. Before the script commits or pushes a release tag, the guard checks
the complete ZIP, nonempty signature files, source and Javadoc JARs, and checksums. Every file in a release counts
against a monthly publishing budget, so the bundle carries only the MD5 and SHA-1 checksums Central requires, and the
guard rejects SHA-256 and SHA-512 files; each new published artifact adds about six files. Central validates the
signatures cryptographically after upload. The script rechecks and uploads those exact ZIP bytes using the Central Publisher API.
For release-related changes CI runs the release dry run (below) in its own job: it builds the release bundle of the
whole reactor without tests and verifies it, including the source and Javadoc JARs of every published module, without
uploading anything. The dependency-only starters package a small documentation index instead of invoking Javadoc on
their package-only sources.

Every published artifact, the parent and the BOM included, also ships its CycloneDX SBOM (TASK-526) as
`<artifact>-<version>-cyclonedx.json`. The parent pom and the BOM pom (which has no parent) declare
`cyclonedx-maven-plugin` for it; it runs in the `package` phase and is signed and checksummed with the other files.
The development profile sets `prefab.sbom.skip`, because the goal needs network access, so local and CI test builds
do not run it: the release profile (`-P '!development'`) does, and `-Dprefab.sbom.skip=false` switches it on anywhere.
Use `prefab.sbom.skip`, not `cyclonedx.skip`, which would also switch off the SBOM that the Spring Boot parent
configures for an application. The bundle guard requires the file, and rejects the XML variant: the SBOM adds four files
per published artifact (the file, its signature and the two checksums), against the monthly budget above, and one
format is enough. `check_release_artifacts.py` reads each module's `target/bom.json` and checks that it is a CycloneDX
document of that module and version. The Spring Boot parent also manages an execution of the plugin that embeds an
"application" SBOM in the jar; the parent pom turns it off (`<phase>none</phase>`), because a library has no use for it.
Users find the file as described in [Modules](backlog/docs/modules.md#software-bill-of-materials-of-the-prefab-artifacts).

Configure these repository secrets for publishing. The workflow checks them, together with the App settings above,
before it does anything else.

| Secret             | Content                                                                    |
|--------------------|----------------------------------------------------------------------------|
| `CENTRAL_USERNAME` | Username of a Central Portal user token                                    |
| `CENTRAL_PASSWORD` | Password of that user token                                                |
| `GPG_PRIVATE_KEY`  | ASCII-armored private signing key; its public key must be on a key server  |
| `GPG_PASSPHRASE`   | Passphrase of that key                                                     |

The workflow hands the Central token to `release.sh` as `MAVEN_USERNAME` and `MAVEN_PASSWORD`, and the passphrase as
`MAVEN_GPG_PASSPHRASE`.

Prefab follows the [Semantic Versioning policy](CHANGELOG.md#versioning-policy). Before each release, add the
matching `## x.y.z` section to `CHANGELOG.md` with non-empty `### Breaking Changes`, `### New Features`, and
`### Bug Fixes` categories; use `- None.` to explicitly mark an empty category. `release.sh` validates this section
before changing versions or creating a tag, and refuses to release if it is missing or incomplete.

The workflow requests automatic Central publication and waits for the deployment to reach `PUBLISHED` before recording
the publication or creating the GitHub Release. The deployment ID and tag commit are recorded in
`release/central-publications.tsv`; this record is the durable guard against publishing or tagging the same version
again. Release notes use the matching `CHANGELOG.md` section and include Maven coordinates, documentation links, and a
breaking-change/upgrade-guidance section. Stable versions
are marked as the latest GitHub Release; a semantic-version prerelease suffix (for example `1.2.3-rc.1`) is explicitly
marked as a prerelease. The tag remains the plain version without a `v` prefix.

If GitHub Release creation fails after Central publication, rerun the Release workflow with the same version inputs;
the publication record makes the rerun skip Maven publication and tag creation. If a run stops after pushing the tag
but before recording publication, inspect the Central Portal first. For a deployment confirmed as `PUBLISHED`, dispatch
the workflow with its deployment ID in **Confirmed Central deployment ID**; the script verifies that state and resumes
without uploading or retagging. Check in Central that the ID belongs to the exact release version and its intended
coordinates; the script checks the deployment's state, not its contents. Failed or ambiguous Central deployments must
be resolved in the Central Portal before recovery. Never publish a GitHub Release for an unconfirmed deployment or
republish an already released GAV. If staging
or the guard fails before the push, inspect the working-tree version edits and correct the cause before trying again.

**Tests in a release.** CI already ran the tests of the commit being released, so `release.sh` does not repeat them
when the latest CI `build` check of that commit (GitHub Actions, looked up through the check-runs API with the
workflow's `github.token`, hence `checks: read`) succeeded: it builds the bundle with `-DskipTests`. For a commit CI
never saw, or whose check is missing, still running, failed or unreadable, the script says so and runs the full test
suite before it pushes anything. Dispatch the workflow with **Run tests** (or pass `--run-tests`) to force the full run
anyway. This relies on CI's affected-module selection on `main`: if a release must be verified by every module's tests
(for example after a long series of changes that CI each verified in part), force the run. The Central wait is
unaffected.

**Dry run.** `bash release.sh --dry-run [--skip-changelog] [release-version [next-development-version]]` (or the
workflow's **Dry run** input) does everything a release does before its first push, in this order: validates the
changelog and upgrade recipes (unless `--skip-changelog`, which CI uses because the section is written at release time),
sets the release version, builds the signed bundle with a throwaway GPG key in a temporary keyring, runs
`ReleasePublisher verify`, and runs `.github/scripts/check_release_artifacts.py`. It needs no credentials and no
`main` checkout, never pushes, tags or uploads, skips the tests unless `--run-tests` is given, and restores the POM
versions afterwards (the working tree must be clean). The bundle guard checks the signatures and checksums of every
artifact, the source and Javadoc JARs, and in each deployed POM the name, URL, licenses, developers and SCM (a POM may
inherit all but the name from a parent in the bundle) and the absence of snapshot references. Central validates the
signatures cryptographically after the upload, which only the real key can show. CI runs the dry run when a change
touches `release.sh`, `release/`, the release workflow, or any POM. It takes about 4.5 minutes without the tests.

The workflow pushes the release commit to `main` before creating and pushing the tag. A rejected main push therefore
does not reserve the release number: correct the App installation or bypass configuration and rerun with the same
version inputs. If the main push succeeded but the tag push failed, rerun with the same inputs while that release
commit is still the tip of `main`; the script rebuilds and verifies it before creating the tag. If the tag exists but
there is no publication record, inspect Central before choosing recovery. If no version was published and no
deployment for it is active (resolve or remove failed deployments first), select **Retry unpublished** with the same
version inputs. This rebuilds from the tagged commit, requires the tag to be the current `main` tip, and uploads once.
Do not select it for an ambiguous upload or an existing publication. If the deployment was published, use the
confirmed deployment ID instead, not **Retry unpublished**. If `main` moved, stop and reconcile the release manually;
the workflow will not rebuild a different commit as the tagged release. These recovery options do not configure
branch-rule bypass: a rejected publication-record push requires correcting that configuration before resuming.

When adding or removing a public artifact, review `release/central-artifacts.txt` alongside its POM. Keep internal
examples, integration fixtures, and benchmark out of publication, but do not remove them from the reactor. The
release snapshot check covers tracked build POMs, not the standalone backlog prototypes or benchmark template.
For both release and next-development bumps, the script selects every `be.appify.prefab` artifact at the current
reactor version, including the standalone BOM, then updates the separate `prefab.version` properties.
Run the guard's focused tests with:

```bash
mkdir -p target/release-tools
javac -d target/release-tools release/ReleaseBundle.java release/ReleasePublisher.java release/ReleaseBundleTest.java
java -cp target/release-tools ReleaseBundleTest
node release/test-github-app-token.mjs
bash release/test-release-flow.sh
```

### Building a single module

```bash
cd annotation-processor
mvn test
```

---

## Running the Tests

Run the smallest checks that cover the change, locally and in CI. Select individual test classes for narrow fixes
and affected modules for broader changes; include downstream consumers when production code changes. Build prerequisites
without running their tests when required. Do not run full-reactor tests for documentation, instructions or isolated
module changes. Shared build changes or genuinely cross-cutting impact can justify a full run.

CI selects verification using `.github/scripts/ci_plan.py`. It reads reactor dependencies (including parents and
processor paths), expands production changes to downstream modules, and includes showcase variants that copy changed
showcase sources/tests. Test-only changes stay in their module unless those tests are shared (copied showcase tests or
exported test JARs). Documentation changes run the recipe/workspace contract tests, while contributor-only changes skip
Maven. Release guards run for release inputs; root build configuration, CI selector changes, missing diff history and
unknown paths conservatively trigger full verification. Superseded runs on the same ref are cancelled. Start the CI
workflow manually for an explicit full run; the Release workflow still builds the full release reactor, without its tests when CI already verified the commit.

The selected modules are verified in parallel jobs (`Verify <group>`), one per module group. The groups are listed in
`GROUPS` in `ci_plan.py`, balanced by measured test time; a module that is in no group runs in the group `other`, so a
new module is never skipped. Each job builds the prerequisites of its own modules with tests skipped and then verifies
them. Every job runs on its own runner and therefore on its own Docker daemon, which keeps the container-backed tests
apart: they use fixed container names (see `TestContainerNameResolver`) and must not run in parallel on one daemon, so
do not use `mvn -T` for them. When you add a module, add it to the group whose containers it shares, or to a group with
little test time. Separate jobs verify the upgrade recipe, the documentation and boundary contracts, and the release
inputs (the release dry run of the whole reactor). The `build` job at the end is the single check
to require on a pull request: it fails when any of those jobs failed or was cancelled and passes when they were skipped
because nothing needed them.

Every job that builds with Maven uses the local action `.github/actions/maven-cache` instead of the cache of
`actions/setup-java`. It caches `~/.m2/repository` under a key made of the job kind (`scope`) and a hash of all
`pom.xml` files, and falls back to the most recent cache of the same kind, then of any kind, so a changed pom downloads
only the difference. The artifacts of Prefab itself are not cached. It also sets `MAVEN_ARGS` so that Maven retries a
rate limited download 4 times, waiting 10, 20, 30 and 40 seconds; Maven already honors a `Retry-After` header, but
Maven Central does not send one, and a longer window only makes a blocked build hang silently. It sets
`aether.enhancedLocalRepository.trackingFilename` to a name that does not exist, so Maven ignores which repository ID an
artifact was downloaded from: third-party poms declare Maven Central a second time as `maven-central`, and an artifact
cached under that ID is otherwise "present, but unavailable" to a job that builds only some modules, which then
downloads it again.

The first run after a pom change used to be cold on every parallel job at once, and Maven Central rate limits that
(HTTP 429); caches of a pull request are not visible to `main`, so the pull request alone never shows it. The job
`Warm the Maven cache` therefore runs first in `ci.yml`. With an exact cache match it only restores the cache and
ends. Without one it builds the whole reactor the way the verify jobs do and runs the tests of `core` and
`avro-processor`, which makes Maven download the Surefire test provider (resolved only when tests run), and the integration
test of `rest/integration-tests/no-rest-application`, whose Failsafe version (3.5.4) needs a provider of its own (test
failures are ignored there: only the download matters), and saves the
cache. `avro-processor` is there because Surefire adds `junit-vintage-engine` to the provider of a module with JUnit 4
on its test classpath, and only that module's run downloads it. `dependency:go-offline` is not enough: it misses
annotation processor dependencies. The same job downloads the tooling of `release.sh`: the release-profile build
(`clean deploy -P '!development'`, which runs the source, Javadoc and signing plugins), the `versions` and `help` plugins
and, in a run of its own, the `versions` plugin of the BOM. The BOM has no parent, so Maven resolves the newest
version of that plugin from the repository metadata instead of the one the Spring Boot parent manages. The `Verify`
jobs and `Verify the release inputs` restore that cache (`mode: restore`) and never save it: the release job used to
keep a cache of its own that only a successful run saved, so while it failed on a cold cache it never got one. The
scope of the shared cache carries a version (`ci-v3`) because the key is only a hash of the poms, and an older cache
would be an exact hit that lacks new downloads: raise it when the warm steps change. The other jobs need other
artifacts (the OpenRewrite recipe) and keep a cache of their own (`scope`), which they fall back to the most recent
cache of any kind from. If the warm job fails, the jobs behind it are skipped and it
is the single failure to look at. Use the action, and not `cache: maven`, in a new job or workflow, with a `scope` of
its own; a job that runs in parallel with many others should restore the cache that a job before it filled.

A warm cache lowers the chance of a rate limit but cannot remove it, and a refused download says nothing about the
change under test. Every Maven step in `ci.yml` therefore runs through `.github/scripts/ci_retry.py`, so such a failure
is never a red check:

- A step that failed on a *download problem* (an `[ERROR]` line of Maven about a failed transfer with HTTP 429, 502-504,
  a timeout or a dropped connection as the cause) runs again after 60 and then 120 seconds, and the job stays in
  progress. Maven continues at the module that failed (`-rf`), so finished modules are not built again; other commands
  start over. The log (`--log`) holds every attempt, and the job summary only the modules of the last one.
- When all 3 attempts failed that way, the script cancels the workflow run through the API and the check shows as
  cancelled. The `build` job is skipped on a cancelled run (`if: !cancelled()`), like on a run that a newer push
  replaced. Re-run the run when Maven Central answers again. Without the token, or when GitHub refuses (a pull request
  from a fork has a read-only token), the step fails as before.
- Every other failure, a compile error or a failing test, ends the step at once with its own exit code. A warning about
  a download that Maven retried and then got never counts.
- The jobs that use the script have `actions: write` (to cancel) and pass the token as `CI_RETRY_TOKEN`, which the script
  removes from the environment of the command it runs. Use the script for every new Maven step in `ci.yml`.

While the build runs, each verify job pulls the container images its modules' tests start in the background
(`.github/scripts/ci_images.py` reads them from the Java sources of those modules and their dependencies, so a new
image needs no change there). A failed pull is only reported; the tests pull what is missing themselves.

### Reading the CI output

The verify jobs keep the Maven log short: `-Dmaven.test.redirectTestOutputToFile=true` sends what a test prints to
`target/surefire-reports/<class>-output.txt`, so the log holds the results, the failures and their stack traces.

- **A failed job uploads its Surefire reports** as the artifact `surefire-reports-<group>` (7 days), with the XML,
  text and `-output.txt` file of every test class. Download it from the run page when the log does not explain a
  failure. Run `mvn -Dmaven.test.redirectTestOutputToFile=true ...` locally to get the same layout.
- **The job summary** (bottom of the run page, per `Verify <group>` job) lists the module durations from the Reactor
  Summary, the ten slowest test classes, the number of container starts and of Maven warnings. It is written by
  `.github/scripts/ci_summary.py` (tests: `test_ci_summary.py`); run it on a local log to preview:
  `mvn verify ... | tee verify.log; python3 .github/scripts/ci_summary.py --log verify.log`.
- **The duration budget:** a test class that takes more than 30 s produces a `Slow test class` annotation on the run.
  Make it faster (stub the slow dependency, start a container once, do not wait for a timeout), or add it to
  `.github/ci-duration-allowlist.txt` as `fully.qualified.ClassName: reason`; an entry without a reason is rejected.
  A run that takes more than 50 % longer than its last known time (`.github/ci-duration-baselines.json`, seconds of
  the Maven run per group) produces a `Slow run` annotation; update the baseline when a change makes the run slower on
  purpose or faster for good. The checks only annotate for now; `--strict` makes them fail the step once they have
  proved stable.
- **JDK coverage:** see decision-028. The required checks run on JDK 25; the job `Test the annotation processor on
  JDK 21` is an extra, non-required check of the minimum supported JDK.
- **Dependabot** lists every module of the reactor (`test_dependabot.py` fails when a new module is missing) and the
  local composite actions.

### Scanning dependencies for vulnerabilities

The workflow `.github/workflows/dependency-scan.yml` (TASK-526) fails on a known vulnerability with a CVSS score of 7.0
(high) or more in what Prefab ships. It builds the reactor with the SBOMs switched on (`-Dprefab.sbom.skip=false`: the
same files the release publishes, plus those of the example applications, which show a realistic classpath), runs a
pinned and checksum-verified [OSV-Scanner](https://google.github.io/osv-scanner/) over every `target/bom.json`, and
`.github/scripts/osv_gate.py` applies the threshold, because OSV-Scanner fails on any advisory. An advisory without a
score falls back to the severity label of its database entry; one without either is reported as a warning only.
Test and `provided` dependencies are not scanned, because they are not in the SBOMs.

It is not a job of the `CI` workflow on purpose: a new advisory can turn the scan red without any change in the
repository, and that must not block a pull request that touches no dependency. It runs when a `pom.xml`, the
suppression file or the scan itself changes, on `main`, and every day (04:23 UTC), which is what finds an advisory
published after the last change. Because of the path filter it is not a required check; look at it on a pull request
that changes a dependency, and at the daily run on `main`. The run uploads the SBOMs and the scanner's JSON report as
the artifact `sbom-and-scan-report` (30 days), and writes the findings to the job summary.

When it fails:

1. **Upgrade the dependency.** The version of a managed library is a property in the root `pom.xml`; a transitive
   library that no pom declares is pinned in `dependencyManagement` there and in `bom/pom.xml` (TASK-551; `BomTest`
   keeps both in step), which is where Dependabot can update it. The summary names the fixed versions.
2. **Suppress it only when nothing can be upgraded yet**, or the vulnerable code cannot be reached. Add an
   `[[IgnoredVulns]]` entry to `osv-scanner.toml` with the `id` the scan reports, a `reason`, and `ignoreUntil`, at most
   a year ahead; after that date the scan fails again. `osv_gate.py` rejects an entry without all three. Say in the pull
   request why it is safe, and open a backlog task for the upgrade.

Reproduce a run locally (needs network access, and OSV-Scanner on the path):

```bash
mvn package -DskipTests -Dprefab.sbom.skip=false
osv-scanner scan source --config osv-scanner.toml --format json --output-file osv-report.json \
  $(find . -path '*/target/bom.json' -not -path './backlog/*' -printf '-L %p ')
python3 .github/scripts/osv_gate.py osv-report.json --suppressions osv-scanner.toml
```

Raise `OSV_SCANNER_VERSION` and `OSV_SCANNER_SHA256` (from the `osv-scanner_SHA256SUMS` of the release) in the
workflow together; Dependabot does not see them.

The scan complements what GitHub provides for this repository, which stays enabled: Dependabot alerts and security
updates (alerts need a dependency a pom declares, which is why TASK-551 declares the patched transitive libraries),
secret scanning with push protection, CodeQL code scanning, and the automatic dependency submission of the Maven
dependency graph. Those report on the repository; the scan gates on what is released.

Check or preview CI selection without Maven (Python 3.10+):

```bash
python3 -m unittest discover -s .github/scripts -p 'test_*.py'
python3 .github/scripts/ci_plan.py --base origin/main --head HEAD --pull-request
```

### Unit tests (fast, no Docker required)

```bash
# All unit tests in the annotation-processor module
mvn -pl annotation-processor test

# A single test class
mvn -pl annotation-processor test -Dtest=RestWriterTest
```

The annotation-processor tests use [google/compile-testing](https://github.com/google/compile-testing)
to run the annotation processor inside an in-memory Java compiler. A typical test looks like this:

```java
@Test
void requestValidationAnnotationsAreGenerated() {
    var compilation = javac()
            .withProcessors(new PrefabProcessor())
            .compile(sourceOf("rest/validation/source/Product.java"));

    assertThat(compilation).succeeded();
    assertThat(compilation)
            .generatedSourceFile("rest.validation.application.CreateProductRequest")
            .contentsAsUtf8String()
            .contains("@NotNull");
}
```

Test source fixtures live under `annotation-processor/src/test/resources/` and are loaded by
`ProcessorTestUtil.sourceOf(path)`.

### Integration tests (require Docker)

Integration tests live in the `examples/showcase*` modules (one test suite, recompiled per technology variant)
and use Testcontainers to spin up real PostgreSQL, Kafka, MongoDB, Pub/Sub or SNS/SQS instances:

```bash
# Run all integration tests — Docker must be running
mvn verify -pl examples/showcase,examples/showcase-mongodb,examples/showcase-pubsub,examples/showcase-sns-sqs
```

---

## Writing a `PrefabPlugin`

`PrefabPlugin` is the primary extension point for adding code-generation behaviour to Prefab. Plugins
are discovered at compile time via the Java `ServiceLoader`, so they need no Spring wiring.

### Step 1 — Pick a module to host your plugin

A plugin is an annotation processor component. Locate it in:
- A **separate Maven module** that declares `prefab-annotation-processor` as a `provided` dependency.
- Or directly **inside `annotation-processor`** for built-in plugins that ship with the framework.

### Step 2 — Implement `PrefabPlugin`

Override only the callback methods you need — all of them have default no-op implementations:

```java
package com.example.processor;

import be.appify.prefab.processor.ClassManifest;
import be.appify.prefab.processor.PrefabContext;
import be.appify.prefab.processor.PrefabPlugin;
import com.palantir.javapoet.MethodSpec;
import com.palantir.javapoet.TypeSpec;

import javax.lang.model.element.Modifier;

public class MetricsPlugin implements PrefabPlugin {

    private PrefabContext context;

    @Override
    public void initContext(PrefabContext context) {
        this.context = context;          // store context for use in later callbacks
    }

    @Override
    public void writeService(ClassManifest manifest, TypeSpec.Builder builder) {
        // Add a custom method to every generated *Service class
        var method = MethodSpec.methodBuilder("metricsTag")
                .addModifiers(Modifier.PUBLIC)
                .returns(String.class)
                .addStatement("return $S", manifest.simpleName())
                .build();
        builder.addMethod(method);
    }
}
```

### Important callbacks

| Method                                              | When called                | Typical use                                  |
|-----------------------------------------------------|----------------------------|----------------------------------------------|
| `initContext(PrefabContext)`                         | Once at startup            | Store `PrefabContext` for later callbacks     |
| `writeController(manifest, builder)`                | Per aggregate              | Add endpoints or fields to the controller    |
| `writeService(manifest, builder)`                   | Per aggregate              | Add helper methods to the service            |
| `writeRepository(manifest, builder)`                | Per aggregate              | Add custom query methods to the repository   |
| `writeTestClient(manifest, builder)`                | Per aggregate              | Extend the generated REST test client        |
| `writeAdditionalFiles(manifests)`                   | Once, after all aggregates | Generate entirely new source files           |
| `writeGlobalFiles(manifests, polymorphicManifests)` | Once, all rounds done      | Generate files that span all aggregates      |

See the full table in [Extension Point Guide §8.1](backlog/docs/extension-points.md#81-prefabplugin-interface).
Plugins run in ascending `order()` (default `0`, the same as built-in plugins), then by class name. Adding a member
that Prefab or another plugin already added to a generated type is a compile error naming both plugins.

### Step 3 — Register via `ServiceLoader`

Create the file:

```
src/main/resources/META-INF/services/be.appify.prefab.processor.PrefabPlugin
```

Containing the fully qualified class name:

```
com.example.processor.MetricsPlugin
```

Or, if you use `@AutoService` (from `com.google.auto.service:auto-service`), annotate the class:

```java
@AutoService(PrefabPlugin.class)
public class MetricsPlugin implements PrefabPlugin { … }
```

### Step 4 — Write a test

Use `compile-testing` to verify your plugin's output without running a full Spring Boot application:

```java
@Test
void metricsTagMethodIsGeneratedOnService() {
    var compilation = javac()
            .withProcessors(new PrefabProcessor())
            .compile(sourceOf("myfeature/source/Widget.java"));

    assertThat(compilation).succeeded();
    assertThat(compilation)
            .generatedSourceFile("myfeature.application.WidgetService")
            .contentsAsUtf8String()
            .contains("metricsTag");
}
```

Place the fixture Java file at
`annotation-processor/src/test/resources/myfeature/source/Widget.java`.

### Using `PrefabContext` in a plugin

`PrefabContext` is passed to every plugin via `initContext` and provides:

| Method                                     | Returns                                                          |
|--------------------------------------------|------------------------------------------------------------------|
| `processingEnvironment()`                  | The APT `ProcessingEnvironment` (elements, types, messager, filer) |
| `eventElements()`                          | `@Event`-annotated types in the current compilation              |
| `eventElementsIncludingConsumedDependencies()` | Events from the current module **and** its dependencies      |
| `roundEnvironment()`                       | The current APT `RoundEnvironment`                               |
| `fileWriter(packageSuffix)`                | A `JavaFileWriter` for generating main-source files              |
| `testFileWriter(packageSuffix)`            | A `TestJavaFileWriter` for generating test-support files         |

### Failure handling in processors and plugins

Report invalid input by throwing `PrefabProcessingException` (an actionable `ERROR` with element and suggested fix),
let programming errors escape (they are reported as internal errors naming your plugin), and never swallow
exceptions. See [Compiler Diagnostics and Failure Handling](backlog/docs/extension-points.md#88-compiler-diagnostics-and-failure-handling)
for the conventions and `-Aprefab.diagnostics.stacktrace=true`.

---

## Coding Standards

All code in this repository follows the standards defined in [AGENTS.md](AGENTS.md):

- **Java 25 target.** Use records, sealed interfaces, pattern matching, text blocks, `var`.
- **Clean Code** (Robert C. Martin): small focused methods, meaningful names, no comments that explain
  what the code already says.
- **Hexagonal architecture**: domain model → application services → infrastructure/adapters.
- **Tests first** where practical. Use JUnit 5 + AssertJ + Mockito; follow Arrange-Act-Assert.
- **Zero compiler warnings.** No raw types, no unused imports.
- **Conventional commits**: `feat:`, `fix:`, `refactor:`, `test:`, `docs:`.

### Documentation rule

When you change or add any Prefab feature — annotation, generated artefact, module, extension point,
or configuration property — **update the relevant document** in `backlog/docs/` in the same commit.
The entry point is [backlog/docs/developer-guide.md](backlog/docs/developer-guide.md).

### Marking the API boundary

Every public type of a published runtime artifact (`prefab-core`, `prefab-test`, persistence, streams, security,
OpenAPI, AsyncAPI, Thymeleaf, Avro) has one tier, defined in decision-020 and explained in the
[extension point guide](backlog/docs/extension-points.md#813-compatibility-tiers):

| Marker (`be.appify.prefab.core.api`) | Use for |
|---|---|
| `@PrefabApi` | what applications write against: annotations, value types, SPIs, customizers, exceptions they catch |
| `@GeneratedCodeSupport` | what only generated code calls; public because generated code lives in the application's packages |
| `@Incubating` | application-facing capabilities whose shape is still settling (the Thymeleaf frontend for 1.0) |
| `@PrefabInternal` | implementation: auto-configurations, serializers, `*Util` classes |

- Put the marker in `package-info.java` when all types of a package share a tier; mark single types otherwise (a type
  marker wins over the package marker). A package marker does not cover subpackages, so every package needs its own.
- A new package gets a `package-info.java` with its tier. New internal code goes into an `internal` package.
- Verify callers before choosing a tier: a type that generated code calls is `@GeneratedCodeSupport`, not
  `@PrefabInternal`. Adding to the API tier is a promise; when in doubt choose the narrower tier.
- Classify every API interface and abstract class with `@Implementable` (applications may implement or extend it: SPIs,
  customizers, functional callbacks) or `@CallOnly` (only Prefab implements it; applications call it). The two decide
  what a minor release may add: `default` methods only to an implementable type, abstract methods too to a call-only
  type. When in doubt choose `@Implementable`, the stricter promise. `ApiBoundaryTest` and `PluginApiBoundaryTest`
  fail for an unclassified type and for a marker on anything else.
- A signature of an API type must not expose a non-API type. Fix that by marking the exposed type API or by changing the
  signature, not by weakening the rule.
- Run `mvn test -pl api-boundary -am` (after `mvn install -DskipTests` for the modules it checks) to check the
  rules. The module is not published; its tests also check that the example applications, benchmark task sources,
  recipes and the cheat sheet refer to application-facing types only.

---

## Submitting Changes

1. **Fork** the repository and create a feature branch.
2. **Look for an existing backlog task** before starting work — check `backlog/tasks/`. If none
   exists, create one so the intent is on record.
3. **Write tests first** (TDD). The full test suite must remain green.
4. **Commit in small, focused increments** with conventional-commit messages.
5. **Update `backlog/docs/`** if your change affects any documented feature or extension point.
6. **Rebase on the latest `main`** (`git fetch origin main && git rebase origin/main`) and re-run focused
   checks covering the changed behaviour and affected consumers. Reserve the full suite for justified cross-cutting changes.
7. **Open a pull request** against `main` — include a brief description of *why* the change is needed
   and a reference to the backlog task ID.
