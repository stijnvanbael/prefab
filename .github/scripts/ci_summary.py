"""Summarise a Maven run for the GitHub job summary and guard test durations (stdlib only).

Reads the Maven log (for the Reactor Summary, the total time and the warnings) and the Surefire XML reports (for the
duration per test class and the container starts). It writes Markdown to ``$GITHUB_STEP_SUMMARY`` and prints a workflow
annotation for every test class above the time budget that is not on the allow-list, and for a run that took far longer
than its last known time. The checks only annotate, unless ``--strict`` is given (TASK-538).
"""

import argparse
import json
import os
from pathlib import Path
import re
import sys
import xml.etree.ElementTree as ET


ROOT = Path(__file__).resolve().parents[2]
DEFAULT_ALLOWLIST = ROOT / ".github" / "ci-duration-allowlist.txt"
DEFAULT_BASELINES = ROOT / ".github" / "ci-duration-baselines.json"

REACTOR_LINE = re.compile(
    r"^\[INFO\] (?P<module>\S.*?) \.{2,} (?P<status>SUCCESS|FAILURE|SKIPPED)(?: \[\s*(?P<time>[\d:.]+ (?:s|min|h))\])?\s*$"
)
TOTAL_TIME = re.compile(r"^\[INFO\] Total time:\s+(?P<time>[\d:.]+ (?:s|min|h))\s*$")
CONTAINER_START = re.compile(r"Container \S+ started in PT")


def clean(line):
    """A log line without the timestamp that GitHub puts before it, when the log was downloaded from there."""
    return re.sub(r"^\d{4}-\d\d-\d\dT[\d:.]+Z ", "", line)


def parse_duration(text):
    """Seconds of a duration as Maven prints it: ``4.123 s``, ``01:23 min`` or ``1:02 h``."""
    value, unit = text.split()
    if unit == "s":
        return float(value)
    first, second = (int(part) for part in value.split(":"))
    return first * 60 + second if unit == "min" else first * 3600 + second * 60


def reactor_summary(lines):
    """The modules of the last Reactor Summary as ``(module, status, seconds)`` and the total time, if printed."""
    modules, total = [], None
    for line in map(clean, lines):
        if line.startswith("[INFO] Reactor Summary"):
            modules, total = [], None
        elif (match := REACTOR_LINE.match(line)):
            time = match["time"]
            modules.append((match["module"], match["status"], parse_duration(time) if time else 0.0))
        elif (match := TOTAL_TIME.match(line)):
            total = parse_duration(match["time"])
    return modules, total


def count_warnings(lines):
    return sum(1 for line in map(clean, lines) if line.startswith("[WARNING]"))


def test_classes(root):
    """Every test class of the Surefire XML reports below root as ``(module, class, seconds, tests)``."""
    found = []
    for report in sorted(root.glob("**/target/surefire-reports/TEST-*.xml")):
        suite = ET.parse(report).getroot()
        module = report.parents[2].relative_to(root).as_posix()
        found.append((module, suite.get("name"), float(suite.get("time", "0")), int(suite.get("tests", "0"))))
    return found


def container_starts(root, lines):
    """Container starts in the log and in the test output that Surefire redirected to files."""
    count = sum(1 for line in lines if CONTAINER_START.search(line))
    for output in root.glob("**/target/surefire-reports/*-output.txt"):
        with output.open(encoding="utf-8", errors="replace") as stream:
            count += sum(1 for line in stream if CONTAINER_START.search(line))
    return count


def read_allowlist(path):
    """``(allowed, problems)``: the class names with their reasons, and the entries that carry no reason."""
    allowed, problems = {}, []
    if not path.is_file():
        return allowed, problems
    for number, raw in enumerate(path.read_text(encoding="utf-8").splitlines(), start=1):
        entry = raw.strip()
        if not entry or entry.startswith("#"):
            continue
        name, _, reason = entry.partition(":")
        if reason.strip():
            allowed[name.strip()] = reason.strip()
        else:
            problems.append(f"{path.name}:{number}: '{name.strip()}' has no reason (write 'class: reason')")
    return allowed, problems


def over_budget(classes, budget, allowed):
    """The slowest classes above the budget that have no allow-list entry."""
    slow = [entry for entry in classes if entry[2] > budget and entry[1] not in allowed]
    return sorted(slow, key=lambda entry: entry[2], reverse=True)


def read_baselines(path):
    return json.loads(path.read_text(encoding="utf-8")) if path.is_file() else {}


def over_baseline(total, baseline, margin):
    """Whether the run took more than its last known time plus the margin (a fraction, for example 0.5)."""
    return total is not None and baseline is not None and total > baseline * (1 + margin)


def minutes(seconds):
    return f"{int(seconds // 60)}:{int(seconds % 60):02d} min" if seconds >= 60 else f"{seconds:.1f} s"


def render(title, modules, total, classes, facts, top):
    lines = [f"### {title}", ""]
    lines += [f"{label}: **{value}**  " for label, value in facts]
    if total is not None:
        lines += [f"Maven total time: **{minutes(total)}**", ""]
    if modules:
        lines += ["#### Module durations", "", "| Module | Status | Time |", "|---|---|---|"]
        lines += [f"| {m} | {s} | {minutes(t)} |" for m, s, t in sorted(modules, key=lambda e: e[2], reverse=True)]
        lines.append("")
    if classes:
        lines += [f"#### Slowest test classes (top {top})", "", "| Class | Module | Tests | Time |", "|---|---|---|---|"]
        lines += [f"| `{c}` | {m} | {n} | {minutes(t)} |"
                  for m, c, t, n in sorted(classes, key=lambda e: e[2], reverse=True)[:top]]
        lines.append("")
    return "\n".join(lines)


def annotate(level, title, message):
    print(f"::{level} title={title}::{message}")


def check(classes, budget, allowed, strict):
    """Annotate every class above the budget; the number of findings."""
    level = "error" if strict else "warning"
    slow = over_budget(classes, budget, allowed)
    for module, name, seconds, _ in slow:
        annotate(level, "Slow test class",
                 f"{name} ({module}) took {seconds:.0f} s, above the budget of {budget:.0f} s. Make it faster, or add "
                 f"it with a reason to .github/ci-duration-allowlist.txt")
    return len(slow)


def build_parser():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--root", type=Path, default=ROOT, help="where the target directories are looked up")
    parser.add_argument("--log", type=Path, help="the Maven log (Reactor Summary, total time and warnings)")
    parser.add_argument("--title", default="Maven run")
    parser.add_argument("--group", help="the module group, to look up the last known time of the run")
    parser.add_argument("--budget", type=float, default=30.0, help="seconds a test class may take")
    parser.add_argument("--margin", type=float, default=0.5, help="how much longer than its last known time a run may take")
    parser.add_argument("--top", type=int, default=10)
    parser.add_argument("--allowlist", type=Path, default=DEFAULT_ALLOWLIST)
    parser.add_argument("--baselines", type=Path, default=DEFAULT_BASELINES)
    parser.add_argument("--strict", action="store_true", help="fail instead of annotating")
    return parser


def main(argv):
    args = build_parser().parse_args(argv)
    lines = args.log.read_text(encoding="utf-8", errors="replace").splitlines() if args.log and args.log.is_file() else []
    modules, total = reactor_summary(lines)
    classes = test_classes(args.root)
    allowed, problems = read_allowlist(args.allowlist)
    facts = [("Test classes", len(classes)), ("Container starts", container_starts(args.root, lines)),
             ("Maven warnings", count_warnings(lines))]

    summary = render(args.title, modules, total, classes, facts, args.top)
    target = os.environ.get("GITHUB_STEP_SUMMARY")
    if target:
        with open(target, "a", encoding="utf-8") as stream:
            stream.write(summary + "\n")
    else:
        print(summary)

    findings = check(classes, args.budget, allowed, args.strict)
    for problem in problems:
        annotate("error" if args.strict else "warning", "Allow-list entry without a reason", problem)
    baseline = read_baselines(args.baselines).get(args.group)
    if over_baseline(total, baseline, args.margin):
        annotate("error" if args.strict else "warning", "Slow run",
                 f"{args.title} took {minutes(total)}, more than {args.margin:.0%} above its last known "
                 f"{minutes(baseline)} (.github/ci-duration-baselines.json)")
        findings += 1
    return 1 if args.strict and (findings or problems) else 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
