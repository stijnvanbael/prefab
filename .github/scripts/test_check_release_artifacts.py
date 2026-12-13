import json
from pathlib import Path
import tempfile
import unittest
from zipfile import ZipFile

import check_release_artifacts


CENTRAL_METADATA = (
    "<url>https://example.org</url>"
    "<licenses><license><name>MIT</name></license></licenses>"
    "<developers><developer><name>Dev</name></developer></developers>"
    "<scm><url>https://example.org/scm</url></scm>"
)


class ReleaseArtifactTest(unittest.TestCase):
    def setUp(self):
        self.temporary = tempfile.TemporaryDirectory()
        self.addCleanup(self.temporary.cleanup)
        self.root = Path(self.temporary.name)
        (self.root / "pom.xml").write_text(
            '<project xmlns="http://maven.apache.org/POM/4.0.0">'
            f'<artifactId>root</artifactId><version>1.0</version>{CENTRAL_METADATA}<modules><module>example</module></modules></project>'
        )
        (self.root / "example" / "target").mkdir(parents=True)
        (self.root / "example" / "pom.xml").write_text(
            '<project xmlns="http://maven.apache.org/POM/4.0.0">'
            f'<artifactId>example</artifactId>{CENTRAL_METADATA}</project>'
        )
        (self.root / "release").mkdir()
        (self.root / "release" / "central-artifacts.txt").write_text("example jar\n")
        self.jar("sources", "example/Example.java")
        self.jar("javadoc", "index.html")
        self.sbom()

    def sbom(self, document=None):
        document = document or {
            "bomFormat": "CycloneDX",
            "metadata": {"component": {"name": "example", "version": "1.0"}},
        }
        path = self.root / "example" / "target" / "bom.json"
        path.write_text(json.dumps(document))
        return path

    def jar(self, classifier, entry):
        path = self.root / "example" / "target" / f"example-1.0-{classifier}.jar"
        with ZipFile(path, "w") as archive:
            archive.writestr(entry, "content")
        return path

    def test_valid_artifacts(self):
        check_release_artifacts.verify(self.root)

    def test_missing_and_invalid_artifacts_fail(self):
        for classifier, entry, message in (
            ("sources", "META-INF/MANIFEST.MF", "no Java sources"),
            ("javadoc", "META-INF/MANIFEST.MF", "no index.html"),
        ):
            with self.subTest(classifier=classifier):
                path = self.jar(classifier, entry)
                with self.assertRaisesRegex(ValueError, message):
                    check_release_artifacts.verify(self.root)
                path.unlink()
                with self.assertRaisesRegex(ValueError, "Cannot read release artifact"):
                    check_release_artifacts.verify(self.root)
                self.jar(classifier, "example/Example.java" if classifier == "sources" else "index.html")

    def test_missing_sbom_fails(self):
        (self.root / "example" / "target" / "bom.json").unlink()
        with self.assertRaisesRegex(ValueError, "Cannot read the SBOM of example"):
            check_release_artifacts.verify(self.root)

    def test_sbom_of_another_format_or_module_fails(self):
        for document, message in (
            ({"bomFormat": "SPDX"}, "Not a CycloneDX SBOM"),
            (
                {"bomFormat": "CycloneDX", "metadata": {"component": {"name": "other", "version": "1.0"}}},
                "describes other:1.0, not example:1.0",
            ),
        ):
            with self.subTest(message=message):
                self.sbom(document)
                with self.assertRaisesRegex(ValueError, message):
                    check_release_artifacts.verify(self.root)

    def test_pom_artifact_needs_an_sbom_too(self):
        (self.root / "release" / "central-artifacts.txt").write_text("example pom\n")
        check_release_artifacts.verify(self.root)
        (self.root / "example" / "target" / "bom.json").unlink()
        with self.assertRaisesRegex(ValueError, "Cannot read the SBOM of example"):
            check_release_artifacts.verify(self.root)

    def test_root_pom_needs_an_sbom_too(self):
        (self.root / "release" / "central-artifacts.txt").write_text("root pom\n")
        with self.assertRaisesRegex(ValueError, "Cannot read the SBOM of root"):
            check_release_artifacts.verify(self.root)
        (self.root / "target").mkdir()
        (self.root / "target" / "bom.json").write_text(
            json.dumps({"bomFormat": "CycloneDX", "metadata": {"component": {"name": "root", "version": "1.0"}}})
        )
        check_release_artifacts.verify(self.root)

    def test_parentless_module_without_central_metadata_fails(self):
        (self.root / "example" / "pom.xml").write_text(
            '<project xmlns="http://maven.apache.org/POM/4.0.0"><artifactId>example</artifactId></project>'
        )
        with self.assertRaisesRegex(ValueError, r"requires url, licenses, developers, scm in example/pom.xml"):
            check_release_artifacts.verify(self.root)

    def test_module_with_parent_inherits_central_metadata(self):
        (self.root / "example" / "pom.xml").write_text(
            '<project xmlns="http://maven.apache.org/POM/4.0.0"><parent/><artifactId>example</artifactId></project>'
        )
        check_release_artifacts.verify(self.root)

    def test_root_without_central_metadata_fails(self):
        (self.root / "pom.xml").write_text(
            '<project xmlns="http://maven.apache.org/POM/4.0.0">'
            '<artifactId>root</artifactId><version>1.0</version><modules><module>example</module></modules></project>'
        )
        with self.assertRaisesRegex(ValueError, r"requires url, licenses, developers, scm in pom.xml"):
            check_release_artifacts.verify(self.root)

    def test_unknown_published_module_fails(self):
        (self.root / "release" / "central-artifacts.txt").write_text("unknown jar\n")
        with self.assertRaisesRegex(ValueError, "missing from reactor"):
            check_release_artifacts.verify(self.root)


if __name__ == "__main__":
    unittest.main()
