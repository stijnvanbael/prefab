"""Fail the dependency scan on known high or critical vulnerabilities (TASK-526).

OSV-Scanner has no severity threshold: it fails on every advisory it finds. CI runs it over the CycloneDX SBOMs of the
modules, writes a JSON report, and this script decides. An advisory counts as high or critical from a CVSS score of 7.0;
one without a score falls back to the severity label of its database entry. An advisory with neither is reported but
does not fail the run, because nothing says how serious it is.

A vulnerability that cannot be fixed yet is suppressed in osv-scanner.toml, which the scanner reads itself. This script
checks that every entry says why and until when, so that a suppression never stays behind unnoticed.
"""

import argparse
from collections import defaultdict
from datetime import date, datetime
import json
import os
from pathlib import Path
import re
import sys
import tomllib

HIGH = 7.0
LABELS = {"CRITICAL": 9.0, "HIGH": 7.0, "MODERATE": 4.0, "MEDIUM": 4.0, "LOW": 0.1}
# A suppression is a decision to revisit, not a permanent exception.
MAX_SUPPRESSION_DAYS = 366


def check_suppressions(path, today=None):
    """Return the problems of the suppression file: an entry needs an id, a reason and a bounded expiry date."""
    today = today or date.today()
    try:
        entries = tomllib.loads(Path(path).read_text(encoding="utf-8")).get("IgnoredVulns", [])
    except (OSError, tomllib.TOMLDecodeError) as error:
        return [f"Cannot read the suppression file {path}: {error}"]
    problems = []
    for index, entry in enumerate(entries, start=1):
        name = entry.get("id") or f"entry {index}"
        if not entry.get("id"):
            problems.append(f"{name}: an id is required")
        if not str(entry.get("reason", "")).strip():
            problems.append(f"{name}: a reason is required")
        until = entry.get("ignoreUntil")
        if until is None:
            problems.append(f"{name}: ignoreUntil is required, so that the suppression is revisited")
            continue
        until = until.date() if isinstance(until, datetime) else until
        if not isinstance(until, date):
            problems.append(f"{name}: ignoreUntil must be a date (yyyy-mm-dd)")
        elif (until - today).days > MAX_SUPPRESSION_DAYS:
            problems.append(f"{name}: ignoreUntil is more than a year away")
    return problems


def score(group, vulnerabilities):
    """The CVSS score of a group of advisories, else the largest severity label of its entries, else None."""
    try:
        return float(group.get("max_severity", ""))
    except ValueError:
        pass
    labels = [
        LABELS[label]
        for vulnerability in vulnerabilities
        if vulnerability.get("id") in group.get("ids", [])
        if (label := str(vulnerability.get("database_specific", {}).get("severity", "")).upper()) in LABELS
    ]
    return max(labels, default=None)


def numbers(version):
    return tuple(int(part) for part in re.findall(r"\d+", version))


def fixed_versions(group, vulnerabilities, current):
    """Versions that fix the advisories of the group. The database also lists the fixes of older release lines, which
    do not help: only versions after the one in use are kept, unless that leaves none."""
    fixed = {
        event["fixed"]
        for vulnerability in vulnerabilities
        if vulnerability.get("id") in group.get("ids", [])
        for affected in vulnerability.get("affected", [])
        for range_ in affected.get("ranges", [])
        for event in range_.get("events", [])
        if "fixed" in event
    }
    newer = {version for version in fixed if numbers(version) > numbers(current)}
    return sorted(newer or fixed, key=numbers)


def module_of(source, base=None):
    """`core/target/bom.json` is the SBOM of the module `core`. The scanner reports absolute paths, so a path inside
    the base directory (the workspace) is first made relative to it."""
    path = Path(source)
    if base and path.is_absolute() and path.is_relative_to(base):
        path = path.relative_to(base)
    parts = path.parts
    return "/".join(parts[:parts.index("target")]) if "target" in parts else path.as_posix()


def findings(report, base=None):
    """Every affected package once, with the modules whose SBOM contains it."""
    found = {}
    modules = defaultdict(set)
    for result in report.get("results", []):
        module = module_of(result.get("source", {}).get("path", ""), base)
        for package in result.get("packages", []):
            name, version = package["package"]["name"], package["package"]["version"]
            for group in package.get("groups", []):
                key = (name, version, tuple(sorted(group.get("ids", []))))
                modules[key].add(module or ".")
                found[key] = {
                    "package": f"{name}@{version}",
                    "ids": list(key[2]),
                    "score": score(group, package.get("vulnerabilities", [])),
                    "fixed": fixed_versions(group, package.get("vulnerabilities", []), version),
                }
    for key, finding in found.items():
        finding["modules"] = sorted(modules[key])
    return sorted(found.values(), key=lambda finding: (-(finding["score"] or 0), finding["package"]))


def evaluate(report, threshold=HIGH, base=None):
    """Split the findings into those that fail the run and those that are only reported."""
    all_findings = findings(report, base)
    failing = [finding for finding in all_findings if (finding["score"] or 0) >= threshold]
    unscored = [finding for finding in all_findings if finding["score"] is None]
    return failing, unscored


def describe(finding):
    fixed = ", ".join(finding["fixed"]) or "no fixed version listed"
    score_text = "no score" if finding["score"] is None else f"CVSS {finding['score']}"
    modules = ", ".join(finding["modules"])
    return f"{finding['package']} ({', '.join(finding['ids'])}; {score_text}; fixed in {fixed}) in {modules}"


def summary(failing, unscored, threshold):
    lines = ["## Dependency scan", ""]
    if not failing and not unscored:
        lines.append(f"No known vulnerability with a CVSS score of {threshold} or higher.")
    if failing:
        lines += [f"{len(failing)} vulnerable dependencies with a CVSS score of {threshold} or higher.", "",
                  "| Package | Advisories | CVSS | Fixed in | Modules |", "| --- | --- | --- | --- | --- |"]
        lines += [
            f"| `{finding['package']}` | {', '.join(finding['ids'])} | {finding['score']} "
            f"| {', '.join(finding['fixed']) or '-'} | {', '.join(finding['modules'])} |"
            for finding in failing
        ]
        lines += ["", "Upgrade the dependency, or suppress the advisory with a reason and an end date in "
                      "`osv-scanner.toml` while no fix exists."]
    if unscored:
        lines += ["", "Advisories without a severity (reported, not failing):", ""]
        lines += [f"- {describe(finding)}" for finding in unscored]
    return "\n".join(lines) + "\n"


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("report", help="JSON report of osv-scanner")
    parser.add_argument("--suppressions", help="osv-scanner.toml to validate")
    parser.add_argument("--threshold", type=float, default=HIGH, help="lowest failing CVSS score (default 7.0)")
    args = parser.parse_args()

    problems = check_suppressions(args.suppressions) if args.suppressions else []
    report = json.loads(Path(args.report).read_text(encoding="utf-8"))
    failing, unscored = evaluate(report, args.threshold, Path.cwd())
    text = summary(failing, unscored, args.threshold)
    print(text)
    if destination := os.environ.get("GITHUB_STEP_SUMMARY"):
        with open(destination, "a", encoding="utf-8") as file:
            file.write(text)
    for finding in failing:
        print(f"::error title=Vulnerable dependency::{describe(finding)}")
    for finding in unscored:
        print(f"::warning title=Advisory without severity::{describe(finding)}")
    for problem in problems:
        print(f"::error title=Invalid suppression::{problem}")
    sys.exit(1 if failing or problems else 0)


if __name__ == "__main__":
    main()
