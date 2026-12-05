#!/bin/bash
# Verify that a proposed release version matches the checked-in release facts: the development line that releases
# it, its dated changelog section, and latestGaVersion. That fact names the latest version on Maven Central, so in
# the release commit it still names the previous release of the changelog, or nothing before the first release; the
# post-release commit moves it.

set -euo pipefail

REPO_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
VERSION="${1:-}"
MODE="${2:-prepare}"
FACTS_FILE="${REPO_ROOT}/gradle.properties"
CHANGELOG="${REPO_ROOT}/CHANGELOG.md"

fail() {
    echo "Release facts check failed: $*" >&2
    exit 1
}

fact() {
    local key="$1"
    awk -F= -v key="${key}" '$1 == key { print substr($0, index($0, "=") + 1) }' "${FACTS_FILE}"
}

if [[ ! "${VERSION}" =~ ^(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)(-[0-9A-Za-z.-]+)?(\+[0-9A-Za-z.-]+)?$ ]]; then
    fail "expected a SemVer release version, got ${VERSION:-<missing>}"
fi

if [[ "${MODE}" != "prepare" && "${MODE}" != "resume" ]]; then
    fail "mode must be prepare or resume, got ${MODE}"
fi

LATEST_GA_VERSION="$(fact latestGaVersion)"
DEVELOPMENT_VERSION="$(fact developmentVersion)"

# The documentation says that latestGaVersion is released, and GitHub and the site show main at once. So the release
# commit keeps the previous value, and a resumed run, which checks the same commit, expects the same.
[[ "${LATEST_GA_VERSION}" != "${VERSION}" ]] ||
    fail "latestGaVersion is already ${VERSION}: the release commit keeps it at the previous release (empty before the first), and the post-release commit moves it once Maven Central serves ${VERSION} (docs/release-runbook.md)"

if [[ "${MODE}" == "prepare" ]]; then
    [[ "${DEVELOPMENT_VERSION}" == "${VERSION}-SNAPSHOT" ]] ||
        fail "developmentVersion is ${DEVELOPMENT_VERSION}, expected ${VERSION}-SNAPSHOT"
fi

grep -Eq "^## \[${VERSION//./\\.}\] - [0-9]{4}-[0-9]{2}-[0-9]{2}$" "${CHANGELOG}" ||
    fail "CHANGELOG.md has no dated ${VERSION} release heading"
grep -Fq "[Unreleased]: https://github.com/frikit/random-data-generator-core/compare/v${VERSION}...HEAD" "${CHANGELOG}" ||
    fail "CHANGELOG.md Unreleased link does not start at v${VERSION}"

# The previous release is the next dated release heading below this one.
PREVIOUS_VERSION="$(awk -v heading="## [${VERSION}] - " '
    index($0, heading) == 1 { found = 1; next }
    found && /^## \[[^]]+\] - [0-9][0-9][0-9][0-9]-[0-9][0-9]-[0-9][0-9]$/ {
        sub(/^## \[/, "")
        sub(/\].*$/, "")
        print
        exit
    }
' "${CHANGELOG}")"

# Until the post-release commit, the latest version on Maven Central is the previous release. An empty or older
# value here would be the fact of an earlier state, and the post-release checks would then start from a wrong one.
if [[ "${LATEST_GA_VERSION}" != "${PREVIOUS_VERSION}" ]]; then
    if [[ -z "${PREVIOUS_VERSION}" ]]; then
        fail "latestGaVersion is ${LATEST_GA_VERSION} although CHANGELOG.md has no dated release heading below ${VERSION}: it stays empty until the post-release commit of the first release"
    fi
    fail "latestGaVersion is ${LATEST_GA_VERSION:-empty}, expected ${PREVIOUS_VERSION}, the previous release in CHANGELOG.md: the release commit of ${VERSION} keeps it there (docs/release-runbook.md)"
fi

if [[ -z "${PREVIOUS_VERSION}" ]]; then
    # The first release has no earlier heading: its link names its own tag instead of a comparison.
    grep -Fq "[${VERSION}]: https://github.com/frikit/random-data-generator-core/releases/tag/v${VERSION}" "${CHANGELOG}" ||
        fail "CHANGELOG.md has no dated release heading below ${VERSION}, and its ${VERSION} link does not name tag v${VERSION}"
    echo "Release facts verified: ${VERSION}, the first release (${MODE} mode)."
    exit 0
fi
grep -Fq "[${VERSION}]: https://github.com/frikit/random-data-generator-core/compare/v${PREVIOUS_VERSION}...v${VERSION}" "${CHANGELOG}" ||
    fail "CHANGELOG.md ${VERSION} link does not start at the previous release v${PREVIOUS_VERSION}"

echo "Release facts verified: ${VERSION} after ${PREVIOUS_VERSION} (${MODE} mode)."
