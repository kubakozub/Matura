package com.matura.app.ui

import com.matura.app.platform.BuildInfo as BuildConfig
import com.matura.app.learn.FormyLiczby
import com.matura.app.learn.Podsumowanie
import com.matura.app.learn.TekstyDzialu
import com.matura.app.learn.TekstyRundy
import com.matura.app.model.UiLanguage

/**
 * Tiny two-language string table. OPTIONS offers "change language" in the design
 * document, and the app itself is bilingual PL/EN.
 */
class Str(val lang: UiLanguage) {
    private fun <T> pick(pl: T, en: T): T = if (lang == UiLanguage.PL) pl else en

    /**
     * Haslo pod logo na ekranie startowym.
     *
     * Do 0.9.18 stalo tu "Verbum + Game" — haslo reklamowe nazwy VERBUME, ktora aplikacja
     * porzucila przy zmianie pakietu na com.matura.app (README). Uczen widzial wiec pod logo
     * MATURA nazwe, ktorej nie ma ani w sklepie, ani w aplikacji, a napis trafia na zrzuty
     * ekranu w Google Play.
     *
     * DLUGOSC: rysuje to PixelText bez zawijania (Screens.kt, StartScreen), przy glyphHeight
     * 9 dp jeden znak zajmuje do ok. 9 dp, a na ekranie 320 dp zostaje po marginesach 276 dp.
     * Stad prog ok. 28 znakow na wariant — dluzsze haslo wyjdzie poza ekran zamiast sie zawinac.
     */
    val appTagline get() = pick("Słówka na maturę podstawową", "Polish matura vocabulary")
    val zacznijGre get() = pick("ZACZYNAMY", "LET'S GO")
    val offlineNote
        get() = pick(
            "Bez kont i bez logowania. Wpisz nazwę i graj. Postęp i wyniki zostają w Twoim telefonie.",
            "No accounts, no sign-in. Pick a name and play. Your progress and scores stay on your phone."
        )
    val modeClassic get() = pick("KLASYCZNY", "CLASSIC")
    val modeTrueFalse get() = pick("PRAWDA / FAŁSZ", "TRUE / FALSE")
    val modeMultiple get() = pick("WIELOKROTNY WYBÓR", "MULTIPLE CHOICE")
    val modeTimeAttack get() = pick("NA CZAS", "TIME ATTACK")
    val modeTrueFalseDesc get() = pick("Oceń, czy tłumaczenie pasuje", "Decide if the translation fits")
    val modeMultipleDesc get() = pick("Wybierz poprawne z czterech", "Pick the right one of four")
    val modeTimeAttackDesc get() = pick("Ile zdążysz, zanim czas minie", "How many before the clock runs out")
    val filterAll get() = pick("WSZYSTKIE", "ALL")
    val yourName get() = pick("Nazwa gracza", "Your name")
    /** Podpowiedz w polu nazwy i nazwa zapisywana, gdy uczen zostawi pole puste. */
    val defaultPlayerName get() = pick("Gracz", "Player")

    val play get() = pick("GRAJ", "PLAY")
    val sets get() = pick("ZESTAWY", "SETS")
    val privacy get() = pick("Prywatność", "Privacy")
    val privacyOpen get() = pick("Otwórz pełną wersję na matura.uk", "Open the full version on matura.uk")
    val privacyShow get() = pick("POKAŻ", "SHOW")
    val privacyBody
        get() = pick(
            politykaPl(TEST_MIKROFONU_OSIAGALNY),
            politykaEn(TEST_MIKROFONU_OSIAGALNY),
        )
    val options get() = pick("OPCJE", "OPTIONS")
    val achievements get() = pick("OSIĄGNIĘCIA", "ACHIEVEMENTS")
    val scores get() = pick("WYNIKI", "SCORES")
    val exit get() = pick("WYJŚCIE", "EXIT")
    val back get() = pick("Wróć", "Back")

    val chooseSet get() = pick("Wybierz zestaw", "Choose a set")
    val chooseTopic get() = pick("Wybierz dział", "Choose a topic")
    val randomMix get() = pick("LOSOWY MIKS", "RANDOM MIX")
    val randomMixDesc
        get() = pick("40 słówek ze wszystkich działów · za każdym razem inne",
            "40 words from every topic · a fresh draw each time")
    val speakAnswer get() = pick("POWIEDZ ODPOWIEDŹ", "SPEAK THE ANSWER")
    val listeningNow get() = pick("SŁUCHAM…", "LISTENING…")
    val micDenied get() = pick("Bez zgody na mikrofon tryb głosowy nie zadziała.",
        "Voice mode needs microphone access.")
    // Podpisy pod paskiem glosu, gdy nie ma silnika do zwiazania: ktora droga pojdzie glos.
    // Krotkie — mieszcza sie w jednej linii 12 sp.
    val voiceDialog get() = pick("głos przez okno systemowe", "voice via system dialog")
    val voiceKeyboardHint get() = pick("głos przez klawiaturę telefonu", "voice via phone keyboard")
    // Komunikaty w linii pod przyciskiem: JEDNA linia (pasek ma stala wysokosc, pod nim jest
    // klawiatura gry), wiec do ~45 znakow — tyle miesci sie w 12 sp na ekranie 360 dp.
    val voiceKeyboardAuto get() = pick(
        "Głos: użyj mikrofonu klawiatury telefonu",
        "Voice: use the mic key on your keyboard")
    val micDeniedSettings get() = pick(
        "Mikrofon zablokowany — włącz w ustawieniach",
        "Mic blocked — allow it in app settings")

    /**
     * Zapis postepu na dysk sie nie udal.
     *
     * Repository.save() zwracalo `false`, a lastSaveError niosl wyjatek, ale ani jeden z 13
     * wolajacych w App.kt tego nie czytal — uczen nie mial jak zauwazyc, ze nauka z tej rundy
     * nie przetrwa zamkniecia gry. Cache jest odswiezany dopiero po UDANYM zapisie, wiec
     * ekran po cichu wracal do poprzedniego stanu, jakby dotkniecie nie mialo skutku.
     */
    val saveFailed get() = pick(
        "Nie udało się zapisać postępu na telefonie. Sprawdź wolne miejsce — ostatnia zmiana może nie przetrwać zamknięcia gry.",
        "Could not save your progress on this device. Check free space — the last change may not survive closing the game.")
    /** Silnik zglosil brak zgody (kod w nawiasie) — podstawiane do VoiceInput jak reszta komunikatow. */
    val voiceNoPermission get() = pick("Brak zgody na mikrofon (%s)", "No microphone permission (%s)")
    val voiceOtherEngine get() = pick("próbuję innego silnika mowy…", "trying another speech engine…")
    val voiceNoSpeech get() = pick("Nie rozpoznaję mowy — wpisz odpowiedź", "Speech not recognised — type your answer")

    // KOMUNIKATY O AWARII GLOSU. Trafiaja do VoiceInput przez pola (patrz LaunchedEffect w PlayScreen),
    // bo warstwa mowy nie ma dostepu do Str — jest tworzona poza kompozycja i zyje dluzej niz ekran.
    // Wzorce "%s" wypelnia VoiceInput: nazwa jezyka albo kod bledu i liczba silnikow.
    // Komunikaty z poleceniem ("— wpisz odpowiedz") zaczynaja sie wielka litera jak reszta instrukcji
    // pod paskiem ("Mikrofon zawiodl — wpisz odpowiedz"); mala litera zostaje dla stanow ("slucham").
    val voiceNoNetwork get() = pick(
        "Brak internetu dla głosu — wpisz odpowiedź",
        "No internet for speech — type your answer",
    )
    /** "%s" to nazwa jezyka ([voiceLangPolish] / [voiceLangEnglish]); po dwukropku, zeby zmiescic sie w linii. */
    val voiceNoLanguagePack get() = pick(
        "Brak pakietu mowy: %s — wpisz odpowiedź",
        "No %s speech pack — type your answer",
    )
    /** Gdy tag jezyka jest nieznany — bez nazwy, zamiast zgadywania. */
    val voiceNoPack get() = pick(
        "Brak pakietu mowy — wpisz odpowiedź",
        "Speech pack missing — type your answer",
    )
    /**
     * Silnik on-device NIE MA pobranego pakietu tego jezyka; "%s" to nazwa jezyka.
     *
     * To nie jest awaria: nasluch idzie dalej, tylko przez siec. Zdanie ma powiedziec uczniowi,
     * co sie stalo i co da sie z tym zrobic — do 0.9.16 gra schodzila na siec zupelnie po cichu.
     */
    val voiceNoOfflinePack get() = pick(
        "Brak pakietu offline: %s — słucham przez sieć",
        "No offline %s pack — listening online",
    )
    val voiceEngineSilent get() = pick(
        "Silnik mowy milczy (%s/%s) — wpisz odpowiedź",
        "Speech engine silent (%s/%s) — type your answer",
    )
    val voiceUnavailable get() = pick(
        "Głos niedostępny (%s/%s) — wpisz odpowiedź",
        "Speech unavailable (%s/%s) — type your answer",
    )
    // Po polsku mianownik po dwukropku ("Brak pakietu mowy: polski"), po angielsku przydawka ("no Polish speech pack").
    val voiceLangPolish get() = pick("polski", "Polish")
    val voiceLangEnglish get() = pick("angielski", "English")


    // ---- SILNIK MOWY WBUDOWANY (offline, Vosk) -----------------------------
    // Ustawienie w OPCJACH i komunikaty drogi offline. "Wbudowany" zamiast "Vosk":
    // uczen nie ma powodu znac nazwy biblioteki, a ma powod wiedziec, ze ta droga
    // nie potrzebuje ani internetu, ani aplikacji Google.
    val speechEngine get() = pick("Silnik mowy", "Speech engine")
    val speechEngineAuto get() = pick("AUTOMATYCZNY", "AUTOMATIC")
    val speechEngineSystem get() = pick("SYSTEMOWY", "SYSTEM")
    val speechEngineOffline get() = pick("WBUDOWANY", "BUILT-IN")
    val speechEngineAutoDesc get() = pick(
        "Najpierw systemowy, a gdy zamilknie — wbudowany.",
        "System first; the built-in one takes over if it goes quiet.",
    )
    val speechEngineSystemDesc get() = pick(
        "Rozpoznawanie Google lub producenta telefonu.",
        "Recognition by Google or by your phone's maker.",
    )
    val speechEngineOfflineDesc get() = pick(
        "Wbudowany w grę — działa bez internetu i bez aplikacji Google. Zajmuje więcej miejsca.",
        "Built into the game — works with no internet and no Google app. Takes more space.",
    )
    /** Pierwsze uzycie glosu offline: model jedzie z pakietu na dysk. Trwa kilka sekund. */
    val voskPreparing get() = pick("Przygotowuję głos offline…", "Preparing offline voice…")
    /** Modelu nie da sie wczytac (brak miejsca, uszkodzone pliki) — zostaje wpisywanie. */
    val voskUnavailable get() = pick(
        "Głos offline niedostępny — wpisz odpowiedź",
        "Offline voice unavailable — type your answer",
    )
    /** Telefon zglasza sie jako maloplamieciowy — model 100 MB by go przewrocil. */
    val voskLowMemory get() = pick(
        "Mało pamięci na głos offline — wpisz słowo",
        "Low memory for offline voice — type instead",
    )
    /**
     * Przelacznik prywatnosci mikrofonu (Android 12+). To JEDYNY komunikat, ktory nazywa
     * przyczyne ciszy wprost — dowiadujemy sie o niej z AppOps, a nie zgadujemy z braku probek.
     */
    val micPrivacyToggle get() = pick(
        "Mikrofon wyłączony przełącznikiem prywatności",
        "Microphone is off (privacy toggle)",
    )

    // ---- Etap 3: trudne slowa i codzienna sesja ----------------------------
    val playMenuDesc get() = pick("Wybierz dział i tryb, graj o wynik", "Pick a topic and a mode, play for score")
    val hardWordsMenu get() = pick("TRUDNE SŁOWA", "HARD WORDS")
    val hardWordsMenuDesc get() = pick("Słowa, przy których się potykasz", "The words you keep missing")
    val dailyMenu get() = pick("DZISIEJSZE 5 MINUT", "TODAY'S 5 MINUTES")
    val dailyMenuDesc get() = pick("Krótka sesja na dziś", "A short session for today")
    val hardWords get() = pick("TRUDNE SŁOWA", "HARD WORDS")
    val hardWordsCount get() = pick("Słowa do powtórki", "Words to review")
    val hardReasonDue get() = pick("termin powtórki minął", "review overdue")
    val hardReasonBackToStart get() = pick("cofnięte po błędzie", "reset after a mistake")
    val hardReasonMistakes get() = pick("były pomyłki", "answered wrong before")
    val hardReasonHints get() = pick("z podpowiedzią", "needed a hint")
    val hardCountMistakes get() = pick("pomyłki", "mistakes")
    val hardCountHints get() = pick("podpowiedzi", "hints")
    val hardOverdueDays get() = pick("dni po terminie", "days overdue")
    val hardDueToday get() = pick("termin: dzisiaj", "due today")
    val hardListen get() = pick("Posłuchaj wymowy", "Listen to the pronunciation")
    val hardPractice get() = pick("ĆWICZ", "PRACTISE")
    val hardPracticeAll get() = pick("ĆWICZ WSZYSTKIE", "PRACTISE ALL")
    val hardCannotType get() = pick(
        "Tej odpowiedzi nie da się tu wpisać. Ćwicz to słowo w trybie PRAWDA / FAŁSZ albo WIELOKROTNY WYBÓR.",
        "This answer cannot be typed here. Practise the word in TRUE / FALSE or MULTIPLE CHOICE.",
    )
    val hardEmptyNoHistory get() = pick(
        "Nic tu jeszcze nie ma. Zagraj kilka rund — wrócą tutaj słowa, przy których się potkniesz.",
        "Nothing here yet. Play a few rounds — the words you stumble on will show up here.",
    )
    val hardEmptyNothingHard get() = pick(
        "Nic tu nie wymaga poprawki — wszystko czeka na swój termin.",
        "Nothing here needs fixing — everything is waiting for its next review.",
    )
    val micSilentHint get() = pick(
        "Mikrofon milczy — wyłączony lub zajęty?",
        "Mic silent — muted or in use elsewhere?")
    // Okno systemowe zamkniete bez odpowiedzi; kod wyniku ekran dokleja w nawiasie.
    val voiceDialogNoResult get() = pick("Okno zamknięte bez odpowiedzi", "Dialog closed without an answer")
    // Naglowek nakladki z diagnostyka glosu (czcionka pikselowa — bez polskich znakow).
    val voiceDiagnostics get() = pick("DIAGNOSTYKA MIKROFONU", "MICROPHONE DIAGNOSTICS")
    // Skad wziac pelny test silnikow — diagnostyka pokazuje JEDEN przebieg drabinki,
    // ekran testu przechodzi cala matryce konfiguracji po kolei.
    val voiceTestWhere get() = pick("Pełny test silników: OPCJE → Test mowy", "Full engine test: OPTIONS → Speech test")

    // --- EKRAN TESTU MOWY ---
    // Nazwy konfiguracji w wynikach sa techniczne i te same w obu jezykach (trafiaja do
    // raportu dla programisty); tlumaczymy tylko to, co czyta uzytkownik.
    val voiceTest get() = pick("Test mowy", "Speech test")

    // ---- ETYKIETY KLAWISZY DLA CZYTNIKA EKRANU -------------------------------
    // Klawiatura gry rysuje klawisze ze sprite'ow, wiec bez tych napisow TalkBack czytal
    // "przycisk" na wszystkich 31 klawiszach. Litery biora nazwe ze swojego PixelText;
    // te piec nie ma zadnego tekstu, wiec nazwe trzeba podac wprost.
    val keyBackspace get() = pick("Skasuj znak", "Backspace")
    val keyEnter get() = pick("Zatwierdź", "Enter")
    val keySpace get() = pick("Spacja", "Space")
    val keyCursorLeft get() = pick("Kursor w lewo", "Cursor left")
    val keyCursorRight get() = pick("Kursor w prawo", "Cursor right")
    val voiceTestOpen get() = pick("OTWÓRZ", "OPEN")
    val voiceTestIntro get() = pick(
        "Powiedz wyraźnie: KOLANO — test sprawdzi po kolei wszystkie silniki mowy w tym telefonie.",
        "Say clearly: KOLANO — the test checks every speech engine in this phone, one by one.")
    val voiceTestRepeat get() = pick(
        "Powtarzaj to słowo, aż test się skończy. Każda próba trwa najwyżej 8 sekund, więc całość to około minuty.",
        "Keep repeating the word until the test ends. Each attempt takes at most 8 seconds, so the whole run is about a minute.")
    val voiceTestStart get() = pick("START", "START")
    val voiceTestStop get() = pick("PRZERWIJ", "STOP")
    val voiceTestAgain get() = pick("JESZCZE RAZ", "RUN AGAIN")
    // Glowny przycisk w trakcie przebiegu jest MARTWY (PRZERWIJ stoi osobno, nizej): napis ma
    // powiedziec, ze test idzie, zeby uczen nie dotykal go po raz drugi i nie zabijal przebiegu.
    // Czcionka pikselowa przycisku nie ma polskich znakow — stad napis bez diakrytykow.
    val voiceTestRunning get() = pick("TEST TRWA", "TEST RUNNING")
    // Raport z POPRZEDNIEGO przebiegu przezyl zamkniecie aplikacji (SharedPreferences) — przebieg
    // trwa okolo minuty i najczesciej konczy go system, ubijajac aplikacje w tle.
    val voiceTestCopyLast get() = pick("KOPIUJ OSTATNI RAPORT", "COPY LAST REPORT")
    // Proba zamknieta w locie przez przerwanie przebiegu (KOD_PRZERWANE) — to nie jest blad
    // silnika i nie wolno jej tak opisac; reszta linii (czas, gotowosc, RMS max) zostaje.
    val voiceTestAborted get() = pick("próba przerwana", "attempt interrupted")
    val voiceTestProgress get() = pick("Próba", "Attempt")
    val voiceTestCopy get() = pick("KOPIUJ RAPORT", "COPY REPORT")
    val voiceTestCopied get() = pick(
        "Raport skopiowany — wklej go w wiadomości do autora aplikacji.",
        "Report copied — paste it into a message to the app author.")
    val voiceTestNoMic get() = pick(
        "Bez zgody na mikrofon test nie ma czego sprawdzić. Włącz mikrofon w ustawieniach aplikacji i uruchom go jeszcze raz.",
        "Without microphone access there is nothing to test. Allow the microphone in app settings and run it again.")
    val voiceTestSettings get() = pick("USTAWIENIA APLIKACJI", "APP SETTINGS")
    val voiceTestNothing get() = pick(
        "Ten telefon nie ma ani jednego silnika mowy do sprawdzenia — zostaje klawiatura telefonu z mikrofonem.",
        "This phone has no speech engine to test — the phone keyboard microphone is the way to go.")
    val voiceTestWorksWith get() = pick("Działa konfiguracja: ", "Working configuration: ")
    /**
     * Przebieg, ktory nie objal calej matrycy. Zdanie MUSI byc inne niz [voiceTestNone]: raport
     * z trzech prob nie ma prawa orzekac o telefonie, a przerwanie (zgaszony ekran, PRZERWIJ,
     * przejscie do innej aplikacji) nie jest przypadkiem brzegowym przy minutowym tescie.
     */
    fun voiceTestInterrupted(wykonane: Int, ile: Int) = pick(
        "PRZEBIEG PRZERWANY po " + wykonane + " z " + ile +
            " prób — wynik jest niepełny i nic nie mówi o tym telefonie. Uruchom test jeszcze raz.",
        "RUN INTERRUPTED after " + wykonane + " of " + ile +
            " attempts — the result is incomplete and says nothing about this phone. Run the test again.")
    val voiceTestTextNote get() = pick(
        "Raport zawiera to, co usłyszał silnik — jeśli trafiło tam coś prywatnego, usuń to przed wklejeniem.",
        "The report contains what the engine heard — if anything private landed there, delete it before pasting.")
    val voiceTestNone get() = pick(
        "Żadna konfiguracja nie rozpoznała słowa — na tym telefonie rozpoznawanie mowy w aplikacji nie działa.",
        "No configuration recognised the word — in-app speech recognition does not work on this phone.")
    val voiceTestMicHeard get() = pick(
        "Mikrofon działa (silniki słyszały dźwięk), więc brakuje polskiego pakietu mowy — sprawdź języki rozpoznawania mowy w ustawieniach aplikacji Google.",
        "The microphone works (engines heard sound), so the Polish speech pack is missing — check the speech recognition languages in the Google app settings.")
    val voiceTestMicSilent get() = pick(
        "Mikrofon nie dał żadnego sygnału — sprawdź przełącznik prywatności mikrofonu i czy nie zajmuje go inna aplikacja.",
        "The microphone gave no signal at all — check the mic privacy toggle and whether another app is holding it.")
    // TRZECI stan, bez ktorego dwa poprzednie klamia: wywolanie onRmsChanged nie jest obowiazkowe
    // i czesc uslug wiazanych po ComponentName go nie implementuje. Wtedy KAZDA proba ma "brak
    // pomiaru" — a to nie jest to samo co "mikrofon milczal" i prowadzi do zupelnie innej naprawy.
    val voiceTestMicUnknown get() = pick(
        "Żaden silnik nie podał poziomu mikrofonu — z tego przebiegu nie wynika, czy mikrofon słyszał.",
        "No engine reported a microphone level — this run does not say whether the mic heard anything.")
    // Etykiety pojedynczej proby (VoiceTestTeksty).
    val voiceTestWorks get() = pick("DZIAŁA", "WORKS")
    val voiceTestSilence get() = pick("cisza (silnik nic nie zwrócił)", "silence (engine returned nothing)")
    val voiceTestError get() = pick("błąd", "error")
    val voiceTestNoEngine get() = pick("nie udało się utworzyć rozpoznawacza", "could not create the recognizer")
    val voiceTestReady get() = pick("gotowość", "ready")
    val voiceTestNoReady get() = pick("bez gotowości", "no ready signal")
    val voiceTestPartial get() = pick("wyniki częściowe", "partial results")
    // Model on-device (API 33+): silnik obsługuje język, ale pakiet nie jest pobrany — można to zlecić stąd.
    val voiceTestDownloadModel get() = pick("POBIERZ MODEL OFFLINE", "DOWNLOAD OFFLINE MODEL")
    val voiceTestDownloadHint get() = pick(
        "Ten telefon obsługuje polski offline, ale model nie jest pobrany. Po pobraniu rozpoznawanie działa bez internetu.",
        "This phone supports offline Polish, but the model is not downloaded. Once it is, recognition works without internet.")
    val voiceTestDownloadScheduled get() = pick("Pobieranie zlecone — uruchom test jeszcze raz za chwilę.", "Download scheduled — run the test again in a moment.")
    val voiceTestDownloadProgress get() = pick("Pobieranie modelu: %s%%", "Downloading model: %s%%")
    val voiceTestDownloadDone get() = pick("Model pobrany — uruchom test jeszcze raz.", "Model downloaded — run the test again.")
    val voiceTestDownloadFailed get() = pick("Nie udało się pobrać modelu (%s).", "Could not download the model (%s).")

    // ---- TEST MIKROFONU (surowy) — patrz RawMicTest.kt ----------------------
    val rawMic get() = pick("Test mikrofonu", "Microphone test")
    val rawMicOpen get() = pick("OTWÓRZ", "OPEN")
    val rawMicWhere get() = pick("Surowy test mikrofonu: OPCJE → Test mikrofonu", "Raw microphone test: OPTIONS → Microphone test")
    val rawMicIntro get() = pick(
        "Ten test pomija rozpoznawanie mowy. Nagrywa po dwie sekundy z każdego wejścia mikrofonu i liczy, co naprawdę dotarło do aplikacji.",
        "This test skips speech recognition entirely. It records two seconds from every microphone input and measures what actually reached the app.",
    )
    val rawMicSpeak get() = pick(
        "Mów normalnie przez cały czas trwania testu — na przykład licz: raz, dwa, trzy.",
        "Keep talking for the whole test — counting out loud works fine.",
    )
    val rawMicPlay get() = pick("ODSŁUCHAJ NAGRANIE", "PLAY THE RECORDING")
    val rawMicPlayHint get() = pick(
        "Nagranie zostaje w pamięci aplikacji i jest nadpisywane przy każdym teście. Nic nie wychodzi z telefonu.",
        "The recording stays in the app's private storage and is overwritten by the next test. Nothing leaves the phone.",
    )
    val rawMicVerdictHears get() = pick(
        "Mikrofon fizycznie działa: do aplikacji dochodzi dźwięk. Winna jest warstwa rozpoznawania mowy, nie mikrofon.",
        "The microphone physically works: audio reaches the app. The fault is in the speech layer, not the microphone.",
    )
    val rawMicVerdictZeros get() = pick(
        "Dźwięk NIE dochodzi: system oddaje aplikacji same zera. Żaden silnik mowy nie ma czego rozpoznać.",
        "No audio reaches the app: the stream is all zeros. No speech engine could recognise anything.",
    )
    val rawMicVerdictNoFrames get() = pick(
        "Strumień ruszył, ale nie oddał ani jednej próbki — tor audio stoi.",
        "Capture started but not a single frame came back — the audio path is stalled.",
    )
    val rawMicVerdictNoInit get() = pick(
        "Nie udało się otworzyć mikrofonu z żadnego źródła — coś go trzyma albo sprzęt nie odpowiada.",
        "The microphone could not be opened from any source — something holds it, or the hardware does not answer.",
    )
    val rawMicVerdictNone get() = pick("Brak pomiaru.", "No measurement.")
    val rawMicSilencedBySystem get() = pick(
        "System potwierdza wyciszenie (isClientSilenced): przełącznik prywatności mikrofonu albo inna aplikacja z wyższym priorytetem.",
        "The system confirms silencing (isClientSilenced): the microphone privacy toggle, or another app with higher priority.",
    )
    val rawMicQuiet get() = pick("cicho, ale nie zero", "quiet, but not zero")
    val rawMicError get() = pick("błąd", "error")
    val rawMicNoInit get() = pick("nie udało się otworzyć", "could not open")
    val speakNow get() = pick("Powiedz odpowiedź", "Say the answer")
    val voicePaused get() = pick("Gra wstrzymana — wznów, aby mówić", "Game paused — resume to speak")
    val voiceOnDevice get() = pick("na urządzeniu", "on-device")
    val voiceOnline get() = pick("online", "online")
    val speakPl get() = pick("mów po polsku", "answer in Polish")
    val speakEn get() = pick("mów po angielsku", "answer in English")
    val ownSets get() = pick("Moje zestawy", "My own sets")
    val chooseMode get() = pick("Wybierz tryb", "Choose a mode")
    val classic get() = pick("KLASYCZNY", "CLASSIC")
    val classicDesc
        get() = pick(
            "Wpisuj tłumaczenia, zanim potworki dojdą do działka.",
            "Type translations before the monsters reach the cannon."
        )
    val createSet get() = pick("Utwórz zestaw", "Create a set")
    val editSet get() = pick("Edytuj zestaw", "Edit set")
    val setTitle get() = pick("Tytuł zestawu", "Set title")
    val terms get() = pick("Hasła", "Terms")
    val definitions get() = pick("Tłumaczenia", "Definitions")
    val addRow get() = pick("DODAJ WIERSZ", "ADD ROW")
    val save get() = pick("ZAPISZ", "SAVE")
    val delete get() = pick("Usuń", "Delete")
    val confirmDelete get() = pick("Na pewno?", "Sure?")
    val deleteHint
        get() = pick(
            "Wbudowanych zestawów nie da się usunąć. Własne kasujesz koszem: dwa razy, żeby nie zrobić tego przypadkiem.",
            "Built-in sets cannot be removed. Your own go with the bin: twice, so it does not happen by accident."
        )
    val swapLanguages get() = pick("Zamień strony", "Swap sides")
    val builtIn get() = pick("wbudowany", "built-in")
    /** Nazwa zestawu, gdy uczen zapisze go bez tytulu — w jezyku interfejsu, nie na sztywno. */
    val untitledSet get() = pick("Bez tytułu", "Untitled")
    // LICZBA Z NAZWA. Po polsku forma zalezy od liczby (1 haslo, 2-4 hasla, 5+ hasel; 22 hasla!),
    // wiec sklejanie "$n ${str.entriesLabel}" dawalo "22 hasel". Regule ma juz Podsumowanie.forma.
    fun entriesCount(n: Int): String = "$n " + pick(
        Podsumowanie.forma(n, FormyLiczby("hasło", "hasła", "haseł")),
        if (n == 1) "entry" else "entries",
    )
    fun playsCount(n: Int): String = "$n " + pick(
        Podsumowanie.forma(n, FormyLiczby("rozegranie", "rozegrania", "rozegrań")),
        if (n == 1) "play" else "plays",
    )
    fun setsCount(n: Int): String = "$n " + pick(
        Podsumowanie.forma(n, FormyLiczby("zestaw", "zestawy", "zestawów")),
        if (n == 1) "set" else "sets",
    )
    val commaHint
        get() = pick(
            "Kilka tłumaczeń rozdziel przecinkiem: każde będzie zaliczone.",
            "Separate alternative translations with commas, each one is accepted."
        )
    /** Same wiersze w rodzaju "€ = euro": zapisane nie pokazalyby sie w GRAJ (List.playable). */
    val needWordRow
        get() = pick(
            "Przynajmniej jeden wiersz musi mieć słowo po obu stronach, nie sam znak. " +
                "Bez niego zestawu nie będzie w GRAJ.",
            "At least one row needs a word on both sides, not just a symbol. " +
                "Without it the set will not appear under PLAY.",
        )
    val needTwoEntries
        get() = pick(
            "Zestaw musi mieć przynajmniej jedno wypełnione hasło z tłumaczeniem.",
            "A set needs at least one row with both sides filled in."
        )

    // ---- LISTA ZESTAWOW: wlasne na gorze, katalog tylko do odczytu ----------
    // Naglowki, przyciski i plakietki rysuje PixelText, wiec trzymaja sie znakow arkusza.
    val mySets get() = pick("MOJE ZESTAWY", "MY SETS")
    val noOwnSets get() = pick(
        "Nie masz jeszcze własnych zestawów. Utwórz pierwszy albo skopiuj któryś z katalogu.",
        "No sets of your own yet. Create one or copy one from the catalogue.",
    )
    val catalogue get() = pick("KATALOG", "CATALOGUE")
    val catalogueNote get() = pick(
        "Zestawy z katalogu są tylko do odczytu. Chcesz któryś przerobić? Skopiuj go do swoich: " +
            "postęp w jego słówkach skopiuje się razem z nim.",
        "Catalogue sets are read-only. Want to rework one? Copy it to your own sets: " +
            "your progress on its words is copied with it.",
    )
    /** Dzial dla zestawu z katalogu bez tematu w tytule: uczen mogl go zmienic do wersji 0.9.18. */
    val catalogueOther get() = pick("Pozostałe", "Other")
    val topicExpanded get() = pick("rozwinięty", "expanded")
    val topicCollapsed get() = pick("zwinięty", "collapsed")
    /** Przycisk na karcie zestawu wlasnego. Krotszy niz [editSet], bo obok stoi jeszcze kosz. */
    val edit get() = pick("Edytuj", "Edit")
    val copyToMine get() = pick("SKOPIUJ DO MOICH", "COPY TO MINE")
    val savedPill get() = pick("ZAPISANO", "SAVED")
    val draftPill get() = pick("SZKIC", "DRAFT")
    /** Druga linia przycisku "Utworz zestaw", gdy na dysku czeka szkic nowego zestawu. */
    val unfinishedDraft get() = pick("masz niedokończony szkic", "you have an unfinished draft")

    // ---- EDYTOR ZESTAWU -------------------------------------------------------
    /** Dopisek do tytulu kopii zestawu z katalogu. Slowo, a nie nawias: font nie ma nawiasow. */
    val copySuffix get() = pick("kopia", "copy")
    val copySet get() = pick("Kopia zestawu", "Copy of a set")
    val copyNote get() = pick(
        "To kopia zestawu z katalogu. Oryginał zostaje bez zmian. Po zapisaniu kopia trafi do " +
            "Twoich zestawów razem z postępem w tych słówkach.",
        "This is a copy of a catalogue set. The original stays as it is. Once saved, the copy " +
            "lands in your sets together with your progress on these words.",
    )
    // Nazwy pol i przyciskow dla czytnika ekranu: pole bez tresci nie ma skad wziac nazwy,
    // a kosz przy wierszu to sama ikona.
    val termLanguage get() = pick("Język haseł", "Language of the terms")
    val definitionLanguage get() = pick("Język tłumaczeń", "Language of the translations")
    fun termLabel(n: Int) = pick("Hasło $n", "Term $n")
    fun definitionLabel(n: Int) = pick("Tłumaczenie $n", "Translation $n")
    fun deleteRow(n: Int) = pick("Usuń wiersz $n", "Delete row $n")
    fun rowsCount(n: Int): String = "$n " + pick(
        Podsumowanie.forma(n, FormyLiczby("wiersz", "wiersze", "wierszy")),
        if (n == 1) "row" else "rows",
    )

    val unsavedChanges get() = pick("Masz niezapisane zmiany.", "You have unsaved changes.")
    val discardChanges get() = pick("ODRZUĆ ZMIANY", "DISCARD CHANGES")
    val backToEditing get() = pick("WRÓĆ DO EDYCJI", "KEEP EDITING")

    /**
     * Wiersze, ktorych zestaw nie przyjmie. [numery] to numery z ekranu, rosnaco. Trzy i wiecej kolejnych
     * skleja sie w zakres ("4-25"): przy zestawie wpisanym najpierw jedna kolumna komunikat
     * mialby inaczej dwadziescia liczb.
     */
    fun incompleteRows(numery: List<Int>): String {
        val lista = listaNumerow(numery, pick("i", "and"))
        return if (numery.size == 1) {
            pick(
                "Wiersz $lista jest niepełny.",
                "Row $lista is incomplete.",
            )
        } else {
            pick(
                "Wiersze $lista są niepełne.",
                "Rows $lista are incomplete.",
            )
        } + " " + pick(
            "Do zestawu trafiają tylko wiersze z hasłem i tłumaczeniem.",
            "Only rows with both a term and a translation go into the set.",
        )
    }
    private fun listaNumerow(numery: List<Int>, spojnik: String): String {
        val kawalki = ArrayList<String>()
        var i = 0
        while (i < numery.size) {
            var j = i
            while (j + 1 < numery.size && numery[j + 1] == numery[j] + 1) j++
            if (j - i >= 2) {
                kawalki.add("${numery[i]}-${numery[j]}")
            } else {
                for (k in i..j) kawalki.add("${numery[k]}")
            }
            i = j + 1
        }
        if (kawalki.size < 2) return kawalki.joinToString()
        return kawalki.dropLast(1).joinToString() + " $spojnik " + kawalki.last()
    }
    val fillInRows get() = pick("UZUPEŁNIĘ", "I'LL FILL THEM IN")
    /** Liczba stoi w napisie, zeby uczen widzial, ile wierszy odpadnie, zanim dotknie przycisku. */
    fun saveWithoutRows(n: Int) = pick(
        if (n == 1) "ZAPISZ BEZ TEGO WIERSZA" else "ZAPISZ BEZ NICH: $n",
        if (n == 1) "SAVE WITHOUT THAT ROW" else "SAVE WITHOUT THEM: $n",
    )
    val missingTerm get() = pick("brakuje hasła", "term missing")
    val missingDefinition get() = pick("brakuje tłumaczenia", "translation missing")
    /** Obie strony bez jednej litery i cyfry ("? = !"): gra nie ma czego porownac z odpowiedzia. */
    val onlySymbols get() = pick("wpisz słowo, nie sam znak", "type a word, not just a symbol")

    /**
     * Zapis zestawu sie nie udal i edytor zostaje otwarty. Ogolny [saveFailed] mowi "ostatnia
     * zmiana moze nie przetrwac", a tu byloby to nieprawda w obie strony: zestawu na dysku nie
     * ma wcale, za to wpisane wiersze nigdzie nie zniknely.
     */
    val setNotSaved get() = pick(
        "Nie udało się zapisać zestawu na telefonie. Zestaw NIE jest zapisany, ale Twoje wiersze " +
            "nadal tu są. Sprawdź wolne miejsce i spróbuj jeszcze raz.",
        "Could not save the set on this device. The set is NOT saved, but your rows are still " +
            "here. Check free space and try again.",
    )

    val draftFound get() = pick(
        "Znaleziono niedokończony szkic z ostatniego razu.",
        "Found an unfinished draft from last time.",
    )
    fun draftSummary(tytul: String, wiersze: Int) =
        tytul.ifBlank { untitledSet } + ": " + rowsCount(wiersze)
    val restoreDraft get() = pick("PRZYWRÓĆ", "RESTORE")
    val discardDraft get() = pick("ODRZUĆ", "DISCARD")

    fun rowDeleted(n: Int) = pick("Usunięto wiersz $n.", "Row $n deleted.")
    val undo get() = pick("COFNIJ", "UNDO")

    val sound get() = pick("Dźwięk", "Sound")
    val lives get() = pick("Życia", "Lives")
    val texture get() = pick("Tło planszy", "Board background")
    val textureGrass get() = pick("TRAWA", "GRASS")
    val textureNight get() = pick("NOC", "NIGHT")
    val textureSand get() = pick("PIASEK", "SAND")
    val systemKeyboard get() = pick("Klawiatura telefonu", "Phone keyboard")
    val systemKeyboardHint get() = pick(
        "Zamiast klawiatury z gry — z mikrofonem do dyktowania",
        "Use your phone's keyboard — it has a microphone")
    val speed get() = pick("Tempo", "Speed")
    val speedSlow get() = pick("WOLNO", "SLOW")
    val speedNormal get() = pick("NORMALNIE", "NORMAL")
    val speedFast get() = pick("SZYBKO", "FAST")
    val speedNote
        get() = pick(
            "Tempo ustawia szybkość potworków. Na WOLNO masz więcej czasu na wpisanie " +
                "dłuższych haseł: punkty liczą się tak samo.",
            "Speed sets how fast monsters walk. On SLOW you get more time for longer " +
                "answers: scoring is unchanged."
        )
    val language get() = pick("Język", "Language")
    val direction get() = pick("Kierunek tłumaczenia", "Translation direction")
    val dirTermToDef get() = pick("hasło → tłumaczenie", "term → definition")
    val dirDefToTerm get() = pick("tłumaczenie → hasło", "definition → term")
    val dirRandom get() = pick("losowo", "random")
    /**
     * Notka pod przelacznikiem Dzwiek w OPCJACH.
     *
     * Do 0.9.18 mowila "nie ma plikow audio". Bylo to prawda, zanim doszla wymowa: paczka
     * wiezie dzis 1955 nagran .ogg w assets/audio (odtwarza je Pronunciation), a uczen slyszy
     * je przyciskiem glosnika w TRUDNYCH SLOWACH. Notka przeczyla wiec temu, co aplikacja
     * przed chwila zrobila. Zdanie o lektorze systemowym jest tu, bo dla hasla spoza naszych
     * nagran Pronunciation schodzi na TextToSpeech telefonu — czyli tekst hasla trafia do
     * INNEJ aplikacji, i uczen ma prawo o tym wiedziec z ekranu, ktory tlumaczy ten przelacznik.
     */
    val soundNote
        get() = pick(
            "Efekty gry to proste tony generowane na urządzeniu. Wymowa haseł pochodzi z nagrań " +
                "dołączonych do aplikacji — nic nie jest pobierane z sieci. Hasło spoza tych " +
                "nagrań przeczyta lektor systemowy Twojego telefonu.",
            "Game effects are simple tones generated on the device. Word pronunciation comes " +
                "from recordings bundled with the app — nothing is downloaded. A word without " +
                "a recording is read out by your phone's system text-to-speech."
        )

    val score get() = pick("Punkty", "Score")
    val level get() = pick("Poziom", "Level")
    val gameOver get() = pick("KONIEC GRY", "GAME OVER")

    /** Przegrana runda, ktora pobila rekord: ten sam moment, ale to nie porazka. */
    val roundOver get() = pick("KONIEC RUNDY", "ROUND OVER")
    /** Tytul ekranu wyniku, gdy runda skonczona zamknela sie sama: kazde slowo ma odpowiedz. */
    val roundComplete get() = pick("RUNDA UKOŃCZONA", "ROUND COMPLETE")
    val playAgain get() = pick("JESZCZE RAZ", "PLAY AGAIN")
    val toMenu get() = pick("DO MENU", "TO MENU")
    /** Glowny przycisk ekranu wyniku, gdy runda jest krokiem czegos wiekszego (sesja, trudne slowa). */
    val next get() = pick("DALEJ", "NEXT")

    // ---- EKRAN WYNIKU: slowa, ktore doszly do dziala --------------------------
    // Naglowek rysuje czcionka pikselowa, wiec bez nawiasow i cudzyslowow; wiersze listy i
    // zdanie o pustej liscie ida zwyklym Text.
    val toReview get() = pick("DO POWTÓRKI", "TO REVIEW")
    /** Jedna linia takze na telefonie 320 dp (13 sp), stad zdanie bez zadnych dopowiedzen. */
    val nothingMissed get() = pick(
        "Żadne słowo nie doszło do działka.",
        "No word reached the cannon.",
    )
    /** Licznik przy slowie przepuszczonym wiecej niz raz, dla czytnika ekranu (na ekranie stoi "×2"). */
    fun missedTimes(n: Int): String = pick("$n razy", "$n times")
    val pause get() = pick("Pauza", "Pause")
    val resume get() = pick("Wróć do gry", "Resume")
    val killsLabel get() = pick("Pokonane", "Defeated")
    val bestStreakLabel get() = pick("Najdłuższa seria", "Best streak")
    val noScores get() = pick("Brak wyników: zagraj pierwszą grę.", "No scores yet: play your first game.")
    val gamesPlayed get() = pick("Rozegrane gry", "Games played")
    val totalKills get() = pick("Łącznie pokonanych", "Total defeated")
    val bestScore get() = pick("Najlepszy wynik", "Best score")
    val unlocked get() = pick("zdobyte", "unlocked")
    val locked get() = pick("zablokowane", "locked")
    val emptySetWarning
        get() = pick(
            "Ten zestaw nie ma hasła z tłumaczeniem. Uzupełnij go w ZESTAWACH.",
            "This set has no usable rows. Fill it in under SETS."
        )
    val topSet get() = pick("Najpopularniejszy zestaw", "Most played set")
    val bestRuns get() = pick("Najlepsze gry", "Best games")

    // ---- Etykiety dostepnosci edytora zestawow (TalkBack / VoiceOver) -------

    val iosDiagnosticsUnavailable
        get() = pick(
            "Diagnostyka silników mikrofonu dotyczy wyłącznie wersji na Androida. " +
                "Na iOS rozpoznawaniem mowy zarządza system (Ustawienia → Prywatność i ochrona → Rozpoznawanie mowy).",
            "Microphone engine diagnostics apply to Android only. " +
                "On iOS speech recognition is managed by the system (Settings → Privacy & Security → Speech Recognition).",
        )

    // ---- Podsumowanie nauki po rundzie (Podsumowanie.kt / PodsumowanieRundy.kt) ----
    val roundSummaryHeader get() = pick("NAUKA", "STUDY")
    val roundNoAttempts get() = pick(
        "Ta runda nie sprawdziła żadnego słowa",
        "No words were checked in this round",
    )
    val roundPractised get() = pick("Przećwiczone: %s", "Practised: %s")
    val roundToRepeat get() = pick("Do ponowienia: %s", "To revisit: %s")
    val roundNoMistakes get() = pick(
        "Bez błędów — nic do ponowienia",
        "No slips — nothing to revisit",
    )
    val roundNewlyLearned get() = pick("Nowe słowa: %s", "New words: %s")
    val roundTomorrow get() = pick("Jutro wróć do %s", "Come back tomorrow for %s")
    val roundInDays get() = pick("Za %1\$s wróć do %2\$s", "In %1\$s come back for %2\$s")
    val roundNoReviews get() = pick(
        "Nic nie czeka na powtórkę",
        "No reviews scheduled yet",
    )
    val roundScheduledTotal get() = pick(
        "Zaplanowanych powtórek: %s",
        "Scheduled reviews in total: %s",
    )
    val roundRetryHeader get() = pick("KRÓTKA POPRAWKA", "QUICK RETRY")
    val roundRetryStart get() = pick("POPRAW", "RETRY")
    val roundRetrySkip get() = pick("POMIŃ", "SKIP")

    val sectionProgressHeader get() = pick("POSTĘP DZIAŁU", "SET PROGRESS")
    val sectionNew get() = pick("Nowe", "New")
    val sectionLearning get() = pick("W nauce", "Learning")
    val sectionDue get() = pick("Do powtórki", "Due now")
    val sectionMastered get() = pick("Utrwalone", "Retained")

    fun tekstyRundy(): TekstyRundy = TekstyRundy(
        brakProb = roundNoAttempts,
        przecwiczone = roundPractised,
        doPonowienia = roundToRepeat,
        bezBledow = roundNoMistakes,
        nowoPoznane = roundNewlyLearned,
        jutro = roundTomorrow,
        zaDni = roundInDays,
        brakPowtorek = roundNoReviews,
        zaplanowaneRazem = roundScheduledTotal,
        slowa = pick(FormyLiczby("słowo", "słowa", "słów"), FormyLiczby("word", "words", "words")),
        powtorki = pick(FormyLiczby("powtórki", "powtórek", "powtórek"), FormyLiczby("review", "reviews", "reviews")),
        dni = pick(FormyLiczby("dzień", "dni", "dni"), FormyLiczby("day", "days", "days")),
    )

    fun tekstyDzialu(): TekstyDzialu = TekstyDzialu(
        naglowek = sectionProgressHeader,
        nowe = sectionNew,
        wNauce = sectionLearning,
        doPowtorki = sectionDue,
        utrwalone = sectionMastered,
    )
}


/**
 * Czy W TYM WARIANCIE BUILDU uczen ma jak otworzyc OPCJE → Test mikrofonu.
 *
 * Wartosc musi isc krok w krok za bramka `if (BuildConfig.DEBUG)` na liscie OPCJI
 * (Screens.kt): to jedyna droga do RawMicTestScreen, a ten ekran jest JEDYNYM miejscem
 * w aplikacji, ktore zapisuje plik audio (RawMicTest.zapiszWav -> filesDir). Gdy droga
 * znika, znika tez jedyny wyjatek od zdania "nie zapisujemy zadnych plikow audio".
 *
 * Powod istnienia flagi: w 0.9.18 ekrany diagnostyczne schowano za DEBUG, a polityka dalej
 * opisywala uczniowi nagranie i pozycje w menu, ktorych jego paczka ze sklepu nie ma.
 * Tekst i bramka musza zmieniac sie RAZEM, wiec tekst pyta dokladnie o to, co bramka.
 */
private val TEST_MIKROFONU_OSIAGALNY: Boolean get() = BuildConfig.DEBUG

/**
 * Polityka prywatnosci wbudowana w aplikacje. Google Play wymaga, zeby byla dostepna
 * NIE tylko jako link w Konsoli, ale takze w samej aplikacji — a ze aplikacja nie ma
 * uprawnienia do internetu, tekst musi byc lokalny. Pelna wersja (i data aktualizacji)
 * zyje pod https://matura.uk/polityka-prywatnosci i otwiera ja przegladarka.
 *
 * FUNKCJA, a nie stala: jedno zdanie tej polityki zalezy od wariantu buildu (patrz
 * [TEST_MIKROFONU_OSIAGALNY]), a flaga jest PARAMETREM, zeby test mogl sprawdzic OBA
 * warianty bez udawania BuildConfig.
 *
 * Tekst sklejamy z trzech kawalkow, zamiast wstawiac zmienna do jednego `trimIndent()`:
 * interpolacja dzieje sie PRZED trimIndent(), wiec wieloliniowa wstawka wyrownana do lewej
 * wyzerowalaby wspolne wciecie i rozjechalaby caly dokument.
 *
 * @param testMikrofonuOsiagalny czy w tym buildzie istnieje pozycja OPCJE → Test mikrofonu
 */
internal fun politykaPl(testMikrofonuOsiagalny: Boolean): String =
    POLITYKA_PL_GLOWA + "\n" + punktAudioPl(testMikrofonuOsiagalny) + "\n" + POLITYKA_PL_OGON

/** Wersja angielska tej samej polityki — patrz [politykaPl]. */
internal fun politykaEn(testMikrofonuOsiagalny: Boolean): String =
    POLITYKA_EN_GLOWA + "\n" + punktAudioEn(testMikrofonuOsiagalny) + "\n" + POLITYKA_EN_OGON

/**
 * Punkt o zapisywaniu dzwieku. W wersji sklepowej jest MOCNIEJSZY niz dawny tekst z wyjatkiem,
 * bo mowi prawde o calej paczce: bez ekranu Test mikrofonu zaden plik audio nie powstaje nigdy.
 */
private fun punktAudioPl(testMikrofonuOsiagalny: Boolean): String =
    if (testMikrofonuOsiagalny) {
        """
        • W czasie gry nie nagrywamy dźwięku i nie zapisujemy plików audio — wypowiedź idzie prosto do usługi rozpoznawania mowy.
        • JEDYNY wyjątek to OPCJE → Test mikrofonu, uruchamiany ręcznie: żeby pokazać, czy mikrofon w ogóle działa, zapisuje on kilkusekundowe nagranie do prywatnej pamięci aplikacji i pozwala je odsłuchać. Plik jest nadpisywany przy każdym teście, znika dopiero po odinstalowaniu aplikacji i nigdzie nie jest wysyłany — aplikacja nie ma dostępu do internetu.
        """.trimIndent()
    } else {
        "• Nie nagrywamy dźwięku i nie zapisujemy żadnych plików audio — ani w czasie gry, ani poza nią. " +
            "Wypowiedź idzie prosto do usługi rozpoznawania mowy."
    }

/** Patrz [punktAudioPl]. */
private fun punktAudioEn(testMikrofonuOsiagalny: Boolean): String =
    if (testMikrofonuOsiagalny) {
        """
        • During play we do not record or store any audio — your speech goes straight to the speech recognition service.
        • The ONLY exception is OPTIONS → Microphone test, which you start yourself: to show whether the microphone works at all, it saves a few seconds of audio to the app's private storage and lets you play it back. The file is overwritten by the next test, disappears only when you uninstall the app, and is never sent anywhere — the app has no internet access.
        """.trimIndent()
    } else {
        "• We do not record or store any audio at all — neither during play nor outside it. " +
            "Your speech goes straight to the speech recognition service."
    }

private val POLITYKA_PL_GLOWA = """
MATURA — słówka angielskie · polityka prywatności
Ostatnia aktualizacja: 24 grudnia 2026

W SKRÓCIE
Gra działa na Twoim urządzeniu. Nie ma kont, logowania, reklam ani śledzenia. Aplikacja nie ma uprawnienia dostępu do internetu, więc sama nie może niczego wysłać.

CO ZAPISUJEMY (tylko na urządzeniu)
• nazwę gracza, którą wpisujesz na starcie — pokazuje się przy Twoich wynikach,
• najlepsze wyniki i statystyki gry,
• ustawienia (życia, tempo, kierunek tłumaczenia, język, dźwięk, klawiatura),
• zestawy słówek, które sam(a) dodasz,
• postęp nauki (które słowa znasz i kiedy wracają do powtórki),
• punkty nauki (XP), cel dnia, serię dni, liczbę dni nauki i zdobyte odznaki (same liczby i nazwy odznak, bez listy odpowiedzi),
• datę matury ustawioną w opcjach,
• niedokończony zestaw słówek z edytora, żeby nie zginął, gdy wyjdziesz bez zapisywania,
• przerwaną sesję „Dzisiejsze 5 minut”, żeby dało się ją wznowić.
Te dane leżą w pamięci aplikacji i znikają po jej odinstalowaniu. Nie mamy do nich dostępu.

UDOSTĘPNIANIE
Przycisk UDOSTĘPNIJ przekazuje wybranej przez Ciebie aplikacji sam tekst wyniku, bez nazwy gracza. Wysyła go tamta aplikacja, nie gra.

DŹWIĘK I WYMOWA
Efekty gry to proste tony liczone na urządzeniu. Wymowa haseł pochodzi z nagrań dołączonych do aplikacji — nic nie jest pobierane z sieci. Hasła, których w tych nagraniach nie ma (na przykład z Twoich własnych zestawów), czyta lektor systemowy telefonu: dostaje on sam tekst hasła i to on decyduje, jak go wypowie.

MIKROFON I TRYB GŁOSOWY
Tryb głosowy jest opcjonalny — możesz grać, wpisując odpowiedzi z klawiatury. Jeśli go włączysz, aplikacja poprosi o zgodę na mikrofon (RECORD_AUDIO).
""".trimIndent().trimEnd()

private val POLITYKA_PL_OGON = """
• Wypowiedź zamienia na tekst usługa rozpoznawania mowy zainstalowana w Twoim telefonie (na Androidzie najczęściej Google lub producenta, na iOS usługa Apple). Aplikacja dostaje sam tekst.
• To ta usługa, a nie my, decyduje, GDZIE rozpozna Twoją wypowiedź: na urządzeniu albo w swojej usłudze sieciowej. W tym drugim przypadku wypowiedź trafia do dostawcy (najczęściej Google lub Apple) i podlega JEGO polityce prywatności. Nie obiecujemy więc, że dźwięk nie opuści telefonu — nie mamy nad tym kontroli.
• O rozpoznanie bez internetu prosimy tylko wtedy, gdy telefon potwierdzi pobrany model danego języka, a na Androidzie zapytać o to da się dopiero na Androidzie 13 i nowszym (na iOS decyduje dostępność pakietu dyktowania offline). Na starszych wersjach systemu takiej prośby nie wysyłamy w ogóle.
• Nawet wysłana prośba jest tylko prośbą: gdy silnik jej nie przyjmie albo zamilknie, ponawiamy rozpoznanie bez niej — i wtedy może ono pójść przez sieć.
• To samo dotyczy systemowego okna dyktowania i mikrofonu na klawiaturze telefonu.
• Zgodę na mikrofon cofniesz w Ustawieniach systemu → Aplikacje → MATURA → Uprawnienia (na iOS: Ustawienia → Prywatność i ochrona).

CZEGO NIE ZBIERAMY
Adresu e-mail, lokalizacji, kontaktów, zdjęć, identyfikatorów reklamowych. Brak reklam, analityki i bibliotek śledzących. Nazwa gracza, którą wpisujesz, zostaje na telefonie — nigdzie jej nie wysyłamy i nie musi być Twoim prawdziwym imieniem.

KONTAKT
kuba1k@gmail.com · https://matura.uk/polityka-prywatnosci
""".trimIndent().trimStart()

private val POLITYKA_EN_GLOWA = """
MATURA — English vocabulary · privacy policy
Last updated: 24 December 2026

IN SHORT
The game runs on your device. No accounts, no sign-in, no ads, no tracking. The app has no internet permission, so it cannot send anything anywhere by itself.

WHAT IS STORED (on the device only)
• the player name you type at the start — it shows next to your scores,
• best scores and game statistics,
• settings (lives, speed, translation direction, language, sound, keyboard),
• word sets you add yourself,
• learning progress (which words you know and when they come back for review),
• study points (XP), the daily goal, the day streak, the number of study days and earned badges (numbers and badge names only, no list of answers),
• the exam date set in options,
• an unfinished word set from the editor, so that it is not lost when you leave without saving,
• an interrupted “Today's 5 minutes” session, so that it can be resumed.
This data lives in the app storage and is removed when you uninstall the app. We have no access to it.

SHARING
The SHARE button hands the app you choose the result text only, without your player name. That app sends it, not the game.

SOUND AND PRONUNCIATION
Game effects are simple tones computed on the device. Word pronunciation comes from recordings bundled with the app — nothing is downloaded. Words that are not in those recordings (for example from your own sets) are read out by your phone's system text-to-speech: it receives the word itself and decides how to say it.

MICROPHONE AND VOICE MODE
Voice mode is optional — you can always type your answers. If you turn it on, the app asks for the microphone permission (RECORD_AUDIO).
""".trimIndent().trimEnd()

private val POLITYKA_EN_OGON = """
• Your speech is turned into text by the speech recognition service installed on your phone (on Android usually Google or the manufacturer's own, on iOS Apple's speech service). The app only receives the text.
• That service, not us, decides WHERE your speech is recognised: on the device or in its own online service. In the latter case your speech goes to the provider (usually Google or Apple) under THEIR privacy policy. So we do not promise that the audio never leaves your phone — that is not ours to control.
• We ask for recognition without the internet only when the phone confirms a downloaded model for that language, and on Android that question can only be asked on Android 13 and newer (on iOS it depends on an installed offline dictation pack). On older systems we never send the request at all.
• Even when sent, the request is only a request: if the engine refuses it or goes silent, we retry recognition without it — and then it may go over the network.
• The same applies to the system dictation dialog and to your keyboard's microphone key.
• You can revoke the permission in System settings → Apps → MATURA → Permissions (on iOS: Settings → Privacy & Security).

WHAT WE DO NOT COLLECT
E-mail address, location, contacts, photos, advertising identifiers. No ads, no analytics, no tracking libraries. The player name you type stays on the phone — we never send it anywhere, and it does not have to be your real name.

CONTACT
kuba1k@gmail.com · https://matura.uk/polityka-prywatnosci
""".trimIndent().trimStart()
