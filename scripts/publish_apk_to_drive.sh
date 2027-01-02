#!/usr/bin/env bash
set -euo pipefail

# Builds (optional --build) and uploads PhoneAgent-AI-v<version>-release.apk to Google Drive,
# then moves any older PhoneAgent-AI-*.apk files in Google Drive to Trash.

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "$SCRIPT_DIR/.." && pwd)"
cd "$REPO_ROOT"

if [[ "${1:-}" == "--build" ]]; then
  ./gradlew assembleRelease --console=plain --no-daemon
fi

APK_SRC="app/build/outputs/apk/release/app-release.apk"
if [[ ! -f "$APK_SRC" ]]; then
  echo "Error: $APK_SRC not found. Run with --build or run ./gradlew assembleRelease first." >&2
  exit 1
fi

VERSION="$(sed -n 's/.*versionName = "\([^"]*\)".*/\1/p' app/build.gradle.kts | head -n 1)"
if [[ -z "$VERSION" ]]; then
  echo "Error: could not read versionName from app/build.gradle.kts" >&2
  exit 1
fi

TARGET_NAME="PhoneAgent-AI-v${VERSION}-release.apk"
STAGE_PATH="/tmp/${TARGET_NAME}"
cp -f "$APK_SRC" "$STAGE_PATH"

# Capture existing PhoneAgent-AI-*.apk IDs before uploading the new one
OLD_IDS="$(gdrive readonly search --name-contains "PhoneAgent-AI-" --json | jq -r '.[] | select(.name | endswith(".apk")) | .id')"

echo "Uploading ${TARGET_NAME} to Google Drive..."
UPLOAD_OUT="$(gdrive mutate upload "$STAGE_PATH" --mime-type "application/vnd.android.package-archive")"
echo "$UPLOAD_OUT"

# Trash older PhoneAgent-AI-*.apk files only after upload succeeds
if [[ -n "$OLD_IDS" ]]; then
  while IFS= read -r fid; do
    [[ -z "$fid" ]] && continue
    echo "Trashing old APK file ID: $fid"
    gdrive mutate trash "$fid"
  done <<< "$OLD_IDS"
fi

rm -f "$STAGE_PATH"
echo "Done: ${TARGET_NAME} published to Google Drive and old versions removed."
