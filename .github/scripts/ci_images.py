"""List the container images the tests of the selected modules start (stdlib only).

CI pulls these in the background while the build runs. The list is read from the Java sources of the selected
modules and of everything they depend on, so a new image needs no change here.
"""

import re
import sys
from pathlib import Path

import ci_plan


ROOT = Path(__file__).resolve().parents[2]
IMAGE = r"(?:[a-z0-9.-]+(?::\d+)?/)?[a-z0-9][a-z0-9._/-]*:[A-Za-z0-9][A-Za-z0-9._-]*"
# A constant named like an image, or a literal handed to DockerImageName.parse or to a Testcontainers constructor.
DECLARATIONS = (
    re.compile(rf'\b[A-Za-z_]*IMAGE[A-Za-z_]*\s*=\s*"({IMAGE})"'),
    re.compile(rf'(?:DockerImageName\.parse|\w+Container(?:<[^>()]*>)?)\(\s*"({IMAGE})"'),
)


def closure(graph, modules):
    selected = set(modules)
    pending = list(selected)
    while pending:
        for dependency in graph.get(pending.pop(), ()):
            if dependency not in selected:
                selected.add(dependency)
                pending.append(dependency)
    return selected


def images(root, modules):
    """The images of the given modules and their dependencies, sorted."""
    found = set()
    for module in closure(ci_plan.reactor(root), modules):
        for source in (root / module / "src").glob("*/java/**/*.java"):
            text = source.read_text(encoding="utf-8")
            found.update(match for pattern in DECLARATIONS for match in pattern.findall(text))
    return sorted(found)


def main(argv):
    modules = [module for module in ",".join(argv).split(",") if module]
    print("\n".join(images(ROOT, modules)))


if __name__ == "__main__":
    main(sys.argv[1:])
