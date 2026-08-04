#!/usr/bin/env bash
#═══════════════════════════════════════════════════════════════════════════════
# SIMJOT RUN SCRIPT
#═══════════════════════════════════════════════════════════════════════════════
# Builds (if needed) and runs Simjot with proper Java configuration.
#
# Usage:
#   ./run.sh [options] [-- java-args]
#
# Options:
#   --no-build    Skip building, use existing JAR
#   --build       Force rebuild (default if JAR missing)
#   --no-native   Run without native library (pure Java mode)
#   --            Pass remaining args to Java
#═══════════════════════════════════════════════════════════════════════════════
set -euo pipefail

# Colors
GREEN='\033[0;32m'
YELLOW='\033[1;33m'
CYAN='\033[0;36m'
NC='\033[0m'

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
PROJECT_DIR="${ROOT}/Simjot"
POM_FILE="${PROJECT_DIR}/pom.xml"
NATIVE_DIR="${PROJECT_DIR}/src/main/native"

REQUIRED_VERSION="24"
if [[ -f "${POM_FILE}" ]]; then
  REQUIRED_VERSION="$(awk -F'[<>]' '/maven.compiler.release/{print $3; exit}' "${POM_FILE}")"
  if [[ -z "${REQUIRED_VERSION}" ]]; then
    REQUIRED_VERSION="24"
  fi
fi

java_major_version() {
  local java_bin="$1"
  local version
  version="$("${java_bin}" -version 2>&1 | awk -F'[\".]' '/version/ {print $2; exit}')"
  if [[ "${version}" == "1" ]]; then
    version="$("${java_bin}" -version 2>&1 | awk -F'[\".]' '/version/ {print $3; exit}')"
  fi
  echo "${version}"
}

java_home_ok() {
  local home="$1"
  [[ -x "${home}/bin/java" ]] || return 1
  local major
  major="$(java_major_version "${home}/bin/java")"
  [[ -n "${major}" && "${major}" -ge "${REQUIRED_VERSION}" ]]
}

resolve_maven_cmd() {
  if [[ -x "${ROOT}/mvnw" ]]; then
    echo "${ROOT}/mvnw"
    return 0
  fi
  if [[ -x "${PROJECT_DIR}/mvnw" ]]; then
    echo "${PROJECT_DIR}/mvnw"
    return 0
  fi
  if command -v mvn >/dev/null 2>&1; then
    echo "mvn"
    return 0
  fi
  return 1
}

resolve_java_home() {
  if [[ -n "${JAVA_HOME:-}" ]] && java_home_ok "${JAVA_HOME}"; then
    echo "${JAVA_HOME}"
    return 0
  fi

  if command -v /usr/libexec/java_home >/dev/null 2>&1; then
    local mac_home
    mac_home="$(/usr/libexec/java_home -v "${REQUIRED_VERSION}" 2>/dev/null || true)"
    if [[ -n "${mac_home}" ]] && java_home_ok "${mac_home}"; then
      echo "${mac_home}"
      return 0
    fi
  fi

  local candidates=(
    "/opt/homebrew/opt/openjdk@${REQUIRED_VERSION}"
    "/usr/local/opt/openjdk@${REQUIRED_VERSION}"
    "/opt/homebrew/opt/openjdk"
    "/usr/local/opt/openjdk"
    "${HOME}/.local/opt/jdk-${REQUIRED_VERSION}"
    "${HOME}/.local/opt/jdk"
  )

  # Homebrew keeps versioned JDKs keg-only. Accept newer compatible versions
  # without requiring users to create a system-wide JavaVirtualMachines symlink.
  shopt -s nullglob
  candidates+=(/opt/homebrew/opt/openjdk@* /usr/local/opt/openjdk@*)
  shopt -u nullglob

  local home
  for home in "${candidates[@]}"; do
    if java_home_ok "${home}"; then
      echo "${home}"
      return 0
    fi
  done

  for home in /usr/lib/jvm/java-"${REQUIRED_VERSION}"* /usr/lib/jvm/jdk-"${REQUIRED_VERSION}"* /usr/lib/jvm/*"${REQUIRED_VERSION}"*; do
    if [[ -d "${home}" ]] && java_home_ok "${home}"; then
      echo "${home}"
      return 0
    fi
  done

  return 1
}

JAVA_HOME="$(resolve_java_home)" || {
  echo "Simjot requires JDK ${REQUIRED_VERSION} or newer." >&2
  if command -v java >/dev/null 2>&1; then
    detected_java="$(command -v java)"
    detected_version="$(java_major_version "${detected_java}")"
    if [[ -n "${detected_version}" ]]; then
      echo "Found Java ${detected_version} at ${detected_java}, which is too old." >&2
    fi
  fi
  echo "" >&2
  if [[ "$(uname)" == "Darwin" ]] && command -v brew >/dev/null 2>&1; then
    echo "Install a compatible JDK with:" >&2
    echo "  brew install openjdk" >&2
    echo "" >&2
    echo "Then rerun ./run.sh; no JAVA_HOME change is required." >&2
  else
    echo "Install a compatible JDK or set JAVA_HOME to its installation directory." >&2
  fi
  exit 1
}
export JAVA_HOME
export PATH="${JAVA_HOME}/bin:${PATH}"

BUILD_MODE="auto"
USE_NATIVE=true
RUN_ARGS=()
while [[ $# -gt 0 ]]; do
  case "$1" in
    --no-build) BUILD_MODE="skip"; shift ;;
    --build) BUILD_MODE="force"; shift ;;
    --no-native) USE_NATIVE=false; shift ;;
    --) shift; RUN_ARGS+=("$@"); break ;;
    *) RUN_ARGS+=("$1"); shift ;;
  esac
done

#═══════════════════════════════════════════════════════════════════════════════
# CHECK NATIVE LIBRARY
#═══════════════════════════════════════════════════════════════════════════════

NATIVE_LIB=""
NATIVE_OPTS=()

native_library_matches_host() {
  local library_path="$1"

  if [[ "$(uname)" != "Darwin" ]] || ! command -v lipo >/dev/null 2>&1; then
    return 0
  fi

  local host_arch
  local library_arches
  host_arch="$(uname -m)"
  library_arches="$(lipo -archs "${library_path}" 2>/dev/null || true)"
  [[ " ${library_arches} " == *" ${host_arch} "* ]]
}

if [[ "${USE_NATIVE}" == true ]]; then
  # Detect platform-specific library name
  if [[ "$(uname)" == "Darwin" ]]; then
    LIB_NAME="libsimjot_native.dylib"
  elif [[ "$(uname)" == "Linux" ]]; then
    LIB_NAME="libsimjot_native.so"
  else
    LIB_NAME="libsimjot_native.dll"
  fi

  # Check for native library in various locations
  for loc in "${NATIVE_DIR}/${LIB_NAME}" \
             "${NATIVE_DIR}/build/${LIB_NAME}" \
             "${PROJECT_DIR}/src/main/resources/native/${LIB_NAME}"; do
    if [[ -f "${loc}" ]] && native_library_matches_host "${loc}"; then
      NATIVE_LIB="${loc}"
      break
    fi
  done

  if [[ -n "${NATIVE_LIB}" ]]; then
    NATIVE_LIB_DIR="$(dirname "${NATIVE_LIB}")"
    echo -e "${GREEN}✓${NC} Native library found: ${NATIVE_LIB}"
    
    # Add library path for FFM
    NATIVE_OPTS+=(
      "-Djava.library.path=${NATIVE_LIB_DIR}"
      "--enable-native-access=ALL-UNNAMED"
    )
    
    # Platform-specific library path
    if [[ "$(uname)" == "Darwin" ]]; then
      export DYLD_LIBRARY_PATH="${NATIVE_LIB_DIR}:${DYLD_LIBRARY_PATH:-}"
    else
      export LD_LIBRARY_PATH="${NATIVE_LIB_DIR}:${LD_LIBRARY_PATH:-}"
    fi
  else
    echo -e "${YELLOW}⚠${NC}  Native library not found. Running in pure Java mode."
    echo -e "   To enable native acceleration, run: ${CYAN}./compile-native.sh${NC}"
    echo ""
  fi
fi

is_valid_jar() {
  local jar_path="$1"
  [[ -s "${jar_path}" ]] || return 1
  "${JAVA_HOME}/bin/jar" tf "${jar_path}" >/dev/null 2>&1
}

find_latest_valid_jar() {
  local candidate
  local latest=""

  shopt -s nullglob
  local candidates=( "${PROJECT_DIR}"/target/Simjot-*.jar )
  shopt -u nullglob

  for candidate in "${candidates[@]}"; do
    if is_valid_jar "${candidate}" && { [[ -z "${latest}" ]] || [[ "${candidate}" -nt "${latest}" ]]; }; then
      latest="${candidate}"
    fi
  done

  if [[ -n "${latest}" ]]; then
    echo "${latest}"
  fi
}

build_and_publish_jar() {
  local maven_cmd="$1"
  local build_parent="${TMPDIR:-/tmp}"
  local build_dir
  local built_jar
  local publish_tmp
  local destination

  build_parent="${build_parent%/}"
  build_dir="$(mktemp -d "${build_parent}/simjot-maven-build.XXXXXX")"

  if ! "${maven_cmd}" -f "${POM_FILE}" -DskipTests -Dsimjot.build.dir="${build_dir}" package; then
    rm -rf -- "${build_dir}"
    return 1
  fi

  built_jar="$(find "${build_dir}" -maxdepth 1 -type f -name 'Simjot-*.jar' ! -name 'original-*' -print -quit)"
  if [[ -z "${built_jar}" ]] || ! is_valid_jar "${built_jar}"; then
    echo "Maven completed, but the produced Simjot JAR failed integrity validation." >&2
    rm -rf -- "${build_dir}"
    return 1
  fi

  mkdir -p "${PROJECT_DIR}/target"
  publish_tmp="$(mktemp "${PROJECT_DIR}/target/.Simjot-jar.XXXXXX")"
  cp "${built_jar}" "${publish_tmp}"
  if ! is_valid_jar "${publish_tmp}"; then
    echo "The copied Simjot JAR failed integrity validation." >&2
    rm -f -- "${publish_tmp}"
    rm -rf -- "${build_dir}"
    return 1
  fi

  destination="${PROJECT_DIR}/target/$(basename "${built_jar}")"
  mv -f -- "${publish_tmp}" "${destination}"
  rm -rf -- "${build_dir}"
  echo -e "${GREEN}✓${NC} Built and verified: ${destination}"
}

JAR_PATH="$(find_latest_valid_jar)"

SHOULD_BUILD=false
case "${BUILD_MODE}" in
  force)
    SHOULD_BUILD=true
    ;;
  skip)
    SHOULD_BUILD=false
    ;;
  auto)
    if [[ -z "${JAR_PATH}" ]]; then
      SHOULD_BUILD=true
    elif [[ "${POM_FILE}" -nt "${JAR_PATH}" ]] || find "${PROJECT_DIR}/src" -type f -newer "${JAR_PATH}" -print -quit | grep -q .; then
      SHOULD_BUILD=true
    fi
    ;;
esac

if [[ "${SHOULD_BUILD}" == true ]]; then
  MAVEN_CMD="$(resolve_maven_cmd)" || {
    echo "Maven is required to build Simjot, but neither ./mvnw nor mvn was found." >&2
    echo "Install Maven 3.8+ or add a Maven wrapper, then rerun ./run.sh --build." >&2
    exit 1
  }
  echo "Building Simjot with JDK ${REQUIRED_VERSION}+..."
  build_and_publish_jar "${MAVEN_CMD}"
  JAR_PATH="$(find_latest_valid_jar)"
fi

if [[ "${BUILD_MODE}" == "skip" && -z "${JAR_PATH}" ]]; then
  echo "No valid Simjot jar was found in ${PROJECT_DIR}/target while --no-build was requested." >&2
  echo "Run ./run.sh --build after installing Maven 3.8+." >&2
  exit 1
fi

if [[ -z "${JAR_PATH}" ]]; then
  echo "Unable to locate a valid built Simjot jar in ${PROJECT_DIR}/target." >&2
  exit 1
fi

#═══════════════════════════════════════════════════════════════════════════════
# RUN SIMJOT
#═══════════════════════════════════════════════════════════════════════════════

# Build Java command with native options
JAVA_CMD=(
  "${JAVA_HOME}/bin/java"
  -Xmx1G
  "--enable-preview"
)

# Add native library options if available
if [[ ${#NATIVE_OPTS[@]} -gt 0 ]]; then
  JAVA_CMD+=("${NATIVE_OPTS[@]}")
fi

# Add JAR and user args
JAVA_CMD+=(-jar "${JAR_PATH}")
if [[ ${#RUN_ARGS[@]} -gt 0 ]]; then
  JAVA_CMD+=("${RUN_ARGS[@]}")
fi

exec "${JAVA_CMD[@]}"
