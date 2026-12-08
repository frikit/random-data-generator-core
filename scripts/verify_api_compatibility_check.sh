#!/usr/bin/env bash
# Exercises the public API check (./gradlew checkApiCompatibility) against a baseline that this build
# publishes itself, so that the path a release depends on runs before the first release sets
# apiBaselineVersion, and keeps running after it:
#  1. the build compared with itself is compatible, with no additions;
#  2. a baseline that also holds a public class and a `requires transitive` which the build lacks fails,
#     and the failure names both;
#  3. against that baseline, the accepted-breaks file of the development line subtracts exactly the breaks it
#     lists: on a 0.N.0-SNAPSHOT line (accepted-breaks-0.N.txt) and on a major N.0.0-SNAPSHOT line
#     (accepted-breaks-N.0.txt) the check passes only when the file lists every break and nothing else, and on
#     a 0.N.M patch line, or with the file of another line, the file itself fails the check.
#     developmentVersion is overridden on the command line, and the file is written to core/api for the run.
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

# The build compared with itself makes none of the breaks that a major line or a 0.N line accepts, and the
# check reports each as stale. Such a line has a release baseline, which exercises the check on every build.
shopt -s nullglob
for accepted in core/api/accepted-breaks-*.txt; do
    if grep -qvE '^[[:space:]]*(#|$)' "${accepted}"; then
        echo "Skipped: ${accepted} lists accepted breaks, which a build compared with itself does not make."
        exit 0
    fi
done
shopt -u nullglob

WORK="$(mktemp -d "${TMPDIR:-/tmp}/random-data-generator-api-check.XXXXXX")"
REPOSITORY="${WORK}/m2"
OUTPUT="${WORK}/check.log"
# Step 3 writes accepted-breaks files to core/api. An empty file of the current line, which may exist there,
# is kept in ${WORK}/api meanwhile; cleanup restores it and removes what the script wrote.
API_DIRECTORY="${REPO_ROOT}/core/api"
API_DIRECTORY_EXISTED=false
[[ -d "${API_DIRECTORY}" ]] && API_DIRECTORY_EXISTED=true
API_FILES_WRITTEN=false
mkdir -p "${WORK}/api"
cleanup() {
    if [[ "${API_FILES_WRITTEN}" == true ]]; then
        rm -f "${API_DIRECTORY}"/accepted-breaks-*.txt
        for kept in "${WORK}/api"/accepted-breaks-*.txt; do
            if [[ -e "${kept}" ]]; then mv "${kept}" "${API_DIRECTORY}/"; fi
        done
        if [[ "${API_DIRECTORY_EXISTED}" != true ]]; then rmdir "${API_DIRECTORY}" 2>/dev/null || true; fi
    fi
    rm -rf "${WORK}"
}
trap cleanup EXIT

step() { echo; echo "==> $*"; }
fail() {
    echo "FAIL: $*" >&2
    echo "Output of the last checkApiCompatibility run:" >&2
    sed 's/^/  /' "${OUTPUT}" >&2
    exit 1
}

# Runs the check against the baseline in ${REPOSITORY}, with any further Gradle arguments, and returns its exit
# status; the output goes to ${OUTPUT}. Dependency verification is lenient for this invocation only, because the
# baseline was built here and has no reviewed checksum; verified_except_baseline then requires that nothing else
# lacked one.
check_api() {
    local status=0
    "${GRADLEW}" checkApiCompatibility "$@" \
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
# The breaks exactly as the failure lists them, one per line, the form an accepted-breaks file lists: the lost
# 'requires transitive' and those of the removed class (the class itself, its constructor and its superclass).
BREAKS=()
while IFS= read -r found; do
    BREAKS+=("${found}")
done < <(awk '
    / breaks the .* public API \(/ { listing = 1; next }
    listing && /To fix it/ { exit }
    listing { sub(/^[[:space:]]+/, ""); print }' "${OUTPUT}")
REQUIRES_BREAK=""
OTHER_BREAKS=()
for found in "${BREAKS[@]}"; do
    if [[ "${found}" == "${REMOVED_REQUIRES}: no longer required transitively by module "* ]]; then
        REQUIRES_BREAK="${found}"
    else
        OTHER_BREAKS+=("${found}")
    fi
done
[[ -n "${REQUIRES_BREAK}" ]] || fail "the failure does not list the lost 'requires transitive' on a line of its own"
[[ " ${OTHER_BREAKS[*]} " == *" ${REMOVED_PACKAGE}.${REMOVED_CLASS}: CLASS_REMOVED (breaks binary and source) "* ]] ||
    fail "the failure does not list the removed class on a line of its own"
BREAK_COUNT="${#BREAKS[@]}"
STALE_BREAK="${REMOVED_PACKAGE}.NeverInTheBaseline: CLASS_REMOVED (breaks binary and source)"

# Writes core/api/<file> with a header comment and the given entries, after removing every other
# accepted-breaks file.
accept_breaks() {
    local file="$1"
    shift
    rm -f "${API_DIRECTORY}"/accepted-breaks-*.txt
    { echo "# Written by scripts/verify_api_compatibility_check.sh for one run of the check."; printf '%s\n' "$@"; } \
        > "${API_DIRECTORY}/${file}"
}

# Requires that the last run failed and printed the given text.
expect_failure() {
    local status="$1" expected="$2"
    [[ "${status}" -ne 0 ]] || fail "the check passed, although it should fail with: ${expected}"
    verified_except_baseline
    grep -qF "${expected}" "${OUTPUT}" || fail "the failure does not say: ${expected}"
    echo "OK: failed with ${expected}"
}

step "Accept listed breaks on a 0.N line and on a major line, and nothing else"
API_FILES_WRITTEN=true
mkdir -p "${API_DIRECTORY}"
for kept in "${API_DIRECTORY}"/accepted-breaks-*.txt; do
    if [[ -e "${kept}" ]]; then mv "${kept}" "${WORK}/api/"; fi
done
for line in "0.2:0.2.0-SNAPSHOT" "2.0:2.0.0-SNAPSHOT"; do
    LINE="${line%%:*}"
    LINE_VERSION="${line#*:}"
    FILE="accepted-breaks-${LINE}.txt"

    echo "-- development line ${LINE_VERSION}, ${FILE}"
    accept_breaks "${FILE}" "${OTHER_BREAKS[@]}"
    status=0
    check_api -PdevelopmentVersion="${LINE_VERSION}" || status=$?
    expect_failure "${status}" "breaks the ${BASELINE_VERSION} public API (1 incompatible change not listed in core/api/${FILE}):"
    grep -qF "  ${REQUIRES_BREAK}" "${OUTPUT}" || fail "the failure does not list the unlisted break: ${REQUIRES_BREAK}"
    grep -qF "If the ${LINE} plan names this break, add each line above to core/api/${FILE}" "${OUTPUT}" ||
        fail "the failure does not say how to list a break of the ${LINE} plan"

    # Indented, as a failure prints them: the check trims each entry.
    accept_breaks "${FILE}" "${BREAKS[@]/#/  }"
    check_api -PdevelopmentVersion="${LINE_VERSION}" || fail "the check rejected breaks that core/api/${FILE} lists"
    verified_except_baseline
    ACCEPTED="random-data-generator-core: compatible with the ${BASELINE_VERSION} public API (0 additions; ${BREAK_COUNT} accepted breaks in core/api/${FILE})."
    grep -qxF "${ACCEPTED}" "${OUTPUT}" || fail "the check did not print: ${ACCEPTED}"
    echo "OK: ${ACCEPTED}"

    accept_breaks "${FILE}" "${BREAKS[@]}" "${STALE_BREAK}"
    status=0
    check_api -PdevelopmentVersion="${LINE_VERSION}" || status=$?
    expect_failure "${status}" "core/api/${FILE} lists 1 break that random-data-generator-core no longer makes"
    grep -qF "  ${STALE_BREAK}" "${OUTPUT}" || fail "the failure does not list the stale entry: ${STALE_BREAK}"
done

# A 0.N.M patch line, a minor line from 1.0.0 on and 0.0.0 accept no break, so any accepted-breaks file fails;
# another 0.N line rejects the file of 0.2.
for line_version in 0.2.1-SNAPSHOT 2.1.0-SNAPSHOT 0.0.0-SNAPSHOT; do
    echo "-- development line ${line_version}, accepted-breaks-0.2.txt"
    accept_breaks accepted-breaks-0.2.txt "${BREAKS[@]}"
    status=0
    check_api -PdevelopmentVersion="${line_version}" || status=$?
    expect_failure "${status}" "core/api/accepted-breaks-0.2.txt exists, but the development line ${line_version} is neither a major N.0.0-SNAPSHOT nor a 0.N.0-SNAPSHOT"
done
echo "-- development line 0.3.0-SNAPSHOT, accepted-breaks-0.2.txt"
status=0
check_api -PdevelopmentVersion=0.3.0-SNAPSHOT || status=$?
expect_failure "${status}" "core/api/accepted-breaks-0.2.txt does not belong to the development line 0.3.0-SNAPSHOT, whose accepted breaks are in core/api/accepted-breaks-0.3.txt"

echo
echo "Public API check verified: it resolves a published baseline, accepts an unchanged API, reports a removed class and a lost 'requires transitive', and accepts exactly the breaks that the accepted-breaks file of a 0.N or major development line lists."
