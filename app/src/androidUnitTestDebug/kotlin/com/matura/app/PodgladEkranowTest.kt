package com.matura.app

import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import com.matura.app.data.Repository
import com.matura.app.learn.Clock
import com.matura.app.learn.Nagrody
import com.matura.app.learn.Wplyw
import com.matura.app.learn.Zaliczenie
import com.matura.app.ui.MaturaApp
import com.matura.app.ui.EkranWyniku
import com.matura.app.ui.NaglowekKonca
import com.matura.app.ui.NagrodaRundyBlok
import com.matura.app.ui.Palette
import com.matura.app.ui.PrzyciskWyniku
import com.matura.app.ui.Px
import com.matura.app.ui.pixel
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import com.matura.app.data.BuiltInSets
import com.matura.app.learn.Sesja
import com.matura.app.model.Direction
import com.matura.app.model.Entry
import com.matura.app.model.GameMode
import com.matura.app.model.Options
import com.matura.app.model.Profile
import com.matura.app.model.SaveData
import com.matura.app.model.ScoreRecord
import com.matura.app.model.UiLanguage
import com.matura.app.model.WordSet
import com.matura.app.ui.AchievementsScreen
import com.matura.app.ui.DzisiejszaSesjaScreen
import com.matura.app.ui.MenuScreen
import com.matura.app.ui.ModePickScreen
import com.matura.app.ui.MultipleChoiceScreen
import com.matura.app.ui.OptionsScreen
import com.matura.app.ui.PlayScreen
import com.matura.app.ui.SetsScreen
import com.matura.app.ui.SetEditorScreen
import com.matura.app.ui.PrivacyScreen
import com.matura.app.ui.ScoresScreen
import com.matura.app.ui.SetPickScreen
import com.matura.app.ui.StartScreen
import com.matura.app.ui.Str
import com.matura.app.ui.TimeAttackScreen
import com.matura.app.ui.TrueFalseScreen
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream

/**
 * PODGLADY EKRANOW RYSOWANE NA JVM, bez emulatora i bez telefonu.
 *
 * Po co: uklad i tak trzeba OBEJRZEC, a testy semantyki (A11y*, TouchTargetAudit) mowia tylko,
 * ze wezel istnieje i ma rozmiar, nie ze ekran sie miesci i wyglada sensownie. Galaz 0.9.0
 * miala do tego wtyczke zrzutow opartych o Layoutlib i to one pokazaly zepsuty uklad w poziomie;
 * drzewo produkcyjne jej nie przejelo. Ten plik robi to samo jednym testem Robolectrica
 * z natywna grafika: sklada ekran, rysuje okno Activity do bitmapy i zapisuje PNG.
 *
 * Obrazy laduja w `app/build/podglad/<rozmiar>/<nazwa>.png`, czyli w katalogu budowania:
 * NIE sa wersjonowane (ta sama zasada co przy APK i obrazach referencyjnych) i nie sa z niczym
 * porownywane. Test pada tylko wtedy, gdy ekran rzuci wyjatkiem przy skladaniu albo rysowaniu,
 * wiec przy okazji jest dymnym testem kazdego ekranu w kazdym z rozmiarow.
 *
 * Uruchomienie:
 *     ./gradlew :app:testDebugUnitTest --tests 'com.matura.app.PodgladEkranowTest'
 *
 * Dlaczego rysowanie widoku, a nie `captureToImage()`: pod Robolectrikiem `captureToImage`
 * czeka na przerysowanie okna, ktore przy wstrzymanej petli glownej nie nadchodzi (konczy sie
 * ComposeTimeoutException). `decorView.draw(Canvas(bitmap))` idzie ta sama sciezka rysowania
 * i z natywna grafika daje pelny obraz, razem ze sprite'ami i fontem bitmapowym.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class PodgladEkranowTest {

    @get:Rule val rule = createEmptyComposeRule()

    private val str = Str(UiLanguage.PL)

    /**
     * Rozmiary, w ktorych ogladamy kazdy ekran. Maly telefon jest tu najwazniejszy: to na nim
     * przyciski wypadaja poza ekran. Poziom i tablet sa po to, ze Android 16 ignoruje blokade
     * orientacji na ekranach od 600 dp, wiec gra trafi tam niezaleznie od manifestu.
     */
    private val rozmiary = listOf(
        "telefon-maly" to "w320dp-h568dp-port-xhdpi",
        "telefon-niski" to "w360dp-h640dp-port-xhdpi",
        "telefon" to "w360dp-h740dp-port-xhdpi",
        "telefon-poziomo" to "w740dp-h360dp-land-xhdpi",
        "tablet-poziomo" to "w1280dp-h800dp-land-mdpi",
    )

    /**
     * Sklada [ekran] w kazdym z rozmiarow i zapisuje obraz po kazdym kroku z [kroki].
     * Krok to para: nazwa pliku i to, co zrobic PRZED zrzutem (np. przesunac zegar gry).
     */
    private fun podglad(
        nazwa: String,
        kroki: List<Pair<String, () -> Unit>> = listOf("" to {}),
        tylko: List<String>? = null,
        ekran: @Composable () -> Unit,
    ) {
        for ((rozmiar, kwalifikatory) in rozmiary) {
            if (tylko != null && rozmiar !in tylko) continue
            RuntimeEnvironment.setQualifiers(kwalifikatory)
            // Zegar stoi: gra nie biegnie sama, wiec zrzut "w toku" jest powtarzalny.
            rule.mainClock.autoAdvance = false
            zapis = Repository(kotlin.io.path.createTempDirectory("matura").toFile())
            ActivityScenario.launch(ComponentActivity::class.java).use { scenariusz ->
                scenariusz.onActivity { it.setContent { ekran() } }
                for ((przyrostek, przed) in kroki) {
                    przed()
                    rule.mainClock.advanceTimeByFrame()
                    rule.waitForIdle()
                    scenariusz.onActivity { activity ->
                        val widok = activity.window.decorView
                        val bmp = Bitmap.createBitmap(widok.width, widok.height, Bitmap.Config.ARGB_8888)
                        widok.draw(Canvas(bmp))
                        val katalog = File(KATALOG, rozmiar).apply { mkdirs() }
                        val plik = if (przyrostek.isEmpty()) nazwa else "$nazwa-$przyrostek"
                        FileOutputStream(File(katalog, "$plik.png")).use {
                            bmp.compress(Bitmap.CompressFormat.PNG, 100, it)
                        }
                    }
                }
            }
        }
    }

    private fun czas(ms: Long): () -> Unit = { rule.mainClock.advanceTimeBy(ms) }

    private val profil = Profile(name = "Ola", gamesPlayed = 7, totalKills = 120, bestScore = 640, bestStreak = 7)

    private val dane: SaveData
        get() {
            val zestawy = BuiltInSets.all()
            return SaveData(
                profile = profil,
                sets = zestawy,
                scores = listOf(
                    ScoreRecord("Ola", zestawy[0].title, 640, 4, 7, 31, 0L, GameMode.CLASSIC),
                    ScoreRecord("Ola", zestawy[1].title, 410, 3, 5, 22, 0L, GameMode.TIME_ATTACK),
                    ScoreRecord("Ola", zestawy[2].title, 280, 2, 4, 18, 0L, GameMode.MULTIPLE_CHOICE),
                ),
            )
        }

    @Test
    fun start() = podglad("start") {
        StartScreen(str = str, profile = Profile(), onPlayAnonymously = {})
    }

    @Composable
    private fun menuZ(d: SaveData, jezyk: Str = str) = MenuScreen(
        str = jezyk, profile = d.profile, stan = StanyGrywalizacji.menu(d),
        onDaily = {}, onHardWords = {}, onPlay = {}, onSets = {}, onOptions = {},
        onAchievements = {}, onScores = {}, onExit = {},
    )

    @Test
    fun menu() = podglad("menu") { menuZ(StanyGrywalizacji.wToku) }

    @Test
    fun menu_nowy() = podglad("menu-nowy") { menuZ(StanyGrywalizacji.nowy) }

    @Test
    fun menu_dluga_seria() = podglad("menu-dluga-seria") {
        val d = StanyGrywalizacji.dlugaSeria
        menuZ(d.copy(options = d.options.copy(uiLanguage = UiLanguage.EN)), Str(UiLanguage.EN))
    }

    /**
     * Prawdziwa aplikacja od ekranu startowego do konca przegranej rundy KLASYCZNEJ z jednym
     * trafieniem: tu widac, co uczen dostaje najczesciej, czyli runde bez rekordu i bez odznak.
     */
    @Test
    fun aplikacja_runda() = podglad(
        "aplikacja",
        kroki = listOf(
            "menu" to { stuknij(str.zacznijGre) },
            "wybor" to { stuknij(str.play) },
            "koniec" to {
                stuknij("LOSOWY MIKS"); stuknij(str.modeClassic)
                czas(170_000)()
                repeat(4) { rule.mainClock.advanceTimeByFrame() }
            },
        ),
    ) {
        MaturaApp(
            repo = zapis,
            onExitApp = {}, zegar = Clock { StanyGrywalizacji.DZIEN * 86_400_000L + 43_200_000L },
        )
    }

    // Poza kompozycja: lint nie rozpoznaje typu Repository(File) i "remember { Repository(...) }"
    // uznaje za remember, ktory nic nie zwraca, a to jest blad przerywajacy lintDebug.
    // Kazdy rozmiar ekranu dostaje swiezy zapis (patrz podglad), zeby wszystkie pokazywaly to samo.
    private lateinit var zapis: Repository

    private fun stuknij(opis: String) {
        rule.onNodeWithContentDescription(opis).performClick()
        repeat(4) { rule.mainClock.advanceTimeByFrame() }
    }

    /** Blok nagrod w pelnym skladzie: rekord, nowy etap, cel dnia, dzien wolny i odznaki. */
    @Test
    fun nagroda_po_rundzie() = podglad(
        "nagroda",
        kroki = listOf("" to czas(1_500), "dol" to {
            // Przy stojacym zegarze performScrollTo czeka w nieskonczonosc na koniec przewijania.
            rule.mainClock.autoAdvance = true
            rule.onNodeWithContentDescription("UDOSTĘPNIJ").performScrollTo()
            rule.mainClock.autoAdvance = false
            czas(300)()
        }),
    ) {
        val przed = StanyGrywalizacji.wToku.dorobek.copy(seria = 6, dniNauki = 11, wolne = 1)
        val po = przed.copy(
            xp = 510, xpDzis = 75, seria = 7, seriaDzien = StanyGrywalizacji.DZIEN, dniNauki = 12, wolne = 2,
            odznaki = przed.odznaki + mapOf("SERIA_7" to StanyGrywalizacji.DZIEN, "SLOWA_75" to StanyGrywalizacji.DZIEN),
        )
        val baza = StanyGrywalizacji.wToku
        val rekord = ScoreRecord("Ola", baza.sets[0].title, 910, 4, 9, 31, 0L, GameMode.CLASSIC)
        val wczesniej = rekord.copy(score = 640)
        val n = Nagrody.roznica(
            baza.copy(dorobek = przed, scores = listOf(wczesniej)),
            baza.copy(dorobek = po, scores = listOf(rekord, wczesniej)),
            listOf(Wplyw(Zaliczenie.AWANS, 20, null), Wplyw(Zaliczenie.UTRWALENIE, 30, null)),
            rekord, StanyGrywalizacji.DZIEN,
        )
        val naglowek = NaglowekKonca(Px.icon_trophy, str.roundOver, Palette.Gold)
        EkranWyniku(
            ikona = pixel(naglowek.ikona), tytul = naglowek.tytul, kolorTytulu = naglowek.kolor,
            punkty = 910, opisPunktow = "Punkty 910",
            glowny = PrzyciskWyniku(str.playAgain) {}, drugi = PrzyciskWyniku(str.toMenu) {},
        ) {
            NagrodaRundyBlok(n, emptyList(), przed.xp, UiLanguage.PL, dzwiek = false, onNoweSlowa = {}, onUdostepnij = {})
        }
    }

    @Test
    fun wybor_dzialu() = podglad("wybor-dzialu") {
        SetPickScreen(
            str = str, sets = BuiltInSets.all(), onBack = {}, onPick = {},
            progress = StanyGrywalizacji.wToku.progress, dzis = StanyGrywalizacji.DZIEN,
        )
    }

    /** Lista zestawow: wlasne na gorze (jeden ze szkicem), pod nimi katalog w dzialach. */
    @Test
    fun lista_zestawow() = podglad(
        "zestawy",
        kroki = listOf("" to {}, "dzial" to {
            rule.onNode(hasScrollToIndexAction()).performScrollToIndex(6)
            czas(300)()
        }),
    ) {
        SetsScreen(
            str = str,
            sets = BuiltInSets.all() + malyZestaw.copy(id = "user-1", title = "Słówka z lekcji 12") +
                malyZestaw.copy(id = "user-2", title = "Kartkówka w piątek"),
            onBack = {}, onCreate = {}, onEdit = {}, onDelete = {}, szkice = setOf("user-1"),
        )
    }

    @Test
    fun edytor_nowy() = podglad("edytor-nowy") {
        SetEditorScreen(str = str, existing = null, onBack = {}, onSave = { true })
    }

    @Test
    fun edytor_wlasny() = podglad("edytor-wlasny") {
        SetEditorScreen(
            str = str, existing = malyZestaw.copy(id = "user-1", title = "Słówka z lekcji 12"),
            onBack = {}, onSave = { true },
        )
    }

    @Test
    fun edytor_z_katalogu() = podglad("edytor-katalog") {
        SetEditorScreen(str = str, existing = BuiltInSets.all().first(), onBack = {}, onSave = { true })
    }

    @Test
    fun prywatnosc() = podglad("prywatnosc") { PrivacyScreen(str = str, onBack = {}) }

    @Test
    fun wybor_trybu() = podglad("wybor-trybu") {
        ModePickScreen(str = str, set = BuiltInSets.all().first(), onBack = {}, onPickMode = {})
    }

    @Test
    fun opcje() = podglad("opcje") {
        OptionsScreen(str = str, options = Options(), onBack = {}, onChange = {})
    }

    @Test
    fun osiagniecia() = podglad(
        "osiagniecia",
        kroki = listOf("" to {}, "odznaki" to { przewinListe(9) }, "etapy" to { przewinListe(30) }),
    ) { StanyGrywalizacji.Osiagniecia() }

    private fun przewinListe(doPozycji: Int) {
        rule.onNode(hasScrollToIndexAction()).performScrollToIndex(doPozycji)
        czas(300)()
    }

    @Test
    fun wyniki() = podglad("wyniki") {
        ScoresScreen(str = str, data = dane, onBack = {})
    }

    @Test
    fun gra_klasyczna() = podglad(
        "gra-klasyczna",
        kroki = listOf("w-toku" to czas(14_000), "koniec" to czas(150_000)),
    ) {
        PlayScreen(
            set = BuiltInSets.all().first(), options = Options(), str = str,
            playerName = "Ola", onExit = {}, onFinished = {}, onAttempt = {},
        )
    }

    /**
     * Runda przy nieudanym zapisie. W trakcie komunikat lezy u dolu, na klawiaturze, tak jak
     * kladzie go aplikacja nad kazdym ekranem; po rundzie stoi nad przyciskami wyniku, a nie na nich.
     */
    @Test
    fun gra_klasyczna_blad_zapisu() = podglad(
        "gra-klasyczna-blad-zapisu",
        kroki = listOf("w-toku" to czas(14_000), "koniec" to czas(150_000)),
    ) {
        PlayScreen(
            set = BuiltInSets.all().first(), options = Options(), str = str,
            playerName = "Ola", onExit = {}, onFinished = {},
            uwaga = str.saveFailed, onAttempt = {},
        )
    }

    /**
     * Cztery slowa, zeby runde skonczona dalo sie w podgladzie PRZEJSC klawiatura gry, a nie
     * tylko obejrzec w biegu. "schoolmate" ma jedna z najdluzszych odpowiedzi w katalogu: to na niej
     * widac, czy odkryta odpowiedz i wiersz listy mieszcza sie na waskim telefonie. Najdluzsza
     * ("meet friends") oglada sie jako PYTANIE w dlugie_pytanie.
     */
    private val malyZestaw = WordSet(
        id = "podglad",
        title = "Podglad",
        entries = listOf(
            Entry("ache", "ból", "w000000000001"),
            Entry("schoolmate", "kolega ze szkoły, koleżanka ze szkoły", "w000000000002"),
            Entry("salary", "pensja", "w000000000003"),
            Entry("homework", "praca domowa", "w000000000004"),
        ),
    )

    /** Najdluzsze pytania katalogu na planszy: maja sie zmniejszyc, a nie stracic oba konce. */
    @Test
    fun dlugie_pytanie() = podglad("gra-dlugie-pytanie", kroki = listOf("" to czas(9_000))) {
        PlayScreen(
            set = WordSet(
                id = "podglad", title = "Podglad",
                entries = BuiltInSets.all().flatMap { it.entries }
                    .filter { it.term == "meet friends" || it.term == "schoolmate" },
            ),
            options = Options(direction = Direction.DEF_TO_TERM), str = str,
            playerName = "Ola", onExit = {}, onFinished = {}, onAttempt = {},
        )
    }

    private fun jest(opis: String): Boolean =
        rule.onAllNodesWithContentDescription(opis).fetchSemanticsNodes().isNotEmpty()

    /** Przesuwa zegar gry, az [warunek] bedzie prawda (plansza jest rysunkiem, wiec pytamy semantyke). */
    private fun grajAz(co: String, warunek: () -> Boolean) {
        repeat(400) {
            if (warunek()) return
            rule.mainClock.advanceTimeBy(250)
        }
        error("po 100 s gry dalej nie ma: $co")
    }

    /** Odpowiedz wpisana klawiatura gry i zatwierdzona. */
    private fun wpisz(odpowiedz: String) {
        for (znak in odpowiedz) {
            rule.onNodeWithContentDescription(if (znak == ' ') str.keySpace else znak.uppercase()).performClick()
        }
        rule.onNodeWithContentDescription(str.keyEnter).performClick()
    }

    /**
     * Runda spokojna i skonczona od srodka do konca, tak jak idzie krok dziennej sesji:
     *  - "w-toku": cztery slowa na planszy, jedno zaliczone, w rogu licznik zamiast serc;
     *  - "odkrycie": trzy zaliczone, czwarte doszlo do dziala i plansza pokazuje odpowiedz;
     *  - "koniec": czwarte wrocilo i dostalo odpowiedz, wiec runda zamknela sie sama.
     */
    @Test
    fun gra_klasyczna_spokojna() = podglad(
        "gra-klasyczna-spokojna",
        kroki = listOf(
            // Po 13 s wszystkie cztery potworki sa juz na planszy, a zaden jeszcze nie doszedl.
            "w-toku" to { czas(13_000)(); wpisz("pensja"); czas(700)() },
            "odkrycie" to {
                wpisz("bol"); wpisz("praca domowa")
                grajAz("odkryta odpowiedz") { jest("schoolmate: kolega ze szkoły, koleżanka ze szkoły") }
                czas(400)()
            },
            "koniec" to {
                // Slowo wraca na plansze najpozniej 3,8 s po tym, jak doszlo do dziala.
                czas(4_500)()
                wpisz("kolega ze szkoly")
                grajAz("ekran RUNDA UKONCZONA") { jest(str.roundComplete) }
            },
        ),
    ) {
        PlayScreen(
            set = malyZestaw, options = Options(), str = str,
            playerName = "Ola", onExit = {}, onFinished = {},
            calm = true, finite = true, onContinue = {}, onAttempt = {},
        )
    }

    /** Runda ukonczona bez jednego przepuszczonego slowa: zdanie zamiast pustej ramki listy. */
    @Test
    fun gra_klasyczna_bez_bledow() = podglad(
        "gra-klasyczna-bez-bledow",
        kroki = listOf(
            "koniec" to {
                czas(13_000)()
                wpisz("pensja"); wpisz("bol"); wpisz("praca domowa"); wpisz("kolega ze szkoly")
                grajAz("ekran RUNDA UKONCZONA") { jest(str.roundComplete) }
            },
        ),
    ) {
        PlayScreen(
            set = malyZestaw, options = Options(), str = str,
            playerName = "Ola", onExit = {}, onFinished = {},
            calm = true, finite = true, onAttempt = {},
        )
    }

    /**
     * Runda skonczona z zyciami (krok GRA bez nowych slow). Licznik stoi w rzedzie serc, za
     * ostatnim, dopoki miesci sie przed przyciskiem pauzy: tak jest na niskich telefonach.
     * Na wysokiej planszy caly HUD jest wiekszy i licznik schodzi pod serca.
     */
    @Test
    fun gra_klasyczna_skonczona() = podglad(
        "gra-klasyczna-skonczona",
        kroki = listOf("w-toku" to { czas(13_000)(); wpisz("pensja"); czas(700)() }),
    ) {
        PlayScreen(
            set = malyZestaw, options = Options(), str = str,
            playerName = "Ola", onExit = {}, onFinished = {},
            finite = true, onContinue = {}, onAttempt = {},
        )
    }

    /** Pierwszy dzien: piec nowych slow, wiec runda gry jest spokojna i ma plakietke. */
    @Test
    fun dzisiejsza_sesja() = podglad("dzisiejsza-sesja") {
        val dzien = 19_875
        val plan = Sesja.zaplanuj(
            emptyMap(), BuiltInSets.all().first().entries.map { it.id }, Direction.TERM_TO_DEF, dzien,
        )
        val stan = Sesja.rozpocznij(plan) { 0L }
        DzisiejszaSesjaScreen(
            jezyk = UiLanguage.PL,
            plan = plan,
            stan = stan,
            podsumowanie = Sesja.podsumuj(plan, stan, emptyMap(), dzien),
            czasNaKoniec = true,
            wznowiona = true,
            onPrzerwij = {}, onKrok = {}, onDalej = {}, onZakoncz = {},
        )
    }

    @Test
    fun prawda_falsz() = podglad(
        "prawda-falsz",
        kroki = listOf("w-toku" to czas(1_000), "koniec" to czas(150_000)),
    ) {
        TrueFalseScreen(
            set = BuiltInSets.all().first(), options = Options(), str = str,
            playerName = "Ola", onExit = {}, onFinished = {}, onAttempt = {},
        )
    }

    @Test
    fun wielokrotny_wybor() = podglad(
        "wielokrotny-wybor",
        kroki = listOf("w-toku" to czas(1_000), "koniec" to czas(150_000)),
    ) {
        MultipleChoiceScreen(
            set = BuiltInSets.all().first(), options = Options(), str = str,
            playerName = "Ola", onExit = {}, onFinished = {}, onAttempt = {},
        )
    }

    @Test
    fun na_czas() = podglad(
        "na-czas",
        kroki = listOf("w-toku" to czas(3_000), "koniec" to czas(200_000)),
    ) {
        TimeAttackScreen(
            set = BuiltInSets.all().first(), options = Options(), str = str,
            playerName = "Ola", onExit = {}, onFinished = {}, onAttempt = {},
        )
    }

    private companion object {
        /** Katalog budowania modulu: Gradle uruchamia testy z katalogiem roboczym `app/`. */
        val KATALOG = File(System.getProperty("podglad.dir") ?: "build/podglad")
    }
}
