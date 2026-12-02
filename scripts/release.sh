#!/usr/bin/env bash
# Build a signed release APK and publish it as a GitHub release that the in-app updater picks up.
#
# Before running: bump versionCode AND versionName in app/build.gradle.kts.
# Usage: scripts/release.sh "Short release notes"
#
# Needs: JDK 17, gh signed in, and the release key from ~/.gradle/gradle.properties
# (GRAV_KEYSTORE, GRAV_KEYSTORE_PASSWORD, GRAV_KEY_ALIAS, GRAV_KEY_PASSWORD).
# Every release MUST be signed with that same key, or phones will refuse the update.
set -euo pipefail
cd "$(dirname "$0")/.."
export JAVA_HOME="${JAVA_HOME:-/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home}"

grep -q '^GRAV_KEYSTORE=' ~/.gradle/gradle.properties || { echo "Release key not configured in ~/.gradle/gradle.properties" >&2; exit 1; }
VERSION=$(sed -n 's/.*versionName = "\([^"]*\)".*/\1/p' app/build.gradle.kts | head -1)
TAG="v$VERSION"
NOTES="${1:-GRAV $VERSION}"

if gh release view "$TAG" >/dev/null 2>&1; then echo "$TAG already exists. Bump versionCode/versionName first." >&2; exit 1; fi

./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleRelease
APK=app/build/outputs/apk/release/app-release.apk
[ -f "$APK" ] || { echo "Signed APK not found (is the release key configured?)" >&2; exit 1; }
OUT="app/build/outputs/apk/release/grav-$VERSION.apk"
cp "$APK" "$OUT"

git tag -a "$TAG" -m "GRAV $VERSION" 2>/dev/null || true
git push origin "$TAG"
gh release create "$TAG" "$OUT" --title "GRAV $VERSION" --notes "$NOTES"
echo "Published $TAG. Phones on an older version can now tap Settings → Check for updates."
