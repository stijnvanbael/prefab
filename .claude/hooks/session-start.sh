#!/bin/bash
# Keeps the Maven repository of a cloud session in line with the pom.xml files (AGENTS.md, "Environment cache").
#
# The environment warms ~/.m2 in its setup script, which only reruns when the script text changes. A branch that
# changes a pom would otherwise start sessions on a stale cache. This hook compares a hash of every pom.xml with the
# one stored in ~/.m2 after the last successful install, and installs the reactor again when they differ.
set -euo pipefail

if [ "${CLAUDE_CODE_REMOTE:-}" != "true" ]; then
  exit 0
fi

cd "${CLAUDE_PROJECT_DIR:-.}"

# Same formula as AGENTS.md uses for the cache key of the setup script.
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
