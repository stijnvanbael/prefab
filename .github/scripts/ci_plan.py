"""Select CI checks from the reactor graph and changed repository paths (stdlib only)."""

import argparse
import json
import os
from pathlib import Path, PurePosixPath
import re
import subprocess
import xml.etree.ElementTree as ET


ROOT = Path(__file__).resolve().parents[2]
NS = {"m": "http://maven.apache.org/POM/4.0.0"}

# Selected modules are verified in parallel jobs, one per group. Each job runs on its own runner and so on its own
# Docker daemon: the container-backed tests use fixed container names (TestContainerNameResolver) and must never
# share a daemon with another group. Groups are balanced by measured verify time (TASK-530), keep the modules that
# share containers together, and a module that is in no group still lands in `other`, so it is never skipped.
GROUPS = {
    "processor": ["annotation-processor"],
    "messaging": [
        "kafka", "pubsub", "sns-sqs", "async-api", "avro", "avro-processor", "avro/integration-tests/event-only",
    ],
    "streams": ["streams", "streams-engine", "streams-kafka", "streams-postgres", "streams-mongodb"],
    "streams-cloud": ["streams-pubsub", "streams-sns-sqs"],
    "web": ["rest", "rest/integration-tests/no-rest-application", "security", "openapi", "thymeleaf"],
    "persistence": ["postgres", "mongodb", "starter-postgres", "starter-mongodb", "test"],
    "showcase": [
        "examples/showcase", "examples/showcase-variant-parent", "examples/theme-high-contrast",
        "examples/showcase-inmemory", "examples/showcase-mongodb",
    ],
    "showcase-cloud": ["examples/showcase-pubsub", "examples/showcase-sns-sqs"],
    "tooling": [
        "core", "bom", "maven-plugin", "maven-plugin/integration-tests/minimal-application", "rewrite", "benchmark",
        "api-boundary",
    ],
}
FALLBACK_GROUP = "other"


def matrix(modules):
    """Split the selected modules into the job matrix of the verify step: one entry per non-empty group."""
    owners = {module: name for name, members in GROUPS.items() for module in members}
    grouped = {}
    for module in sorted(module for module in modules if module):
        grouped.setdefault(owners.get(module, FALLBACK_GROUP), []).append(module)
    return {"include": [
        {"group": name, "modules": ",".join(members)}
        for name, members in sorted(grouped.items())
    ]}


def reactor(root, test_artifacts=False):
    """Read reactor edges, including parents, test dependencies and processor paths."""
    projects = {}

    def read(directory):
        pom = ET.parse(root / directory / "pom.xml").getroot()
        projects[directory.as_posix()] = pom
        for module in pom.findall("m:modules/m:module", NS):
            read(directory / module.text)

    read(PurePosixPath("."))
    coordinates = {}
    for directory, pom in projects.items():
        group = pom.findtext("m:groupId", namespaces=NS)
        group = group or pom.findtext("m:parent/m:groupId", namespaces=NS)
        artifact = pom.findtext("m:artifactId", namespaces=NS)
        coordinates[(group, artifact)] = directory

    graph = {}
    for directory, pom in projects.items():
        # Managed versions are not usage: the BOM lists every module without depending on any of them.
        managed = set(pom.findall(".//m:dependencyManagement//m:dependency", NS))
        references = [
            reference for reference in pom.findall(".//m:dependency", NS) if reference not in managed
        ] + pom.findall(".//m:path", NS)
        if test_artifacts:
            references = [
                reference for reference in references
                if reference.findtext("m:type", namespaces=NS) == "test-jar"
                or reference.findtext("m:classifier", namespaces=NS) == "tests"
            ]
        parent = pom.find("m:parent", NS)
        if parent is not None:
            references.append(parent)
        graph[directory] = {
            coordinates[coordinate]
            for reference in references
            if (coordinate := (
                reference.findtext("m:groupId", namespaces=NS),
                reference.findtext("m:artifactId", namespaces=NS),
            )) in coordinates
        } - {directory, "."}
    del graph["."]
    return graph


def dependents(graph, seeds):
    selected = set(seeds)
    while additions := {
        module for module, dependencies in graph.items()
        if dependencies & selected and module not in selected
    }:
        selected.update(additions)
    return selected


def plan(root, changed, full=False):
    graph = reactor(root)
    recipe_sources = {
        os.path.relpath(recipe.parent / source, root).replace(os.sep, "/")
        for recipe in (root / "backlog" / "docs" / "recipes").glob("*.md")
        for source in re.findall(r"\]\(([^)]+\.java)\)", recipe.read_text(encoding="utf-8"))
    }
    production, tests = set(), set()
    documentation = release = False
    reasons = []
    for path in changed:
        documentation = documentation or path in recipe_sources
        module = next(
            (name for name in sorted(graph, key=len, reverse=True) if path.startswith(name + "/")),
            None,
        )
        shared_ci = (".mvn/", ".github/scripts/", ".github/actions/")
        if path in {"pom.xml", ".github/workflows/ci.yml"} or path.startswith(shared_ci):
            full = True
            reasons.append(f"Shared build or CI change: {path}")
        elif path == "release.sh" or path.startswith("release/") or path == ".github/workflows/release.yml":
            release = True
        elif path == ".github/workflows/benchmark.yml":
            tests.add("benchmark")
        elif path.startswith("backlog/docs/"):
            documentation = True
        elif path.startswith(("backlog/", ".agents/", ".claude/", ".idea/")):
            continue
        elif path in {"AGENTS.md", "CLAUDE.md", "CONTRIBUTING.md", "readme.md", "LICENSE", ".gitignore"}:
            continue
        elif path in {
            ".github/copilot-instructions.md", ".github/dependabot.yml",
            # The dependency scan is a workflow of its own, which runs when these change.
            ".github/workflows/dependency-scan.yml", "osv-scanner.toml",
        }:
            continue
        elif module:
            if path.endswith(".md") and "/src/" not in path and module != "benchmark":
                documentation = module.startswith("examples/") or documentation
                continue
            if path.startswith(module + "/src/test/"):
                tests.add(module)
            else:
                production.add(module)
            if path.endswith("/pom.xml"):
                release = True
            if path.startswith(("examples/", "annotation-processor/src/")):
                documentation = True
            # Variants copy sources/tests rather than declaring a Maven dependency.
            if path.startswith("examples/showcase/src/"):
                tests.update(name for name, deps in graph.items() if "examples/showcase-variant-parent" in deps)
                documentation = True
        elif path == "examples/README.md":
            documentation = True
        else:
            full = True
            reasons.append(f"Unclassified path: {path}")

    tests = dependents(reactor(root, test_artifacts=True), tests)
    modules = set(graph) if full else dependents(graph, production) | tests
    if "rest" in modules:
        modules.add("rest/integration-tests/no-rest-application")
    if "maven-plugin" in modules:
        # The application declares the plugin, which no dependency edge shows.
        modules.add("maven-plugin/integration-tests/minimal-application")
    return {
        "full": full,
        "modules": ",".join(sorted(modules)),
        "matrix": matrix(modules),
        "documentation": (documentation or full) and "benchmark" not in modules,
        # The boundary check reads docs, examples and benchmark tasks, so it must run for each of them, also when
        # the benchmark module suppresses the documentation checks. Selecting api-boundary already runs it.
        "boundary": (documentation or full or "benchmark" in modules) and "api-boundary" not in modules,
        "release": release or full,
        "reasons": reasons,
    }


def changed_paths(root, base, head, pull_request=False):
    if not base or set(base) == {"0"}:
        return None
    # Missing history is an explicit full-run fallback, never an empty change set.
    for revision in (base, head):
        result = subprocess.run(
            ["git", "cat-file", "-e", f"{revision}^{{commit}}"], cwd=root, capture_output=True,
        )
        if result.returncode:
            return None
    if pull_request:
        merge_base = subprocess.run(
            ["git", "merge-base", base, head], cwd=root, capture_output=True, text=True,
        )
        if merge_base.returncode:
            return None
        base = merge_base.stdout.strip()
    output = subprocess.check_output(
        ["git", "diff", "--name-only", "--no-renames", "-z", base, head, "--"], cwd=root,
    )
    return [path for path in output.decode("utf-8").split("\0") if path]


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--base", default=os.environ.get("BASE_SHA", ""))
    parser.add_argument("--head", default=os.environ.get("HEAD_SHA", "HEAD"))
    parser.add_argument("--pull-request", action="store_true")
    parser.add_argument("--full", action="store_true")
    args = parser.parse_args()
    changed = changed_paths(ROOT, args.base, args.head, args.pull_request) if not args.full else []
    result = plan(ROOT, changed or [], full=args.full or changed is None)
    if changed is None:
        result["reasons"].append("Diff history unavailable: running full verification")
    print(json.dumps(result, indent=2))
    if output := os.environ.get("GITHUB_OUTPUT"):
        with open(output, "a", encoding="utf-8") as file:
            for key in ("modules", "documentation", "boundary", "release", "full"):
                value = result[key]
                file.write(f"{key}={str(value).lower() if isinstance(value, bool) else value}\n")
            file.write(f"matrix={json.dumps(result['matrix'], separators=(',', ':'))}\n")
    if summary := os.environ.get("GITHUB_STEP_SUMMARY"):
        with open(summary, "a", encoding="utf-8") as file:
            file.write("## Verification scope\n\n```json\n" + json.dumps(result, indent=2) + "\n```\n")


if __name__ == "__main__":
    main()
