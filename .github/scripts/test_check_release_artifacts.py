from pathlib import Path
import tempfile
import unittest
from zipfile import ZipFile

import check_release_artifacts


class ReleaseArtifactTest(unittest.TestCase):
    def setUp(self):
        self.temporary = tempfile.TemporaryDirectory()
        self.addCleanup(self.temporary.cleanup)
        self.root = Path(self.temporary.name)
        (self.root / "pom.xml").write_text(
            '<project xmlns="http://maven.apache.org/POM/4.0.0">'
            '<version>1.0</version><modules><module>example</module></modules></project>'
        )
        (self.root / "example" / "target").mkdir(parents=True)
        (self.root / "example" / "pom.xml").write_text(
            '<project xmlns="http://maven.apache.org/POM/4.0.0">'
            '<artifactId>example</artifactId></project>'
        )
        (self.root / "release").mkdir()
        (self.root / "release" / "central-artifacts.txt").write_text("example jar\n")
        self.jar("sources", "example/Example.java")
        self.jar("javadoc", "index.html")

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

    def test_unknown_published_module_fails(self):
        (self.root / "release" / "central-artifacts.txt").write_text("unknown jar\n")
        with self.assertRaisesRegex(ValueError, "missing from reactor"):
            check_release_artifacts.verify(self.root)


if __name__ == "__main__":
    unittest.main()
