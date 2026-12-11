"""Run a command again when it failed on a transient download problem (stdlib only).

Maven Central answers a busy runner with HTTP 429, sometimes with a 5xx or a dropped connection. Such a failure says
nothing about the change under test, so a red check is a false alarm. This wrapper:

1. streams the output of the command and notes whether it failed on a download problem and, for Maven, which module to
   resume at, so the modules that already passed are not built again;
2. runs the command again after a growing wait (the job stays in progress), up to --attempts times;
3. when every attempt failed that way, cancels the workflow run (--cancel-run) so the check shows as cancelled instead
   of failed and a re-run is all it takes. Without a token, or when GitHub refuses, it fails with the exit code of the
   command.

Any other failure (a compile error, a failing test) ends the command at once with its own exit code.
"""

import argparse
import os
import re
import subprocess
import sys
import time
import urllib.error
import urllib.request
from dataclasses import dataclass
from pathlib import Path


TOKEN_VARIABLE = "CI_RETRY_TOKEN"
# Only Maven's own error lines count: a warning about a download that Maven retried and then got must not turn a
# failing test into a retry. A download problem is a failed transfer (or what depends on it) with a cause that is
# not the build's fault.
TRANSFER = re.compile(
    r"Could not transfer|Failed to transfer|Transfer failed|could not be resolved|Failed to read artifact descriptor"
    r"|Failed to collect dependencies"
)
CAUSE = re.compile(
    r"status code: (?:429|50[234])|Too Many Requests|Service Unavailable|Bad Gateway|Gateway Time-?out|timed out"
    r"|Connection reset|Remote host terminated|Premature end of Content-Length|Temporary failure in name resolution"
)
RESUME = re.compile(r"-rf :(?P<module>[\w.-]+)\s*$")
RESUME_OPTIONS = {"-rf", "--resume-from"}
CANCEL_GRACE_SECONDS = 120


@dataclass(frozen=True)
class Outcome:
    code: int
    transient: bool = False
    resume_module: str | None = None


def is_download_problem(line):
    return "[ERROR]" in line and TRANSFER.search(line) is not None and CAUSE.search(line) is not None


def resume_module(line):
    """The module in Maven's hint ``mvn <args> -rf :module``, if the line is that hint."""
    match = RESUME.search(line) if "[ERROR]" in line and "mvn <args>" in line else None
    return match["module"] if match else None


def resumed(command, module):
    """The Maven command continuing at the module that failed, or the command itself when it cannot resume."""
    if not module or Path(command[0]).name != "mvn":
        return command
    rest = []
    skip = False
    for argument in command[1:]:
        if skip:
            skip = False
        elif argument in RESUME_OPTIONS:
            skip = True
        else:
            rest.append(argument)
    return [command[0], "-rf", f":{module}", *rest]


def execute(command, log):
    """Run the command, copy its output to stdout and the log, and say how it ended."""
    environment = {name: value for name, value in os.environ.items() if name != TOKEN_VARIABLE}
    transient = False
    module = None
    with subprocess.Popen(command, stdout=subprocess.PIPE, stderr=subprocess.STDOUT, text=True, errors="replace",
                          env=environment) as process:
        for line in process.stdout:
            sys.stdout.write(line)
            sys.stdout.flush()
            if log:
                log.write(line)
            transient = transient or is_download_problem(line)
            module = resume_module(line) or module
        code = process.wait()
    return Outcome(code, transient, module)


def annotate(level, title, message):
    print(f"::{level} title={title}::{message}", flush=True)


def cancel_run(environ, opener=urllib.request.urlopen):
    """Ask GitHub to cancel this workflow run. False when that is not possible, so the caller fails as usual."""
    token = environ.get(TOKEN_VARIABLE)
    repository = environ.get("GITHUB_REPOSITORY")
    run = environ.get("GITHUB_RUN_ID")
    if not (token and repository and run):
        return False
    api = environ.get("GITHUB_API_URL", "https://api.github.com")
    request = urllib.request.Request(
        f"{api}/repos/{repository}/actions/runs/{run}/cancel", method="POST",
        headers={"Authorization": f"Bearer {token}", "Accept": "application/vnd.github+json"})
    try:
        with opener(request, timeout=30):
            return True
    except (urllib.error.URLError, OSError) as error:
        annotate("warning", "Could not cancel the run", str(error))
        return False


def build_parser():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--attempts", type=int, default=3, help="how many times to run the command in total")
    parser.add_argument("--wait", type=int, default=60, help="seconds to wait before the second attempt; it grows")
    parser.add_argument("--log", type=Path, help="a file that receives the output of every attempt")
    parser.add_argument("--cancel-run", action="store_true",
                        help=f"cancel the workflow run when every attempt failed on a download problem (needs "
                             f"{TOKEN_VARIABLE}, GITHUB_REPOSITORY and GITHUB_RUN_ID, and the actions: write permission)")
    parser.add_argument("command", nargs=argparse.REMAINDER, help="-- followed by the command")
    return parser


def run(args, environ=os.environ, sleep=time.sleep, execute=execute, cancel=cancel_run):
    command = args.command[1:] if args.command[:1] == ["--"] else args.command
    if not command:
        raise SystemExit("ci_retry: no command given")
    attempts = max(args.attempts, 1)
    log = args.log.open("w", encoding="utf-8") if args.log else None
    try:
        for attempt in range(1, attempts + 1):
            outcome = execute(command, log)
            if outcome.code == 0 or not outcome.transient:
                return outcome.code
            if attempt == attempts:
                break
            wait = args.wait * attempt
            annotate("warning", "Maven Central did not answer",
                     f"Attempt {attempt} of {attempts} failed on a download problem; trying again in {wait} s")
            sleep(wait)
            command = resumed(command, outcome.resume_module)
    finally:
        if log:
            log.close()
    annotate("error", "Maven Central did not answer", f"All {attempts} attempts failed on a download problem")
    if args.cancel_run and cancel(environ):
        annotate("notice", "Run cancelled", "Not a failure of the change: re-run the run when Maven Central answers")
        sleep(CANCEL_GRACE_SECONDS)
    return outcome.code


if __name__ == "__main__":
    sys.exit(run(build_parser().parse_args()))
