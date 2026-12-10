#!/usr/bin/env bash
# Proves that the upgrade recipe of this build works on a real application: takes the showcase as the previous
# release shipped it, runs prefab-rewrite on it and compiles the result against the version under development.
# A previous release that predates the showcase is reported and skipped; the check starts to apply with the first
# release that contains it.
#
# Usage: rewrite/verify-showcase-upgrade.sh [previous-release-tag]
#
# Without an argument the newest release tag is used. Needs the git history with tags and network access to Maven
# Central for the previous release.
set -euo pipefail

REWRITE_MAVEN_PLUGIN_VERSION=6.39.0
RECIPE=be.appify.prefab.rewrite.UpgradePrefab

fail() {
    echo "Error: $*" >&2
    exit 1
}

root=$(cd "$(dirname "$0")/.." && pwd)
cd "$root"

previous=${1:-$(git tag --list '[0-9]*.[0-9]*.[0-9]*' --sort=-v:refname | head -n 1)}
[[ -n "$previous" ]] || fail "No release tag found; fetch the tags first (git fetch --tags)."
git rev-parse --verify --quiet "refs/tags/$previous" >/dev/null || fail "Unknown release tag $previous."

current=$(mvn --batch-mode --no-transfer-progress help:evaluate -Dexpression=project.version -q -DforceStdout)
[[ "$current" != "$previous" ]] || fail "The version under development equals the previous release $previous."

work=$(mktemp -d)
trap 'rm -rf -- "$work"' EXIT

example=examples/showcase
if ! git cat-file -e "$previous:$example/pom.xml" 2>/dev/null; then
    echo "Skipped: release $previous does not contain $example, so there is nothing to upgrade yet."
    exit 0
fi

echo "Installing the recipes and the Prefab modules of $current."
mvn --batch-mode --no-transfer-progress install -DskipTests -Dgpg.skip=true -pl rewrite,examples/showcase -am

echo "Checking out $example as released in $previous."
git archive "$previous" "$example" | tar -x -C "$work"
app="$work/$example"
# The release inherits from the reactor root; a real application inherits from the published parent.
sed -i '/<relativePath>/d' "$app/pom.xml"
grep -q "<version>$previous</version>" "$app/pom.xml" || fail "$example of $previous is not a release of $previous."

# Maven output of the recipe run is not part of the application; keep it out of the idempotence check.
printf 'target/\n' > "$work/.gitignore"
git -C "$work" init --quiet
git -C "$work" add --all
git -C "$work" -c user.name=verify -c user.email=verify@localhost commit --quiet --message "$example $previous"

echo "Running $RECIPE on it."
upgrade() {
    mvn --batch-mode --no-transfer-progress -f "$app/pom.xml" \
        "org.openrewrite.maven:rewrite-maven-plugin:$REWRITE_MAVEN_PLUGIN_VERSION:run" \
        "-Drewrite.recipeArtifactCoordinates=be.appify.prefab:prefab-rewrite:$current" \
        "-Drewrite.activeRecipes=$RECIPE"
}
upgrade
git -C "$work" diff --stat
grep -q "<version>$current</version>" "$app/pom.xml" || fail "The recipe did not upgrade $example to $current."
if grep -q "<version>$previous</version>" "$app/pom.xml"; then
    fail "The recipe left a reference to $previous in the pom of $example."
fi

# Clean first: the recipe run compiled against the previous release, and its generated types must not leak in.
# The release was compiled without the warning guard of the parent (failOnWarning); processor diagnostics about its
# sources, such as column length hints, are advice for the application and not a failure of the upgrade.
echo "Compiling the upgraded $example against $current."
mvn --batch-mode --no-transfer-progress -f "$app/pom.xml" -Dgpg.skip=true -Dmaven.compiler.failOnWarning=false \
    clean test-compile

echo "Running the recipe again; an upgraded application must not change."
git -C "$work" add --all
git -C "$work" -c user.name=verify -c user.email=verify@localhost commit --quiet --message "Upgraded to $current"
upgrade
[[ -z "$(git -C "$work" status --porcelain --untracked-files=no)" ]] \
    || fail "The recipe is not idempotent: it changed the already upgraded $example."

echo "$example of $previous upgrades to $current and compiles."
