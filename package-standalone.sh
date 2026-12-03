#!/usr/bin/env bash
# Builds self-contained zips (jar + a trimmed Java runtime) that run on machines without Java.
# Usage: ./package-standalone.sh [platform...]
#   platforms: linux-x64 linux-aarch64 windows-x64 mac-x64 mac-aarch64   (default: linux-x64 windows-x64 mac-aarch64)
# Output: target/dist/cpi-rule-checker-<version>-<platform>.zip
set -euo pipefail
DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
cd "$DIR"

JAVA_FEATURE=17
MODULES="java.base,java.xml"   # from: jdeps --print-module-deps --ignore-missing-deps target/cpi-rule-checker.jar
PLATFORMS=("$@")
[[ ${#PLATFORMS[@]} -eq 0 ]] && PLATFORMS=(linux-x64 windows-x64 mac-aarch64)

command -v jlink >/dev/null || { echo "jlink not found: a JDK $JAVA_FEATURE+ is required to package." >&2; exit 1; }

./mvnw -B -q package -DskipTests
VERSION="$(./mvnw -B -q help:evaluate -Dexpression=project.version -DforceStdout)"
JAR="target/cpi-rule-checker.jar"
WORK="target/standalone"
DIST="target/dist"
mkdir -p "$WORK/jdks" "$DIST"

for P in "${PLATFORMS[@]}"; do
  OS="${P%-*}"; ARCH="${P#*-}"
  echo "== $P"

  # jlink needs the target platform's jmods, so fetch that platform's JDK (cached in target/).
  JDK_DIR="$WORK/jdks/$P"
  if [[ ! -d "$JDK_DIR" ]]; then
    EXT=tar.gz; [[ $OS == windows ]] && EXT=zip
    ARCHIVE="$WORK/jdks/$P.$EXT"
    curl -fsSL --retry 3 -o "$ARCHIVE" \
      "https://api.adoptium.net/v3/binary/latest/$JAVA_FEATURE/ga/$OS/$ARCH/jdk/hotspot/normal/eclipse"
    mkdir -p "$JDK_DIR.tmp"
    if [[ $EXT == zip ]]; then unzip -q "$ARCHIVE" -d "$JDK_DIR.tmp"; else tar -xzf "$ARCHIVE" -C "$JDK_DIR.tmp"; fi
    mv "$JDK_DIR.tmp" "$JDK_DIR"; rm -f "$ARCHIVE"
  fi
  JMODS="$(find "$JDK_DIR" -type d -name jmods | head -1)"

  NAME="cpi-rule-checker-$VERSION-$P"
  OUT="$WORK/$NAME"
  rm -rf "$OUT"; mkdir -p "$OUT"
  jlink --module-path "$JMODS" --add-modules "$MODULES" --output "$OUT/runtime" \
    --strip-java-debug-attributes --no-header-files --no-man-pages --compress=2
  cp "$JAR" "$OUT/"
  cp README.md "$OUT/"

  if [[ $OS == windows ]]; then
    printf '%s\r\n' '@echo off' \
      'rem Runs the CPI Rule Checker with the bundled Java runtime.' \
      'rem Usage: cpi-rule-checker.bat [options] ^<iflow-or-package.zip ^| folder^>...' \
      '"%~dp0runtime\bin\java.exe" -jar "%~dp0cpi-rule-checker.jar" %*' > "$OUT/cpi-rule-checker.bat"
  else
    cat > "$OUT/cpi-rule-checker" <<'EOF'
#!/bin/sh
# Runs the CPI Rule Checker with the bundled Java runtime.
# Usage: ./cpi-rule-checker [options] <iflow-or-package.zip | folder>...
DIR="$(cd "$(dirname "$0")" && pwd)"
exec "$DIR/runtime/bin/java" -jar "$DIR/cpi-rule-checker.jar" "$@"
EOF
    chmod +x "$OUT/cpi-rule-checker"
  fi

  rm -f "$DIST/$NAME.zip"
  (cd "$WORK" && zip -qr -y "$OLDPWD/$DIST/$NAME.zip" "$NAME")
  echo "   -> $DIST/$NAME.zip ($(du -h "$DIST/$NAME.zip" | cut -f1))"
done
