import contextlib
import io
from pathlib import Path
import sys
import tempfile
import unittest
import unittest.mock
import urllib.error

import ci_retry


CENTRAL_429 = (
    "[ERROR] Failed to execute goal org.apache.maven.plugins:maven-surefire-plugin:3.6.1:test (default-test) on project "
    "prefab-avro-processor: Failed to collect dependencies at org.junit.vintage:junit-vintage-engine:jar:6.1.3: Failed to "
    "read artifact descriptor for org.junit.vintage:junit-vintage-engine:jar:6.1.3: Could not transfer artifact "
    "org.junit.vintage:junit-vintage-engine:pom:6.1.3 from/to central (https://repo.maven.apache.org/maven2): status "
    "code: 429, reason phrase: Too Many Requests (429) -> [Help 1]"
)
RESUME_HINT = "[ERROR]   mvn <args> -rf :prefab-avro-processor"


class Arguments:
    def __init__(self, command, attempts=3, wait=10, log=None, cancel_run=False):
        self.command = command
        self.attempts = attempts
        self.wait = wait
        self.log = log
        self.cancel_run = cancel_run


class ClassificationTest(unittest.TestCase):
    def test_a_rate_limited_download_is_transient(self):
        self.assertTrue(ci_retry.is_download_problem(CENTRAL_429))

    def test_other_causes_of_a_failed_download_are_transient(self):
        for cause in ("status code: 503, reason phrase: Service Unavailable", "Read timed out", "Connection reset",
                      "Temporary failure in name resolution"):
            line = f"[ERROR] Could not transfer artifact g:a:pom:1 from/to central (https://repo): {cause}"
            with self.subTest(cause=cause):
                self.assertTrue(ci_retry.is_download_problem(line))

    def test_a_missing_artifact_is_not_transient(self):
        line = "[ERROR] Could not transfer artifact g:a:pom:1 from/to central (https://repo): status code: 404"
        self.assertFalse(ci_retry.is_download_problem(line))

    def test_a_warning_about_a_retried_download_is_ignored(self):
        self.assertFalse(ci_retry.is_download_problem(CENTRAL_429.replace("[ERROR]", "[WARNING]")))

    def test_a_failing_test_that_mentions_a_timeout_is_not_transient(self):
        self.assertFalse(ci_retry.is_download_problem("[ERROR]   SlowTest.waits:12 Expected request timed out"))

    def test_the_resume_hint_names_the_module(self):
        self.assertEqual("prefab-avro-processor", ci_retry.resume_module(RESUME_HINT))
        self.assertIsNone(ci_retry.resume_module("[INFO] building -rf :other"))


class ResumeTest(unittest.TestCase):
    def test_maven_continues_at_the_failed_module(self):
        command = ["mvn", "--batch-mode", "verify", "-pl", "a,b"]
        self.assertEqual(["mvn", "-rf", ":b", "--batch-mode", "verify", "-pl", "a,b"], ci_retry.resumed(command, "b"))

    def test_an_earlier_resume_is_replaced(self):
        command = ["mvn", "-rf", ":a", "verify"]
        self.assertEqual(["mvn", "-rf", ":b", "verify"], ci_retry.resumed(command, "b"))

    def test_other_commands_start_over(self):
        self.assertEqual(["bash", "release.sh"], ci_retry.resumed(["bash", "release.sh"], "b"))

    def test_without_a_module_the_command_is_unchanged(self):
        self.assertEqual(["mvn", "verify"], ci_retry.resumed(["mvn", "verify"], None))


class RunTest(unittest.TestCase):
    def setUp(self):
        self.commands = []
        self.sleeps = []
        self.cancelled = []

    def run_with(self, outcomes, cancel_result=True, **arguments):
        queue = list(outcomes)

        def execute(command, log):
            self.commands.append(command)
            return queue.pop(0)

        def cancel(environ):
            self.cancelled.append(environ)
            return cancel_result

        with contextlib.redirect_stdout(io.StringIO()) as output:
            code = ci_retry.run(Arguments(arguments.pop("command", ["--", "mvn", "verify"]), **arguments), environ={},
                                sleep=self.sleeps.append, execute=execute, cancel=cancel)
        return code, output.getvalue()

    def test_a_passing_command_runs_once(self):
        code, _ = self.run_with([ci_retry.Outcome(0)])
        self.assertEqual(0, code)
        self.assertEqual([["mvn", "verify"]], self.commands)
        self.assertEqual([], self.sleeps)

    def test_a_real_failure_is_not_repeated(self):
        code, _ = self.run_with([ci_retry.Outcome(1)])
        self.assertEqual(1, code)
        self.assertEqual(1, len(self.commands))

    def test_a_transient_failure_resumes_after_a_growing_wait(self):
        code, output = self.run_with([ci_retry.Outcome(1, True, "b"), ci_retry.Outcome(1, True, "c"),
                                      ci_retry.Outcome(0)])
        self.assertEqual(0, code)
        self.assertEqual([10, 20], self.sleeps)
        self.assertEqual([["mvn", "verify"], ["mvn", "-rf", ":b", "verify"], ["mvn", "-rf", ":c", "verify"]],
                         self.commands)
        self.assertIn("::warning", output)
        self.assertEqual([], self.cancelled)

    def test_a_transient_failure_that_then_passes_never_cancels(self):
        code, _ = self.run_with([ci_retry.Outcome(1, True), ci_retry.Outcome(0)], cancel_run=True)
        self.assertEqual(0, code)
        self.assertEqual([], self.cancelled)

    def test_the_run_is_cancelled_when_every_attempt_failed_on_a_download(self):
        code, output = self.run_with([ci_retry.Outcome(1, True)] * 2, attempts=2, cancel_run=True)
        self.assertEqual(1, code)
        self.assertEqual(1, len(self.cancelled))
        self.assertEqual([10, ci_retry.CANCEL_GRACE_SECONDS], self.sleeps)
        self.assertIn("Run cancelled", output)

    def test_the_command_fails_when_the_run_cannot_be_cancelled(self):
        code, output = self.run_with([ci_retry.Outcome(1, True)] * 2, attempts=2, cancel_run=True, cancel_result=False)
        self.assertEqual(1, code)
        self.assertEqual([10], self.sleeps)
        self.assertNotIn("Run cancelled", output)

    def test_the_command_fails_without_cancel_run(self):
        code, _ = self.run_with([ci_retry.Outcome(1, True)] * 2, attempts=2)
        self.assertEqual(1, code)
        self.assertEqual([], self.cancelled)

    def test_the_log_receives_the_output_of_every_attempt(self):
        with tempfile.TemporaryDirectory() as directory:
            log = Path(directory) / "verify.log"
            args = ci_retry.build_parser().parse_args(
                ["--attempts", "2", "--wait", "0", "--log", str(log), "--", sys.executable, "-c", "print('hello')"])
            with contextlib.redirect_stdout(io.StringIO()):
                self.assertEqual(0, ci_retry.run(args))
            self.assertEqual("hello\n", log.read_text(encoding="utf-8"))


class ExecuteTest(unittest.TestCase):
    def execute(self, script):
        with contextlib.redirect_stdout(io.StringIO()) as output:
            return ci_retry.execute([sys.executable, "-c", script], None), output.getvalue()

    def test_output_is_streamed_and_a_download_problem_noted(self):
        script = f"print({CENTRAL_429!r}); print({RESUME_HINT!r}); raise SystemExit(1)"
        outcome, output = self.execute(script)
        self.assertEqual(ci_retry.Outcome(1, True, "prefab-avro-processor"), outcome)
        self.assertIn("Too Many Requests", output)

    def test_the_token_is_not_passed_to_the_command(self):
        with unittest.mock.patch.dict("os.environ", {ci_retry.TOKEN_VARIABLE: "secret"}):
            outcome, output = self.execute(f"import os; print(os.environ.get({ci_retry.TOKEN_VARIABLE!r}, 'absent'))")
        self.assertEqual(0, outcome.code)
        self.assertEqual("absent\n", output)


class CancelRunTest(unittest.TestCase):
    ENVIRONMENT = {ci_retry.TOKEN_VARIABLE: "t", "GITHUB_REPOSITORY": "o/r", "GITHUB_RUN_ID": "42"}

    def test_the_run_is_cancelled_through_the_api(self):
        requests = []

        def opener(request, timeout):
            requests.append(request)
            return contextlib.nullcontext()

        self.assertTrue(ci_retry.cancel_run(self.ENVIRONMENT, opener))
        self.assertEqual("https://api.github.com/repos/o/r/actions/runs/42/cancel", requests[0].full_url)
        self.assertEqual("POST", requests[0].get_method())
        self.assertEqual("Bearer t", requests[0].get_header("Authorization"))

    def test_nothing_is_sent_without_a_token(self):
        def opener(request, timeout):
            self.fail("no request expected")

        self.assertFalse(ci_retry.cancel_run({"GITHUB_REPOSITORY": "o/r", "GITHUB_RUN_ID": "42"}, opener))

    def test_a_refused_request_is_reported_not_raised(self):
        def opener(request, timeout):
            raise urllib.error.HTTPError(request.full_url, 403, "Forbidden", {}, None)

        with contextlib.redirect_stdout(io.StringIO()) as output:
            self.assertFalse(ci_retry.cancel_run(self.ENVIRONMENT, opener))
        self.assertIn("Could not cancel the run", output.getvalue())


if __name__ == "__main__":
    unittest.main()
