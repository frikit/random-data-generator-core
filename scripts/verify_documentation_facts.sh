#!/bin/bash
# Verify public documentation against the release/module/locale facts in gradle.properties.

set -euo pipefail

REPO_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
FACTS_FILE="${REPO_ROOT}/gradle.properties"

fact() {
    local key="$1"
    awk -F= -v key="${key}" '$1 == key { print substr($0, index($0, "=") + 1) }' "${FACTS_FILE}"
}

fail() {
    echo "Documentation facts check failed: $*" >&2
    exit 1
}

# Fail with <message> when the extended regular expression matches any line of the given files or
# directories. Uses portable grep (BSD and GNU) and treats grep errors (exit >= 2: missing path,
# unreadable file, missing tool) as failures, so a renamed file cannot read as "no match".
# Usage: reject_pattern <message> <ERE> [grep options...] <path>...
# BSD grep stops parsing options at the first path, so options must precede the paths.
reject_pattern() {
    local message="$1" pattern="$2" status=0
    shift 2
    grep -rEnI -e "${pattern}" "$@" || status=$?
    case "${status}" in
        0) fail "${message}" ;;
        1) ;;
        *) fail "could not search for /${pattern}/ (grep exit status ${status})" ;;
    esac
}

DEVELOPMENT_VERSION="$(fact developmentVersion)"
LATEST_GA_VERSION="$(fact latestGaVersion)"
JAVA_MINIMUM_VERSION="$(fact javaMinimumVersion)"
PUBLISHED_MODULES="$(fact publishedModules)"
NATIVE_LOCALE_COUNT="$(fact nativeLocaleCount)"
FALLBACK_LOCALE_COUNT="$(fact fallbackLocaleCount)"
LOCALE_VARIANT_COUNT="$(fact localeVariantCount)"
BEAN_VALIDATION_CONSTRAINTS="$(fact beanValidationConstraints)"
SCHEMA_EXPORT_FORMATS="$(fact schemaExportFormats)"

# The version that installation docs show: the latest release, or before the first release the version that
# the development line will release.
DOCUMENTED_VERSION="${LATEST_GA_VERSION:-${DEVELOPMENT_VERSION%-SNAPSHOT}}"

# Before the first release checkApiCompatibility has no baseline and checks nothing. Once the line has moved past a
# release (the close-out commit after it), the public API of that release must be protected.
API_BASELINE_VERSION="$(fact apiBaselineVersion)"
if [[ -n "${LATEST_GA_VERSION}" && "${DEVELOPMENT_VERSION}" != "${LATEST_GA_VERSION}-SNAPSHOT" \
    && -z "${API_BASELINE_VERSION}" ]]; then
    fail "apiBaselineVersion is empty although ${LATEST_GA_VERSION} is released; set it to the release whose API ${DEVELOPMENT_VERSION} keeps"
fi

for value in \
    "${DEVELOPMENT_VERSION}" \
    "${JAVA_MINIMUM_VERSION}" \
    "${PUBLISHED_MODULES}" \
    "${NATIVE_LOCALE_COUNT}" \
    "${FALLBACK_LOCALE_COUNT}" \
    "${LOCALE_VARIANT_COUNT}" \
    "${BEAN_VALIDATION_CONSTRAINTS}" \
    "${SCHEMA_EXPORT_FORMATS}"; do
    [[ -n "${value}" ]] || fail "a required gradle.properties fact is empty"
done

SUPPORTED_LOCALE_FILE="${REPO_ROOT}/core/src/main/java/io/github/frikit/rdg/generator/locale/SupportedLocale.java"
# Count the enum constants, and those declared with more than the two native arguments (language and
# country). Each declaration is joined before counting so the result does not depend on how the
# formatter wraps the argument list.
read -r ACTUAL_TOTAL ACTUAL_FALLBACK < <(awk '
    /^    [A-Z][A-Z]_[A-Z][A-Z]\(/ { declaration = ""; collecting = 1 }
    collecting {
        declaration = declaration $0
        if ($0 ~ /\)[,;][ \t]*$/) {
            total++
            if (gsub(/,/, ",", declaration) > 2) fallback++
            collecting = 0
        }
    }
    END { printf "%d %d\n", total, fallback }' "${SUPPORTED_LOCALE_FILE}")
ACTUAL_NATIVE="$(( ACTUAL_TOTAL - ACTUAL_FALLBACK ))"

[[ "${ACTUAL_TOTAL}" == "${LOCALE_VARIANT_COUNT}" ]] || fail "SupportedLocale has ${ACTUAL_TOTAL} variants, expected ${LOCALE_VARIANT_COUNT}"
[[ "${ACTUAL_NATIVE}" == "${NATIVE_LOCALE_COUNT}" ]] || fail "SupportedLocale has ${ACTUAL_NATIVE} native variants, expected ${NATIVE_LOCALE_COUNT}"
[[ "${ACTUAL_FALLBACK}" == "${FALLBACK_LOCALE_COUNT}" ]] || fail "SupportedLocale has ${ACTUAL_FALLBACK} fallback variants, expected ${FALLBACK_LOCALE_COUNT}"

BEAN_VALIDATION_FILE="${REPO_ROOT}/core/src/main/java/io/github/frikit/rdg/generator/object/BeanValidationSupport.java"
BEAN_VALIDATION_GUIDE="${REPO_ROOT}/docs-site/guides/bean-validation.md"
IFS=',' read -r -a constraints <<< "${BEAN_VALIDATION_CONSTRAINTS}"
for constraint in "${constraints[@]}"; do
    grep -Fq "import jakarta.validation.constraints.${constraint};" "${BEAN_VALIDATION_FILE}" || fail "Bean Validation fact ${constraint} is not implemented"
    grep -Fq "| \`@${constraint}\` |" "${BEAN_VALIDATION_GUIDE}" || fail "Bean Validation guide does not document ${constraint}"
done
ACTUAL_CONSTRAINT_COUNT="$(grep -Ec '^import jakarta\.validation\.constraints\.' "${BEAN_VALIDATION_FILE}")"
[[ "${ACTUAL_CONSTRAINT_COUNT}" == "${#constraints[@]}" ]] || fail "BeanValidationSupport imports ${ACTUAL_CONSTRAINT_COUNT} constraints, facts list ${#constraints[@]}"

SCHEMA_FILE="${REPO_ROOT}/core/src/main/java/io/github/frikit/rdg/generator/schema/Schema.java"
IFS=',' read -r -a schema_formats <<< "${SCHEMA_EXPORT_FORMATS}"
for format in "${schema_formats[@]}"; do
    case "${format}" in
        CSV) method="toCsv" ;;
        JSON) method="toJson" ;;
        JSONL) method="toJsonLines" ;;
        XML) method="toXml" ;;
        SQL) method="toSqlInserts" ;;
        YAML) method="toYaml" ;;
        TOML) method="toToml" ;;
        *) fail "unknown schema export format fact: ${format}" ;;
    esac
    grep -Fq " ${method}(" "${SCHEMA_FILE}" || fail "Schema export fact ${format} has no ${method} method"
done

IFS=',' read -r -a modules <<< "${PUBLISHED_MODULES}"
for module in "${modules[@]}"; do
    grep -Fq "random-data-generator-${module}" "${REPO_ROOT}/README.md" || fail "README does not list random-data-generator-${module}"
done

CORE_MODULE_NAME="io.github.frikit.rdg"
CORE_MODULE_DESCRIPTOR="${REPO_ROOT}/core/src/main/java/module-info.java"
OBJECT_GENERATION_GUIDE="${REPO_ROOT}/docs-site/guides/object-generation.md"
grep -Fq "module ${CORE_MODULE_NAME} {" "${CORE_MODULE_DESCRIPTOR}" || fail "core module descriptor name changed"
grep -Fq "opens com.example.fixtures.model to ${CORE_MODULE_NAME};" "${OBJECT_GENERATION_GUIDE}" || fail "object guide is missing the qualified opens contract"
# Palantir Java Format wraps a qualified `opens` directive after `to`, so collapse whitespace first.
OPEN_CONSUMER_DESCRIPTOR="$(tr -s '[:space:]' ' ' < "${REPO_ROOT}/examples/java-jpms/open-consumer/src/main/java/module-info.java")"
[[ "${OPEN_CONSUMER_DESCRIPTOR}" == *"opens io.github.frikit.rdg.examples.jpms.openconsumer to ${CORE_MODULE_NAME};"* ]] \
    || fail "JPMS open consumer does not exercise the documented core module name"

NATIVE_METADATA="${REPO_ROOT}/core/src/main/resources/META-INF/native-image/io.github.frikit/rdg/reachability-metadata.json"
NATIVE_GUIDE="${REPO_ROOT}/docs-site/guides/native-image.md"
DATA_PACK_GUIDE="${REPO_ROOT}/docs-site/guides/local-data-packs.md"
[[ -f "${NATIVE_METADATA}" ]] || fail "native-image reachability metadata is missing"
[[ -x "${REPO_ROOT}/scripts/verify_native_image.sh" ]] || fail "native-image smoke script is not executable"
grep -Fq 'ObjectGenerator' "${NATIVE_METADATA}" || fail "native-image metadata lacks object-generator reflection"
grep -Fq 'rdg/.*\\.txt' "${NATIVE_METADATA}" || fail "native-image metadata lacks classpath resource reachability"
grep -Fq './scripts/verify_native_image.sh' "${NATIVE_GUIDE}" || fail "native-image guide lacks smoke command"
grep -Fq 'allDeclaredConstructors' "${NATIVE_GUIDE}" || fail "native-image guide lacks consumer reflection guidance"
grep -Fq 'university.sha256' "${DATA_PACK_GUIDE}" || fail "local data-pack guide lacks checksum contract"
grep -Fq 'registerDataPack(pack)' "${DATA_PACK_GUIDE}" || fail "local data-pack guide lacks scoped registration"
grep -Fq 'SchemaProjection' "${REPO_ROOT}/docs-site/guides/schema-and-provider-hub.md" || fail "schema guide lacks existing-object projection"
[[ -x "${REPO_ROOT}/scripts/verify_release_rehearsal.sh" ]] || fail "release rehearsal script is not executable"
[[ -x "${REPO_ROOT}/scripts/verify_examples_central.sh" ]] || fail "Central consumer verification script is not executable"
grep -Fq 'resumeGithubRelease=true' "${REPO_ROOT}/docs/release-runbook.md" || fail "release runbook lacks GitHub Release recovery guidance"
grep -Fq 'verify_examples_central.sh' "${REPO_ROOT}/docs/release-runbook.md" || fail "release runbook lacks Central consumer verification"
grep -Fq 'mutationThreshold.set(90)' "${REPO_ROOT}/core/build.gradle.kts" || fail "critical-path mutation threshold changed without documentation review"
grep -Fq 'coverageThreshold.set(98)' "${REPO_ROOT}/core/build.gradle.kts" || fail "critical-path mutation coverage threshold changed without documentation review"
grep -Fq '90% mutation score' "${REPO_ROOT}/CONTRIBUTING.md" || fail "CONTRIBUTING does not document the mutation score gate"
grep -Fq '98% mutated-class line coverage' "${REPO_ROOT}/CONTRIBUTING.md" || fail "CONTRIBUTING does not document the mutation coverage gate"

if [[ -n "${LATEST_GA_VERSION}" ]]; then
    grep -Fq "The latest released version is \`${LATEST_GA_VERSION}\`" "${REPO_ROOT}/README.md" || fail "README latest GA version is stale"
    grep -Fq "The latest stable release is \`${LATEST_GA_VERSION}\`" "${REPO_ROOT}/VERSIONING.md" || fail "version policy latest GA is stale"
    grep -Fq "The current version is \`${LATEST_GA_VERSION}\`" "${REPO_ROOT}/docs-site/getting-started.md" || fail "getting-started latest GA version is stale"
else
    grep -Fq "No version is released yet; the first release will be \`${DOCUMENTED_VERSION}\`" "${REPO_ROOT}/README.md" || fail "README does not say that ${DOCUMENTED_VERSION} is the first release"
    grep -Fq "No stable release exists yet; the first will be \`${DOCUMENTED_VERSION}\`" "${REPO_ROOT}/VERSIONING.md" || fail "version policy does not say that ${DOCUMENTED_VERSION} is the first release"
    grep -Fq "The first version will be \`${DOCUMENTED_VERSION}\`" "${REPO_ROOT}/docs-site/getting-started.md" || fail "getting-started does not say that ${DOCUMENTED_VERSION} is the first release"
    grep -Fq "No version is released yet; the first will be \`${DOCUMENTED_VERSION}\`" "${REPO_ROOT}/docs-site/index.md" || fail "the site's home page does not say that ${DOCUMENTED_VERSION} is the first release"
fi
grep -Fq "current repository development line: \`${DEVELOPMENT_VERSION}\`" "${REPO_ROOT}/README.md" || fail "README development version is stale"
grep -Fq "The repository development line is \`${DEVELOPMENT_VERSION}\`" "${REPO_ROOT}/VERSIONING.md" || fail "version policy development line is stale"
# javaMinimumVersion is also the --release of the Java modules (build.gradle.kts).
grep -Fq "toolkit for Java ${JAVA_MINIMUM_VERSION} and later" "${REPO_ROOT}/README.md" || fail "README Java minimum is stale"
grep -Fq -- "- Java ${JAVA_MINIMUM_VERSION}+ for every module" "${REPO_ROOT}/docs-site/getting-started.md" || fail "getting-started Java minimum is stale"
grep -Fq "| All modules | Java ${JAVA_MINIMUM_VERSION} or later" "${REPO_ROOT}/VERSIONING.md" || fail "version policy Java minimum is stale"
grep -Fq "io.github.frikit:random-data-generator-core:${DOCUMENTED_VERSION}" "${REPO_ROOT}/README.md" || fail "README core coordinate is stale"
grep -Fq "io.github.frikit:random-data-generator-bom:${DOCUMENTED_VERSION}" "${REPO_ROOT}/README.md" || fail "README BOM coordinate is stale"
grep -Fq "io.github.frikit:random-data-generator-bom:${DOCUMENTED_VERSION}" "${REPO_ROOT}/docs-site/getting-started.md" || fail "getting-started BOM coordinate is stale"
grep -Fq "${NATIVE_LOCALE_COUNT} native locale datasets" "${REPO_ROOT}/docs-site/guides/locale-aware-data.md" || fail "native locale documentation is stale"
grep -Fq "${FALLBACK_LOCALE_COUNT} curated fallback variants" "${REPO_ROOT}/docs-site/guides/locale-aware-data.md" || fail "fallback locale documentation is stale"
grep -Fq "${LOCALE_VARIANT_COUNT} supported locale variants" "${REPO_ROOT}/docs-site/guides/locale-aware-data.md" || fail "total locale documentation is stale"
for term in 'Format-valid' 'Checksum-valid' 'Semantically plausible' 'Test-safe / non-routable'; do
    grep -Fq "${term}" "${REPO_ROOT}/docs-site/guides/data-validity-and-safety.md" || fail "data validity term is missing: ${term}"
done
for term in 'STRIPE_SANDBOX' 'bankingSafetyPolicy' 'nationalIdSafetyPolicy'; do
    grep -Fq "${term}" "${REPO_ROOT}/docs-site/guides/data-validity-and-safety.md" || fail "data validity guide is missing: ${term}"
done
reject_pattern "current installation/migration documentation contains snapshot coordinates" \
    'io\.github\.frikit:random-data-generator-[^`" ]*:[0-9]+\.[0-9]+\.[0-9]+-SNAPSHOT|<version>[0-9]+\.[0-9]+\.[0-9]+-SNAPSHOT</version>' \
    "${REPO_ROOT}/README.md" \
    "${REPO_ROOT}/docs-site" \
    "${REPO_ROOT}/docs/migration"
# Every versioned coordinate of a module this repository publishes, in the installation and migration docs, names
# the documented version: as group:artifact:version, and as the <version> that follows its Maven <artifactId>.
# Modules of the language repositories version on their own, so they are not checked here.
STALE_COORDINATES="$(python3 -I - "${DOCUMENTED_VERSION}" "${PUBLISHED_MODULES}" \
    "${REPO_ROOT}/README.md" "${REPO_ROOT}/docs-site" "${REPO_ROOT}/docs/migration" <<'PYTHON'
import pathlib, re, sys
version, modules, roots = sys.argv[1], sys.argv[2].split(","), sys.argv[3:]
artifact = "random-data-generator-(?:" + "|".join(map(re.escape, modules)) + ")"
patterns = [
    re.compile(r"io\.github\.frikit:(" + artifact + r"):([0-9][0-9A-Za-z.-]*)"),
    re.compile(r"<artifactId>(" + artifact + r")</artifactId>\s*<version>([^<]+)</version>"),
]
stale = set()
for root in map(pathlib.Path, roots):
    for file in [root] if root.is_file() else sorted(root.rglob("*.md")):
        text = file.read_text(encoding="utf-8")
        for pattern in patterns:
            for name, found in pattern.findall(text):
                if found != version:
                    stale.add(f"{file.name}: {name}:{found}")
print(", ".join(sorted(stale)))
PYTHON
)"
[[ -z "${STALE_COORDINATES}" ]] || fail "documentation names coordinates other than ${DOCUMENTED_VERSION}: ${STALE_COORDINATES}"

# The site documents random-data-generator, whose first release is 1.0.0; kRandom's history, whose versions run from
# 1.x to 4.1.0, would read as releases of this library. So every version on a site page fails unless it is allowed:
# a version-like token (N.N.N, N.N.x, N.x, N.N+), and N.N after a word that dates a change ("From 3.2", "in 3.x"),
# anywhere and across line ends, unless it is the documented version or a released one (at most latestGaVersion),
# part of a coordinate, URL, timestamp or tag (after ':', '/' or '>'), or follows a third-party name or "kRandom"
# that starts a word (not the end of an artifact name), as on from-krandom.md, which names kRandom's versions.
VERSION_NOTES="$(python3 -I - "${DOCUMENTED_VERSION}" "${LATEST_GA_VERSION}" "${REPO_ROOT}/docs-site" <<'PYTHON'
import pathlib, re, sys
documented, latest, root = sys.argv[1], sys.argv[2], pathlib.Path(sys.argv[3])
token = re.compile(r"(?<![\w.:/<>])(\d+\.\d+\.(?:\d+|x)\+?|\d+\.x\b|\d+\.\d+\+)(?![\w.]*\d)")
dated = re.compile(r"(?i)\b(?:from|since|before|until|up to|in|as|where)\s+\x60?([1-9]\.\d+)(?![\w.]*\d)")
third_party = re.compile(
    r"(?i)(?<![\w-])(?:Kotlin(?: Gradle plugin)?|kotlin-stdlib\x60?|Android Gradle plugin|JDK|Java|JMH|Spring Boot|"
    r"Jackson|Jupiter|JUnit|JavaFaker|OpenAPI|XML|Mockito|Gradle|Scala|sbt|Mill|MUnit|ScalaTest|GraalVM|Kotest|kRandom)"
    r"\s+\x60?$")
def released(found):
    plain = found.rstrip("+")
    # The documented version, and its major line ("the 1.x line depends on core 1.x").
    if plain in (documented, documented.split(".")[0] + ".x"):
        return True
    if not latest or plain.endswith("x"):
        return False
    return tuple(map(int, plain.split("."))) <= tuple(map(int, latest.split(".")))
hits = []
for file in sorted(root.rglob("*.md")):
    text = file.read_text(encoding="utf-8")
    for pattern in (token, dated):
        for match in pattern.finditer(text):
            found = match.group(1)
            before = re.sub(r"\s+", " ", text[max(0, match.start(1) - 60):match.start(1)])
            if released(found) or third_party.search(before):
                continue
            hit = f"{file.relative_to(root)}:{text.count(chr(10), 0, match.start(1)) + 1}: {found}"
            if hit not in hits:
                hits.append(hit)
print(", ".join(hits))
PYTHON
)"
[[ -z "${VERSION_NOTES}" ]] || fail "docs-site names versions that random-data-generator has not released: ${VERSION_NOTES}"

# The modules of the java, kotlin and scala repositories version on their own, and this repository cannot check
# their versions. So a version of one is written on its language page only (java.md, kotlin.md, scala.md): the
# guides, the README and the migration guides name it through a variable such as rdgJavaVersion, which only those
# pages give a value. Core and the BOM are checked above.
INTEGRATION_VERSIONS="$(python3 -I - "${REPO_ROOT}" <<'PYTHON'
import pathlib, re, sys
repo = pathlib.Path(sys.argv[1])
module = r"random-data-generator-(?!core\b|bom\b)[\w-]+"
patterns = [
    re.compile(r"io\.github\.frikit::?" + module + r"(?:_3)?:[0-9]"),
    # Up to the end of the dependency, an exclusion, the next artifactId or the end of a code block.
    re.compile(r"<artifactId>" + module + r"</artifactId>(?:(?!</dependency>|</exclusion>|<artifactId>|\x60\x60\x60).)*?<version>[0-9]", re.DOTALL),
    # A value for the variable: Kotlin, Groovy, a typed val, by extra(...), extra["..."], properties or Maven.
    re.compile(r"\brdg(?:Java|Kotlin|Scala)Version(?:\"\])?(?:\s*:\s*\w+)?(?:\s+by\s+extra)?\s*[=>(]\s*[\"']?[0-9]"),
    # A version after the artifact name, in prose or without the group.
    re.compile(r"(?<![\w/-])" + module + r"\x60?[\s:]\s*\x60?v?[0-9]+\.[0-9]"),
    re.compile(r"\"io\.github\.frikit\"\s*%%?\s*\"" + module + r"\"\s*%\s*\"[0-9]"),
]
language_pages = {"docs-site/java.md", "docs-site/kotlin.md", "docs-site/scala.md"}
files = [repo / "README.md", *sorted((repo / "docs-site").rglob("*.md")), *sorted((repo / "docs/migration").rglob("*.md"))]
hits = []
for file in files:
    if file.relative_to(repo).as_posix() in language_pages:
        continue
    text = file.read_text(encoding="utf-8")
    for pattern in patterns:
        for match in pattern.finditer(text):
            hit = f"{file.relative_to(repo)}:{text.count(chr(10), 0, match.start()) + 1}"
            if hit not in hits:
                hits.append(hit)
print(", ".join(hits))
PYTHON
)"
[[ -z "${INTEGRATION_VERSIONS}" ]] || fail "an integration module's version is written outside its language page (docs-site/java.md, kotlin.md or scala.md): ${INTEGRATION_VERSIONS}"

EXAMPLE_VERSION_FILES=(
    "examples/java-gradle/build.gradle.kts"
    "examples/java-jpms/open-consumer/build.gradle.kts"
    "examples/java-jpms/closed-consumer/build.gradle.kts"
    "examples/java-maven/pom.xml"
)
for example_file in "${EXAMPLE_VERSION_FILES[@]}"; do
    grep -Fq "${DEVELOPMENT_VERSION}" "${REPO_ROOT}/${example_file}" || fail "${example_file} does not use developmentVersion ${DEVELOPMENT_VERSION}"
done

reject_pattern "documentation still makes a stale DataFaker bulk/schema capability claim" \
    'DataFaker (has no|does not have|does not support) (bulk|schema|export)' \
    "${REPO_ROOT}/README.md" \
    "${REPO_ROOT}/docs" \
    "${REPO_ROOT}/docs-site"

reject_pattern "locale contribution guide still contains the obsolete flat resource layout" \
    '<locale>_(first_male|first_female|last|street_names|street_types_short|street_types_long|secondary_units)\.txt' \
    "${REPO_ROOT}/docs/locale-contribution-guide.md"

# The contributor guides name files and classes so that a reader can open them. Each name in backticks
# that looks like a repository path, a core path or a test class must still exist, so a rename or deletion
# fails here instead of leaving the guides pointing at nothing. Example commits from before the move are
# links to kRandom's history, which this repository does not contain.
CONTRIBUTOR_GUIDES=(
    "AGENTS.md"
    "docs/development/architecture.md"
    "docs/development/determinism-and-compatibility.md"
    "docs/development/adding-a-generator.md"
    "docs/development/testing.md"
)
CORE_MAIN="core/src/main/java/io/github/frikit/rdg"
CORE_TEST="core/src/test/java/io/github/frikit/rdg"
SOURCE_CLASSES="$(find "${REPO_ROOT}" -path '*/build' -prune -o -path '*/src/*' \
    \( -name '*.java' -o -name '*.kt' \) -print | sed -E 's#.*/##; s#\.(java|kt)$##' | sort -u)"
guide_names_exist() {
    local guide="$1" token
    [[ -f "${REPO_ROOT}/${guide}" ]] || fail "${guide} is missing"
    while IFS= read -r token; do
        # Placeholders such as <module>, X or a wildcard name a pattern, not a file.
        [[ "${token}" == *[\<\>\*\ ]* ]] && continue
        if [[ "${token}" =~ ^(core|jackson|junit|spring-boot-starter|kotest-extensions|kotlin-dsl|bom|buildSrc|scripts|docs|docs-site|gradle|examples|examples-e2e|benchmarks|\.github)/ ]]; then
            [[ -e "${REPO_ROOT}/${token%/}" ]] || fail "${guide} names ${token}, which does not exist"
        elif [[ "${token}" =~ ^(generator|internal)(/[A-Za-z0-9_]+)*/?(\.java)?$ ]]; then
            local path="${token%/}"
            [[ -e "${REPO_ROOT}/${CORE_MAIN}/${path}" || -e "${REPO_ROOT}/${CORE_TEST}/${path}" \
                || -e "${REPO_ROOT}/${CORE_MAIN}/${path}.java" || -e "${REPO_ROOT}/${CORE_TEST}/${path}.java" ]] \
                || fail "${guide} names ${token}, which is not under ${CORE_MAIN} or ${CORE_TEST}"
        elif [[ "${token}" =~ ^[A-Z][A-Za-z0-9]*Test$ && ! "${token}" =~ ^X[A-Z] ]]; then
            grep -Fxq "${token}" <<< "${SOURCE_CLASSES}" || fail "${guide} names test class ${token}, which does not exist"
        fi
    done < <(grep -oE '`[^`]+`' "${REPO_ROOT}/${guide}" | tr -d '`' | sort -u)
}
for guide in "${CONTRIBUTOR_GUIDES[@]}"; do
    guide_names_exist "${guide}"
done
for module in "${modules[@]}"; do
    grep -Fq "\`${module}/\`" "${REPO_ROOT}/AGENTS.md" || fail "AGENTS.md repository layout does not list ${module}/"
done

echo "Documentation facts verified: ${DOCUMENTED_VERSION} release docs, ${DEVELOPMENT_VERSION} development, ${#modules[@]} modules, ${ACTUAL_TOTAL} locale variants."
