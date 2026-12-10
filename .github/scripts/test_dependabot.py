import re
import unittest

import ci_plan


DEPENDABOT = ci_plan.ROOT / ".github" / "dependabot.yml"


def maven_directories():
    """The directories of the maven ecosystem (a small reader, because the standard library has no YAML parser)."""
    text = DEPENDABOT.read_text(encoding="utf-8")
    block = text.split("package-ecosystem: maven", 1)[1].split("package-ecosystem:", 1)[0]
    return set(re.findall(r"^\s+- (/\S*)\s*$", block.split("directories:", 1)[1].split("schedule:", 1)[0], re.M))


class DependabotTest(unittest.TestCase):
    def test_every_reactor_module_is_covered(self):
        modules = {"/" + module for module in ci_plan.reactor(ci_plan.ROOT)}
        self.assertEqual(sorted(modules - maven_directories()), [])

    def test_every_listed_directory_has_a_pom(self):
        for directory in maven_directories():
            self.assertTrue((ci_plan.ROOT / directory.lstrip("/") / "pom.xml").is_file(), directory)

    def test_github_actions_ecosystem_covers_the_local_actions(self):
        text = DEPENDABOT.read_text(encoding="utf-8").split("package-ecosystem: github-actions", 1)[1]
        for action in (ci_plan.ROOT / ".github" / "actions").iterdir():
            self.assertIn(f"/.github/actions/{action.name}", text)


if __name__ == "__main__":
    unittest.main()
