# Matura na iOS (Kotlin Multiplatform)

Od gałęzi `kmp-ios` aplikacja jest **jednym modułem Kotlin Multiplatform** (`:app`), z którego
powstają dwie aplikacje: Android (jak dotąd, APK/AAB) i iOS (framework `MaturaKit` osadzony
w małej aplikacji SwiftUI z katalogu `iosApp/`). Gra, nauka, zapis i wszystkie ekrany są
napisane **raz**, w Compose Multiplatform.

> [!IMPORTANT]
> Wersja na iOS **nie była jeszcze uruchomiona na iPhonie ani w symulatorze** — migracja
> powstała na Linuksie. Sprawdzone jest tyle: cały kod (`commonMain` + `iosMain`) kompiluje
> się dla `iosArm64` i `iosSimulatorArm64`, a Android przechodzi wszystkie testy.
> Linkowanie frameworka i budowa aplikacji wymagają macOS z Xcode (patrz niżej; to samo
> sprawdza job `ios` w CI).

## Podział kodu

```
app/src/commonMain/   gra (GameEngine), nauka (Srs, Sesja, Trudne), zapis (Repository),
                      słownictwo (BuiltInSets), WSZYSTKIE ekrany Compose
app/src/androidMain/  MainActivity, rozpoznawanie mowy Androida (VoiceInput), MediaPlayer/TTS,
                      ToneGenerator, java.io pod zapisem (PlikiJvm), assets/ i res/
app/src/iosMain/      MainViewController, SFSpeechRecognizer (IosGlos), AVAudioPlayer/
                      AVSpeechSynthesizer, POSIX pod zapisem (PlikiIos)
iosApp/               aplikacja SwiftUI (MaturaApp.swift), Info.plist, ikona, XcodeGen
```

Granica między kodem wspólnym a systemem to dwa pliki z deklaracjami `expect`:

- `commonMain/…/platform/Platforma.kt` — czas, log, `BuildInfo.DEBUG`, synchronizacja;
- `commonMain/…/ui/Platforma.kt` — grafika, dźwięki, głos, zgoda na mikrofon, „wstecz",
  ekrany diagnostyczne, otwieranie adresów.

Na Androidzie każda implementacja `actual` owija **dokładnie ten sam kod**, który był w ekranach
do 0.9.18 — zachowanie aplikacji ze sklepu się nie zmienia.

### Zasoby — jedno źródło dla obu platform

| Zasób | Android | iOS |
|---|---|---|
| Grafiki pikselowe | `androidMain/res/drawable-nodpi/*.png` | ten sam katalog, dołączany przez `project.yml` jako folder `drawable-nodpi` |
| Nagrania wymowy | `androidMain/assets/audio/*.ogg` (Opus) | `iosApp/Generated/audio/*.m4a` (AAC) z `tools/ios-audio.sh` — AVAudioPlayer nie gra Ogg |
| Indeks słów → nagrań | `assets/audio/index.json` | kopia w `Generated/audio/index.json` |

Po dodaniu albo usunięciu grafiki: `python3 tools/gen-obrazy.py` (generuje `Px.kt` i
`Px.android.kt`; bezpośrednie `R.drawable.*`, żeby R8 nie wyciął grafik).

## Czym iOS różni się od Androida

| | Android | iOS |
|---|---|---|
| Rozpoznawanie mowy | drabinka silników, okno systemowe, strażnicy ciszy | jeden silnik (`SFSpeechRecognizer`); na urządzeniu, gdy iOS ma pakiet języka, inaczej przez serwery Apple |
| Zgody | mikrofon | mikrofon **i** rozpoznawanie mowy (iOS pyta osobno) |
| Słowo bez nagrania | TextToSpeech | `AVSpeechSynthesizer` (także gdy nagrań nie przekonwertowano) |
| Dźwięki gry | `ToneGenerator` | systemowe dźwięki interfejsu (`AudioServicesPlaySystemSound`) |
| Przycisk WYJDŹ | jest | brak — aplikacje iOS nie zamykają się same (wytyczne Apple) |
| „Wstecz" | przycisk/gest systemowy | strzałki na ekranach |
| Test mowy / mikrofonu (debug) | są | ekran z informacją, że to tylko Android |
| Katalog danych | `Context.filesDir` | `Library/Application Support/Matura` |

Zapis gry ma na iOS tę samą semantykę co na Androidzie (plik tymczasowy, `fsync`, `rename(2)`,
kopia `.bak`, kwarantanna) — `PlikiIos` implementuje ten sam interfejs `PlikiZapisu`.

## Pierwsze uruchomienie (Mac)

Wymagania: macOS, Xcode 15 lub nowszy, Homebrew. Resztę doinstaluje skrypt.

```bash
cd iosApp && ./setup.sh
```

Skrypt sprawdza Xcode, instaluje JDK 17, XcodeGen i ffmpeg, konwertuje nagrania,
kompiluje framework Kotlina (pierwszy raz kilka minut), generuje `Matura.xcodeproj`
i otwiera go w Xcode. Potem:

1. Target **Matura** → *Signing & Capabilities* → *Team* (albo `DEVELOPMENT_TEAM`
   w `iosApp/Configuration/Config.xcconfig`).
2. Symulator albo podłączony iPhone → **Run** (⌘R).
3. Na iPhonie przy buildzie deweloperskim: *Ustawienia → Ogólne → VPN i urządzenia →
   zaufaj deweloperowi*.

Projekt Xcode **nie jest w repozytorium** — źródłem prawdy jest `iosApp/project.yml`.
Po jego zmianie: `cd iosApp && xcodegen generate`. Każdy build w Xcode sam woła
`./gradlew :app:embedAndSignAppleFrameworkForXcode` i `tools/ios-audio.sh --jesli-mozna`.

## Sprawdzanie bez Maca

```bash
./gradlew :app:compileKotlinIosArm64 :app:compileKotlinIosSimulatorArm64
```

Działa na Linuksie i Windows dzięki `kotlin.native.enableKlibsCrossCompilation=true`
(`gradle.properties`). Łapie błędy typów i brakujące `actual`, ale **nie** błędy
linkowania ani działania — te widać dopiero na macOS (`linkDebugFrameworkIosSimulatorArm64`).

## Wydanie w App Store

1. **Identyfikator** `com.matura.app` trzeba zarejestrować w Apple Developer
   (*Certificates, Identifiers & Profiles*) i założyć aplikację w App Store Connect.
2. **Wersja** — `MARKETING_VERSION` i `CURRENT_PROJECT_VERSION` w `iosApp/project.yml`
   trzymamy równo z `versionName` / `versionCode` z `app/build.gradle.kts`
   (dziś 0.9.18 / 35). Przy każdym wydaniu zmienić **oba** pliki.
3. Xcode → *Any iOS Device* → **Product → Archive** → *Distribute App* → TestFlight.
4. **Prywatność w App Store Connect**: aplikacja nie zbiera danych i nie śledzi
   (`PrivacyInfo.xcprivacy`). Rozpoznawanie mowy bez pakietu językowego idzie przez
   usługę Apple — mówią o tym teksty zgód w `Info.plist`
   (`NSMicrophoneUsageDescription`, `NSSpeechRecognitionUsageDescription`).
5. `ITSAppUsesNonExemptEncryption = false` jest już w `Info.plist`, więc TestFlight nie
   pyta o szyfrowanie przy każdej wersji.

### Kontrola przed pierwszym TestFlightem

Na prawdziwym iPhonie (symulator nie ma mikrofonu z rozpoznawaniem na urządzeniu):

- [ ] start aplikacji, menu, ekran DZISIAJ, wszystkie cztery tryby — po jednej rundzie;
- [ ] grafiki pikselowe ostre (bez rozmycia) i font bitmapowy z polskimi znakami;
- [ ] wymowa: słowo z pakietu (nagranie AAC) i słowo z własnego zestawu (synteza);
- [ ] tryb głosowy: obie zgody, odmowa → komunikat i przejście do Ustawień, nasłuch PL i EN;
- [ ] zapis: zagraj, zamknij aplikację z przełącznika, uruchom — postęp jest;
- [ ] notch / Dynamic Island / pasek domowy i klawiatura systemowa nie zasłaniają treści;
- [ ] iPad w poziomie: układ dwukolumnowy.

## Kontrola wydania Androida

Od 0.9.19 wydanie Androida idzie **przez R8** (`isMinifyEnabled = true`) — paczka spadła
z ~17,7 MB do ~9,1 MB. R8 usuwa kod sięgany przez refleksję, a tego nie widać przy budowaniu
ani w testach jednostkowych (te działają na kodzie przed R8). Dlatego przed wysłaniem do Play:

```bash
./gradlew :app:testDebugUnitTest :app:testReleaseUnitTest :app:bundleRelease
```

i na telefonie z **paczką wydania** (nie debug):

- [ ] rundy wszystkich czterech trybów, KONIEC GRY z listą DO POWTÓRKI;
- [ ] zapis i odczyt po ponownym uruchomieniu (kotlinx.serialization — reguły w `proguard-rules.pro`);
- [ ] edytor zestawów: nowy zestaw, edycja, usunięcie;
- [ ] wymowa (nagranie i TextToSpeech) oraz tryb głosowy;
- [ ] wariant `-Pvosk=true`, jeśli wychodzi: start nasłuchu offline (JNA — reguły `-keep`).

Ślady stosu z Play Console są czytelne dzięki `mapping.txt`, który trafia do paczki `.aab`.
