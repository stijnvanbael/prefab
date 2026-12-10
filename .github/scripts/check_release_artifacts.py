"""Verify that the release-profile reactor produced all published documentation artifacts."""

from pathlib import Path
import sys
import xml.etree.ElementTree as ET
from zipfile import BadZipFile, ZipFile

import ci_plan


ROOT = Path(__file__).resolve().parents[2]
NS = {"m": "http://maven.apache.org/POM/4.0.0"}


def verify(root):
    version = ET.parse(root / "pom.xml").getroot().findtext("m:version", namespaces=NS)
    if not version:
        raise ValueError("Root project version is missing")

    projects = {}
    for directory in ci_plan.reactor(root):
        pom = ET.parse(root / directory / "pom.xml").getroot()
        artifact = pom.findtext("m:artifactId", namespaces=NS)
        if artifact in projects:
            raise ValueError(f"Duplicate reactor artifact: {artifact}")
        projects[artifact] = directory

    for line in (root / "release" / "central-artifacts.txt").read_text(encoding="utf-8").splitlines():
        fields = line.split()
        if not fields or fields[0].startswith("#"):
            continue
        artifact, packaging = fields[:2]
        if packaging != "jar":
            continue
        if artifact not in projects:
            raise ValueError(f"Published artifact missing from reactor: {artifact}")
        target = root / projects[artifact] / "target"
        for classifier in ("sources", "javadoc"):
            jar = target / f"{artifact}-{version}-{classifier}.jar"
            try:
                with ZipFile(jar) as archive:
                    names = archive.namelist()
                    if classifier == "sources" and not any(name.endswith(".java") for name in names):
                        raise ValueError(f"Source JAR contains no Java sources: {jar}")
                    if classifier == "javadoc" and "index.html" not in names:
                        raise ValueError(f"Javadoc JAR has no index.html: {jar}")
            except (OSError, BadZipFile) as error:
                raise ValueError(f"Cannot read release artifact: {jar}") from error
    print("Release source and Javadoc artifacts verified")


if __name__ == "__main__":
    try:
        verify(ROOT)
    except ValueError as error:
        sys.exit(str(error))
