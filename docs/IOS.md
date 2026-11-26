# Matura na iOS (Kotlin Multiplatform)

Od gałęzi `kmp-ios` aplikacja jest **jednym modułem Kotlin Multiplatform** (`:app`), z którego
powstają dwie aplikacje: Android (APK/AAB) i iOS (framework `MaturaKit` osadzony w aplikacji
SwiftUI z katalogu `iosApp/`). Gra, system powtórek SRS, zapis i wszystkie ekrany są napisane
**raz**, w Compose Multiplatform (`1.7.3`).

> [!IMPORTANT]
> Kod `commonMain` + `iosMain` kompiluje się na Linuksie dla `iosArm64`, `iosSimulatorArm64`
> i `iosX64`, natomiast linkowanie frameworka `MaturaKit`, konwersja audio i uruchomienie na
> symulatorze / iPhonie wymagają macOS z Xcode (sprawdza to również job `ios` w CI).

## Podział kodu

```
app/src/commonMain/   gra (GameEngine), nauka (Srs, Sesja, Trudne, Podsumowanie),
                      zapis (Repository), słownictwo (BuiltInSets), WSZYSTKIE ekrany Compose
app/src/androidMain/  MainActivity, rozpoznawanie mowy Androida (VoiceInput), MediaPlayer/TTS,
                      ToneGenerator, java.io pod zapisem (PlikiJvm), assets/ i res/
app/src/bezVoska/     domyślne spięcie rememberGlos() z silnikiem systemowym Androida
app/src/vosk/         zapasowy silnik offline Vosk (GlosZapasowy + VoskVoiceInput, -Pvosk=true)
app/src/iosMain/      MainViewController, SFSpeechRecognizer (IosGlos), AVAudioPlayer/
                      AVSpeechSynthesizer, POSIX pod zapisem (PlikiIos), NSRecursiveLock (Zamek)
iosApp/               aplikacja SwiftUI (MaturaApp.swift), Info.plist, PrivacyInfo, XcodeGen
```

Granica między kodem wspólnym a systemem to dwa pliki z deklaracjami `expect`:

- `commonMain/…/platform/Platforma.kt` — czas, log, `BuildInfo.DEBUG`, reentrant `Zamek`;
- `commonMain/…/ui/Platforma.kt` — grafika, dźwięki, głos, zgoda na mikrofon, „wstecz",
  ekrany diagnostyczne, otwieranie adresów.

### Zasoby — jedno źródło dla obu platform

| Zasób | Android | iOS |
|---|---|---|
| Grafiki pikselowe (155 PNG) | `androidMain/res/drawable-nodpi/*.png` | ten sam katalog, dołączany przez `project.yml` jako folder `drawable-nodpi` |
| Nagrania wymowy (1955 plików) | `androidMain/assets/audio/*.ogg` (Opus) | `iosApp/Generated/audio/*.m4a` (AAC) z `tools/ios-audio.sh` — `AVAudioPlayer` nie gra Ogg |
| Indeks słów → nagrań | `assets/audio/index.json` | kopia w `Generated/audio/index.json` |

Po dodaniu albo usunięciu grafiki: `python3 tools/gen-obrazy.py` (generuje `Px.kt` i
`Px.android.kt`; bezpośrednie `R.drawable.*`, żeby R8 nie wyciął grafik).

## Czym iOS różni się od Androida

| | Android | iOS |
|---|---|---|
| Rozpoznawanie mowy | drabinka silników, okno systemowe, strażnicy ciszy (+ opcjonalny Vosk) | `SFSpeechRecognizer` + `AVAudioEngine` (z obsługą słuchawek Bluetooth `AllowBluetooth` i automatycznym przejściem online, gdy brak pobranego pakietu dyktowania offline) |
| Zgody | mikrofon (`RECORD_AUDIO`) | mikrofon **i** rozpoznawanie mowy (iOS pyta osobno) |
| Słowo bez nagrania | `TextToSpeech` (`en-GB` → `en-US`) | `AVSpeechSynthesizer` (`en-GB` → `en-US`) |
| Dźwięki gry | `ToneGenerator` | systemowe dźwięki interfejsu (`AudioServicesPlaySystemSound`) |
| Przycisk WYJDŹ w menu | jest | brak — aplikacje iOS nie zamykają się same (wytyczne Apple) |
| „Wstecz" w grze | przycisk ekranowy **Wróć** + gest systemowy | przycisk ekranowy **Wróć** (>= 48 × 48 dp) na każdym ekranie, także na planszy CLASSIC |
| Test mowy / mikrofonu (debug) | pełna matryca diagnostyczna | dwujęzyczna informacja o zarządzaniu mową przez iOS |
| Katalog danych | `Context.filesDir` | `Library/Application Support/Matura` |

## Pierwsze uruchomienie (Mac)

Wymagania: macOS, Xcode 15 lub nowszy, Homebrew. Resztę doinstaluje skrypt:

```bash
cd iosApp && ./setup.sh
```

Skrypt sprawdza Xcode, instaluje `openjdk@17`, `xcodegen` i `ffmpeg`, konwertuje nagrania,
kompiluje framework Kotlina, generuje `Matura.xcodeproj` i otwiera go w Xcode. Potem:

1. Target **Matura** → *Signing & Capabilities* → *Team* (albo `DEVELOPMENT_TEAM`
   w `iosApp/Configuration/Config.xcconfig`).
2. Symulator albo podłączony iPhone → **Run** (⌘R).

Projekt Xcode **nie jest w repozytorium** — źródłem prawdy jest `iosApp/project.yml`.
Po jego zmianie: `cd iosApp && xcodegen generate`.

## Sprawdzanie bez Maca

```bash
./gradlew :app:compileKotlinIosArm64 :app:compileKotlinIosSimulatorArm64 :app:compileKotlinIosX64
```

Działa na Linuksie i Windows dzięki `kotlin.native.enableKlibsCrossCompilation=true`.

## Wydanie w App Store

1. **Identyfikator** `com.matura.app` zarejestrować w Apple Developer i App Store Connect.
2. **Wersja** — `MARKETING_VERSION` i `CURRENT_PROJECT_VERSION` w `iosApp/project.yml`
   trzymamy równo z `versionName` / `versionCode` z `app/build.gradle.kts`
   (**0.9.19 / 36**). Przy każdym wydaniu zmienić **oba** pliki.
3. Xcode → *Any iOS Device* → **Product → Archive** → *Distribute App* → TestFlight.
4. **Prywatność**: `PrivacyInfo.xcprivacy` deklaruje brak śledzenia i zbierania danych
   (`NSPrivacyAccessedAPICategoryFileTimestamp` — `C617.1`), a `Info.plist` zawiera polskie
   i spójne z polityką opisy `NSMicrophoneUsageDescription` i `NSSpeechRecognitionUsageDescription`
   oraz `ITSAppUsesNonExemptEncryption = false`.

### Kontrola przed pierwszym TestFlightem

Na prawdziwym iPhonie:

- [ ] start aplikacji, menu, ekran DZISIEJSZE 5 MINUT (oba kroki do `RUNDA UKOŃCZONA`), 4 tryby gry i `PodsumowanieRundy` z przyciskiem `POPRAW`;
- [ ] grafiki pikselowe ostre (`FilterQuality.None`) i font bitmapowy z polskimi znakami;
- [ ] wymowa: słowo z pakietu (nagranie AAC) i słowo z własnego zestawu (`AVSpeechSynthesizer`);
- [ ] tryb głosowy: obie zgody, odmowa → przejście do Ustawień, nasłuch PL i EN (także ze słuchawkami Bluetooth oraz bez internetu);
- [ ] wyjście przyciskiem **Wróć** z planszy CLASSIC i wszystkich pozostałych trybów;
- [ ] zapis: zagraj, zamknij aplikację, uruchom ponownie — postęp i sesja zostają;
- [ ] notch / Dynamic Island / pasek domowy i klawiatura systemowa nie zasłaniają treści (brak podwójnego podnoszenia widoku);
- [ ] iPhone i iPad w poziomie: układ dwukolumnowy na planszy i na ekranach końca gry.

## Kontrola wydania Androida

Od 0.9.19 wydanie Androida przechodzi przez **R8 + shrinkResources**:

```bash
./gradlew :app:lintDebug :app:testDebugUnitTest :app:testReleaseUnitTest :app:bundleRelease
```

Przed wysłaniem do Google Play sprawdź na telefonie paczkę **release**:

- [ ] rundy wszystkich czterech trybów oraz `PodsumowanieRundy` i krótka poprawka (`POPRAW`);
- [ ] zapis i odczyt po ponownym uruchomieniu (`kotlinx.serialization` + `ZapisException`);
- [ ] edytor zestawów: nowy zestaw, edycja, zamiana stron, usunięcie;
- [ ] wymowa (nagranie `.ogg` i `TextToSpeech`) oraz tryb głosowy;
- [ ] wariant `-Pvosk=true` (jeśli publikowany): przejęcie nasłuchu przez `GlosZapasowy` / `VoskVoiceInput`.
