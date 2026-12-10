#!/usr/bin/env bash
set -euo pipefail

usage() {
    echo "Usage: $0 <release-version> <next-development-version> [confirmed-central-deployment-id] [--retry-unpublished]" >&2
    exit 1
}

fail() {
    echo "Error: $*" >&2
    exit 1
}

validate_version() {
    local label="$1"
    local version="$2"

    [[ "$version" =~ ^(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)(-([0-9A-Za-z-]*[A-Za-z-][0-9A-Za-z-]*|0|[1-9][0-9]*)(\.([0-9A-Za-z-]*[A-Za-z-][0-9A-Za-z-]*|0|[1-9][0-9]*))*)?$ ]] \
        && [[ "$version" != *-SNAPSHOT ]] \
        || fail "$label must use x.y.z format, optionally followed by a semantic-version prerelease suffix."
}

validate_changelog_entry() {
    local version="$1"
    local changelog="CHANGELOG.md"

    [[ -f "$changelog" ]] || fail "$changelog is required before releasing."
    awk -v version="$version" '
        function is_version_header(line) {
            return line == "## " version || index(line, "## " version " - ") == 1
        }
        /^## / {
            if (in_release) exit
            if (is_version_header($0)) {
                in_release = 1
                found = 1
            }
            next
        }
        in_release && /^### / {
            if ($0 == "### Breaking Changes") {
                category = "breaking"
            } else if ($0 == "### New Features") {
                category = "features"
            } else if ($0 == "### Bug Fixes") {
                category = "fixes"
            } else {
                category = ""
            }
            next
        }
        in_release && category != "" && /[^[:space:]]/ {
            entries[category] = 1
        }
        END {
            exit !(found && entries["breaking"] && entries["features"] && entries["fixes"])
        }
    ' "$changelog" || fail "$changelog must contain a $version section with non-empty Breaking Changes, New Features, and Bug Fixes categories (use '- None.' when empty)."
}

# Prints one line per Breaking Changes / Deprecations entry of the release, with continuation lines joined.
upgrade_entries() {
    awk -v version="$1" '
        function flush() {
            if (entry != "") print entry
            entry = ""
        }
        /^## / {
            flush()
            in_release = ($0 == "## " version || index($0, "## " version " - ") == 1)
            category = ""
            next
        }
        in_release && /^### / {
            flush()
            category = ($0 == "### Breaking Changes" || $0 == "### Deprecations") ? "upgrade" : ""
            next
        }
        in_release && category == "upgrade" && /^- / {
            flush()
            entry = $0
            next
        }
        in_release && category == "upgrade" && /^[[:space:]]+[^[:space:]]/ && entry != "" {
            line = $0
            sub(/^[[:space:]]+/, " ", line)
            entry = entry line
            next
        }
        END { flush() }
    ' CHANGELOG.md
}

# Every breaking change and deprecation needs an OpenRewrite recipe in prefab-rewrite or a stated reason why the
# change cannot be automated, so that upgrading stays "run the recipe, then read what is left".
validate_upgrade_recipes() {
    local version="$1"
    local entry recipe

    while IFS= read -r entry; do
        [[ "$entry" == "- None." ]] && continue
        if [[ "$entry" =~ Recipe:\ \`([A-Za-z0-9_.]+)\` ]]; then
            recipe="${BASH_REMATCH[1]}"
            if [[ ! -f "rewrite/src/main/java/${recipe//.//}.java" ]] \
                    && ! grep -qxF "name: $recipe" rewrite/src/main/resources/META-INF/rewrite/*.yml 2>/dev/null; then
                fail "CHANGELOG.md names the recipe $recipe, which prefab-rewrite does not contain: $entry"
            fi
        elif [[ ! "$entry" =~ Not\ automated:\ [^[:space:]] ]]; then
            fail "CHANGELOG.md entries under Breaking Changes and Deprecations must end with 'Recipe: \`<recipe name>\`' (a recipe in prefab-rewrite) or 'Not automated: <reason>': $entry"
        fi
    done < <(upgrade_entries "$version")
}

verify_version_state() {
    local expected_project_version="$1"
    local expected_prefab_version="$2"
    local phase="$3"
    local actual_project_version
    local actual_prefab_version

    actual_project_version=$(mvn --no-transfer-progress help:evaluate -Dexpression=project.version -q -DforceStdout)
    actual_prefab_version=$(mvn --no-transfer-progress help:evaluate -Dexpression=prefab.version -q -DforceStdout)

    [[ "$actual_project_version" == "$expected_project_version" ]] \
        || fail "$phase left project.version at $actual_project_version instead of $expected_project_version."
    [[ "$actual_prefab_version" == "$expected_prefab_version" ]] \
        || fail "$phase left prefab.version at $actual_prefab_version instead of $expected_prefab_version."
}

set_prefab_version() {
    local version="$1"
    mvn --no-transfer-progress versions:set -DgroupId=be.appify.prefab '-DartifactId=*' \
        -DnewVersion="$version" -DgenerateBackupPoms=false
    mvn --no-transfer-progress versions:set-property -Dproperty=prefab.version \
        -DnewVersion="$version" -DgenerateBackupPoms=false
    verify_version_state "$version" "$version" "Setting the Prefab version"
}

publication_record() {
    awk -F '\t' -v version="$1" '$1 == version { print $2 "\t" $3; found = 1 } END { if (!found) exit 1 }' \
        release/central-publications.tsv
}

record_publication() {
    local version="$1"
    local tag_commit="$2"
    local deployment_id="$3"

    if publication_record "$version" >/dev/null 2>&1; then
        fail "Central publication for $version is already recorded."
    fi
    printf '%s\t%s\t%s\n' "$version" "$tag_commit" "$deployment_id" >> release/central-publications.tsv
}

compile_release_tools() {
    mkdir -p target/release-tools
    javac -d target/release-tools release/ReleaseBundle.java release/ReleasePublisher.java
}

refresh_release_token() {
    if [[ -z "${RELEASE_APP_ID:-}" && -z "${RELEASE_APP_PRIVATE_KEY:-}" && -z "${RELEASE_APP_INSTALLATION_ID:-}" ]]; then
        return
    fi
    GH_TOKEN=$(node release/github-app-token.mjs) || fail "Could not refresh the GitHub App token."
    [[ -n "$GH_TOKEN" ]] || fail "GitHub App token refresh returned an empty token."
    export GH_TOKEN
    if [[ "${GITHUB_ACTIONS:-}" == "true" ]]; then
        printf '::add-mask::%s\n' "$GH_TOKEN" >&2
    fi
    export GIT_CONFIG_COUNT=1
    export GIT_CONFIG_KEY_0="http.${GITHUB_SERVER_URL:-https://github.com}/.extraheader"
    GIT_CONFIG_VALUE_0="AUTHORIZATION: basic $(printf 'x-access-token:%s' "$GH_TOKEN" | base64 | tr -d '\r\n')"
    export GIT_CONFIG_VALUE_0
}

release_exists() {
    local actual_tag

    refresh_release_token
    if ! actual_tag=$(gh release view "$release_version" --json tagName --jq .tagName 2>/dev/null); then
        return 1
    fi
    [[ "$actual_tag" == "$release_version" ]] || fail "GitHub Release $release_version does not point at its matching tag."
}

create_github_release() {
    local changelog_section=""
    local changelog_available=false
    local changes=""
    local previous_tag=""

    git cat-file -e "$release_version:release/central-artifacts.txt" \
        || fail "Tag $release_version does not contain its Central artifact manifest."
    if git cat-file -e "$release_version:CHANGELOG.md" 2>/dev/null; then
        changelog_available=true
        changelog_section=$(git show "$release_version:CHANGELOG.md" | awk -v version="$release_version" '
            /^## / {
                heading = $0
                sub(/^## /, "", heading)
                if (heading == "[" version "]" || index(heading, "[" version "] ") == 1 ||
                        heading == version || index(heading, version " ") == 1) {
                    found = 1
                    next
                }
                if (found) {
                    exit
                }
            }
            found { print }
        ')
    fi

    if [[ -n "${changelog_section//[[:space:]]/}" ]]; then
        changes="$changelog_section"
    else
        previous_tag=$(git describe --tags --abbrev=0 "$release_version^" 2>/dev/null || true)
        if [[ -n "$previous_tag" ]]; then
            changes=$(git log --no-merges --format='- %s%n%b' "$previous_tag..$release_version^")
        else
            changes=$(git log --no-merges --format='- %s%n%b' "$release_version^")
        fi
        [[ -n "${changes//[[:space:]]/}" ]] || changes="No commit messages were available."
    fi

    release_notes_file=$(mktemp)
    {
        printf '# Prefab %s\n\n' "$release_version"
        printf '## Changes\n\n%s\n\n' "$changes"
        printf '## Breaking changes and upgrade guidance\n\n'
        printf 'Review the changes above; consult the changelog section when present for breaking changes and upgrade guidance.\n\n'
        printf '## Maven coordinates\n\n'
        while read -r artifact packaging classifier; do
            classifier=${classifier%$'\r'}
            [[ -z "$artifact" || "$artifact" == \#* ]] && continue
            if [[ -n "$classifier" ]]; then
                printf '`be.appify.prefab:%s:%s` (classifier: `%s`)\n' "$artifact" "$release_version" "$classifier"
            else
                printf '`be.appify.prefab:%s:%s`\n' "$artifact" "$release_version"
            fi
        done < <(git show "$release_version:release/central-artifacts.txt")
        printf '\n## Documentation\n\n'
        printf -- '- [Developer guide](https://github.com/stijnvanbael/prefab/tree/%s/backlog/docs/developer-guide.md)\n' \
            "$release_version"
        if [[ "$changelog_available" == true ]]; then
            printf -- '- [Changelog](https://github.com/stijnvanbael/prefab/blob/%s/CHANGELOG.md)\n' "$release_version"
        fi
    } > "$release_notes_file"

    if release_exists; then
        echo "GitHub Release $release_version already exists; leaving it unchanged."
        return
    fi

    local -a release_args=(release create "$release_version" --verify-tag --title "Prefab $release_version"
        --notes-file "$release_notes_file")
    if [[ "$release_version" == *-* ]]; then
        release_args+=(--prerelease)
    else
        release_args+=(--latest)
    fi
    refresh_release_token
    gh "${release_args[@]}"
}

resume_development_version() {
    local current_project_version
    local next_snapshot_version="$next_development_version-SNAPSHOT"

    current_project_version=$(mvn --no-transfer-progress help:evaluate -Dexpression=project.version -q -DforceStdout)
    if [[ "$current_project_version" == "$release_version" ]]; then
        set_prefab_version "$next_snapshot_version"
    elif [[ "$current_project_version" == "$next_snapshot_version" ]]; then
        verify_version_state "$next_snapshot_version" "$next_snapshot_version" "Resuming the release"
    else
        fail "Cannot resume $release_version from project.version $current_project_version."
    fi
}

commit_publication_record() {
    git add .
    if git diff --cached --quiet; then
        fail "Publication record or next development version produced no changes to commit."
    fi
    git commit -m "Record Maven Central publication for $release_version"
    refresh_release_token
    git push origin main
}

stage_release() {
    if git grep -n -e '-SNAPSHOT' -- ':(glob)**/pom.xml' \
            ':(exclude)backlog/prototypes/**' ':(exclude)benchmark/template/**'; then
        fail "Snapshot versions remain in build POMs after setting the release version."
    elif [[ "$?" -ne 1 ]]; then
        fail "Could not check build POMs for remaining snapshot versions."
    fi

    mvn --no-transfer-progress clean deploy -P '!development' -DskipUpload=true
    compile_release_tools
    java -cp target/release-tools ReleasePublisher verify "$manifest" "$bundle" "$release_version"
}

publish_and_record() {
    local upload_output deployment_id tag_commit
    upload_output=$(java -cp target/release-tools ReleasePublisher upload "$manifest" "$bundle" "$release_version") \
        || { printf '%s\n' "$upload_output" >&2; exit 1; }
    printf '%s\n' "$upload_output"
    deployment_id=$(printf '%s\n' "$upload_output" | sed -n 's/^Central deployment ID: //p' | tail -n 1)
    [[ "$deployment_id" =~ ^[0-9a-fA-F-]{36}$ ]] || fail "Central publication completed without a valid deployment ID."

    resume_development_version
    tag_commit=$(git rev-parse "$release_version^{commit}")
    record_publication "$release_version" "$tag_commit" "$deployment_id"
    commit_publication_record
    create_github_release
}

if [[ "$#" -lt 2 || "$#" -gt 4 ]]; then
    usage
fi

release_version="$1"
next_development_version="$2"
confirmed_deployment_id="${3:-}"
retry_unpublished="${4:-}"
[[ -z "$retry_unpublished" || "$retry_unpublished" == "--retry-unpublished" ]] || usage
[[ -z "$retry_unpublished" || -z "$confirmed_deployment_id" ]] \
    || fail "A confirmed deployment ID and --retry-unpublished cannot be used together."
# The central-publishing plugin aggregates every module into the first module of the reactor, which is the BOM
# (it has no parent, so it is built before the root POM), not into the root's target directory.
bundle="bom/target/central-publishing/central-bundle.zip"
manifest="release/central-artifacts.txt"
release_notes_file=""
trap 'if [[ -n "$release_notes_file" ]]; then rm -f -- "$release_notes_file"; fi' EXIT

validate_version "Release version" "$release_version"
[[ "$next_development_version" =~ ^(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)$ ]] \
    || fail "Next development version must use x.y.z format."
[[ "$release_version" != "$next_development_version" ]] \
    || fail "Release version and next development version must differ."
[[ -z "$confirmed_deployment_id" || "$confirmed_deployment_id" =~ ^[0-9a-fA-F-]{36}$ ]] \
    || fail "Confirmed Central deployment ID must be a UUID."
[[ "${MAVEN_USERNAME:-}" =~ [^[:space:]] ]] || fail "MAVEN_USERNAME must contain the Central user token username."
[[ "${MAVEN_PASSWORD:-}" =~ [^[:space:]] ]] || fail "MAVEN_PASSWORD must contain the Central user token password."
validate_changelog_entry "$release_version"
validate_upgrade_recipes "$release_version"
[[ "${GH_TOKEN:-}" =~ [^[:space:]] ]] || fail "GH_TOKEN must be set to create a GitHub Release."
command -v gh >/dev/null 2>&1 || fail "GitHub CLI (gh) is required to create a GitHub Release."

current_branch=$(git branch --show-current)
[[ "$current_branch" == "main" ]] || fail "Release must run from main, found $current_branch."
[[ -z "$(git status --porcelain)" ]] || fail "Git working tree must be clean before releasing."

refresh_release_token
git fetch origin main --tags

local_head=$(git rev-parse HEAD)
remote_main_head=$(git rev-parse origin/main)
[[ "$local_head" == "$remote_main_head" ]] || fail "Local HEAD must match origin/main before releasing."

remote_tag=$(git ls-remote --tags origin "refs/tags/$release_version")
local_tag=false
if git rev-parse -q --verify "refs/tags/$release_version" >/dev/null; then
    local_tag=true
    tag_commit=$(git rev-parse "$release_version^{commit}")
fi

if [[ -n "$remote_tag" ]]; then
    [[ "$local_tag" == true ]] || fail "Tag $release_version exists on origin but is missing locally."
    remote_tag_commit=$(printf '%s\n' "$remote_tag" | cut -f1)
    [[ "$tag_commit" == "$remote_tag_commit" ]] \
        || fail "Local tag commit $tag_commit and remote tag commit $remote_tag_commit for $release_version do not match."

    if release_exists; then
        echo "GitHub Release $release_version already exists; skipping publication and tag creation."
        exit 0
    fi

    if publication=$(publication_record "$release_version"); then
        [[ -z "$retry_unpublished" ]] || fail "Publication is already recorded; refusing to retry upload."
        recorded_tag_commit="${publication%%$'\t'*}"
        recorded_deployment_id="${publication#*$'\t'}"
        [[ "$recorded_tag_commit" == "$tag_commit" ]] \
            || fail "Recorded publication for $release_version points at a different tag commit."
        [[ "$recorded_deployment_id" =~ ^[0-9a-fA-F-]{36}$ ]] \
            || fail "Recorded Central deployment ID for $release_version is invalid."
        create_github_release
        exit 0
    fi

    if [[ -n "$retry_unpublished" ]]; then
        [[ "$local_head" == "$tag_commit" ]] \
            || fail "Retrying an unpublished release requires the release tag to be the current main commit."
        verify_version_state "$release_version" "$release_version" "Retrying the release"
        stage_release
        publish_and_record
        exit 0
    fi

    [[ -n "$confirmed_deployment_id" ]] \
        || fail "Tag $release_version already exists without a confirmed publication record. Inspect Central; rerun with its PUBLISHED deployment ID, or use --retry-unpublished only after confirming no publication or active deployment exists."
    compile_release_tools
    java -cp target/release-tools ReleasePublisher confirm "$confirmed_deployment_id"
    resume_development_version
    record_publication "$release_version" "$tag_commit" "$confirmed_deployment_id"
    commit_publication_record
    create_github_release
    exit 0
fi

[[ -z "$retry_unpublished" && -z "$confirmed_deployment_id" ]] \
    || fail "Recovery options require an existing remote release tag."
if [[ "$local_tag" == true ]]; then
    [[ "$tag_commit" == "$local_head" ]] \
        || fail "The unpushed local tag $release_version does not point at current main."
fi

current_version=$(mvn --no-transfer-progress help:evaluate -Dexpression=project.version -q -DforceStdout)
if [[ "$current_version" == *-SNAPSHOT ]]; then
    [[ "$local_tag" == false ]] || fail "The unpushed release tag points at a snapshot version."
    set_prefab_version "$release_version"
    stage_release
    git add .
    if git diff --cached --quiet; then
        fail "Release version update produced no changes to commit."
    fi
    git commit -m "Release version $release_version"
    refresh_release_token
    git push origin main
elif [[ "$current_version" == "$release_version" ]]; then
    verify_version_state "$release_version" "$release_version" "Resuming the release"
    stage_release
else
    fail "Current project version must be a snapshot or the requested release version."
fi

refresh_release_token
remote_main=$(git ls-remote origin refs/heads/main)
[[ "${remote_main%%$'\t'*}" == "$(git rev-parse HEAD)" ]] \
    || fail "Remote main moved during release staging; do not tag this commit. Inspect main before retrying."
if [[ "$local_tag" == false ]]; then
    git tag "$release_version"
fi
refresh_release_token
git push origin "refs/tags/$release_version"
publish_and_record
