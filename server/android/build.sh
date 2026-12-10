#!/bin/bash
# Copyright (C) Dittobuffer Contributors
# Copyright (C) chucny
# Copyright (C) gekkedavi
#
# This file is part of Dittobuffer. It is distributed under the GNU General
# Public License v3.0 (see LICENSE). The copyright notices in this file must
# be preserved in all copies, forks, and derivative works. Removing or
# altering these notices violates the license and copyright law.

# Build the APK with the project-local toolchain. No Android Studio, no admin.
#
# The APK is deliberately small: it carries the server bootstrap only. The
# ~8 GB game payload is imported through Settings/Home as payload.zip, and the
# ~190 MB game client is imported separately as an APK.
set -euo pipefail
cd "$(dirname "$0")"
TOOLS="$(cd ../.private/toolchain && pwd)"
export JAVA_HOME="$TOOLS/jdk21"
export ANDROID_HOME="$TOOLS/sdk"
export ANDROID_SDK_ROOT="$ANDROID_HOME"
GRADLE="$TOOLS/gradle-8.9/bin/gradle"
# Chaquopy 17 requires exactly Python 3.10 as its build interpreter, so the
# toolchain carries a private per-user 3.10 (no admin, no system changes).
# Chaquopy needs a Windows path (C:/...); MSYS /c/... becomes a relative
# path inside Gradle and fails with "not a valid Python 3.10 command".
TOOLS_WIN="$(cygpath -m "$TOOLS")"
export BUILD_PYTHON="${BUILD_PYTHON:-$TOOLS_WIN/python310/python.exe}"

if [ ! -x "$GRADLE" ]; then
  echo "missing $GRADLE" >&2
  exit 1
fi

py make_bootstrap.py

# payload.zip is imported at runtime, never packaged. Rebuilding 8 GiB on every
# APK iteration is pointless, so an existing archive is reused unless asked.
ZIP="../apk/built/payload.zip"
if [ "${SKIP_PAYLOAD_ZIP:-0}" != "1" ] && [ ! -f "$ZIP" ]; then
  py make_payload_bundle.py
fi
if [ ! -f "$ZIP" ]; then
  echo "warning: $ZIP missing; the app will need Import payload.zip" >&2
fi

# The client is imported separately. Never let a stale 190 MB asset sneak back
# into the APK: build.sh used to copy it here on every run.
rm -rf app/src/main/assets/client

# One ABI only: the Pixel is arm64 and this keeps the APK small.
"$GRADLE" --no-daemon :app:assembleDebug "$@"

APK="app/build/outputs/apk/debug/app-debug.apk"
mkdir -p ../apk/built
rm -f ../apk/built/dittobuffer-mobile-base.apk ../apk/built/Dittobuffer-1.0.8.apk
cp "$APK" ../apk/built/dittobuffer-mobile-base.apk
cp "$APK" ../apk/built/Dittobuffer-1.0.8.apk
ls -la ../apk/built | awk '{printf "%12s  %s\n", $5, $9}'
