"""Verify that the release-profile reactor produced all published documentation artifacts."""

import json
from pathlib import Path
import sys
import xml.etree.ElementTree as ET
from zipfile import BadZipFile, ZipFile

import ci_plan


ROOT = Path(__file__).resolve().parents[2]
NS = {"m": "http://maven.apache.org/POM/4.0.0"}


CENTRAL_METADATA = {
    "url": "m:url",
    "licenses": "m:licenses/m:license",
    "developers": "m:developers/m:developer",
    "scm": "m:scm/m:url",
}


def verify_central_metadata(root, directory):
    """Central rejects a deployment whose POM lacks this metadata; a POM with a parent may inherit it."""
    pom_file = root / directory / "pom.xml"
    pom = ET.parse(pom_file).getroot()
    if directory != "." and pom.find("m:parent", NS) is not None:
        return
    missing = [name for name, path in CENTRAL_METADATA.items() if pom.find(path, NS) is None]
    if missing:
        raise ValueError(f"Maven Central requires {', '.join(missing)} in {pom_file.relative_to(root)}")


def verify_sbom(root, directory, artifact, version):
    """Every published artifact ships the CycloneDX SBOM of its module (TASK-526); Central gets it as -cyclonedx.json."""
    sbom = root / directory / "target" / "bom.json"
    try:
        document = json.loads(sbom.read_text(encoding="utf-8"))
    except (OSError, ValueError) as error:
        raise ValueError(f"Cannot read the SBOM of {artifact}: {sbom}") from error
    if document.get("bomFormat") != "CycloneDX":
        raise ValueError(f"Not a CycloneDX SBOM: {sbom}")
    component = document.get("metadata", {}).get("component", {})
    if (component.get("name"), component.get("version")) != (artifact, version):
        raise ValueError(f"SBOM {sbom} describes {component.get('name')}:{component.get('version')}, not {artifact}:{version}")


def verify(root):
    version = ET.parse(root / "pom.xml").getroot().findtext("m:version", namespaces=NS)
    if not version:
        raise ValueError("Root project version is missing")

    verify_central_metadata(root, ".")
    # The reactor listing leaves the root out, but the parent pom is published and ships an SBOM like every module.
    projects = {ET.parse(root / "pom.xml").getroot().findtext("m:artifactId", namespaces=NS): "."}
    for directory in ci_plan.reactor(root):
        verify_central_metadata(root, directory)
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
        if artifact not in projects:
            raise ValueError(f"Published artifact missing from reactor: {artifact}")
        verify_sbom(root, projects[artifact], artifact, version)
        if packaging != "jar":
            continue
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
