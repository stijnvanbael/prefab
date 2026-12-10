from contextlib import redirect_stdout
import io
import os
from pathlib import Path
import tempfile
from unittest import mock
import unittest

import ci_summary


LOG = """\
2026-12-10T18:58:23.1925951Z [INFO] Reactor Summary for Prefab Streams Pub/Sub Backend 1.1.0-SNAPSHOT:
[INFO]
[INFO] Prefab Streams Pub/Sub Backend ..................... SUCCESS [ 24.192 s]
[INFO] Prefab Streams SNS/SQS Backend ..................... SUCCESS [01:07 min]
[INFO] Prefab Never Reached ............................... SKIPPED
[INFO] ------------------------------------------------------------------------
[INFO] BUILD SUCCESS
[INFO] Total time:  01:32 min
[WARNING] something deprecated
[WARNING] something else
"""


def suite(name, seconds, tests=3):
    return f'<testsuite name="{name}" time="{seconds}" tests="{tests}"><testcase name="a"/></testsuite>'


class SummaryTest(unittest.TestCase):
    def setUp(self):
        self.directory = tempfile.TemporaryDirectory()
        self.addCleanup(self.directory.cleanup)
        self.root = Path(self.directory.name)

    def report(self, module, name, seconds, output=None):
        reports = self.root / module / "target" / "surefire-reports"
        reports.mkdir(parents=True, exist_ok=True)
        (reports / f"TEST-{name}.xml").write_text(suite(name, seconds), encoding="utf-8")
        if output is not None:
            (reports / f"{name}-output.txt").write_text(output, encoding="utf-8")

    def run_main(self, *argv):
        out = io.StringIO()
        environment = {key: value for key, value in os.environ.items() if key != "GITHUB_STEP_SUMMARY"}
        with mock.patch.dict(os.environ, environment, clear=True), redirect_stdout(out):
            code = ci_summary.main(["--root", str(self.root), "--allowlist", str(self.root / "allow.txt"),
                                    "--baselines", str(self.root / "base.json"), *argv])
        return code, out.getvalue()

    def test_parses_durations_in_every_unit(self):
        for text, seconds in (("4.123 s", 4.123), ("01:23 min", 83), ("1:02 h", 3720)):
            self.assertEqual(ci_summary.parse_duration(text), seconds)

    def test_reads_reactor_summary_total_and_skipped_modules(self):
        modules, total = ci_summary.reactor_summary(LOG.splitlines())
        self.assertEqual(modules, [("Prefab Streams Pub/Sub Backend", "SUCCESS", 24.192),
                                   ("Prefab Streams SNS/SQS Backend", "SUCCESS", 67.0),
                                   ("Prefab Never Reached", "SKIPPED", 0.0)])
        self.assertEqual(total, 92)

    def test_uses_only_the_last_reactor_summary(self):
        modules, total = ci_summary.reactor_summary((LOG + LOG.replace("24.192", "1.000")).splitlines())
        self.assertEqual(modules[0][2], 1.0)
        self.assertEqual(len(modules), 3)

    def test_counts_warnings(self):
        self.assertEqual(ci_summary.count_warnings(LOG.splitlines()), 2)

    def test_reads_test_classes_with_their_module(self):
        self.report("streams", "a.Slow", 12.5)
        self.report(".", "b.Root", 1)
        self.assertCountEqual(ci_summary.test_classes(self.root), [(".", "b.Root", 1.0, 3), ("streams", "a.Slow", 12.5, 3)])

    def test_counts_container_starts_in_log_and_redirected_output(self):
        line = "INFO tc.postgres:16 - Container postgres:16 started in PT3.9S"
        self.report("kafka", "a.One", 1, output=f"{line}\nunrelated\n{line}\n")
        self.assertEqual(ci_summary.container_starts(self.root, [line, "noise"]), 3)

    def test_allowlist_needs_a_reason(self):
        path = self.root / "allow.txt"
        path.write_text("# comment\n\na.Slow: starts Kafka once\nb.NoReason\nc.Empty:  \n", encoding="utf-8")
        allowed, problems = ci_summary.read_allowlist(path)
        self.assertEqual(allowed, {"a.Slow": "starts Kafka once"})
        self.assertEqual(len(problems), 2)
        self.assertIn("b.NoReason", problems[0])

    def test_over_budget_skips_allow_listed_and_sorts_slowest_first(self):
        classes = [("m", "a.Fast", 5, 1), ("m", "a.Slow", 40, 1), ("m", "a.Slowest", 90, 1), ("m", "a.Allowed", 99, 1)]
        slow = ci_summary.over_budget(classes, 30, {"a.Allowed": "reason"})
        self.assertEqual([name for _, name, _, _ in slow], ["a.Slowest", "a.Slow"])

    def test_exactly_the_budget_is_allowed(self):
        self.assertEqual(ci_summary.over_budget([("m", "a.Edge", 30.0, 1)], 30, {}), [])

    def test_baseline_margin(self):
        self.assertTrue(ci_summary.over_baseline(100, 60, 0.5))
        self.assertFalse(ci_summary.over_baseline(90, 60, 0.5))
        self.assertFalse(ci_summary.over_baseline(100, None, 0.5))
        self.assertFalse(ci_summary.over_baseline(None, 60, 0.5))

    def test_summary_lists_the_ten_slowest_classes_and_the_modules(self):
        for index in range(12):
            self.report("m", f"a.Test{index}", index)
        log = self.root / "maven.log"
        log.write_text(LOG, encoding="utf-8")
        code, output = self.run_main("--log", str(log), "--title", "Verify web")
        self.assertEqual(code, 0)
        self.assertIn("### Verify web", output)
        self.assertIn("| Prefab Streams SNS/SQS Backend | SUCCESS | 1:07 min |", output)
        self.assertIn("`a.Test11`", output)
        self.assertIn("`a.Test2`", output)
        self.assertNotIn("`a.Test1`", output)
        self.assertIn("Maven warnings: **2**", output)

    def test_summary_is_appended_to_the_github_step_summary_file(self):
        self.report("m", "a.One", 1)
        target = self.root / "step-summary.md"
        target.write_text("earlier step\n", encoding="utf-8")
        with mock.patch.dict(os.environ, {"GITHUB_STEP_SUMMARY": str(target)}), redirect_stdout(io.StringIO()):
            ci_summary.main(["--root", str(self.root), "--allowlist", str(self.root / "allow.txt"),
                             "--baselines", str(self.root / "base.json"), "--title", "Verify web"])
        written = target.read_text(encoding="utf-8")
        self.assertTrue(written.startswith("earlier step\n"))
        self.assertIn("### Verify web", written)

    def test_slow_class_is_annotated_but_does_not_fail(self):
        self.report("m", "a.Slow", 31)
        code, output = self.run_main()
        self.assertEqual(code, 0)
        self.assertIn("::warning title=Slow test class::a.Slow (m) took 31 s", output)

    def test_strict_mode_fails_on_a_slow_class(self):
        self.report("m", "a.Slow", 31)
        code, output = self.run_main("--strict")
        self.assertEqual(code, 1)
        self.assertIn("::error title=Slow test class::", output)

    def test_allow_listed_class_is_not_annotated(self):
        self.report("m", "a.Slow", 31)
        (self.root / "allow.txt").write_text("a.Slow: starts Kafka for one test\n", encoding="utf-8")
        code, output = self.run_main("--strict")
        self.assertEqual(code, 0)
        self.assertNotIn("::", output)

    def test_allow_list_entry_without_reason_fails_strict_mode(self):
        (self.root / "allow.txt").write_text("a.Slow\n", encoding="utf-8")
        code, output = self.run_main("--strict")
        self.assertEqual(code, 1)
        self.assertIn("Allow-list entry without a reason", output)

    def test_slow_run_is_annotated_against_its_baseline(self):
        log = self.root / "maven.log"
        log.write_text(LOG, encoding="utf-8")
        (self.root / "base.json").write_text('{"web": 50}', encoding="utf-8")
        code, output = self.run_main("--log", str(log), "--group", "web")
        self.assertEqual(code, 0)
        self.assertIn("::warning title=Slow run::", output)
        _, quiet = self.run_main("--log", str(log), "--group", "unknown")
        self.assertNotIn("Slow run", quiet)

    def test_repository_allowlist_and_baselines_are_valid(self):
        allowed, problems = ci_summary.read_allowlist(ci_summary.DEFAULT_ALLOWLIST)
        self.assertEqual(problems, [])
        self.assertIsInstance(allowed, dict)
        self.assertIsInstance(ci_summary.read_baselines(ci_summary.DEFAULT_BASELINES), dict)


if __name__ == "__main__":
    unittest.main()
