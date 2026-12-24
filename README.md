# Matura — słówka angielskie

[![Pobierz z Google Play](https://img.shields.io/badge/Google%20Play-pobierz-a8e05a?style=for-the-badge&logo=googleplay&logoColor=101322&labelColor=101322)](https://play.google.com/store/apps/details?id=com.matura.app&referrer=utm_source%3Dgithub%26utm_medium%3Dreadme%26utm_campaign%3Drepo)
[![Strona i demo w przeglądarce](https://img.shields.io/badge/matura.uk-demo%20w%20przegl%C4%85darce-101322?style=for-the-badge&labelColor=a8e05a)](https://matura.uk)

**Aplikacja jest w Google Play — darmowa, bez reklam i bez konta.** Grę można też przetestować bez instalacji w przeglądarce na [matura.uk](https://matura.uk).

[![Zwiastun gry MATURA — 32 s na YouTube](https://matura.uk/assets/zwiastun.527946e5.png)](https://www.youtube.com/watch?v=B8ScJBjyoMg)

*Zwiastun (32 s) — kliknij obrazek, żeby obejrzeć na YouTube.*

Gra do nauki angielskiego słownictwa maturalnego w Kotlin Multiplatform i Compose Multiplatform (`1.7.3`): wspólny kod dla **Androida** i **iOS** ([`docs/IOS.md`](docs/IOS.md)).

**Wersja 0.10.0** · 102 zestawy · 2084 hasła · 1958 nagrań wymowy · 14 działów matury podstawowej

> Aplikacja nazywała się wcześniej **Verbume**. Zmieniła się nazwa i identyfikator
> pakietu (`com.verbume.app` → `com.matura.app`); mechanika, słownictwo i grafika
> zostały rozwinięte o system powtórek SRS, 4 tryby rozgrywki, wymowę i wsparcie iOS.

## Co nowego w 0.10.0

- **Nauka daje punkty (XP), etapy i odznaki.** XP rosną za słowa wpisane albo wypowiedziane z pamięci i zaliczone w terminie, a w trybach wyboru po trochu za pierwsze spotkanie ze słowem (do 5 słów dziennie), więc nie da się ich nabić powtarzaniem jednej rundy. Do tego cel dnia, seria dni z zapasem dni wolnych, 13 etapów od *Deklaracji złożonej* do *Wakacji* i profil z zasadami (`learn/Nagrody.kt`, `learn/Odznaki.kt`).
- **Menu dla maturzysty.** Odliczanie do matury z datą do ustawienia w opcjach, jeden duży przycisk dnia, paski postępu przy działach, na telefonie poziomo dwie kolumny.
- **Koniec rundy mówi, co dalej.** Rekord, zdobyte punkty, brakujące XP do celu, słowa do poprawki, runda pięciu nowych słów i udostępnienie wyniku (bez nazwy gracza).
- **Edytor zestawów.** Szkic przeżywa wyjście z edytora, usunięty wiersz da się cofnąć, a zestaw z katalogu otwiera się jako kopia razem z postępem.
- **Głos.** Rozpoznane słowo porównujemy z całym zestawem, a plansza czeka, aż odpowiesz na pytanie o mikrofon.
- **Słownik.** Ponad 40 poprawionych tłumaczeń (np. *boring*, *brunch*, *parking garage*, *dizziness*); postęp poprawionych słów zostaje.

## Co jest zaimplementowane

### Cztery tryby gry + nauka SRS

| Element | Stan |
|---|---|
| **KLASYCZNY (CLASSIC)** | Działko na środku, potworki na 5 torach, podświetlanie po prefiksie, skrzynie z ciężką amunicją (od poz. 2), pancerz (od poz. 3), mnożniki serii `x2 / x3 / x5` (od 3, 6 i 9 trafień) |
| **PRAWDA / FAŁSZ** | Ocena pary hasło–tłumaczenie z filtrowaniem synonimów przez `Matching.answersForPrompt` |
| **WIELOKROTNY WYBÓR** | 4 kafle (1 poprawny + 3 gwarantowanie rozłączne dystraktory), priorytet słów zaległych z SRS |
| **NA CZAS (TIME ATTACK)** | Budżet 60/90/120 s zależny od tempa, bonus `+2 s` za trafienie, kara `-3 s` / `-5 s`, klawiatura gry lub systemowa |
| **DZISIEJSZE 5 MINUT** | Codzienna trasa powtórek Leitnera (`learn/Srs.kt`, `learn/Sesja.kt`) z możliwością przerwania i wznowienia |
| **TRUDNE SŁOWA + wymowa** | Lista słów z pomyłkami lub po terminie, 1958 nagrań `.ogg` w pakiecie + fallback do systemowego TTS (`en-GB` / `en-US`) |
| **Tryb głosowy** | Drabinka silników systemowych + okno dyktowania + klawiatura telefonu (oraz offline Vosk z `-Pvosk=true`); `SFSpeechRecognizer` na iOS |
| **ZESTAWY i edytor** | 102 wbudowane zestawy (2084 hasła w 14 działach CKE) + tworzenie, edycja ze szkicem i cofaniem, kopia zestawu z katalogu, zamiana stron i dwukrokowe usuwanie własnych zestawów |
| **OPCJE, WYNIKI, OSIĄGNIĘCIA** | Życia `1–9`, tempo (`WOLNO` / `NORMALNIE` / `SZYBKO`), kierunek (`hasło → tłumaczenie`, `tłumaczenie → hasło`, `losowo`), 3 motywy tła, język `PL/EN`, cel dnia i data matury, odznaki za naukę, osobne rankingi per tryb |

### Dopasowywanie odpowiedzi

Klawiatura gry ma litery `A–Z`, spację, backspace i strzałki kursora. Dopasowanie (`Matching.kt`) ignoruje polskie znaki diakrytyczne, wielkość liter i nadmiarowe spacje, rozdziela warianty po przecinku/średniku/ukośniku, traktuje dopowiedzenia w nawiasach jako opcjonalne oraz przyjmuje hasła wielowyrazowe, z łącznikiem i z apostrofem (np. `open-minded` → `open minded` / `openminded`, `can't stand` → `cant stand`). Synonimy w obrębie jednego zestawu (`ręka` → `arm` i `hand`) są uznawane równorzędnie.

## Czego nie ma i dlaczego

- **Konta, logowanie, globalne rankingi** — wymagają serwera. Aplikacja działa bez kont i nie ma uprawnienia `INTERNET`; cały stan leży lokalnie: postęp, zestawy i ustawienia w `matura.json` (z zapisem atomowym, `fsync`, kopią `.bak` i kwarantanną uszkodzonych plików), a niedokończone zestawy z edytora w `szkic-zestawu.json`.
- **Automatyczne tłumaczenie w edytorze i import z Quizleta w aplikacji** — edytor zestawów działa w pełni lokalnie (import tekstowy dostępny jest w demie przeglądarkowym).

## Budowanie ze źródeł

```bash
echo "sdk.dir=/sciezka/do/Android/Sdk" > local.properties

./gradlew :app:assembleDebug                  # APK debug w app/build/outputs/apk/debug/
./gradlew :app:assembleRelease                # APK release z minifikacją R8 i shrinkResources
./gradlew :app:lintDebug                      # Android Lint
./gradlew :app:testDebugUnitTest              # pełny zestaw testów JUnit + Compose/Robolectric
./gradlew :app:testReleaseUnitTest            # testy JUnit w konfiguracji release
./gradlew :app:compileKotlinIosArm64          # kompilacja kodu iOS (działa także na Linuksie)
```

Wymagany JDK 17+ oraz Android SDK 36 (minimalny Android na urządzeniu: 7.0 / API 24). Instrukcja budowy aplikacji iOS w Xcode znajduje się w [`docs/IOS.md`](docs/IOS.md).

### Rozpoznawanie offline Vosk (opcjonalne, Android)

Modeli akustycznych Vosk (~82 MB po odchudzeniu) nie przechowujemy w repozytorium — skrypt pobiera archiwa upstreamu, weryfikuje skróty SHA-256 i usuwa nieużywane przejścia `Gr.fst`:

```bash
./tools/vosk-fetch.sh                                        # pobiera i weryfikuje modele
./gradlew :app:testDebugUnitTest -Pvosk=true                 # testy wariantu offline (w tym GlosZapasowyTest)
./gradlew :app:assembleRelease -Pvosk=true                   # paczka z wbudowanym głosem offline
```

## Mapa kodu

```
app/src/commonMain/kotlin/com/matura/app/     kod wspólny Androida i iOS
  model/Models.kt            zestawy, opcje, profil, wyniki, odznaki, postęp per słowo
  data/Repository.kt         zapis do JSON — atomowo, wątkowo bezpiecznie, z kopią i migracją ID
  data/PlikiZapisu.kt        interfejs operacji plikowych pod zapisem (java.io / POSIX)
  data/BuiltInSets.kt        102 wbudowane zestawy słownictwa (leniwym buforem w pamięci)
  game/Matching.kt           normalizacja, warianty z łącznikiem/apostrofem i synonimy
  game/GameEngine.kt         symulacja CLASSIC i kolejka powtórek SRS
  game/VoiceMatch.kt         dopasowanie rozpoznanej mowy do słów na planszy
  learn/Srs.kt               pudełka Leitnera, sufity rozpoznania i terminy powtórek
  learn/Sesja.kt             codzienna trasa „Dzisiejsze 5 minut”
  learn/Nagrody.kt           XP, etapy, cel dnia, seria i odznaki (Odznaki.kt)
  learn/Trudne.kt            dobór trudnych słów do poprawki
  learn/Podsumowanie.kt      statystyki nauki po rundzie i postęp działu
  learn/EntryId.kt           trwała tożsamość wpisu liczona własnym SHA-256 (Sha256.kt)
  platform/Platforma.kt      czas, log, BuildInfo, reentrant Zamek — expect/actual
  audio/Pronunciation.kt     wymowa z pakietu + synteza mowy jako zapas
  ui/App.kt                  nawigacja, sesja dzienna i kolejka zapisu w tle
  ui/PlayScreen.kt           plansza CLASSIC (pion i poziom), pętla klatek, nakładka końca gry
  ui/TrueFalseScreen.kt      ·  ui/MultipleChoiceScreen.kt  ·  ui/TimeAttackScreen.kt
  ui/PodsumowanieRundy.kt    wspólny blok podsumowania nauki i krótkiej poprawki po rundzie
  ui/DzisiejszaSesjaScreen.kt  ·  ui/TrudneSlowaScreen.kt
  ui/VoiceBar.kt             interfejs Glos i pasek trybu głosowego
  ui/VoicePolicy.kt          wybór ścieżki głosu — czysta logika bez systemu
  ui/Keyboard.kt             klawiatura ekranowa z pełnymi opisami dostępności
  ui/Screens.kt              start, menu, zestawy, edytor, opcje, osiągnięcia, wyniki
  ui/Grywalizacja.kt         karta gracza, nagroda po rundzie, profil z odznakami
  ui/Common.kt               wspólne komponenty (ScreenScaffold, przyciski >= 48 dp)
  ui/Sprites.kt              rejestr 155 grafik pixel-art i cache kafelkowanego tła
  ui/PixelFont.kt            renderer fontu bitmapowego font_8x8
  ui/Strings.kt              dwujęzyczna tablica napisów PL/EN i polityka prywatności
app/src/androidMain/         MainActivity, VoiceInput, Pronunciation, Sound, PlikiJvm, assets/res
app/src/bezVoska/kotlin/     wiązanie rememberGlos() z silnikiem systemowym (domyślny build)
app/src/vosk/java/           GlosZapasowy, VoskVoiceInput i VoskGrammar (-Pvosk=true)
app/src/iosMain/             MainViewController, IosGlos (SFSpeechRecognizer), AVAudio, PlikiIos
app/src/androidUnitTest/     testy JUnit wspólnej logiki, zapisu, SRS, migracji i głosu
app/src/androidUnitTestDebug/ testy Compose / Robolectric (układ, klawiatura, WCAG A11y)
iosApp/                      aplikacja SwiftUI dla iOS, Info.plist, PrivacyInfo, XcodeGen
tools/                       vosk-fetch.sh, vosk-slim.py, ios-audio.sh, gen-obrazy.py
```

## Licencja i noty

Składniki stron trzecich — Kotlin Multiplatform, Compose Multiplatform, AndroidX, opcjonalne modele Vosk — są wymienione w [`NOTICE`](NOTICE) wraz z licencjami oraz opisem modyfikacji modeli wymaganych przez Apache License 2.0. Grafika pixel-art, font bitmapowy, nagrania wymowy i słownictwo są własną pracą autora ([`docs/pack/README.md`](docs/pack/README.md)); wyjątkiem są trzy nagrania dodane w 0.10.0, wygenerowane głosem syntetycznym Microsoftu i wymienione w [`NOTICE`](NOTICE).
