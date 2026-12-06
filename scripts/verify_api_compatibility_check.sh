#!/usr/bin/env bash
# Exercises the public API check (./gradlew checkApiCompatibility) against a baseline that this build
# publishes itself, so that the path a release depends on runs before the first release sets
# apiBaselineVersion, and keeps running after it:
#  1. the build compared with itself is compatible, with no additions;
#  2. a baseline that also holds a public class and a `requires transitive` which the build lacks fails,
#     and the failure names both.
# The baseline goes to a Maven local repository of its own in a temporary directory
# (-Dmaven.repo.local), never to ~/.m2, and the check resolves it from there as it resolves a release
# from Maven Central: as the external module io.github.frikit:random-data-generator-core.
#
# Usage: ./scripts/verify_api_compatibility_check.sh
set -euo pipefail

REPO_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
GRADLEW="${REPO_ROOT}/gradlew"
# A version that no release has, and no snapshot: the build rejects a changing module as a dependency.
BASELINE_VERSION="0.0.0-api-check"
BASELINE_MODULE="io.github.frikit:random-data-generator-core:${BASELINE_VERSION}"
REMOVED_PACKAGE="io.github.frikit.rdg.generator"
REMOVED_CLASS="RemovedSinceBaseline"
REMOVED_REQUIRES="java.logging"

cd "${REPO_ROOT}"
"${REPO_ROOT}/scripts/require_java21.sh"
JDK_BIN="${JAVA_HOME:+${JAVA_HOME}/bin/}"

# The build compared with itself makes none of the breaks that a major line accepts, and the check
# reports each as stale. Such a line has a release baseline, which exercises the check on every build.
shopt -s nullglob
for accepted in core/api/accepted-breaks-*.txt; do
    if grep -qvE '^[[:space:]]*(#|$)' "${accepted}"; then
        echo "Skipped: ${accepted} lists accepted breaks, which a build compared with itself does not make."
        exit 0
    fi
done
shopt -u nullglob

WORK="$(mktemp -d "${TMPDIR:-/tmp}/random-data-generator-api-check.XXXXXX")"
trap 'rm -rf "${WORK}"' EXIT
REPOSITORY="${WORK}/m2"
OUTPUT="${WORK}/check.log"

step() { echo; echo "==> $*"; }
fail() {
    echo "FAIL: $*" >&2
    echo "Output of the last checkApiCompatibility run:" >&2
    sed 's/^/  /' "${OUTPUT}" >&2
    exit 1
}

# Runs the check against the baseline in ${REPOSITORY} and returns its exit status; the output goes to
# ${OUTPUT}. Dependency verification is lenient for this invocation only, because the baseline was built
# here and has no reviewed checksum; verified_except_baseline then requires that nothing else lacked one.
check_api() {
    local status=0
    "${GRADLEW}" checkApiCompatibility \
        -PapiBaselineVersion="${BASELINE_VERSION}" \
        -PuseLocalMaven \
        -Dmaven.repo.local="${REPOSITORY}" \
        --dependency-verification lenient \
        --console=plain > "${OUTPUT}" 2>&1 || status=$?
    return "${status}"
}

verified_except_baseline() {
    local unverified
    unverified="$(grep -E '^[[:space:]]+- .+ \(.+\) from repository ' "${OUTPUT}" | grep -vF "(${BASELINE_MODULE})" || true)"
    [[ -z "${unverified}" ]] || fail "the check resolved artifacts without a reviewed checksum besides its own baseline:
${unverified}"
}

step "Publish this build as the baseline ${BASELINE_VERSION} to a temporary Maven repository"
"${GRADLEW}" :core:publishToMavenLocal \
    -PreleaseVersion="${BASELINE_VERSION}" \
    -Dmaven.repo.local="${REPOSITORY}" \
    --console=plain --quiet
BASELINE_JAR="${REPOSITORY}/io/github/frikit/random-data-generator-core/${BASELINE_VERSION}/random-data-generator-core-${BASELINE_VERSION}.jar"
[[ -f "${BASELINE_JAR}" ]] || { echo "FAIL: publishing left no ${BASELINE_JAR}" >&2; exit 1; }

step "Compare the build with itself"
check_api || fail "the build is not compatible with itself"
verified_except_baseline
COMPATIBLE="random-data-generator-core: compatible with the ${BASELINE_VERSION} public API (0 additions)."
grep -qxF "${COMPATIBLE}" "${OUTPUT}" || fail "the check did not print: ${COMPATIBLE}"
echo "OK: ${COMPATIBLE}"

step "Compare the build with a baseline that has a class and a 'requires transitive' more"
# The baseline's module descriptor again, with ${REMOVED_REQUIRES} as its only requirement, so that it
# compiles against the classes of the jar alone, and a public class in an exported package.
mkdir -p "${WORK}/classes" "${WORK}/sources/${REMOVED_PACKAGE//.//}" "${WORK}/patch/${REMOVED_PACKAGE//.//}"
(cd "${WORK}/classes" && "${JDK_BIN}jar" --extract --file "${BASELINE_JAR}")
awk -v required="${REMOVED_REQUIRES}" '
    /^module / { print; print "    requires transitive " required ";"; next }
    /^[[:space:]]*requires / { next }
    { print }' core/src/main/java/module-info.java > "${WORK}/sources/module-info.java"
grep -qF "requires transitive ${REMOVED_REQUIRES};" "${WORK}/sources/module-info.java" ||
    { echo "FAIL: core/src/main/java/module-info.java has no 'module' line to extend" >&2; exit 1; }
printf 'package %s;\n\npublic final class %s {}\n' "${REMOVED_PACKAGE}" "${REMOVED_CLASS}" \
    > "${WORK}/sources/${REMOVED_PACKAGE//.//}/${REMOVED_CLASS}.java"
"${JDK_BIN}javac" --release 17 -d "${WORK}/classes" \
    "${WORK}/sources/module-info.java" "${WORK}/sources/${REMOVED_PACKAGE//.//}/${REMOVED_CLASS}.java"
cp "${WORK}/classes/module-info.class" "${WORK}/patch/"
cp "${WORK}/classes/${REMOVED_PACKAGE//.//}/${REMOVED_CLASS}.class" "${WORK}/patch/${REMOVED_PACKAGE//.//}/"
"${JDK_BIN}jar" --update --file "${BASELINE_JAR}" -C "${WORK}/patch" .

if check_api; then
    fail "the check passed although the baseline has ${REMOVED_PACKAGE}.${REMOVED_CLASS} and requires ${REMOVED_REQUIRES} transitively"
fi
verified_except_baseline
for expected in \
    "${REMOVED_PACKAGE}.${REMOVED_CLASS}: CLASS_REMOVED (breaks binary and source)" \
    "${REMOVED_REQUIRES}: no longer required transitively by module "; do
    grep -qF "${expected}" "${OUTPUT}" || fail "the failure does not name: ${expected}"
    echo "OK: reported ${expected}"
done

echo
echo "Public API check verified: it resolves a published baseline, accepts an unchanged API, and reports a removed class and a lost 'requires transitive'."
