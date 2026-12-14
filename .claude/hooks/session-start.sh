#!/bin/bash
# Prepares a cloud session (AGENTS.md, "Environment cache"): starts the Docker daemon, and keeps the Maven repository
# in line with the pom.xml files.
#
# The environment warms ~/.m2 in its setup script, which only reruns when the script text changes. A branch that
# changes a pom would otherwise start sessions on a stale cache. This hook compares a hash of every pom.xml with the
# one stored in ~/.m2 after the last successful install, and installs the reactor again when they differ.
set -euo pipefail

if [ "${CLAUDE_CODE_REMOTE:-}" != "true" ]; then
  exit 0
fi

cd "${CLAUDE_PROJECT_DIR:-.}"

# The Docker daemon is not running when a session starts: the setup script stops the one it used to pull the test
# images, and a restarted container does not bring it back. Start it, so the Testcontainers tests run here instead of
# being left to CI. This comes first because the next check exits when the poms are unchanged. `start-docker` is
# installed by the environment's setup script; without it (another environment) there is nothing to start.
if command -v start-docker >/dev/null 2>&1; then
  # A resumed container keeps the PID file and socket of the daemon that died with the old one. dockerd then refuses
  # to start ("process with PID n is still running"), because that PID now belongs to another process.
  if ! pgrep -x dockerd >/dev/null; then
    rm -f /var/run/docker.pid /var/run/docker.sock
  fi
  setsid start-docker || echo "The Docker daemon did not start (see /var/log/dockerd.log); tests that need containers will fail"
fi

poms=$(git ls-files -z -- ':(glob)**/pom.xml' | xargs -0 sha256sum | sha256sum | cut -c1-12)
marker="$HOME/.m2/.prefab-poms-hash"

if [ "$(cat "$marker" 2>/dev/null || true)" = "$poms" ]; then
  exit 0
fi

echo "pom.xml files changed since the last Maven install (poms=$poms); refreshing ~/.m2"
if [ -z "${JAVA_HOME:-}" ] && [ -d /usr/lib/jvm/java-25 ]; then
  export JAVA_HOME=/usr/lib/jvm/java-25
fi
# Delete the old marker first, so a failed install runs again next time.
rm -f "$marker"
mvn -B --no-transfer-progress -DskipTests -Dgpg.skip=true install
mkdir -p "$(dirname "$marker")"
echo "$poms" > "$marker"
