#!/usr/bin/env bash
# Jednokomendowe pobranie, przygotowanie srodowiska i zbudowanie projektu Matura
# na MacBooku (macOS) ALBO na maszynie Linux / Google Cloud VM (Debian/Ubuntu):
#
#   curl -fsSL https://raw.githubusercontent.com/kubakozub/Matura/kmp-ios/tools/bootstrap.sh | bash
#
# Opcjonalne zmienne srodowiskowe:
#   MATURA_DIR   — katalog docelowy (domyslnie: ./Matura)
#   MATURA_REF   — galaz do pobrania (domyslnie: kmp-ios)
set -euo pipefail

REPO_URL="https://github.com/kubakozub/Matura.git"
BRANCH="${MATURA_REF:-kmp-ios}"
TARGET_DIR="${MATURA_DIR:-$PWD/Matura}"

say() { printf '\n\033[1;32m==> %s\033[0m\n' "$*"; }

OS="$(uname -s)"

if [ "$OS" = "Linux" ]; then
    say "Sprawdzanie narzedzi systemowych (Linux / Google Cloud VM)"
    BRAKUJE=()
    for cmd in git curl unzip; do
        command -v "$cmd" >/dev/null 2>&1 || BRAKUJE+=("$cmd")
    done
    if ! command -v javac >/dev/null 2>&1; then
        BRAKUJE+=("openjdk-17-jdk")
    fi
    if [ "${#BRAKUJE[@]}" -gt 0 ] && command -v apt-get >/dev/null 2>&1; then
        say "Instalacja brakujacych pakietow: ${BRAKUJE[*]}"
        SUDO=""
        [ "$(id -u)" -ne 0 ] && command -v sudo >/dev/null 2>&1 && SUDO="sudo"
        $SUDO apt-get update -qq
        $SUDO env DEBIAN_FRONTEND=noninteractive apt-get install -y -qq "${BRAKUJE[@]}"
    fi
fi

say "Pobieranie repozytorium Matura (galaz: $BRANCH)"
if [ -d "$TARGET_DIR/.git" ]; then
    git -C "$TARGET_DIR" fetch origin "$BRANCH"
    git -C "$TARGET_DIR" checkout "$BRANCH"
    git -C "$TARGET_DIR" pull --ff-only origin "$BRANCH"
else
    git clone -b "$BRANCH" "$REPO_URL" "$TARGET_DIR"
fi

cd "$TARGET_DIR"

if [ "$OS" = "Darwin" ]; then
    say "Wykryto macOS — uruchamiam pelna konfiguracje projektu iOS (Xcode)"
    cd iosApp && ./setup.sh
    exit 0
fi

say "Konfiguracja Android SDK (Linux / Google Cloud)"
SDK_DIR="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$HOME/android-sdk}}"
if [ ! -d "$SDK_DIR/platforms/android-36" ]; then
    mkdir -p "$SDK_DIR/cmdline-tools"
    if [ ! -x "$SDK_DIR/cmdline-tools/latest/bin/sdkmanager" ]; then
        say "Pobieranie Android Command-Line Tools"
        TMP_ZIP="$(mktemp /tmp/cmdline-tools.XXXXXX.zip)"
        curl -fsSL "https://dl.google.com/android/repository/commandlinetools-linux-11076708_latest.zip" -o "$TMP_ZIP"
        unzip -q -o "$TMP_ZIP" -d "$SDK_DIR/cmdline-tools"
        rm -f "$TMP_ZIP"
        rm -rf "$SDK_DIR/cmdline-tools/latest"
        mv "$SDK_DIR/cmdline-tools/cmdline-tools" "$SDK_DIR/cmdline-tools/latest"
    fi
    yes | "$SDK_DIR/cmdline-tools/latest/bin/sdkmanager" --sdk_root="$SDK_DIR" --licenses >/dev/null || true
    "$SDK_DIR/cmdline-tools/latest/bin/sdkmanager" --sdk_root="$SDK_DIR" \
        "platform-tools" "platforms;android-36" "build-tools;35.0.0"
fi

printf 'sdk.dir=%s\n' "$SDK_DIR" > local.properties

say "Budowanie paczek Android (APK debug + release R8) oraz weryfikacja kodu iOS"
./gradlew --no-daemon :app:assembleDebug :app:assembleRelease :app:compileKotlinIosArm64

DEBUG_APK="$TARGET_DIR/app/build/outputs/apk/debug/app-debug.apk"
RELEASE_APK="$TARGET_DIR/app/build/outputs/apk/release/app-release-unsigned.apk"

if command -v adb >/dev/null 2>&1 && [ "$(adb devices | grep -c $'\tdevice$')" -gt 0 ]; then
    say "Wykryto podlaczony telefon Android — instaluje app-debug.apk"
    adb install -r "$DEBUG_APK"
fi

say "Gotowe!"
cat <<EOF
Katalog projektu : $TARGET_DIR
APK do instalacji: $DEBUG_APK
APK release (R8) : $RELEASE_APK

Aby wyslac wersje iOS do TestFlight / App Store prosto z chmury (bez MacBooka):
  1. Przygotuj certyfikat i klucz API na tej maszynie:
       cd "$TARGET_DIR" && ./tools/ios-cert-linux.sh
  2. Uruchom zdalne budowanie na chmurowym Macu w GitHub Actions:
       gh workflow run ios-appstore.yml --ref $BRANCH
EOF
