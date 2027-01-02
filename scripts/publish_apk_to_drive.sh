#!/usr/bin/env bash
set -euo pipefail

# Builds (optional --build) using the persistent release keystore (auto-fetched from
# Google Drive's private "PhoneAgent-Signing-Private" folder if not cached locally),
# uploads PhoneAgent-AI-v<version>-release.apk to Google Drive, and trashes any older
# PhoneAgent-AI-*.apk versions.

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "$SCRIPT_DIR/.." && pwd)"
cd "$REPO_ROOT"

SIGN_DIR="$HOME/.config/phoneagent-signing"
KS_PATH="$SIGN_DIR/phoneagent-release.jks"
ENV_FILE="$SIGN_DIR/signing.env"

gdrive_retry() {
  local attempt=1
  local max_attempts=5
  while true; do
    if out="$("$@" 2>&1)"; then
      printf '%s\n' "$out"
      return 0
    fi
    if [[ "$attempt" -ge "$max_attempts" ]]; then
      printf '%s\n' "$out" >&2
      return 1
    fi
    sleep $((attempt * 4))
    attempt=$((attempt + 1))
  done
}

ensure_signing_keystore() {
  if [[ -f "$KS_PATH" && -f "$ENV_FILE" ]]; then
    return 0
  fi
  mkdir -p "$SIGN_DIR"
  chmod 700 "$SIGN_DIR"
  echo "Fetching persistent signing keystore from Google Drive..."
  local folder_id
  folder_id="$(gdrive_retry gdrive readonly search --name-exact "PhoneAgent-Signing-Private" --type folder --json | jq -r '.[0].id // empty')"
  if [[ -z "$folder_id" ]]; then
    echo "Warning: PhoneAgent-Signing-Private folder not found in Google Drive; falling back to debug keystore." >&2
    return 1
  fi
  local ks_id env_id
  ks_id="$(gdrive_retry gdrive readonly search --parent-id "$folder_id" --name-exact "phoneagent-release.jks" --json | jq -r '.[0].id // empty')"
  env_id="$(gdrive_retry gdrive readonly search --parent-id "$folder_id" --name-exact "signing.env" --json | jq -r '.[0].id // empty')"
  if [[ -z "$ks_id" || -z "$env_id" ]]; then
    echo "Warning: signing files missing in PhoneAgent-Signing-Private; falling back to debug keystore." >&2
    return 1
  fi
  gdrive_retry gdrive readonly download "$ks_id" --out "$KS_PATH" >/dev/null
  gdrive_retry gdrive readonly download "$env_id" --out "$ENV_FILE" >/dev/null
  chmod 600 "$KS_PATH" "$ENV_FILE"
  return 0
}

if [[ "${1:-}" == "--build" ]]; then
  if ensure_signing_keystore; then
    set -a
    # shellcheck disable=SC1090
    source "$ENV_FILE"
    export PHONEAGENT_KEYSTORE_PATH="$KS_PATH"
    set +a
    echo "Building release APK with persistent signing keystore..."
  fi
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
OLD_IDS="$(gdrive_retry gdrive readonly search --name-contains "PhoneAgent-AI-" --json | jq -r '.[] | select(.name | endswith(".apk")) | .id')"

echo "Uploading ${TARGET_NAME} to Google Drive..."
UPLOAD_OUT="$(gdrive_retry gdrive mutate upload "$STAGE_PATH" --mime-type "application/vnd.android.package-archive")"
echo "$UPLOAD_OUT"

# Trash older PhoneAgent-AI-*.apk files only after upload succeeds
if [[ -n "$OLD_IDS" ]]; then
  while IFS= read -r fid; do
    [[ -z "$fid" ]] && continue
    echo "Trashing old APK file ID: $fid"
    gdrive_retry gdrive mutate trash "$fid"
  done <<< "$OLD_IDS"
fi

rm -f "$STAGE_PATH"
echo "Done: ${TARGET_NAME} published to Google Drive and old versions removed."
