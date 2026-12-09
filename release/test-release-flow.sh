#!/usr/bin/env bash
set -euo pipefail

root=$(cd "$(dirname "$0")/.." && pwd)
work=$(mktemp -d)
trap 'rm -rf -- "$work"' EXIT
mkdir -p "$work/bin" "$work/release"
cp "$root/release.sh" "$work/release.sh"
cp "$root/release/central-artifacts.txt" "$work/release/central-artifacts.txt"
cp "$root/release/central-publications.tsv" "$work/release/central-publications.tsv"
mkdir -p "$work/bom" "$work/benchmark/template" "$work/backlog/prototypes/example"
printf '<version>0.0.1-SNAPSHOT</version>\n' > "$work/benchmark/template/pom.xml"
printf '<version>0.0.1-SNAPSHOT</version>\n' > "$work/backlog/prototypes/example/pom.xml"
git init -q "$work"
git -C "$work" add -f benchmark/template/pom.xml backlog/prototypes/example/pom.xml
printf '<version>0.13.3-SNAPSHOT</version>\n' > "$work/bom/pom.xml"
git -C "$work" add -f bom/pom.xml
export REAL_GIT
REAL_GIT=$(command -v git)
mkdir -p "$work/rewrite/src/main/java/be/appify/prefab/rewrite" "$work/rewrite/src/main/resources/META-INF/rewrite"
: > "$work/rewrite/src/main/java/be/appify/prefab/rewrite/MigrateThing.java"
printf 'name: be.appify.prefab.rewrite.UpgradePrefab\n' > "$work/rewrite/src/main/resources/META-INF/rewrite/prefab.yml"

cat > "$work/bin/git" <<'EOF'
#!/usr/bin/env bash
echo "git $*" >> "$TRACE"
case "$1" in
    grep) exec "$REAL_GIT" "$@" ;;
    branch) echo main ;;
    status) ;;
    fetch|add|commit) ;;
    rev-parse)
        tag=""
        for arg in "$@"; do
            case "$arg" in
                refs/tags/*) tag="${arg#refs/tags/}" ;;
                *'^{commit}') tag="${arg%%^*}" ;;
            esac
        done
        if [[ -n "$tag" ]]; then
            match=$(awk -F '\t' -v tag="$tag" '$1 == tag { print $2 }' "$LOCAL_TAGS_FILE")
            [[ -n "$match" ]] || exit 1
            echo "$match"
        else
            echo main-sha
        fi
        ;;
    ls-remote)
        tag="${@: -1}"
        tag="${tag#refs/tags/}"
        match=$(awk -F '\t' -v tag="$tag" '$1 == tag { print $2 }' "$REMOTE_TAGS_FILE")
        [[ -n "$match" ]] || exit 1
        printf '%s\trefs/tags/%s\n' "$match" "$tag"
        ;;
    tag)
        printf '%s\ttag-commit-%s\n' "$2" "$2" >> "$LOCAL_TAGS_FILE"
        ;;
    push)
        [[ " $* " == *" --dry-run "* ]] && exit 0
        for arg in "$@"; do
            case "$arg" in
                refs/tags/*)
                    tag="${arg#refs/tags/}"
                    printf '%s\ttag-commit-%s\n' "$tag" "$tag" >> "$REMOTE_TAGS_FILE"
                    ;;
            esac
        done
        ;;
    diff) exit 1 ;;
    cat-file)
        [[ -f CHANGELOG.md ]]
        ;;
    show)
        case "$2" in
            *:CHANGELOG.md) cat CHANGELOG.md ;;
            *:release/central-artifacts.txt) cat release/central-artifacts.txt ;;
        esac
        ;;
    describe) exit 1 ;;
    log) echo "- Add release flow fixture" ;;
esac
EOF

cat > "$work/bin/mvn" <<'EOF'
#!/usr/bin/env bash
echo "mvn $*" >> "$TRACE"
case "$*" in
    *help:evaluate*) cat "$VERSION_FILE" ;;
    *versions:set\ *)
        [[ " $* " == *" -DgroupId=be.appify.prefab -DartifactId=* "* ]] || exit 1
        for arg in "$@"; do
            case "$arg" in
                -DnewVersion=*)
                    printf '%s\n' "${arg#*=}" > "$VERSION_FILE"
                    if [[ "${STALE_BOM:-false}" != true ]]; then
                        printf '<version>%s</version>\n' "${arg#*=}" > bom/pom.xml
                    fi
                    ;;
            esac
        done
        ;;
    *"clean deploy"*) rm -rf target ;;
esac
EOF

cat > "$work/bin/javac" <<'EOF'
#!/usr/bin/env bash
echo "javac $*" >> "$TRACE"
touch "$2/ReleasePublisher.class"
EOF

cat > "$work/bin/java" <<'EOF'
#!/usr/bin/env bash
echo "java $*" >> "$TRACE"
[[ -f "$2/ReleasePublisher.class" ]] || exit 1
case "$*" in
    *"ReleasePublisher verify"*)
        if [[ "${FAIL_VERIFY:-false}" == true ]]; then exit 1; fi
        ;;
    *"ReleasePublisher upload"*)
        echo "Central deployment ID: 01234567-89ab-cdef-0123-456789abcdef"
        if [[ "${FAIL_UPLOAD:-false}" == true ]]; then exit 1; fi
        echo "Central deployment 01234567-89ab-cdef-0123-456789abcdef: PUBLISHED"
        ;;
    *"ReleasePublisher confirm"*)
        [[ "${CONFIRM_STATE:-PUBLISHED}" == PUBLISHED ]] || exit 1
        echo "Central deployment 01234567-89ab-cdef-0123-456789abcdef: PUBLISHED"
        ;;
esac
EOF

cat > "$work/bin/gh" <<'EOF'
#!/usr/bin/env bash
echo "gh $*" >> "$TRACE"
if [[ "$1 $2" == "release view" ]]; then
    release="$3"
    if grep -Fxq "$release" "$RELEASES_FILE"; then
        echo "$release"
        exit 0
    fi
    exit 1
fi
if [[ "$1 $2" == "release create" ]]; then
    release="$3"
    notes_file=""
    while (($#)); do
        if [[ "$1" == "--notes-file" ]]; then
            notes_file="$2"
            break
        fi
        shift
    done
    [[ -z "$notes_file" ]] || cp "$notes_file" "$NOTES_CAPTURE"
    if [[ "${FAIL_GH_CREATE:-false}" == true ]]; then exit 1; fi
    echo "$release" >> "$RELEASES_FILE"
fi
EOF

chmod +x "$work/bin/git" "$work/bin/mvn" "$work/bin/javac" "$work/bin/java" "$work/bin/gh"
export PATH="$work/bin:$PATH"
export TRACE="$work/trace" VERSION_FILE="$work/version"
export LOCAL_TAGS_FILE="$work/local-tags" REMOTE_TAGS_FILE="$work/remote-tags"
export RELEASES_FILE="$work/releases" NOTES_CAPTURE="$work/notes"
export MAVEN_USERNAME='test-user' MAVEN_PASSWORD='test-password' GH_TOKEN='test-token'
: > "$TRACE"
: > "$LOCAL_TAGS_FILE"
: > "$REMOTE_TAGS_FILE"
: > "$RELEASES_FILE"
printf '0.13.3-SNAPSHOT\n' > "$VERSION_FILE"
cd "$work"

export MAVEN_PASSWORD=''
if bash release.sh 0.13.3 0.13.4; then
    echo "Expected missing Central credentials to fail" >&2
    exit 1
fi
if [[ -s "$TRACE" ]]; then
    echo "Release started despite missing Central credentials" >&2
    exit 1
fi

export MAVEN_PASSWORD='test-password'
if bash release.sh 01.13.3 0.13.4; then
    echo "Expected a non-semantic release version to fail" >&2
    exit 1
fi
if [[ -s "$TRACE" ]]; then
    echo "Release started with an invalid version" >&2
    exit 1
fi
if bash release.sh 0.13.3 0.13.4; then
    echo "Expected a missing changelog entry to fail" >&2
    exit 1
fi
if [[ -s "$TRACE" ]]; then
    echo "Release started despite a missing changelog entry" >&2
    exit 1
fi

cat > CHANGELOG.md <<'EOF'
## [0.13.2]

### Breaking Changes
- None.

### New Features
- Add a feature.

### Bug Fixes
- Fix a bug.
EOF
if bash release.sh 0.13.3 0.13.4; then
    echo "Expected a changelog entry for a different version to fail" >&2
    exit 1
fi
if [[ -s "$TRACE" ]]; then
    echo "Release started despite a changelog entry for a different version" >&2
    exit 1
fi

cat > CHANGELOG.md <<'EOF'
## [0.13.3]

### Breaking Changes
- None.

### New Features
- Add a feature.

### Bug Fixes
EOF
if bash release.sh 0.13.3 0.13.4; then
    echo "Expected an empty changelog category to fail" >&2
    exit 1
fi
if [[ -s "$TRACE" ]]; then
    echo "Release started despite an empty changelog category" >&2
    exit 1
fi

for entry in \
    "- Rename the thing." \
    "- Rename the thing. Recipe: \`be.appify.prefab.rewrite.DoesNotExist\`" \
    "- Rename the thing. Not automated:"; do
    cat > CHANGELOG.md <<EOF
## [0.13.3]

### Breaking Changes
$entry

### New Features
- Add a feature.

### Bug Fixes
- Fix a bug.
EOF
    : > "$TRACE"
    if bash release.sh 0.13.3 0.13.4; then
        echo "Expected a breaking change without a valid recipe or reason to fail: $entry" >&2
        exit 1
    fi
    if [[ -s "$TRACE" ]]; then
        echo "Release started despite a breaking change without a valid recipe or reason: $entry" >&2
        exit 1
    fi
done

cat > CHANGELOG.md <<'EOF'
## [0.13.3] - 2026-12-01

### Breaking Changes
- Rename the thing. Recipe: `be.appify.prefab.rewrite.MigrateThing`
- Remove the other thing, which has no replacement to migrate to.
  Not automated: nothing in an application refers to it.

### Deprecations
- Deprecate the old thing. Recipe: `be.appify.prefab.rewrite.UpgradePrefab`

### New Features
- Add the release notes fixture.

### Bug Fixes
- None.
EOF

export STALE_BOM=true
if bash release.sh 0.13.3 0.13.4 >"$work/snapshot-error" 2>&1; then
    echo "Expected the stale BOM snapshot to fail" >&2
    exit 1
fi
grep -Fq 'bom/pom.xml:1:' "$work/snapshot-error"
if grep -Eq 'clean deploy|ReleasePublisher upload|^git (commit|tag|push)' "$TRACE"; then
    echo "Release staged or published with a stale BOM" >&2
    exit 1
fi

: > "$TRACE"
printf '0.13.3-SNAPSHOT\n' > "$VERSION_FILE"
export STALE_BOM=false FAIL_VERIFY=true
if bash release.sh 0.13.3 0.13.4; then
    echo "Expected a failed bundle verification" >&2
    exit 1
fi
if grep -Eq '^git (commit|tag|push)|ReleasePublisher upload|gh release create' "$TRACE"; then
    echo "Release refs, publication, or GitHub Release occurred after verification failed" >&2
    exit 1
fi

: > "$TRACE"
printf '0.13.3-SNAPSHOT\n' > "$VERSION_FILE"
export FAIL_VERIFY=false FAIL_GH_CREATE=true
if bash release.sh 0.13.3 0.13.4; then
    echo "Expected the simulated GitHub Release creation to fail" >&2
    exit 1
fi
verify=$(grep -n 'ReleasePublisher verify' "$TRACE" | cut -d: -f1)
release_commit=$(grep -n '^git commit -m Release version' "$TRACE" | cut -d: -f1)
tag=$(grep -n '^git tag 0.13.3$' "$TRACE" | cut -d: -f1)
tag_push=$(grep -n '^git push origin main refs/tags/0.13.3$' "$TRACE" | cut -d: -f1)
upload=$(grep -n 'ReleasePublisher upload' "$TRACE" | cut -d: -f1)
next_version=$(grep -n 'versions:set .* -DnewVersion=0.13.4-SNAPSHOT' "$TRACE" | tail -n 1 | cut -d: -f1)
publication_commit=$(grep -n '^git commit -m Record Maven Central publication' "$TRACE" | cut -d: -f1)
github_release=$(grep -n '^gh release create 0.13.3' "$TRACE" | cut -d: -f1)
if ! (( verify < release_commit && release_commit < tag && tag < tag_push && tag_push < upload \
        && upload < next_version && next_version < publication_commit && publication_commit < github_release )); then
    echo "Release did not verify, publish, record, and create the GitHub Release in order" >&2
    cat "$TRACE" >&2
    exit 1
fi
grep -Fq 'Add the release notes fixture.' "$NOTES_CAPTURE"
grep -Fq '`be.appify.prefab:prefab-core:0.13.3`' "$NOTES_CAPTURE"
if ! grep -Fq '`be.appify.prefab:prefab-streams-engine:0.13.3` (classifier: `tests`)' "$NOTES_CAPTURE"; then
    cat "$NOTES_CAPTURE" >&2
    exit 1
fi
grep -Fq 'backlog/docs/developer-guide.md' "$NOTES_CAPTURE"
if grep -Fq -- '--prerelease' "$TRACE"; then
    echo "A stable release was marked as a prerelease" >&2
    exit 1
fi
grep -q '^gh release create 0.13.3 .*--latest$' "$TRACE"
grep -Fq $'0.13.3\ttag-commit-0.13.3\t01234567-89ab-cdef-0123-456789abcdef' \
    release/central-publications.tsv

: > "$TRACE"
export FAIL_GH_CREATE=false
bash release.sh 0.13.3 0.13.4
if grep -Eq 'ReleasePublisher upload|^git (tag|push origin main refs/tags/)' "$TRACE"; then
    echo "Release rerun republished or retagged an already published version" >&2
    exit 1
fi
grep -q '^gh release create 0.13.3 ' "$TRACE"

: > "$TRACE"
bash release.sh 0.13.3 0.13.4
if grep -Eq 'ReleasePublisher upload|^git (tag|push origin main refs/tags/)|^gh release create' "$TRACE"; then
    echo "Existing GitHub Release rerun was not idempotent" >&2
    exit 1
fi

: > "$TRACE"
cat >> CHANGELOG.md <<'EOF'

## [0.13.4-rc.1]

### Breaking Changes
- None.

### New Features
- Add prerelease fixture.

### Bug Fixes
- None.

## [0.13.5]

### Breaking Changes
- None.

### New Features
- Add recovery fixture.

### Bug Fixes
- None.
EOF
bash release.sh 0.13.4-rc.1 0.13.5
prerelease_line=$(grep '^gh release create 0.13.4-rc.1 ' "$TRACE")
[[ "$prerelease_line" == *"--prerelease"* ]] || {
    echo "Semantic-version prerelease was not explicitly marked as a GitHub prerelease" >&2
    exit 1
}

: > "$TRACE"
printf '0.13.5-SNAPSHOT\n' > "$VERSION_FILE"
export FAIL_UPLOAD=true FAIL_GH_CREATE=false
if bash release.sh 0.13.5 0.13.6; then
    echo "Expected a failed Central publication" >&2
    exit 1
fi
if grep -q '^gh release create 0.13.5 ' "$TRACE" \
        || grep -q $'^0.13.5\t' release/central-publications.tsv; then
    echo "A failed Central publication produced a recorded or public release" >&2
    exit 1
fi

: > "$TRACE"
if bash release.sh 0.13.5 0.13.6 2>"$work/recovery-error"; then
    echo "Expected an unconfirmed pushed tag to require explicit recovery" >&2
    exit 1
fi
grep -Fq 'rerun with its PUBLISHED deployment ID' "$work/recovery-error"
if grep -Eq 'ReleasePublisher upload|^git (tag|push origin main refs/tags/)' "$TRACE"; then
    echo "Unconfirmed rerun uploaded or retagged artifacts" >&2
    exit 1
fi

: > "$TRACE"
export FAIL_UPLOAD=false CONFIRM_STATE=PUBLISHED
rm -f target/release-tools/ReleasePublisher.class
bash release.sh 0.13.5 0.13.6 01234567-89ab-cdef-0123-456789abcdef
grep -q 'ReleasePublisher confirm' "$TRACE"
grep -q '^gh release create 0.13.5 ' "$TRACE"
if grep -Eq 'ReleasePublisher upload|^git (tag|push origin main refs/tags/)' "$TRACE"; then
    echo "Confirmed Central recovery reuploaded or retagged artifacts" >&2
    exit 1
fi
echo "Release flow tests passed"
