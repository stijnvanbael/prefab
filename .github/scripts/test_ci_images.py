from pathlib import Path
import re
import tempfile
import unittest

import ci_images
import ci_plan


ROOT = Path(__file__).resolve().parents[2]


def pom(artifact, dependencies=(), parent=None):
    declared = "".join(
        f"<dependency><groupId>g</groupId><artifactId>{name}</artifactId></dependency>" for name in dependencies
    )
    modules = "".join(f"<module>{name}</module>" for name in ("a", "b", "c") if parent is None)
    parent_xml = f"<parent><groupId>g</groupId><artifactId>{parent}</artifactId></parent>" if parent else ""
    return (
        '<project xmlns="http://maven.apache.org/POM/4.0.0">'
        f"{parent_xml}<groupId>g</groupId><artifactId>{artifact}</artifactId>"
        f"<modules>{modules}</modules><dependencies>{declared}</dependencies></project>"
    )


class ImagesTest(unittest.TestCase):
    def setUp(self):
        self.directory = tempfile.TemporaryDirectory()
        self.addCleanup(self.directory.cleanup)
        self.root = Path(self.directory.name)
        (self.root / "pom.xml").write_text(pom("root"), encoding="utf-8")
        for name, dependencies in (("a", ()), ("b", ("a",)), ("c", ())):
            (self.root / name).mkdir()
            (self.root / name / "pom.xml").write_text(pom(name, dependencies, parent="root"), encoding="utf-8")

    def source(self, module, text, kind="test"):
        file = self.root / module / "src" / kind / "java" / "Example.java"
        file.parent.mkdir(parents=True, exist_ok=True)
        file.write_text(text, encoding="utf-8")

    def test_recognises_the_ways_an_image_is_declared(self):
        self.source("a", """
            class Example {
                static final String DB_IMAGE = "postgres:16-alpine";
                var mongo = new MongoDBContainer(DockerImageName.parse("mongo:9"));
                var generic = new GenericContainer<>("registry.example:5000/team/tool:1.2");
                var emulator = new PubSubEmulatorContainer(
                        "gcr.io/google.com/cloudsdktool/google-cloud-cli:emulators");
            }
        """)
        self.assertEqual(
            [
                "gcr.io/google.com/cloudsdktool/google-cloud-cli:emulators",
                "mongo:9",
                "postgres:16-alpine",
                "registry.example:5000/team/tool:1.2",
            ],
            ci_images.images(self.root, ["a"]),
        )

    def test_ignores_literals_that_are_not_images(self):
        self.source("a", 'class Example { String key = "spring.profiles:active"; String url = "http://host:80"; }')
        self.assertEqual([], ci_images.images(self.root, ["a"]))

    def test_includes_images_of_dependencies_but_not_of_unrelated_modules(self):
        self.source("a", 'class Example { static final String IMAGE = "mongo:9"; }', kind="main")
        self.source("b", 'class Example { static final String IMAGE = "postgres:16-alpine"; }')
        self.source("c", 'class Example { static final String IMAGE = "redis:8"; }')
        self.assertEqual(["mongo:9", "postgres:16-alpine"], ci_images.images(self.root, ["b"]))
        self.assertEqual(["mongo:9"], ci_images.images(self.root, ["a"]))

    def test_repository_images_come_from_the_test_auto_configurations(self):
        modules = set(ci_plan.reactor(ROOT))
        found = ci_images.images(ROOT, modules)
        declared = {
            image
            for source in (ROOT / "test" / "src" / "main").rglob("*.java")
            for image in ci_images.DECLARATIONS[0].findall(source.read_text(encoding="utf-8"))
        }
        self.assertTrue(declared, "the test auto-configurations declare image constants")
        self.assertLessEqual(declared, set(found))

    def test_every_source_that_constructs_a_container_declares_a_recognised_image(self):
        # Guards the scan: a container built from a non-literal image would be pulled lazily without anyone noticing.
        construction = re.compile(r"new \w*Container\b")
        unrecognised = [
            source.relative_to(ROOT).as_posix()
            for source in sorted(ROOT.glob("**/src/*/java/**/*.java"))
            if construction.search(text := source.read_text(encoding="utf-8"))
            and not any(pattern.search(text) for pattern in ci_images.DECLARATIONS)
        ]
        self.assertEqual([], unrecognised)


if __name__ == "__main__":
    unittest.main()
