#!/usr/bin/env bash
set -euo pipefail

root=$(cd "$(dirname "$0")/.." && pwd)
work="$root/.release-flow-test-$$"
mkdir "$work"
trap 'rm -rf -- "$work"' EXIT
export work
mktemp() {
    : > "$work/release-notes"
    printf '%s\n' "$work/release-notes"
}
export -f mktemp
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
    status) [[ "${DIRTY_TREE:-false}" != true ]] || echo " M pom.xml" ;;
    checkout) ;;
    fetch) cat "$REMOTE_HEAD_FILE" > "$TRACKING_HEAD_FILE" ;;
    add) ;;
    commit)
        sequence=$(($(cat "$COMMIT_SEQUENCE_FILE") + 1))
        printf '%s\n' "$sequence" > "$COMMIT_SEQUENCE_FILE"
        printf 'commit-%s\n' "$sequence" > "$HEAD_FILE"
        ;;
    rev-parse)
        tag=""
        for arg in "$@"; do
            case "$arg" in
                refs/tags/*) tag="${arg#refs/tags/}"; tag="${tag%%^*}" ;;
                *'^{commit}') tag="${arg%%^*}" ;;
            esac
        done
        if [[ -n "$tag" ]]; then
            match=$(awk -F '\t' -v tag="$tag" '$1 == tag { print $2 }' "$LOCAL_TAGS_FILE")
            [[ -n "$match" ]] || exit 1
            echo "$match"
        elif [[ " $* " == *" origin/main "* ]]; then
            cat "$TRACKING_HEAD_FILE"
        else
            cat "$HEAD_FILE"
        fi
        ;;
    ls-remote)
        if [[ "${@: -1}" == refs/heads/main ]]; then
            if [[ "${MOVE_REMOTE_MAIN_ON_LOOKUP:-false}" == true ]]; then
                printf 'advanced-main-sha\n' > "$REMOTE_HEAD_FILE"
            fi
            printf '%s\trefs/heads/main\n' "$(cat "$REMOTE_HEAD_FILE")"
            exit 0
        fi
        tag="${@: -1}"
        tag="${tag#refs/tags/}"
        match=$(awk -F '\t' -v tag="$tag" '$1 == tag { print $2 }' "$REMOTE_TAGS_FILE")
        [[ -n "$match" ]] || exit 0
        printf '%s\trefs/tags/%s\n' "$match" "$tag"
        ;;
    tag)
        if awk -F '\t' -v tag="$2" '$1 == tag { found = 1 } END { exit !found }' "$LOCAL_TAGS_FILE"; then
            exit 1
        fi
        printf '%s\t%s\n' "$2" "$(cat "$HEAD_FILE")" >> "$LOCAL_TAGS_FILE"
        ;;
    push)
        [[ " $* " == *" --dry-run "* ]] && exit 0
        if [[ " $* " == *" main "* && "${FAIL_MAIN_PUSH:-false}" == true ]]; then
            exit 1
        fi
        if [[ " $* " == *" refs/tags/"* && "${FAIL_TAG_PUSH:-false}" == true ]]; then
            exit 1
        fi
        for arg in "$@"; do
            case "$arg" in
                main)
                    cat "$HEAD_FILE" > "$REMOTE_HEAD_FILE"
                    cat "$HEAD_FILE" > "$TRACKING_HEAD_FILE"
                    ;;
                refs/tags/*)
                    tag="${arg#refs/tags/}"
                    commit=$(awk -F '\t' -v tag="$tag" '$1 == tag { print $2 }' "$LOCAL_TAGS_FILE")
                    [[ -n "$commit" ]] || exit 1
                    printf '%s\t%s\n' "$tag" "$commit" >> "$REMOTE_TAGS_FILE"
                    ;;
            esac
        done
        ;;
    diff)
        [[ " $* " != *" --name-only "* ]] || { echo bom/pom.xml; exit 0; }
        exit 1
        ;;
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
    *"clean deploy"*)
        rm -rf target
        # The central-publishing plugin stages the bundle in the first reactor module (the BOM), not the root.
        mkdir -p bom/target/central-publishing
        : > bom/target/central-publishing/central-bundle.zip
        ;;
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
    *"ReleasePublisher verify"*|*"ReleasePublisher upload"*)
        [[ -f "$6" ]] || { echo "NoSuchFileException: $6" >&2; exit 1; }
        ;;&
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

cat > "$work/bin/gpg" <<'EOF'
#!/usr/bin/env bash
echo "gpg $*" >> "$TRACE"
[[ "${FAIL_GPG:-false}" != true ]]
EOF

cat > "$work/bin/python3" <<'EOF'
#!/usr/bin/env bash
echo "python3 $*" >> "$TRACE"
[[ "${FAIL_ARTIFACTS:-false}" != true ]]
EOF

cat > "$work/bin/gh" <<'EOF'
#!/usr/bin/env bash
echo "gh ${*//$'\n'/ }" >> "$TRACE"
if [[ "$1" == api ]]; then
    [[ "${FAIL_CI_LOOKUP:-false}" != true ]] || exit 1
    echo "${CI_CONCLUSION:-success}"
    exit 0
fi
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

chmod +x "$work/bin/git" "$work/bin/mvn" "$work/bin/javac" "$work/bin/java" "$work/bin/gh" "$work/bin/gpg" \
    "$work/bin/python3"
export PATH="$work/bin:$PATH"
export TRACE="$work/trace" VERSION_FILE="$work/version"
export LOCAL_TAGS_FILE="$work/local-tags" REMOTE_TAGS_FILE="$work/remote-tags"
export HEAD_FILE="$work/head" REMOTE_HEAD_FILE="$work/remote-head" TRACKING_HEAD_FILE="$work/tracking-head"
export COMMIT_SEQUENCE_FILE="$work/commit-sequence"
export RELEASES_FILE="$work/releases" NOTES_CAPTURE="$work/notes"
export GITHUB_REPOSITORY=example/prefab
export MAVEN_USERNAME='test-user' MAVEN_PASSWORD='test-password' GH_TOKEN='test-token'
: > "$TRACE"
: > "$LOCAL_TAGS_FILE"
: > "$REMOTE_TAGS_FILE"
: > "$RELEASES_FILE"
printf 'main-sha\n' > "$HEAD_FILE"
printf 'main-sha\n' > "$REMOTE_HEAD_FILE"
printf 'main-sha\n' > "$TRACKING_HEAD_FILE"
printf '0\n' > "$COMMIT_SEQUENCE_FILE"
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
## 0.13.2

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
- Fix a bug.
EOF
: > "$TRACE"
if bash release.sh 0.13.3 0.13.4; then
    echo "Expected a bracketed changelog version to fail" >&2
    exit 1
fi
if [[ -s "$TRACE" ]]; then
    echo "Release started with a bracketed changelog version" >&2
    exit 1
fi

cat > CHANGELOG.md <<'EOF'
## 0.13.3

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
## 0.13.3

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
## 0.13.3 - 2026-12-01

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
main_push=$(grep -n '^git push origin main$' "$TRACE" | head -n 1 | cut -d: -f1)
tag_push=$(grep -n '^git push origin refs/tags/0.13.3$' "$TRACE" | cut -d: -f1)
upload=$(grep -n 'ReleasePublisher upload' "$TRACE" | cut -d: -f1)
next_version=$(grep -n 'versions:set .* -DnewVersion=0.13.4-SNAPSHOT' "$TRACE" | tail -n 1 | cut -d: -f1)
publication_commit=$(grep -n '^git commit -m Record Maven Central publication' "$TRACE" | cut -d: -f1)
github_release=$(grep -n '^gh release create 0.13.3' "$TRACE" | cut -d: -f1)
if ! (( verify < release_commit && release_commit < tag && release_commit < main_push \
        && tag < tag_push && main_push < tag_push && tag_push < upload \
        && upload < next_version && next_version < publication_commit && publication_commit < github_release )); then
    echo "Release did not verify, publish, record, and create the GitHub Release in order" >&2
    cat "$TRACE" >&2
    exit 1
fi
grep -Eq '^gh api -X GET repos/example/prefab/commits/main-sha/check-runs -f check_name=build ' "$TRACE"
grep -Eq '^mvn .*clean deploy .*-DskipTests' "$TRACE" || {
    echo "A commit with a successful CI build check still ran its tests" >&2
    exit 1
}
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
tag_commit=$(awk -F '\t' '$1 == "0.13.3" { print $2 }' "$REMOTE_TAGS_FILE")
grep -Fxq $'0.13.3\t'"$tag_commit"$'\t01234567-89ab-cdef-0123-456789abcdef' \
    release/central-publications.tsv

: > "$TRACE"
export FAIL_GH_CREATE=false
bash release.sh 0.13.3 0.13.4
if grep -Eq 'ReleasePublisher upload|^git (tag|push origin refs/tags/)' "$TRACE"; then
    echo "Release rerun republished or retagged an already published version" >&2
    exit 1
fi
grep -q '^gh release create 0.13.3 ' "$TRACE"

: > "$TRACE"
bash release.sh 0.13.3 0.13.4
if grep -Eq 'ReleasePublisher upload|^git (tag|push origin refs/tags/)|^gh release create' "$TRACE"; then
    echo "Existing GitHub Release rerun was not idempotent" >&2
    exit 1
fi

: > "$TRACE"
cat >> CHANGELOG.md <<'EOF'

## 0.13.4-rc.1

### Breaking Changes
- None.

### New Features
- Add prerelease fixture.

### Bug Fixes
- None.

## 0.13.5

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
if grep -Eq 'ReleasePublisher upload|^git (tag|push origin refs/tags/)' "$TRACE"; then
    echo "Unconfirmed rerun uploaded or retagged artifacts" >&2
    exit 1
fi

: > "$TRACE"
export FAIL_UPLOAD=false CONFIRM_STATE=PUBLISHED
rm -f target/release-tools/ReleasePublisher.class
bash release.sh 0.13.5 0.13.6 01234567-89ab-cdef-0123-456789abcdef
grep -q 'ReleasePublisher confirm' "$TRACE"
grep -q '^gh release create 0.13.5 ' "$TRACE"
if grep -Eq 'ReleasePublisher upload|^git (tag|push origin refs/tags/)' "$TRACE"; then
    echo "Confirmed Central recovery reuploaded or retagged artifacts" >&2
    exit 1
fi

cat >> CHANGELOG.md <<'EOF'

## 0.13.7

### Breaking Changes
- None.

### New Features
- Test a rejected main push.

### Bug Fixes
- None.

## 0.13.8

### Breaking Changes
- None.

### New Features
- Test a rejected tag push.

### Bug Fixes
- None.

## 0.13.9

### Breaking Changes
- None.

### New Features
- Test an explicitly retried upload.

### Bug Fixes
- None.

## 0.13.10

### Breaking Changes
- None.

### New Features
- Test a stale local-only tag.

### Bug Fixes
- None.
EOF

reset_push_fixture() {
    : > "$TRACE"
    : > "$LOCAL_TAGS_FILE"
    : > "$REMOTE_TAGS_FILE"
    printf 'main-sha\n' > "$HEAD_FILE"
    printf 'main-sha\n' > "$REMOTE_HEAD_FILE"
    printf 'main-sha\n' > "$TRACKING_HEAD_FILE"
    printf '0\n' > "$COMMIT_SEQUENCE_FILE"
    printf '%s-SNAPSHOT\n' "$1" > "$VERSION_FILE"
    printf '<version>%s-SNAPSHOT</version>\n' "$1" > bom/pom.xml
}

reset_push_fixture 0.13.7
export FAIL_MAIN_PUSH=true FAIL_TAG_PUSH=false
if bash release.sh 0.13.7 0.13.8; then
    echo "Expected the main push to fail" >&2
    exit 1
fi
grep -q '^git push origin main$' "$TRACE"
if grep -Eq '^git push origin refs/tags/|ReleasePublisher upload|^gh release create' "$TRACE" \
        || [[ -s "$REMOTE_TAGS_FILE" ]] || [[ "$(cat "$REMOTE_HEAD_FILE")" != main-sha ]]; then
    echo "Rejected main push changed remote refs or published the release" >&2
    exit 1
fi

reset_push_fixture 0.13.7
export FAIL_MAIN_PUSH=false MOVE_REMOTE_MAIN_ON_LOOKUP=true
if bash release.sh 0.13.7 0.13.8; then
    echo "Expected a remote main advance during staging to stop tagging" >&2
    exit 1
fi
grep -q '^git ls-remote origin refs/heads/main$' "$TRACE"
[[ "$(cat "$REMOTE_HEAD_FILE")" == advanced-main-sha ]]
if grep -Eq '^git (tag|push origin refs/tags/)|ReleasePublisher upload|^gh release create' "$TRACE" \
        || [[ -s "$LOCAL_TAGS_FILE" || -s "$REMOTE_TAGS_FILE" ]]; then
    echo "A moved remote main was tagged or published" >&2
    exit 1
fi
export MOVE_REMOTE_MAIN_ON_LOOKUP=false

reset_push_fixture 0.13.8
export FAIL_MAIN_PUSH=false FAIL_TAG_PUSH=true
if bash release.sh 0.13.8 0.13.9; then
    echo "Expected the tag push to fail" >&2
    exit 1
fi
grep -q '^git push origin main$' "$TRACE"
grep -q '^git push origin refs/tags/0.13.8$' "$TRACE"
release_head=$(cat "$HEAD_FILE")
[[ "$release_head" != main-sha && "$(cat "$REMOTE_HEAD_FILE")" == "$release_head" ]]
grep -Fxq $'0.13.8\t'"$release_head" "$LOCAL_TAGS_FILE"
if [[ -s "$REMOTE_TAGS_FILE" ]] || grep -Eq 'ReleasePublisher upload|^gh release create' "$TRACE"; then
    echo "Rejected tag push created a remote tag or published the release" >&2
    exit 1
fi
[[ "$(cat "$VERSION_FILE")" == 0.13.8 ]]

: > "$TRACE"
export FAIL_TAG_PUSH=false
bash release.sh 0.13.8 0.13.9
verify=$(grep -n 'ReleasePublisher verify' "$TRACE" | cut -d: -f1)
build=$(grep -n 'clean deploy' "$TRACE" | cut -d: -f1)
tag_push=$(grep -n '^git push origin refs/tags/0.13.8$' "$TRACE" | cut -d: -f1)
upload=$(grep -n 'ReleasePublisher upload' "$TRACE" | cut -d: -f1)
if ! (( build < verify && verify < tag_push && tag_push < upload )); then
    echo "Tag-push recovery did not rebuild and verify before pushing and uploading" >&2
    exit 1
fi
if grep -Eq '^git commit -m Release version|^git tag 0.13.8$' "$TRACE"; then
    echo "Tag-push recovery created another release commit or tag" >&2
    exit 1
fi
grep -Fxq $'0.13.8\t'"$release_head" "$REMOTE_TAGS_FILE"
grep -Fxq $'0.13.8\t'"$release_head"$'\t01234567-89ab-cdef-0123-456789abcdef' \
    release/central-publications.tsv

reset_push_fixture 0.13.10
printf 'release-head\n' > "$HEAD_FILE"
printf 'release-head\n' > "$REMOTE_HEAD_FILE"
printf '0.13.10\n' > "$VERSION_FILE"
printf '<version>0.13.10</version>\n' > bom/pom.xml
printf '0.13.10\tother-commit\n' > "$LOCAL_TAGS_FILE"
if bash release.sh 0.13.10 0.13.11; then
    echo "Expected a local-only tag pointing away from main to fail" >&2
    exit 1
fi
if grep -Eq '^git (tag|push)|ReleasePublisher upload|^gh release create' "$TRACE" \
        || [[ -s "$REMOTE_TAGS_FILE" ]]; then
    echo "A stale local-only tag was pushed, recreated, or published" >&2
    exit 1
fi

reset_push_fixture 0.13.9
printf 'release-head\n' > "$HEAD_FILE"
printf 'release-head\n' > "$REMOTE_HEAD_FILE"
printf '0.13.9\n' > "$VERSION_FILE"
printf '<version>0.13.9</version>\n' > bom/pom.xml
printf '0.13.9\trelease-head\n' > "$LOCAL_TAGS_FILE"
printf '0.13.9\trelease-head\n' > "$REMOTE_TAGS_FILE"

if bash release.sh 0.13.9 0.13.10; then
    echo "Expected an unpublished tag without explicit recovery to fail" >&2
    exit 1
fi
if grep -Eq 'ReleasePublisher upload|^git (tag|push origin refs/tags/)' "$TRACE"; then
    echo "An ambiguous unpublished tag was uploaded or retagged" >&2
    exit 1
fi

: > "$TRACE"
if bash release.sh 0.13.9 0.13.10 01234567-89ab-cdef-0123-456789abcdef --retry-unpublished; then
    echo "Expected deployment ID and retry-unpublished together to fail" >&2
    exit 1
fi
if grep -Eq 'ReleasePublisher (upload|confirm)|^git (tag|push)' "$TRACE"; then
    echo "Conflicting recovery options changed refs or published artifacts" >&2
    exit 1
fi

: > "$TRACE"
printf 'later-main-head\n' > "$HEAD_FILE"
printf 'later-main-head\n' > "$REMOTE_HEAD_FILE"
if bash release.sh 0.13.9 0.13.10 "" --retry-unpublished; then
    echo "Expected retry-unpublished to reject a tag behind main" >&2
    exit 1
fi
if grep -Eq 'ReleasePublisher upload|^git (tag|push)' "$TRACE"; then
    echo "A non-HEAD tag was uploaded or changed refs" >&2
    exit 1
fi

: > "$TRACE"
printf 'release-head\n' > "$HEAD_FILE"
printf 'release-head\n' > "$REMOTE_HEAD_FILE"
bash release.sh 0.13.9 0.13.10 "" --retry-unpublished
build=$(grep -n 'clean deploy' "$TRACE" | cut -d: -f1)
verify=$(grep -n 'ReleasePublisher verify' "$TRACE" | cut -d: -f1)
upload=$(grep -n 'ReleasePublisher upload' "$TRACE" | cut -d: -f1)
if ! (( build < verify && verify < upload )); then
    echo "Explicit retry did not rebuild and verify before upload" >&2
    exit 1
fi
if grep -Eq 'ReleasePublisher confirm|^git tag |^git push origin refs/tags/|^git commit -m Release version' "$TRACE"; then
    echo "Explicit retry confirmed a deployment or created a release commit or tag" >&2
    exit 1
fi
grep -Fxq $'0.13.9\trelease-head\t01234567-89ab-cdef-0123-456789abcdef' \
    release/central-publications.tsv
for version in 0.13.11 0.13.12 0.13.13 0.13.14; do
    printf '\n## %s\n\n### Breaking Changes\n- None.\n\n### New Features\n- Test the CI gate.\n\n### Bug Fixes\n- None.\n' \
        "$version" >> CHANGELOG.md
done
export FAIL_MAIN_PUSH=false FAIL_TAG_PUSH=false FAIL_UPLOAD=false FAIL_GH_CREATE=false FAIL_VERIFY=false
export MOVE_REMOTE_MAIN_ON_LOOKUP=false STALE_BOM=false

# Only a commit with a successful CI build check skips the tests; every other state, and a failed lookup, runs them.
release_deploy_line() {
    grep -E '^mvn .*clean deploy' "$TRACE"
}
reset_push_fixture 0.13.11
CI_CONCLUSION=success bash release.sh 0.13.11 0.13.12
[[ "$(release_deploy_line)" == *' -DskipTests'* ]] || { echo "Green CI did not skip the tests" >&2; exit 1; }

for conclusion in failure in_progress none; do
    reset_push_fixture 0.13.12
    rm -f -- "$work/gate-output"
    CI_CONCLUSION=$conclusion bash release.sh 0.13.12 0.13.13 >"$work/gate-output" 2>&1
    if [[ "$(release_deploy_line)" == *' -DskipTests'* ]]; then
        echo "A CI build check in state $conclusion skipped the tests" >&2
        exit 1
    fi
    grep -Fq "running the test suite before releasing" "$work/gate-output"
    # The next iteration releases the same version again: forget the first publication.
    sed -i '/^0\.13\.12\t/d' release/central-publications.tsv
    sed -i '/^0\.13\.12$/d' "$RELEASES_FILE"
done

reset_push_fixture 0.13.12
FAIL_CI_LOOKUP=true bash release.sh 0.13.12 0.13.13
if [[ "$(release_deploy_line)" == *' -DskipTests'* ]]; then
    echo "An unreadable CI build check skipped the tests" >&2
    exit 1
fi

reset_push_fixture 0.13.13
CI_CONCLUSION=success bash release.sh --run-tests 0.13.13 0.13.14
if [[ "$(release_deploy_line)" == *' -DskipTests'* ]] || grep -q '^gh api' "$TRACE"; then
    echo "--run-tests did not force the full test run" >&2
    exit 1
fi

# A dry run builds and verifies the bundle without credentials, without pushing and with the versions restored.
dry_run() {
    env -u MAVEN_USERNAME -u MAVEN_PASSWORD -u GH_TOKEN bash release.sh --dry-run "$@"
}
reset_push_fixture 0.13.14
dry_run --skip-changelog
grep -q 'versions:set .* -DnewVersion=0.13.14 ' "$TRACE" || {
    echo "The dry run did not default to the current version without -SNAPSHOT" >&2
    exit 1
}
[[ "$(release_deploy_line)" == *' -DskipTests'* ]] || { echo "The dry run ran the tests" >&2; exit 1; }
if grep -Eq '^gh |^git (commit|tag|push|fetch)|ReleasePublisher upload' "$TRACE"; then
    echo "The dry run pushed, tagged, uploaded or called GitHub" >&2
    exit 1
fi
grep -q '^gpg --batch .*--quick-generate-key' "$TRACE"
build=$(grep -n 'clean deploy' "$TRACE" | cut -d: -f1)
verify=$(grep -n 'ReleasePublisher verify' "$TRACE" | cut -d: -f1)
artifacts=$(grep -n '^python3 .github/scripts/check_release_artifacts.py' "$TRACE" | cut -d: -f1)
restore=$(grep -n '^git checkout --quiet -- bom/pom.xml$' "$TRACE" | cut -d: -f1)
if ! (( build < verify && verify < artifacts && artifacts < restore )); then
    echo "The dry run did not build, verify, check the artifacts and restore the working tree in order" >&2
    exit 1
fi

reset_push_fixture 0.13.14
dry_run 0.13.14 0.13.15
CI_CONCLUSION=failure dry_run --run-tests --skip-changelog 0.13.14 0.13.15
[[ "$(release_deploy_line | tail -n 1)" != *' -DskipTests'* ]] || { echo "--run-tests was ignored by the dry run" >&2; exit 1; }

: > "$TRACE"
if dry_run 0.13.15 0.13.16; then
    echo "Expected a dry run without a changelog entry to fail" >&2
    exit 1
fi
if [[ -s "$TRACE" ]]; then
    echo "A dry run started despite a missing changelog entry" >&2
    exit 1
fi

for failure in FAIL_VERIFY FAIL_ARTIFACTS FAIL_GPG; do
    reset_push_fixture 0.13.14
    if env "$failure=true" env -u MAVEN_USERNAME -u MAVEN_PASSWORD -u GH_TOKEN \
            bash release.sh --dry-run --skip-changelog 0.13.14 0.13.15; then
        echo "Expected the dry run to fail with $failure" >&2
        exit 1
    fi
    if grep -Eq '^git (commit|tag|push)|ReleasePublisher upload|^gh ' "$TRACE"; then
        echo "A dry run that failed with $failure changed refs or published" >&2
        exit 1
    fi
    if [[ "$failure" != FAIL_GPG ]]; then grep -q '^git checkout --quiet -- bom/pom.xml$' "$TRACE"; fi
done

reset_push_fixture 0.13.14
if env DIRTY_TREE=true env -u MAVEN_USERNAME -u MAVEN_PASSWORD -u GH_TOKEN \
        bash release.sh --dry-run --skip-changelog 0.13.14 0.13.15; then
    echo "Expected a dry run on a dirty working tree to fail" >&2
    exit 1
fi
if grep -Eq 'clean deploy|versions:set|^git checkout' "$TRACE"; then
    echo "A dry run changed a dirty working tree" >&2
    exit 1
fi

if bash release.sh --skip-changelog 0.13.14 0.13.15; then
    echo "Expected --skip-changelog without --dry-run to fail" >&2
    exit 1
fi
if dry_run --skip-changelog 0.13.14 0.13.15 "" --retry-unpublished; then
    echo "Expected a dry run with recovery options to fail" >&2
    exit 1
fi
echo "Release flow tests passed"
