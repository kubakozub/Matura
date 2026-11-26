#!/usr/bin/env bash
# Pierwsze uruchomienie projektu iOS na Macu. Idempotentny — mozna wolac wielokrotnie.
#
#   cd iosApp && ./setup.sh
#
# Co robi: sprawdza Xcode i JDK, doinstalowuje przez Homebrew XcodeGen i ffmpeg, konwertuje
# nagrania wymowy, generuje Matura.xcodeproj i otwiera go w Xcode.
set -euo pipefail
cd "$(dirname "$0")"

say() { printf '\n\033[1m==> %s\033[0m\n' "$*"; }

if [ "$(uname)" != "Darwin" ]; then
    echo "Ten skrypt dziala tylko na macOS (aplikacje iOS buduje wylacznie Xcode)." >&2
    exit 1
fi

say "Xcode"
if ! xcodebuild -version >/dev/null 2>&1; then
    echo "Brak Xcode albo nie wybrano narzedzi: zainstaluj Xcode z App Store, potem:" >&2
    echo "  sudo xcode-select -s /Applications/Xcode.app/Contents/Developer" >&2
    exit 1
fi
xcodebuild -version | head -1

say "Homebrew"
if ! command -v brew >/dev/null 2>&1; then
    echo "Brak Homebrew — zainstaluj z https://brew.sh i uruchom skrypt ponownie." >&2
    exit 1
fi

say "JDK 17 (Gradle buduje framework Kotlina)"
if ! /usr/libexec/java_home -v 17 >/dev/null 2>&1; then
    brew install --cask temurin@17
fi
export JAVA_HOME="$(/usr/libexec/java_home -v 17)"
echo "JAVA_HOME=$JAVA_HOME"

say "XcodeGen i ffmpeg"
command -v xcodegen >/dev/null 2>&1 || brew install xcodegen
command -v ffmpeg   >/dev/null 2>&1 || brew install ffmpeg

say "Nagrania wymowy (Ogg -> AAC)"
../tools/ios-audio.sh

say "Framework Kotlina — pierwsza kompilacja (kilka minut, potem przyrostowo)"
if [ "$(uname -m)" = "x86_64" ]; then
    (cd .. && ./gradlew :app:linkDebugFrameworkIosX64)
else
    (cd .. && ./gradlew :app:linkDebugFrameworkIosSimulatorArm64)
fi

say "Projekt Xcode"
xcodegen generate

say "Gotowe"
cat <<'TXT'
W Xcode:
  1. Matura (projekt) -> target Matura -> Signing & Capabilities -> Team: wybierz swoj zespol
     (albo wpisz DEVELOPMENT_TEAM w iosApp/Configuration/Config.xcconfig).
  2. Wybierz symulator albo podlaczony iPhone i nacisnij Run (Cmd+R).
  3. Na iPhonie za pierwszym razem: Ustawienia -> Ogolne -> VPN i urzadzenia -> zaufaj deweloperowi
     (tylko dla buildow developerskich; TestFlight i App Store tego nie wymagaja).
Wiecej: docs/IOS.md
TXT
open Matura.xcodeproj
