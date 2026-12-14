import contextlib
import io
import os
from pathlib import Path
import subprocess
import tempfile
import unittest
from unittest.mock import patch
import xml.etree.ElementTree as ET

import ci_plan


ROOT = Path(__file__).resolve().parents[2]
MAVEN_NS = {"m": "http://maven.apache.org/POM/4.0.0"}
VARIANTS = {
    "examples/showcase-inmemory", "examples/showcase-mongodb",
    "examples/showcase-pubsub", "examples/showcase-sns-sqs",
}


class PlanTest(unittest.TestCase):
    def scope(self, *paths):
        return ci_plan.plan(ROOT, paths)

    def modules(self, *paths):
        return set(filter(None, self.scope(*paths)["modules"].split(",")))

    def test_dependency_scan_changes_are_left_to_the_scan_workflow(self):
        for path in (".github/workflows/dependency-scan.yml", "osv-scanner.toml", ".github/dependabot.yml"):
            with self.subTest(path=path):
                result = self.scope(path)
                self.assertEqual("", result["modules"])
                self.assertFalse(result["release"])
                self.assertFalse(result["full"])

    def test_instruction_and_backlog_changes_skip_maven_and_release(self):
        for path in (
            "AGENTS.md", "CLAUDE.md", "CONTRIBUTING.md", "readme.md",
            ".github/copilot-instructions.md", ".agents/skills/devops-engineer/SKILL.md",
            "backlog/tasks/task-435.md", "backlog/completed/task-435.md",
        ):
            with self.subTest(path=path):
                result = self.scope(path)
                self.assertEqual("", result["modules"])
                self.assertFalse(result["documentation"])
                self.assertFalse(result["release"])
                self.assertFalse(result["full"])

    def test_documentation_only_checks_contracts(self):
        result = self.scope("backlog/docs/recipes/aggregate-rest-crud.md")
        self.assertEqual("", result["modules"])
        self.assertTrue(result["documentation"])
        self.assertFalse(result["release"])

    def test_boundary_check_runs_for_documentation_examples_and_benchmark_changes(self):
        for paths in (
            ("backlog/docs/recipes/aggregate-rest-crud.md",),
            ("benchmark/tasks/thymeleaf-forms/task.yml",),
            ("benchmark/src/main/java/Changed.java", "backlog/docs/recipes/index.md"),
            ("examples/showcase/src/main/java/Changed.java",),
        ):
            with self.subTest(paths=paths):
                self.assertTrue(self.scope(*paths)["boundary"])

    def test_rest_changes_verify_the_packaged_application_without_rest(self):
        result = self.scope("rest/src/main/java/be/appify/prefab/rest/PrefabRestAutoConfiguration.java")
        self.assertIn("rest/integration-tests/no-rest-application", result["modules"].split(","))

    def test_maven_plugin_changes_verify_the_application_that_builds_with_it(self):
        result = self.scope("maven-plugin/src/main/java/be/appify/prefab/maven/ConfigureMojo.java")
        self.assertIn("maven-plugin/integration-tests/minimal-application", result["modules"].split(","))

    def test_minimal_application_changes_do_not_select_the_plugin(self):
        self.assertEqual(
            {"maven-plugin/integration-tests/minimal-application"},
            self.modules("maven-plugin/integration-tests/minimal-application/src/main/java/test/minimal/Note.java"),
        )

    def test_boundary_check_is_not_repeated_when_the_module_is_selected(self):
        for path in ("core/src/main/java/Changed.java", "api-boundary/src/test/java/Changed.java"):
            with self.subTest(path=path):
                result = self.scope(path, "backlog/docs/recipes/index.md")
                self.assertIn("api-boundary", result["modules"].split(","))
                self.assertFalse(result["boundary"])

    def test_boundary_check_is_skipped_for_unrelated_changes(self):
        self.assertFalse(self.scope("CONTRIBUTING.md")["boundary"])

    def test_agent_guidance_plugin_changes_are_verified_with_the_benchmark_that_installs_it(self):
        self.assertEqual(
            {"maven-plugin", "maven-plugin/integration-tests/minimal-application", "benchmark"},
            self.modules("maven-plugin/src/main/java/be/appify/prefab/maven/GuidanceBundle.java"),
        )

    def test_isolated_production_module_does_not_run_unrelated_tests(self):
        self.assertEqual(
            {"streams-sns-sqs", "examples/showcase-sns-sqs", "api-boundary"},
            self.modules("streams-sns-sqs/src/main/java/Changed.java"),
        )

    def test_bom_is_verified_by_the_boundary_tests_and_never_by_module_changes(self):
        self.assertEqual({"bom", "api-boundary"}, self.modules("bom/pom.xml"))
        self.assertNotIn("bom", self.modules("core/src/main/java/Changed.java"))

    def test_production_changes_include_transitive_consumers(self):
        modules = self.modules("streams/src/main/java/Changed.java")
        self.assertTrue({"streams", "streams-engine", "streams-kafka", "examples/showcase"} <= modules)
        self.assertNotIn("benchmark", modules)
        self.assertNotIn("annotation-processor", modules)

    def test_test_only_changes_do_not_retest_consumers(self):
        self.assertEqual({"security"}, self.modules("security/src/test/java/ChangedTest.java"))
        self.assertEqual({"security"}, self.modules("security/src/test/resources/fixture.json"))
        self.assertEqual({"security"}, self.modules("security/src/test/resources/fixture.md"))

    def test_exported_test_jar_changes_include_fixture_consumers(self):
        self.assertEqual(
            {"streams-engine", "streams-kafka", "streams-postgres", "streams-mongodb", "streams-sns-sqs"},
            self.modules("streams-engine/src/test/java/SharedFixture.java"),
        )

    def test_core_test_helper_changes_include_modules_that_use_them(self):
        modules = self.modules("core/src/test/java/LogCapture.java")
        self.assertTrue({"core", "kafka", "pubsub", "sns-sqs", "thymeleaf"} <= modules)
        self.assertNotIn("security", modules)

    def test_annotation_processor_changes_verify_generated_consumers(self):
        result = self.scope("annotation-processor/src/main/java/Changed.java")
        modules = set(result["modules"].split(","))
        self.assertTrue(VARIANTS | {"annotation-processor", "avro-processor", "examples/showcase"} <= modules)
        self.assertTrue(result["documentation"])

    def test_avro_changes_verify_the_event_only_conformance_fixture(self):
        for path in ("annotation-processor/src/main/java/Changed.java",
                     "avro-processor/src/main/java/Changed.java", "avro/src/main/java/Changed.java"):
            with self.subTest(path=path):
                self.assertIn("avro/integration-tests/event-only", self.modules(path))

    def test_showcase_shared_sources_and_tests_include_variants(self):
        for source in ("main/java/Changed.java", "test/java/ChangedTest.java", "avro-test/java/ChangedTest.java"):
            with self.subTest(source=source):
                result = self.scope("examples/showcase/src/" + source)
                self.assertTrue(VARIANTS | {"examples/showcase"} <= set(result["modules"].split(",")))
                self.assertTrue(result["documentation"])
                self.assertFalse(result["full"])

    def test_variant_test_change_does_not_select_other_variants(self):
        result = self.scope("examples/showcase-inmemory/src/test/java/ChangedTest.java")
        self.assertEqual("examples/showcase-inmemory", result["modules"])
        self.assertTrue(result["documentation"])

    def test_parent_changes_include_children_and_inherited_consumers(self):
        self.assertTrue(
            VARIANTS | {"examples/showcase-variant-parent"}
            <= self.modules("examples/showcase-variant-parent/pom.xml"),
        )
        self.assertTrue(VARIANTS <= self.modules("security/src/main/java/Changed.java"))
        self.assertTrue(self.scope("security/pom.xml")["release"])

    def test_recipe_changes_select_the_upgrade_module(self):
        result = self.scope("rewrite/src/main/java/Changed.java")
        self.assertEqual("rewrite", result["modules"])
        self.assertIn("rewrite", self.modules("core/src/main/java/Changed.java"))

    def test_benchmark_changes_run_benchmark_once(self):
        for path in ("benchmark/src/main/java/Changed.java", "benchmark/contexts/recipes/context.yml"):
            with self.subTest(path=path):
                result = self.scope(path, "backlog/docs/recipes/index.md")
                self.assertEqual("benchmark", result["modules"])
                self.assertFalse(result["documentation"])
                self.assertFalse(result["release"])

    def test_release_changes_do_not_select_maven(self):
        for path in ("release.sh", "release/ReleaseBundle.java", "release/central-artifacts.txt",
                     ".github/workflows/release.yml"):
            with self.subTest(path=path):
                result = self.scope(path)
                self.assertEqual("", result["modules"])
                self.assertTrue(result["release"])

    def test_event_only_conformance_fixture_is_not_published(self):
        pom = ET.parse(ROOT / "avro" / "integration-tests" / "event-only" / "pom.xml").getroot()
        self.assertEqual("true", pom.findtext("m:properties/m:maven.deploy.skip", namespaces=MAVEN_NS))
        central = next(
            plugin for plugin in pom.findall("m:build/m:plugins/m:plugin", MAVEN_NS)
            if plugin.findtext("m:artifactId", namespaces=MAVEN_NS) == "central-publishing-maven-plugin"
        )
        execution = next(
            execution for execution in central.findall("m:executions/m:execution", MAVEN_NS)
            if execution.findtext("m:id", namespaces=MAVEN_NS) == "injected-central-publishing"
        )
        self.assertEqual("none", execution.findtext("m:phase", namespaces=MAVEN_NS))

    def test_release_manifest_matches_public_reactor_artifacts_and_classifiers(self):
        expected = set()
        for module in [".", *ci_plan.reactor(ROOT)]:
            if module.startswith(("examples/", "benchmark", "api-boundary", "rest/integration-tests/")):
                continue
            directory = ROOT / module
            pom = ET.parse(directory / "pom.xml").getroot()
            if pom.findtext("m:properties/m:maven.deploy.skip", namespaces=MAVEN_NS) == "true":
                continue
            artifact = pom.findtext("m:artifactId", namespaces=MAVEN_NS)
            packaging = pom.findtext("m:packaging", namespaces=MAVEN_NS) or "jar"
            if packaging == "maven-plugin":
                packaging = "jar"  # published as an ordinary jar with sources and Javadoc
            classifier = None
            for plugin in pom.findall("m:build/m:plugins/m:plugin", MAVEN_NS):
                if plugin.findtext("m:artifactId", namespaces=MAVEN_NS) != "maven-jar-plugin":
                    continue
                if any(
                    execution.findtext("m:goals/m:goal", namespaces=MAVEN_NS) == "test-jar"
                    for execution in plugin.findall("m:executions/m:execution", MAVEN_NS)
                ):
                    classifier = "tests"
            expected.add((artifact, packaging, classifier))

        manifest_entries = []
        for line in (ROOT / "release" / "central-artifacts.txt").read_text(encoding="utf-8").splitlines():
            fields = line.split()
            if fields and not fields[0].startswith("#"):
                manifest_entries.append((fields[0], fields[1], fields[2] if len(fields) == 3 else None))
        manifest = set(manifest_entries)
        self.assertEqual(len(manifest_entries), len(manifest), "release manifest contains duplicates")
        self.assertEqual(expected, manifest)

    def test_shared_build_and_unknown_paths_fail_closed(self):
        for path in ("pom.xml", ".mvn/maven.config", ".github/workflows/ci.yml",
                     ".github/scripts/ci_plan.py", ".github/actions/maven-cache/action.yml",
                     ".github/workflows/new.yml", "new-build-tool.sh"):
            with self.subTest(path=path):
                result = self.scope(path)
                self.assertTrue(result["full"])
                self.assertEqual(set(ci_plan.reactor(ROOT)), set(result["modules"].split(",")))
                self.assertTrue(result["release"])
                self.assertTrue(result["reasons"])

    def test_explicit_full_and_empty_diff(self):
        self.assertTrue(ci_plan.plan(ROOT, [], full=True)["full"])
        self.assertEqual("", ci_plan.plan(ROOT, [])["modules"])

    def test_union_is_deterministic(self):
        paths = ["benchmark/src/test/java/Test.java", "streams/src/test/java/Test.java"]
        self.assertEqual(self.scope(*paths), self.scope(*reversed(paths)))
        self.assertEqual("benchmark,streams", self.scope(*paths)["modules"])


class MatrixTest(unittest.TestCase):
    def test_full_run_verifies_every_module_in_exactly_one_group(self):
        modules = set(ci_plan.reactor(ROOT))
        entries = ci_plan.matrix(modules)["include"]
        verified = [module for entry in entries for module in entry["modules"].split(",")]
        self.assertEqual(modules, set(verified))
        self.assertEqual(len(verified), len(set(verified)))

    def test_groups_only_name_modules_of_the_reactor(self):
        members = [module for group in ci_plan.GROUPS.values() for module in group]
        self.assertEqual([], sorted(set(members) - set(ci_plan.reactor(ROOT))))
        self.assertEqual(len(members), len(set(members)), "A module is in two groups")

    def test_group_names_are_valid_job_names(self):
        for name in (*ci_plan.GROUPS, ci_plan.FALLBACK_GROUP):
            with self.subTest(name=name):
                self.assertRegex(name, r"^[a-z][a-z-]*$")

    def test_only_groups_with_selected_modules_are_listed(self):
        self.assertEqual(
            {"include": [
                {"group": "messaging", "modules": "kafka,pubsub"},
                {"group": "processor", "modules": "annotation-processor"},
            ]},
            ci_plan.matrix({"pubsub", "annotation-processor", "kafka"}),
        )

    def test_a_module_without_group_is_still_verified(self):
        self.assertEqual(
            {"include": [{"group": "other", "modules": "brand-new"}]},
            ci_plan.matrix({"brand-new"}),
        )

    def test_nothing_selected_runs_no_job(self):
        self.assertEqual({"include": []}, ci_plan.matrix(set()))
        self.assertEqual({"include": []}, ci_plan.plan(ROOT, [])["matrix"])

    def test_plan_matrix_follows_the_selected_modules(self):
        result = ci_plan.plan(ROOT, ["annotation-processor/src/main/java/Changed.java"])
        matrix = ci_plan.matrix(result["modules"].split(","))
        self.assertEqual(matrix, result["matrix"])
        self.assertIn("processor", {entry["group"] for entry in matrix["include"]})


class ReactorTest(unittest.TestCase):
    def test_parent_and_processor_paths_are_edges(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            for name, body in {
                ".": "<artifactId>parent</artifactId><modules><module>processor</module><module>app</module></modules>",
                "processor": "<artifactId>processor</artifactId>",
                "app": """<artifactId>app</artifactId>
                    <parent><groupId>local</groupId><artifactId>processor</artifactId></parent>
                    <build><plugins><plugin><configuration><annotationProcessorPaths>
                    <path><groupId>local</groupId><artifactId>processor</artifactId></path>
                    </annotationProcessorPaths></configuration></plugin></plugins></build>""",
            }.items():
                target = root / name
                target.mkdir(exist_ok=True)
                (target / "pom.xml").write_text(
                    '<project xmlns="http://maven.apache.org/POM/4.0.0"><groupId>local</groupId>'
                    + body + "</project>", encoding="utf-8",
                )
            self.assertEqual({"processor"}, ci_plan.reactor(root)["app"])


class GitDiffTest(unittest.TestCase):
    def setUp(self):
        self.directory = tempfile.TemporaryDirectory()
        self.addCleanup(self.directory.cleanup)
        self.root = Path(self.directory.name)
        self.git("init", "--quiet")
        self.git("config", "user.name", "CI selection test")
        self.git("config", "user.email", "ci-test@example.invalid")
        self.git("config", "commit.gpgsign", "false")
        self.git("config", "core.autocrlf", "false")
        self.write("original.txt")
        self.base = self.commit()

    def git(self, *args):
        return subprocess.check_output(["git", *args], cwd=self.root, stderr=subprocess.PIPE, text=True).strip()

    def write(self, name):
        (self.root / name).write_text(name, encoding="utf-8")

    def commit(self):
        self.git("add", ".")
        self.git("commit", "--quiet", "-m", "fixture")
        return self.git("rev-parse", "HEAD")

    def test_renames_deletions_spaces_and_multiple_commits(self):
        self.git("mv", "original.txt", "renamed file.txt")
        self.commit()
        self.write("added.txt")
        head = self.commit()
        self.assertEqual(
            {"original.txt", "renamed file.txt", "added.txt"},
            set(ci_plan.changed_paths(self.root, self.base, head)),
        )
        (self.root / "added.txt").unlink()
        head = self.commit()
        self.assertEqual(["added.txt"], ci_plan.changed_paths(self.root, "HEAD~1", head))

    def test_pull_request_uses_merge_base_not_target_branch_tip(self):
        self.git("checkout", "--quiet", "-b", "feature")
        self.write("feature.txt")
        head = self.commit()
        self.git("checkout", "--quiet", "--detach", self.base)
        self.write("main-only.txt")
        base = self.commit()
        self.assertEqual(["feature.txt"], ci_plan.changed_paths(self.root, base, head, pull_request=True))

    def test_missing_and_zero_base_require_full_run(self):
        for base in ("", "0" * 40, "missing-revision"):
            self.assertIsNone(ci_plan.changed_paths(self.root, base, "HEAD"))

    def test_unrelated_histories_require_full_run(self):
        self.git("checkout", "--quiet", "--orphan", "unrelated")
        self.write("unrelated.txt")
        head = self.commit()
        self.assertIsNone(ci_plan.changed_paths(self.root, self.base, head, pull_request=True))


class CommandTest(unittest.TestCase):
    def test_github_outputs_and_summary(self):
        with tempfile.TemporaryDirectory() as directory:
            output, summary = Path(directory) / "output", Path(directory) / "summary"
            with patch.dict(os.environ, {"GITHUB_OUTPUT": str(output), "GITHUB_STEP_SUMMARY": str(summary)}), \
                    patch("sys.argv", ["ci_plan.py", "--base", ""]), contextlib.redirect_stdout(io.StringIO()):
                ci_plan.main()
            self.assertIn("full=true\n", output.read_text(encoding="utf-8"))
            self.assertIn("modules=", output.read_text(encoding="utf-8"))
            self.assertIn('matrix={"include":[{"group":', output.read_text(encoding="utf-8"))
            self.assertIn("Diff history unavailable", summary.read_text(encoding="utf-8"))


if __name__ == "__main__":
    unittest.main()
