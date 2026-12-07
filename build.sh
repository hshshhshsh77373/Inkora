#!/usr/bin/env bash
set -euo pipefail

# Inkora Release APK Builder
# Automatically handles missing tools/files (SDK, Gradle, .env), builds release APK,
# signs exclusively with my-release-key.jks (alias: my-key), verifies signature,
# and copies the single signed release APK to the repository root.

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
cd "$ROOT_DIR"

KEYSTORE_FILE="${KEYSTORE_PATH:-$ROOT_DIR/my-release-key.jks}"
KEYSTORE_PASS="${STORE_PASSWORD:-Sh@090609}"
KEY_PASS="${KEY_PASSWORD:-$KEYSTORE_PASS}"
KEY_ALIAS_NAME="${KEY_ALIAS:-my-key}"
REQUIRED_APPLICATION_ID="com.shakti.inkora"
APP_GRADLE_FILE="$ROOT_DIR/app/build.gradle.kts"
OUTPUT_ROOT_APK="$ROOT_DIR/Inkora-release.apk"

log() {
  printf '\n[Inkora Build] %s\n' "$1"
}

fail() {
  printf '\n[Inkora Build ERROR] %s\n' "$1" >&2
  exit 1
}

download_file() {
  local url="$1"
  local dest="$2"
  if command -v curl >/dev/null 2>&1; then
    curl -fsSL "$url" -o "$dest"
  elif command -v wget >/dev/null 2>&1; then
    wget -q "$url" -O "$dest"
  else
    fail "Neither curl nor wget is available to download $url"
  fi
}

# 0. Enforce required applicationId (com.shakti.inkora) under all conditions
log "Enforcing applicationId = \"$REQUIRED_APPLICATION_ID\"..."
if [[ ! -f "$APP_GRADLE_FILE" ]]; then
  fail "App Gradle file not found at: $APP_GRADLE_FILE"
fi
if ! grep -qE "applicationId[[:space:]]*=[[:space:]]*\"${REQUIRED_APPLICATION_ID}\"" "$APP_GRADLE_FILE"; then
  sed -i -E "s|(applicationId[[:space:]]*=[[:space:]]*\")[^\"]*(\")|\1${REQUIRED_APPLICATION_ID}\2|g" "$APP_GRADLE_FILE"
  sed -i -E "s|(applicationId[[:space:]]+\")[^\"]*(\")|\1${REQUIRED_APPLICATION_ID}\2|g" "$APP_GRADLE_FILE"
  log "Updated applicationId in $APP_GRADLE_FILE to \"$REQUIRED_APPLICATION_ID\"."
fi
grep -qE "applicationId[[:space:]]*=[[:space:]]*\"${REQUIRED_APPLICATION_ID}\"" "$APP_GRADLE_FILE" \
  || fail "Failed to enforce applicationId = \"$REQUIRED_APPLICATION_ID\" in $APP_GRADLE_FILE"
log "Verified applicationId is \"$REQUIRED_APPLICATION_ID\"."

# 1. Verify keystore exists and credentials are valid
log "Checking release keystore..."
if [[ ! -f "$KEYSTORE_FILE" ]]; then
  fail "Release keystore not found at: $KEYSTORE_FILE"
fi

if command -v keytool >/dev/null 2>&1; then
  keytool -list -keystore "$KEYSTORE_FILE" -storepass "$KEYSTORE_PASS" -alias "$KEY_ALIAS_NAME" >/dev/null 2>&1 \
    || fail "Keystore verification failed for alias '$KEY_ALIAS_NAME' in $KEYSTORE_FILE"
  log "Verified keystore ($KEYSTORE_FILE) with alias '$KEY_ALIAS_NAME'."
fi

# 2. Ensure .env exists (required by secrets-gradle-plugin if absent)
if [[ ! -f "$ROOT_DIR/.env" ]]; then
  if [[ -f "$ROOT_DIR/.env.example" ]]; then
    cp "$ROOT_DIR/.env.example" "$ROOT_DIR/.env"
    log "Created missing .env from .env.example."
  else
    : > "$ROOT_DIR/.env"
    log "Created empty .env."
  fi
fi

# 3. Ensure Java is available
if ! command -v java >/dev/null 2>&1; then
  for candidate in /usr/lib/jvm/java-21-openjdk* /usr/lib/jvm/java-17-openjdk* /usr/lib/jvm/default-java; do
    if [[ -x "$candidate/bin/java" ]]; then
      export JAVA_HOME="$candidate"
      export PATH="$JAVA_HOME/bin:$PATH"
      break
    fi
  done
fi
command -v java >/dev/null 2>&1 || fail "Java JDK is required but not installed."

# 4. Ensure Android SDK & required build-tools / platform are available
if [[ -z "${ANDROID_SDK_ROOT:-}" ]]; then
  if [[ -n "${ANDROID_HOME:-}" && -d "$ANDROID_HOME" ]]; then
    export ANDROID_SDK_ROOT="$ANDROID_HOME"
  else
    for sdk_candidate in /opt/android/sdk "$HOME/Android/Sdk" "$HOME/android-sdk" /usr/local/lib/android/sdk; do
      if [[ -d "$sdk_candidate" ]]; then
        export ANDROID_SDK_ROOT="$sdk_candidate"
        break
      fi
    done
  fi
fi

if [[ -z "${ANDROID_SDK_ROOT:-}" ]]; then
  export ANDROID_SDK_ROOT="$HOME/android-sdk"
  mkdir -p "$ANDROID_SDK_ROOT/cmdline-tools"
  log "Android SDK not found. Downloading Android command-line tools..."
  CMDLINE_ZIP="$(mktemp /tmp/cmdline-tools.XXXXXX.zip)"
  download_file "https://dl.google.com/android/repository/commandlinetools-linux-11076708_latest.zip" "$CMDLINE_ZIP"
  TMP_EXTRACT="$(mktemp -d /tmp/cmdline-extract.XXXXXX)"
  unzip -q "$CMDLINE_ZIP" -d "$TMP_EXTRACT"
  rm -f "$CMDLINE_ZIP"
  mv "$TMP_EXTRACT/cmdline-tools" "$ANDROID_SDK_ROOT/cmdline-tools/latest"
  rm -rf "$TMP_EXTRACT"
fi

export ANDROID_HOME="$ANDROID_SDK_ROOT"
export PATH="$ANDROID_SDK_ROOT/platform-tools:$ANDROID_SDK_ROOT/cmdline-tools/latest/bin:$PATH"

SDKMANAGER_BIN=""
if command -v sdkmanager >/dev/null 2>&1; then
  SDKMANAGER_BIN="$(command -v sdkmanager)"
elif [[ -x "$ANDROID_SDK_ROOT/cmdline-tools/latest/bin/sdkmanager" ]]; then
  SDKMANAGER_BIN="$ANDROID_SDK_ROOT/cmdline-tools/latest/bin/sdkmanager"
fi

if [[ -n "$SDKMANAGER_BIN" ]]; then
  MISSING_PACKAGES=()
  [[ ! -d "$ANDROID_SDK_ROOT/platforms/android-36" ]] && MISSING_PACKAGES+=("platforms;android-36")
  [[ ! -d "$ANDROID_SDK_ROOT/build-tools/36.0.0" ]] && MISSING_PACKAGES+=("build-tools;36.0.0")
  [[ ! -d "$ANDROID_SDK_ROOT/platform-tools" ]] && MISSING_PACKAGES+=("platform-tools")

  if [[ ${#MISSING_PACKAGES[@]} -gt 0 ]]; then
    log "Installing missing Android SDK packages: ${MISSING_PACKAGES[*]}"
    yes | "$SDKMANAGER_BIN" --sdk_root="$ANDROID_SDK_ROOT" --licenses >/dev/null 2>&1 || true
    "$SDKMANAGER_BIN" --sdk_root="$ANDROID_SDK_ROOT" "${MISSING_PACKAGES[@]}"
  fi
fi

# 5. Resolve Gradle runner (project wrapper -> system gradle -> auto-download matching distribution)
GRADLE_CMD=""
if [[ -x "$ROOT_DIR/gradlew" && -f "$ROOT_DIR/gradle/wrapper/gradle-wrapper.jar" ]]; then
  GRADLE_CMD="$ROOT_DIR/gradlew"
elif command -v gradle >/dev/null 2>&1; then
  GRADLE_CMD="$(command -v gradle)"
else
  GRADLE_VERSION="9.3.1"
  if [[ -f "$ROOT_DIR/gradle/wrapper/gradle-wrapper.properties" ]]; then
    PARSED_VER="$(sed -n 's/.*gradle-\([0-9.]*\)-.*\.zip.*/\1/p' "$ROOT_DIR/gradle/wrapper/gradle-wrapper.properties" | head -n 1)"
    [[ -n "$PARSED_VER" ]] && GRADLE_VERSION="$PARSED_VER"
  fi
  LOCAL_GRADLE_DIR="$ROOT_DIR/.gradle-dist/gradle-$GRADLE_VERSION"
  if [[ ! -x "$LOCAL_GRADLE_DIR/bin/gradle" ]]; then
    log "Gradle not found. Downloading Gradle $GRADLE_VERSION..."
    mkdir -p "$ROOT_DIR/.gradle-dist"
    GRADLE_ZIP="$(mktemp /tmp/gradle-dist.XXXXXX.zip)"
    download_file "https://services.gradle.org/distributions/gradle-${GRADLE_VERSION}-bin.zip" "$GRADLE_ZIP"
    unzip -q "$GRADLE_ZIP" -d "$ROOT_DIR/.gradle-dist"
    rm -f "$GRADLE_ZIP"
    chmod +x "$LOCAL_GRADLE_DIR/bin/gradle"
  fi
  GRADLE_CMD="$LOCAL_GRADLE_DIR/bin/gradle"
fi
log "Using Gradle: $GRADLE_CMD"

# 6. Build signed release APK using temporary init script targeting my-release-key.jks
INIT_SCRIPT="$(mktemp /tmp/snapedge-signing.XXXXXX.gradle)"
cleanup() {
  rm -f "$INIT_SCRIPT"
}
trap cleanup EXIT

cat > "$INIT_SCRIPT" << 'EOF'
allprojects {
    afterEvaluate { project ->
        if (project.plugins.hasPlugin("com.android.application")) {
            def ksPath = System.getenv("SNAPEDGE_KEYSTORE_PATH")
            def ksPass = System.getenv("SNAPEDGE_STORE_PASSWORD")
            def keyAliasName = System.getenv("SNAPEDGE_KEY_ALIAS")
            def keyPass = System.getenv("SNAPEDGE_KEY_PASSWORD")
            project.android.signingConfigs {
                release {
                    storeFile = project.file(ksPath)
                    storePassword = ksPass
                    keyAlias = keyAliasName
                    keyPassword = keyPass
                }
            }
        }
    }
}
EOF

export SNAPEDGE_KEYSTORE_PATH="$KEYSTORE_FILE"
export SNAPEDGE_STORE_PASSWORD="$KEYSTORE_PASS"
export SNAPEDGE_KEY_ALIAS="$KEY_ALIAS_NAME"
export SNAPEDGE_KEY_PASSWORD="$KEY_PASS"

log "Building signed release APK (:app:assembleRelease)..."
"$GRADLE_CMD" \
  --no-daemon \
  --no-configuration-cache \
  --max-workers="${GRADLE_MAX_WORKERS:-1}" \
  -Dorg.gradle.jvmargs="${GRADLE_JVM_ARGS:--Xmx2g -Dfile.encoding=UTF-8}" \
  --init-script "$INIT_SCRIPT" \
  :app:assembleRelease

# 7. Locate the single signed release APK and copy it to project root
RELEASE_APK_DIR="$ROOT_DIR/app/build/outputs/apk/release"
BUILT_APK="$(find "$RELEASE_APK_DIR" -maxdepth 1 -type f -name '*.apk' ! -name '*-unsigned.apk' | head -n 1 || true)"

if [[ -z "$BUILT_APK" || ! -f "$BUILT_APK" ]]; then
  fail "Signed release APK was not produced in $RELEASE_APK_DIR"
fi

# Keep strictly a single release APK at project root
find "$ROOT_DIR" -maxdepth 1 -type f -name '*.apk' -delete
cp -f "$BUILT_APK" "$OUTPUT_ROOT_APK"

# 8. Verify APK package ID (com.shakti.inkora) and signature
AAPT2_BIN="$(find "$ANDROID_SDK_ROOT/build-tools" -name 'aapt2' -type f 2>/dev/null | sort -V | tail -n 1 || true)"
if [[ -n "$AAPT2_BIN" && -x "$AAPT2_BIN" ]]; then
  PACKAGED_ID="$("$AAPT2_BIN" dump packagename "$OUTPUT_ROOT_APK" 2>/dev/null | tr -d '\r\n' || true)"
  if [[ "$PACKAGED_ID" != "$REQUIRED_APPLICATION_ID" ]]; then
    fail "Built APK package ID is '$PACKAGED_ID' instead of '$REQUIRED_APPLICATION_ID'"
  fi
  log "Verified packaged applicationId: $PACKAGED_ID"
fi

APKSIGNER_BIN="$(find "$ANDROID_SDK_ROOT/build-tools" -name 'apksigner' -type f 2>/dev/null | sort -V | tail -n 1 || true)"
if [[ -n "$APKSIGNER_BIN" && -x "$APKSIGNER_BIN" ]]; then
  log "Verifying release signature with apksigner..."
  "$APKSIGNER_BIN" verify --print-certs "$OUTPUT_ROOT_APK"
else
  log "Note: apksigner not found in build-tools; skipping post-verify."
fi

log "SUCCESS! Signed release APK ($REQUIRED_APPLICATION_ID) copied to: $OUTPUT_ROOT_APK"
ls -lh "$OUTPUT_ROOT_APK"
