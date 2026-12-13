from datetime import date
from pathlib import Path
import tempfile
import unittest

import osv_gate


ROOT = Path(__file__).resolve().parents[2]
TODAY = date(2026, 12, 1)


def vulnerability(identifier, label=None, fixed=None):
    entry = {"id": identifier, "database_specific": {}, "affected": []}
    if label:
        entry["database_specific"]["severity"] = label
    if fixed:
        entry["affected"] = [{"ranges": [{"events": [{"introduced": "0"}, {"fixed": fixed}]}]}]
    return entry


def report(*results):
    return {"results": [{"source": {"path": path}, "packages": packages} for path, packages in results]}


def package(name, version, *groups):
    """A group is (ids, max_severity, label, fixed): the label and the fixed version come from the entry."""
    return {
        "package": {"name": name, "version": version, "ecosystem": "Maven"},
        "groups": [{"ids": list(ids), "max_severity": severity} for ids, severity, _, _ in groups],
        "vulnerabilities": [
            vulnerability(identifier, label, fixed) for ids, _, label, fixed in groups for identifier in ids
        ],
    }


class EvaluateTest(unittest.TestCase):
    def test_clean_report_passes(self):
        self.assertEqual(([], []), osv_gate.evaluate({"results": []}))

    def test_high_and_critical_fail_lower_scores_do_not(self):
        scan = report(("core/target/bom.json", [
            package("a:critical", "1", (["GHSA-1"], "9.8", None, None)),
            package("a:high", "1", (["GHSA-2"], "7.0", None, None)),
            package("a:medium", "1", (["GHSA-3"], "6.9", None, None)),
        ]))

        failing, unscored = osv_gate.evaluate(scan)

        self.assertEqual(["a:critical@1", "a:high@1"], [finding["package"] for finding in failing])
        self.assertEqual([], unscored)

    def test_threshold_is_configurable(self):
        scan = report(("core/target/bom.json", [package("a:medium", "1", (["GHSA-3"], "6.9", None, None))]))

        self.assertEqual(1, len(osv_gate.evaluate(scan, threshold=4.0)[0]))

    def test_label_decides_when_there_is_no_score(self):
        scan = report(("core/target/bom.json", [
            package("a:high", "1", (["GHSA-1"], "", "HIGH", None)),
            package("a:low", "1", (["GHSA-2"], "", "LOW", None)),
        ]))

        failing, unscored = osv_gate.evaluate(scan)

        self.assertEqual(["a:high@1"], [finding["package"] for finding in failing])
        self.assertEqual([], unscored)

    def test_advisory_without_any_severity_is_reported_but_does_not_fail(self):
        scan = report(("core/target/bom.json", [package("a:unknown", "1", (["GHSA-1"], "", None, None))]))

        failing, unscored = osv_gate.evaluate(scan)

        self.assertEqual([], failing)
        self.assertEqual(["a:unknown@1"], [finding["package"] for finding in unscored])

    def test_a_package_in_several_modules_is_reported_once_with_all_modules(self):
        affected = package("a:lib", "1", (["GHSA-1"], "8.0", None, "1.1"))
        scan = report(("core/target/bom.json", [affected]), ("rest/target/bom.json", [affected]))

        failing, _ = osv_gate.evaluate(scan)

        self.assertEqual(1, len(failing))
        self.assertEqual(["core", "rest"], failing[0]["modules"])
        self.assertEqual(["1.1"], failing[0]["fixed"])

    def test_the_module_of_the_root_project_is_the_current_directory(self):
        self.assertEqual("core", osv_gate.module_of("core/target/bom.json"))
        self.assertEqual("examples/showcase", osv_gate.module_of("examples/showcase/target/bom.json"))
        self.assertEqual("", osv_gate.module_of("target/bom.json"))

    def test_the_scanner_reports_absolute_paths_which_become_modules_of_the_workspace(self):
        affected = package("a:lib", "1", (["GHSA-1"], "8.0", None, None))
        scan = report(("/work/prefab/core/target/bom.json", [affected]))

        failing, _ = osv_gate.evaluate(scan, base=Path("/work/prefab"))

        self.assertEqual(["core"], failing[0]["modules"])

    def test_only_versions_after_the_one_in_use_are_offered_as_fix(self):
        entry = vulnerability("GHSA-1")
        entry["affected"] = [{"ranges": [{"events": [{"fixed": "2.3.1"}, {"fixed": "2.15.0"}, {"fixed": "2.9.0"}]}]}]
        group = {"ids": ["GHSA-1"]}

        self.assertEqual(["2.15.0"], osv_gate.fixed_versions(group, [entry], "2.14.1"))
        self.assertEqual(["2.3.1", "2.9.0", "2.15.0"], osv_gate.fixed_versions(group, [entry], "3.0"))

    def test_the_most_severe_finding_comes_first(self):
        scan = report(("core/target/bom.json", [
            package("a:high", "1", (["GHSA-1"], "7.5", None, None)),
            package("a:critical", "1", (["GHSA-2"], "10.0", None, None)),
        ]))

        self.assertEqual(
            ["a:critical@1", "a:high@1"], [finding["package"] for finding in osv_gate.evaluate(scan)[0]]
        )

    def test_summary_names_the_package_the_fix_and_the_way_out(self):
        scan = report(("core/target/bom.json", [package("a:lib", "1", (["GHSA-1"], "9.0", None, "2.0"))]))
        failing, unscored = osv_gate.evaluate(scan)

        text = osv_gate.summary(failing, unscored, osv_gate.HIGH)

        self.assertIn("`a:lib@1`", text)
        self.assertIn("GHSA-1", text)
        self.assertIn("2.0", text)
        self.assertIn("osv-scanner.toml", text)


class SuppressionTest(unittest.TestCase):
    def problems(self, content):
        with tempfile.TemporaryDirectory() as directory:
            path = Path(directory) / "osv-scanner.toml"
            path.write_text(content, encoding="utf-8")
            return osv_gate.check_suppressions(path, TODAY)

    def test_no_suppressions_is_fine(self):
        self.assertEqual([], self.problems("# nothing is suppressed\n"))

    def test_a_complete_suppression_is_fine(self):
        self.assertEqual([], self.problems(
            '[[IgnoredVulns]]\nid = "GHSA-1"\nignoreUntil = 2027-03-01\nreason = "No fix released yet"\n'
        ))

    def test_a_suppression_needs_a_reason_and_an_end_date(self):
        problems = self.problems('[[IgnoredVulns]]\nid = "GHSA-1"\n')

        self.assertEqual(2, len(problems))
        self.assertTrue(any("reason" in problem for problem in problems))
        self.assertTrue(any("ignoreUntil" in problem for problem in problems))

    def test_a_suppression_needs_an_id(self):
        problems = self.problems('[[IgnoredVulns]]\nignoreUntil = 2027-03-01\nreason = "Why"\n')

        self.assertEqual(["entry 1: an id is required"], problems)

    def test_a_suppression_cannot_run_for_more_than_a_year(self):
        problems = self.problems(
            '[[IgnoredVulns]]\nid = "GHSA-1"\nignoreUntil = 2028-01-01\nreason = "Why"\n'
        )

        self.assertEqual(["GHSA-1: ignoreUntil is more than a year away"], problems)

    def test_an_unreadable_file_is_a_problem(self):
        self.assertEqual(1, len(osv_gate.check_suppressions(ROOT / "does-not-exist.toml", TODAY)))

    def test_the_suppression_file_of_the_repository_is_valid(self):
        self.assertEqual([], osv_gate.check_suppressions(ROOT / "osv-scanner.toml"))


if __name__ == "__main__":
    unittest.main()
