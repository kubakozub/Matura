package com.matura.app.ui

import com.matura.app.data.SampleData
import com.matura.app.learn.Kalendarz
import com.matura.app.learn.NagrodaRundy
import com.matura.app.learn.Nagrody
import com.matura.app.learn.Odznaki
import com.matura.app.learn.Podpisy
import com.matura.app.learn.Podsumowanie
import com.matura.app.learn.Udostepnianie
import com.matura.app.learn.Wplyw
import com.matura.app.model.UiLanguage
import com.matura.app.model.SaveData
import com.matura.app.model.WordProgress
import com.matura.app.platform.przesuniecieStrefyMs
import com.matura.app.platform.Zamek
import com.matura.app.platform.currentTimeMillis

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.matura.app.audio.rememberPronunciation
import com.matura.app.data.BuiltInSets
import com.matura.app.data.Repository
import com.matura.app.game.Matching
import com.matura.app.learn.Attempt
import com.matura.app.learn.Clock
import com.matura.app.learn.PlanSesji
import com.matura.app.learn.RodzajKroku
import com.matura.app.learn.Sesja
import com.matura.app.learn.Srs
import com.matura.app.learn.Trudne
import com.matura.app.model.Direction
import com.matura.app.model.Entry
import com.matura.app.model.GameMode
import com.matura.app.model.Options
import com.matura.app.model.ScoreRecord
import com.matura.app.model.WordSet
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface Screen {
    data object Start : Screen
    data object Menu : Screen
    data object SetPick : Screen
    data class ModePick(val setId: String) : Screen
    data class Play(val setId: String, val mode: GameMode) : Screen
    data object Sets : Screen
    data class Editor(val setId: String?) : Screen
    data object Options : Screen
    data object Achievements : Screen
    data object Scores : Screen
    data object Privacy : Screen
    data object VoiceTest : Screen

    /**
     * Test SUROWEGO mikrofonu — AudioRecord z pominieciem calej warstwy rozpoznawania mowy.
     *
     * Osobny ekran, a nie czesc [VoiceTest], bo odpowiada na INNE pytanie: tamten mierzy silniki,
     * ten mierzy, czy do aplikacji w ogole dochodzi dzwiek. Gdy kazdy silnik milczy, bez tej
     * odpowiedzi nie da sie odroznic zepsutego silnika od mikrofonu oddajacego same zera.
     */
    data object RawMic : Screen
    data object TrudneSlowa : Screen
    data object DzisiejszaSesja : Screen
}

/**
 * Dokad wraca runda, gdy uczen z niej wyjdzie albo nacisnie DALEJ na ekranie wyniku.
 *
 * Runda uruchomiona z dziennej sesji albo z trudnych slow konczyla sie dotad w MENU: uczen
 * musial sam odszukac ekran, z ktorego przyszedl, zeby zobaczyc, co runda zmienila, i isc dalej.
 * Cel powrotu ustawia KAZDE miejsce, ktore startuje runde, a zwykla gra z GRAJ wraca do menu.
 */
private sealed interface PowrotZRundy {
    data object Menu : PowrotZRundy

    /** [krok]: indeks kroku trasy, z ktorego ruszyla runda. Patrz Sesja.poUkonczonejRundzie. */
    data class DzisiejszaSesja(val krok: Int) : PowrotZRundy

    data object TrudneSlowa : PowrotZRundy
}

/**
 * Kolejka nieblokujacych zapisow prob z rozgrywki.
 *
 * W trakcie rundy zapis `matura.json` + `fsync` idzie w tle, zeby zadna poprawna odpowiedz
 * nie gubila klatek animacji. Przed koncem rundy, wyjsciem z ekranu albo zamknieciem
 * kompozycji kolejka jest synchronicznie oprozniana ([oproznijWszystko]), dzieki czemu
 * `recordGame` i `refresh` zawsze widza komplet odpowiedzi.
 */
private class KolejkaZapisu {
    private val zamek = Zamek()
    private val wykonanie = Zamek()
    private val zadania = ArrayDeque<() -> Boolean>()
    private var wToku = false

    fun dodaj(zadanie: () -> Boolean): Boolean = zamek.podZamkiem {
        zadania.addLast(zadanie)
        if (wToku) {
            false
        } else {
            wToku = true
            true
        }
    }

    /** Wykonuje jedno zadanie; false, gdy kolejka jest pusta i watek w tle ma skonczyc. */
    fun wykonajNastepne(): Boolean = wykonanie.podZamkiem {
        val zadanie = zamek.podZamkiem {
            if (zadania.isEmpty()) {
                wToku = false
                null
            } else {
                zadania.removeFirst()
            }
        }
        zadanie?.invoke()
        zadanie != null
    }

    /**
     * Konczy wszystko, co czeka, RAZEM z zadaniem, ktore watek w tle juz wyjal, ale jeszcze nie
     * zapisal: bez zamka [wykonanie] ekran wyniku czytal wtedy stan bez ostatniej odpowiedzi.
     */
    fun oproznijWszystko() {
        while (true) {
            val bylo = wykonanie.podZamkiem {
                val zadanie = zamek.podZamkiem { if (zadania.isEmpty()) null else zadania.removeFirst() }
                zadanie?.invoke()
                zadanie != null
            }
            if (!bylo) return
        }
    }
}

/**
 * @param onExitApp przycisk WYJDZ w menu; null = brak przycisku (iOS: aplikacja nie zamyka sie sama).
 * @param zegar zrodlo czasu dla dnia harmonogramu, sesji i zapisu prob. Parametr z domyslnym
 *   zegarem systemowym, zeby test mogl przestawic dobe bez czekania do polnocy.
 */
@Composable
fun MaturaApp(
    repo: Repository,
    onExitApp: (() -> Unit)?,
    zegar: Clock = remember { Clock { currentTimeMillis() } },
) {
    var data by remember { mutableStateOf(repo.load()) }
    var stack by remember { mutableStateOf(listOf<Screen>(Screen.Start)) }
    var mixSet by remember { mutableStateOf<WordSet?>(null) }

    val screen = stack.last()
    val str = remember(data.options.uiLanguage) { Str(data.options.uiLanguage) }

    val zakresTla = rememberCoroutineScope()
    val kolejkaZapisu = remember { KolejkaZapisu() }
    DisposableEffect(Unit) { onDispose { kolejkaZapisu.oproznijWszystko() } }

    fun push(s: Screen) { stack = stack + s }
    fun pop() { if (stack.size > 1) stack = stack.dropLast(1) }
    fun replaceTop(s: Screen) { stack = stack.dropLast(1) + s }
    // Czy OSTATNI zapis padl. Repository czysci lastSaveError po udanym zapisie, wiec ta
    // flaga sama gasnie, gdy dysk znowu przyjmie dane — nie trzeba jej odklikiwac.
    var bladZapisu by remember { mutableStateOf(false) }

    // Jedyne gardlo odczytu stanu po zmianie. Dlatego TU, a nie w 13 wywolaniach repo:
    // kazde z nich konczy sie refresh(), a te, ktore go celowo pomijaja (zapis proby w
    // trakcie rundy), i tak domykaja sie przez refresh() w finish().
    // Najpierw kolejka prob z rundy: odczyt ma widziec komplet odpowiedzi.
    fun refresh() {
        kolejkaZapisu.oproznijWszystko()
        data = repo.load()
        bladZapisu = repo.lastSaveError != null
    }

    // Dzien harmonogramu dla calej aplikacji.
    //
    // Byl liczony RAZ na zycie Activity, a proces potrafi przezyc noc w tle. Rano sesja i trudne
    // slowa pracowaly wtedy na wczoraj: dzisiejsze powtorki nie byly proponowane, wznawiala sie
    // wczorajsza niedokonczona sesja, a o slowach zaleglych dzis ekran mowil "nastepna powtorka
    // jutro". Teraz to stan odswiezany w dwoch chwilach: gdy aplikacja wraca na wierzch
    // (ON_START nizej) i gdy uczen otwiera z menu sesje albo trudne slowa.
    //
    // Miedzy tymi chwilami stoi w miejscu i to tez jest celowe: polnoc UTC nie przestawia list
    // pod palcami ucznia, ktory wlasnie na nie patrzy, ani trasy, z ktorej wlasnie wyszla runda.
    var dzisiaj by remember { mutableIntStateOf(Srs.dayOf(zegar)) }
    // Dzien z KALENDARZA telefonu, tylko do odliczania do matury: miedzy polnoca a 1:00 rozni sie
    // od dnia harmonogramu, a liczba dni ma sie zgadzac z kalendarzem na scianie.
    var dzienKalendarza by remember { mutableIntStateOf(dzienZKalendarza(zegar)) }
    fun odswiezDzien() {
        dzisiaj = Srs.dayOf(zegar)
        dzienKalendarza = dzienZKalendarza(zegar)
    }
    // Menu mowi o dzisiejszym dniu (XP, cel, podpis sesji, dni do matury), a wchodzi sie na nie
    // takze z trasy sesji, na ktorej dzien celowo stoi.
    LaunchedEffect(screen) { if (screen == Screen.Menu) odswiezDzien() }
    val wlascicielCyklu = LocalLifecycleOwner.current
    DisposableEffect(wlascicielCyklu, zegar) {
        val obserwator = LifecycleEventObserver { _, zdarzenie ->
            if (zdarzenie == Lifecycle.Event.ON_START) odswiezDzien()
        }
        wlascicielCyklu.lifecycle.addObserver(obserwator)
        onDispose { wlascicielCyklu.lifecycle.removeObserver(obserwator) }
    }
    // Jedna instancja wymowy na cala aplikacje; zwalnia zasoby przy wyjsciu z kompozycji.
    val wymowa = rememberPronunciation()
    DisposableEffect(wymowa) { onDispose { wymowa.release() } }
    // CZYM RUNDA ROZNI SIE OD ZWYKLEJ GRY Z "GRAJ". Piec rzeczy, ustawianych zawsze razem przez
    // [rodzajRundy], zeby zadne miejsce startu rundy nie zostawilo ktorejs po poprzedniej.
    //
    // Spokojna: potworek przy dziale nie zabiera zycia (GameConfig.calm). Tak ida rundy, w ktorych
    // uczen dopiero poznaje slowa: krok sesji z nowymi slowami i cwiczenie trudnych slow.
    var rundaSpokojna by remember { mutableStateOf(false) }
    // Skonczona: zamyka sie sama, gdy kazde slowo dostalo poprawna odpowiedz (GameConfig.finite).
    var rundaSkonczona by remember { mutableStateOf(false) }
    // Kierunek, w ktorym runda ma byc zagrana; null znaczy "wedlug ustawien ucznia". Sesja i lista
    // trudnych slow licza postep w JEDNYM kierunku, wiec runda nie moze losowac go slowo po slowie.
    var kierunekRundy by remember { mutableStateOf<Direction?>(null) }
    var powrotZRundy by remember { mutableStateOf<PowrotZRundy>(PowrotZRundy.Menu) }
    // Plan sesji, z ktorej wyszla biezaca runda; null dla rundy uruchomionej skadinad.
    //
    // Zyje tu, a nie na ekranie sesji, bo ekran sesji jest na czas rundy poza kompozycja.
    // Bez tego dzienna sesja nie dostawala z rundy ani jednej odpowiedzi: pasek postepu stal
    // na zerze przez cala sesje, a podsumowanie pokazywalo "Powtorzone: 0 · Nowe: 0" po
    // przerobieniu calej trasy.
    var planSesji by remember { mutableStateOf<PlanSesji?>(null) }
    fun rodzajRundy(
        spokojna: Boolean,
        skonczona: Boolean,
        kierunek: Direction?,
        powrot: PowrotZRundy,
        plan: PlanSesji?,
    ) {
        rundaSpokojna = spokojna
        rundaSkonczona = skonczona
        kierunekRundy = kierunek
        powrotZRundy = powrot
        planSesji = plan
    }
    // Numer rundy uruchomionej z tego ekranu. Wartosc Screen.Play bywa ta sama dwa razy pod rzad
    // (poprawka po poprawce: MIX i KLASYCZNY), a ekran gry ma wtedy zaczac od nowa.
    var nrRundy by remember { mutableIntStateOf(0) }
    fun zwyklaRunda() = rodzajRundy(false, false, null, PowrotZRundy.Menu, null)
    // Kierunek listy trudnych slow, z ktorej uczen ruszyl na cwiczenie: po rundzie wraca na te
    // sama liste, a nie na te z ustawien. null (wejscie z menu) znaczy "wedlug ustawien".
    var kierunekTrudnych by remember { mutableStateOf<Direction?>(null) }
    var odznakiDoPokazania by remember { mutableStateOf(emptySet<String>()) }

    BackHandler(enabled = stack.size > 1) { pop() }

    Box(
        Modifier
            .fillMaxSize()
            .background(Palette.Background)
            // Jedyne miejsce, ktore odsuwa tresc od chromu systemu - stad w dol
            // insety sa juz skonsumowane i ekrany moga liczyc wysokosc normalnie.
            // Pasek stanu: bez tego zegarek systemowy lezal na sercach i amunicji.
            // Pasek nawigacji: bez tego dolny przycisk w MENU, OPCJACH, SETS i
            // edytorze wpadal pod pasek gestow - klawiatura radzila sobie sama,
            // reszta ekranow nie.
            // IME: StartScreen i edytor maja prawdziwe pola tekstowe, wiec przy
            // otwartej klawiaturze systemowej tresc musi sie podniesc.
            // Wyciecie w ekranie: w poziomie sprite'y nie wchodza pod kamere.
            .safeDrawingPadding()
    ) {
        when (val s = screen) {
            Screen.Start -> StartScreen(
                str = str,
                profile = data.profile,
                onPlayAnonymously = { name ->
                    repo.setProfile(data.profile.copy(name = name, anonymous = true))
                    refresh()
                    replaceTop(Screen.Menu)
                },
                odliczanie = Nagrody.odliczanie(
                    data.options.maturaDzien, dzienKalendarza, data.options.odliczanie,
                )?.let { if (str.lang == UiLanguage.PL) it.pl else it.en },
            )

            Screen.Menu -> MenuScreen(
                str = str,
                profile = data.profile,
                stan = remember(data, dzisiaj, dzienKalendarza) { stanMenu(data, dzisiaj, dzienKalendarza) },
                onDaily = {
                    zwyklaRunda()
                    odswiezDzien()
                    push(Screen.DzisiejszaSesja)
                },
                onHardWords = {
                    kierunekTrudnych = null
                    odswiezDzien()
                    push(Screen.TrudneSlowa)
                },
                onPlay = { zwyklaRunda(); push(Screen.SetPick) },
                onSets = { push(Screen.Sets) },
                onOptions = { push(Screen.Options) },
                onAchievements = {
                    // Otwarcie profilu JEST pokazaniem nowych odznak. Nazwy zostaja tu, zeby
                    // plakietka NOWA dotrwala do wyjscia z ekranu.
                    odznakiDoPokazania = data.dorobek.odznakiNowe
                    if (odznakiDoPokazania.isNotEmpty()) {
                        repo.potwierdzOdznaki()
                        refresh()
                    }
                    push(Screen.Achievements)
                },
                onScores = { push(Screen.Scores) },
                onExit = onExitApp,
            )

            Screen.SetPick -> SetPickScreen(
                str = str,
                sets = data.sets,
                progress = data.progress,
                kierunek = kierunekNauki(data.options),
                dzis = dzisiaj,
                onBack = { pop() },
                onPick = { set ->
                    // Zestaw losowy nie jest zapisany w danych - trzymamy wylosowana
                    // partie tutaj, zeby ModePick i Play widzialy DOKLADNIE ta sama.
                    if (set.id == BuiltInSets.MIX_ID) mixSet = set
                    push(Screen.ModePick(set.id))
                },
            )

            is Screen.ModePick -> ModePickScreen(
                str = str,
                set = if (s.setId == BuiltInSets.MIX_ID) mixSet else data.sets.firstOrNull { it.id == s.setId },
                onBack = { pop() },
                onPickMode = { mode -> replaceTop(Screen.Play(s.setId, mode)) },
            )

            is Screen.Play -> {
                val set = if (s.setId == BuiltInSets.MIX_ID) mixSet else data.sets.firstOrNull { it.id == s.setId }
                if (set == null) {
                    pop()
                } else {
                    // Wszystkie tryby maja ta sama sygnature ekranu; tryb doklejamy
                    // do rekordu tutaj, wiec same ekrany nie musza go znac.
                    // Wyjscie w POLOWIE rundy tez musi przeladowac dane: odpowiedzi poszly juz
                    // do zapisu (postep i slad w dziennej sesji), a ekran sesji czyta je wprost
                    // z `data`. Bez tego uczen, ktory wyszedl z rundy przyciskiem, wracal do
                    // sesji z licznikiem sprzed rundy. Odswiezenie jest tu bezpieczne, bo gra
                    // wlasnie sie konczy - w TRAKCIE rundy byloby zabojcze, patrz komentarz
                    // przy zapiszProbe.
                    //
                    // Runda wraca TAM, SKAD RUSZYLA (patrz PowrotZRundy). Ta sama droga obsluguje
                    // systemowe "wstecz", wyjscie z ekranu wyniku i przycisk DALEJ.
                    //
                    // Dzien aplikacji stoi, dopoki uczen jest na trasie sesji: runda skonczona po
                    // polnocy UTC wracalaby inaczej do kroku pierwszego nowego planu zamiast do
                    // nastepnego kroku tego, ktory wlasnie robi.
                    val zSesji = powrotZRundy is PowrotZRundy.DzisiejszaSesja
                    val exit: () -> Unit = {
                        refresh()
                        if (!zSesji) odswiezDzien()
                        stack = when (powrotZRundy) {
                            PowrotZRundy.Menu -> listOf(Screen.Menu)
                            is PowrotZRundy.DzisiejszaSesja -> listOf(Screen.Menu, Screen.DzisiejszaSesja)
                            PowrotZRundy.TrudneSlowa -> listOf(Screen.Menu, Screen.TrudneSlowa)
                        }
                    }
                    // JEDNO wejscie zapisu proby dla wszystkich czterech trybow. Ekrany dostaja
                    // zwykla lambde, wiec zadne z nich nie siega do repozytorium samo i kazde
                    // zostaje testowalne bez Androida.
                    //
                    // refresh() po zapisie jest CELOWO pominiete: przeladowanie SaveData w trakcie
                    // rundy podmienialoby `data.options` i mape postepu, a te sa kluczami remember
                    // w ekranach gry — czyli kazda poprawna odpowiedz kasowalaby trwajaca gre.
                    // Ekran wyniku i tak czyta swiezy stan, bo finish() wola refresh().
                    //
                    // Runda z dziennej sesji domyka petle TU: Attempt niesie juz i identyfikator
                    // wpisu, i wynik, a stan sesji lezy w zapisie (ekran sesji jest zdjety ze
                    // stosu). Slad idzie tym samym zapisem co postep — osobne setSesja
                    // podwajaloby zapis calego dokumentu po kazdej odpowiedzi.
                    //
                    // Slad dla bloku nagrod: zapis sprzed rundy, proby i to, co ksiega naprawde
                    // dopisala. Zwykle listy, nie stan: w trakcie rundy nic sie z nich nie rysuje.
                    val slad = remember(nrRundy, s) { SladNagrody(repo.load()) }
                    val zapiszProbe: (Attempt) -> Unit = { proba ->
                        slad.proby += proba
                        val plan = planSesji
                        val chwila = zegar.nowMs()
                        // Zapis dokumentu z fsync idzie w tle: na watku ekranu gubil klatki.
                        val startuj = kolejkaZapisu.dodaj {
                            repo.recordAttempt(
                                proba,
                                chwila,
                                if (plan == null) null else { stan ->
                                    Sesja.zaliczOdpowiedz(stan, plan, proba.entryId, proba.outcome)
                                },
                                naWplyw = { slad.wplywy += it },
                            )
                        }
                        if (startuj) {
                            zakresTla.launch(Dispatchers.Default) {
                                while (kolejkaZapisu.wykonajNastepne()) {
                                    val blad = repo.lastSaveError != null
                                    withContext(Dispatchers.Main) { bladZapisu = blad }
                                }
                            }
                        }
                    }
                    // Dzien harmonogramu ustalamy RAZ na runde, gdy rusza. Gdyby liczyl sie na
                    // biezaco, przekroczenie polnocy UTC w trakcie gry przestawiloby plan rundy.
                    // Osobny od dnia aplikacji: runda bierze dzien z chwili, w ktorej ruszyla.
                    // JESZCZE RAZ to nowa runda: ekran wyniku potrafi doczekac rana, a wtedy slowa
                    // z wczoraj sa juz do powtorki.
                    var dzienRundy by remember(nrRundy, s) { mutableIntStateOf(Srs.dayOf(zegar)) }
                    val jeszczeRaz: () -> Unit = { dzienRundy = Srs.dayOf(zegar) }
                    val finish: (ScoreRecord) -> Unit = { record ->
                        kolejkaZapisu.oproznijWszystko()
                        // Rundy spokojnej nie da sie przegrac, wiec jej wynik nie staje obok
                        // prawdziwych gier ani nie odblokowuje odznak za punkty i serie.
                        val wynik = record.copy(mode = s.mode)
                        // Ekran wyniku pokazuje nowe odznaki, wiec ten sam zapis je potwierdza.
                        repo.recordGame(
                            wynik, set.id,
                            doRankingu = !rundaSpokojna,
                            nowMs = zegar.nowMs(),
                            potwierdzOdznaki = true,
                        )
                        refresh()
                        if (!zSesji) odswiezDzien()
                        slad.zamknij(data, wynik, !rundaSpokojna, Srs.dayOf(zegar))
                    }
                    // UKONCZONA runda sesji sama przesuwa trase o krok: uczen wraca na ekran sesji
                    // i ma juz przed soba nastepny punkt, zamiast szukac przycisku DALEJ. Runda
                    // przegrana albo porzucona tu nie trafia (PlayScreen wola to tylko po
                    // ukonczeniu), wiec jej krok zostaje biezacy. Plan jest tym, z ktorym runda
                    // ruszyla, a krok tym, z ktorego ruszyla: druga ukonczona runda tego samego
                    // kroku (JESZCZE RAZ) niczego juz nie przesuwa.
                    val ukonczona: () -> Unit = {
                        val powrot = powrotZRundy
                        val plan = planSesji
                        val zapisany = repo.load().sesja
                        if (powrot is PowrotZRundy.DzisiejszaSesja && plan != null && zapisany != null) {
                            val po = Sesja.poUkonczonejRundzie(zapisany, plan, powrot.krok)
                            if (po != zapisany) {
                                repo.setSesja(po)
                                refresh()
                            }
                        }
                    }
                    // Runda idzie w kierunku, dla ktorego ulozono plan sesji albo liste trudnych
                    // slow. Przy ustawieniu "losowo" silnik rzucal moneta dla kazdego slowa, wiec
                    // polowa odpowiedzi ladowala pod drugim kierunkiem: sesja ich nie widziala
                    // i planowala te same slowa od nowa jako nigdy nieprobowane.
                    val opcjeRundy = kierunekRundy?.let { data.options.copy(direction = it) } ?: data.options
                    // Krotka runda ze slow, ktore uciekly w tej rundzie. Wraca tam, skad przyszla runda
                    // glowna; plan = null, bo poprawka nie jest krokiem dziennej sesji.
                    val rozpocznijPoprawke: (List<Entry>) -> Unit = { wpisy ->
                        // Ekran wyniku pokazuje przycisk wedlug tej samej reguly, wiec lista nie
                        // bywa tu pusta (patrz BlokNaukiPoRundzie).
                        val kierunek = kierunekPoprawki(opcjeRundy)
                        val doWpisania = doRundyPisanej(
                            wpisy.distinctBy { it.id.ifBlank { it.term + "|" + it.definition } },
                            kierunek,
                            opcjeRundy.systemKeyboard,
                        )
                        if (doWpisania.isNotEmpty()) {
                            mixSet = BuiltInSets.randomMix(1)
                                .copy(title = str.roundRetryHeader, entries = doWpisania)
                            rodzajRundy(
                                spokojna = true,
                                skonczona = true,
                                kierunek = kierunek,
                                powrot = powrotZRundy,
                                plan = null,
                            )
                            refresh()
                            nrRundy += 1
                            replaceTop(Screen.Play(BuiltInSets.MIX_ID, GameMode.CLASSIC))
                        }
                    }
                    // Piec slow, ktorych uczen jeszcze nie widzial, w spokojnej rundzie. Droga do celu
                    // dnia wprost z ekranu wyniku, bez szukania dzialu z nowymi slowami.
                    val graNowychSlow: () -> Unit = {
                        val kierunek = kierunekNauki(data.options)
                        val wpisy = Podpisy.noweSlowa(
                            data.sets.filter { it.builtIn }.map { z ->
                                z.copy(entries = doRundyPisanej(z.entries, kierunek, data.options.systemKeyboard))
                            },
                            data.progress, kierunek,
                        )
                        if (wpisy.isNotEmpty()) {
                            mixSet = BuiltInSets.randomMix(1)
                                .copy(title = GryStr(data.options.uiLanguage).noweSlowa, entries = wpisy)
                            rodzajRundy(true, true, kierunek, PowrotZRundy.Menu, null)
                            nrRundy += 1
                            stack = listOf(Screen.Menu, Screen.Play(BuiltInSets.MIX_ID, GameMode.CLASSIC))
                        }
                    }
                    // Przycisk bez slow do pokazania nic by nie robil, wiec wtedy go nie ma.
                    val saNoweSlowa = remember(data.sets, data.progress, slad.wynik) {
                        slad.wynik != null &&
                            Podpisy.noweSlowa(data.sets.filter { it.builtIn }, data.progress, kierunekNauki(data.options))
                                .isNotEmpty()
                    }
                    val udostepnij = rememberUdostepnij()
                    val nagroda: @Composable () -> Unit = {
                        slad.wynik?.let { w ->
                            NagrodaRundyBlok(
                                n = w.nagroda,
                                proby = w.proby,
                                postep = w.postep,
                                dzien = w.dzien,
                                xpPrzed = w.xpPrzed,
                                lang = data.options.uiLanguage,
                                dzwiek = data.options.soundEnabled,
                                // Po rundzie z sesji nastepnym krokiem jest DALEJ, nie nowe slowa.
                                onNoweSlowa = if (saNoweSlowa && powrotZRundy == PowrotZRundy.Menu) graNowychSlow else null,
                                // Zero punktow to nie jest wynik, ktorym ktokolwiek chce sie chwalic.
                                onUdostepnij = if (!w.oWynik || w.rekord.score <= 0) null else {
                                    {
                                        val r = w.rekord
                                        udostepnij(
                                            Udostepnianie.wynik(
                                                tryb = when (r.mode) {
                                                    GameMode.CLASSIC -> str.modeClassic
                                                    GameMode.TRUE_FALSE -> str.modeTrueFalse
                                                    GameMode.MULTIPLE_CHOICE -> str.modeMultiple
                                                    GameMode.TIME_ATTACK -> str.modeTimeAttack
                                                },
                                                zestaw = r.setTitle,
                                                punkty = r.score,
                                                trafienia = r.kills,
                                                seria = r.bestStreak,
                                                rekord = w.nagroda.rekord,
                                                odliczanie = Nagrody.odliczanie(
                                                    data.options.maturaDzien, dzienKalendarza, data.options.odliczanie,
                                                ),
                                                lang = data.options.uiLanguage,
                                            ),
                                        )
                                    }
                                },
                            )
                        }
                    }
                    // Przed koncem rundy wyniku jeszcze nie ma, wiec naglowek nie zdradza rekordu za wczesnie.
                    val rekord = slad.wynik?.nagroda?.rekord == true
                    CompositionLocalProvider(LocalNowyRekord provides rekord) { key(s, nrRundy) { when (s.mode) {
                        GameMode.CLASSIC -> PlayScreen(
                            set = set, options = opcjeRundy, str = str,
                            playerName = data.profile.name, onExit = exit, onFinished = finish,
                            // Gra moze sama wlaczyc klawiature telefonu (awaryjna droga glosu);
                            // zapis ta sama droga co z ekranu OPCJE, wiec zostaje na kolejne gry.
                            // Kierunek wraca przy tym do ustawienia ucznia: gra oddaje opcje
                            // RUNDY, a kierunek rundy z sesji nie jest jego wyborem.
                            onOptionsChange = { o: Options ->
                                repo.setOptions(o.copy(direction = data.options.direction))
                                refresh()
                            },
                            progress = data.progress,
                            today = dzienRundy,
                            calm = rundaSpokojna,
                            finite = rundaSkonczona,
                            onCompleted = ukonczona,
                            // Z rundy, ktora jest krokiem sesji albo cwiczeniem, idzie sie DALEJ
                            // (tam, skad przyszla), a nie do menu.
                            onContinue = if (powrotZRundy == PowrotZRundy.Menu) null else exit,
                            // Komunikat o nieudanym zapisie pokazuje tu ekran gry, a nie karta
                            // na dole okna (patrz koniec tej funkcji).
                            uwaga = if (bladZapisu) str.saveFailed else null,
                            onAttempt = zapiszProbe,
                            onPopraw = rozpocznijPoprawke,
                            onJeszczeRaz = jeszczeRaz,
                            nagroda = nagroda,
                        )
                        GameMode.TRUE_FALSE -> TrueFalseScreen(
                            set = set, options = data.options, str = str,
                            playerName = data.profile.name, onExit = exit, onFinished = finish,
                            onAttempt = zapiszProbe,
                            progress = data.progress,
                            today = dzienRundy,
                            onPopraw = rozpocznijPoprawke,
                            onJeszczeRaz = jeszczeRaz,
                            nagroda = nagroda,
                            uwaga = if (bladZapisu) str.saveFailed else null,
                        )
                        GameMode.MULTIPLE_CHOICE -> MultipleChoiceScreen(
                            set = set, options = data.options, str = str,
                            playerName = data.profile.name, onExit = exit, onFinished = finish,
                            onAttempt = zapiszProbe,
                            progress = data.progress,
                            today = dzienRundy,
                            onPopraw = rozpocznijPoprawke,
                            onJeszczeRaz = jeszczeRaz,
                            nagroda = nagroda,
                            uwaga = if (bladZapisu) str.saveFailed else null,
                        )
                        GameMode.TIME_ATTACK -> TimeAttackScreen(
                            set = set, options = data.options, str = str,
                            playerName = data.profile.name, onExit = exit, onFinished = finish,
                            onAttempt = zapiszProbe,
                            progress = data.progress,
                            today = dzienRundy,
                            onPopraw = rozpocznijPoprawke,
                            onJeszczeRaz = jeszczeRaz,
                            nagroda = nagroda,
                            uwaga = if (bladZapisu) str.saveFailed else null,
                        )
                    } } }
                }
            }

            Screen.TrudneSlowa -> TrudneSlowaScreen(
                teksty = TrudneTeksty(
                    tytul = str.hardWords,
                    wroc = str.back,
                    wszystkieDzialy = str.filterAll,
                    mojeZestawy = str.ownSets,
                    kierunekHasloZnaczenie = str.dirTermToDef,
                    kierunekZnaczenieHaslo = str.dirDefToTerm,
                    etykietaLiczby = str.hardWordsCount,
                    powodZalegle = str.hardReasonDue,
                    powodCofniete = str.hardReasonBackToStart,
                    powodPomylki = str.hardReasonMistakes,
                    powodPodpowiedzi = str.hardReasonHints,
                    etykietaPomylki = str.hardCountMistakes,
                    etykietaPodpowiedzi = str.hardCountHints,
                    etykietaPoTerminie = str.hardOverdueDays,
                    terminDzis = str.hardDueToday,
                    wymowa = str.hardListen,
                    cwicz = str.hardPractice,
                    cwiczWszystkie = str.hardPracticeAll,
                    nieDoWpisania = str.hardCannotType,
                    pustoBrakHistorii = str.hardEmptyNoHistory,
                    pustoNicTrudnego = str.hardEmptyNothingHard,
                ),
                zestawy = data.sets,
                postep = data.progress,
                dzis = dzisiaj,
                onBack = { pop() },
                onWymowa = { slowo -> wymowa.play(slowo, data.options.soundEnabled) },
                // Lista otwiera sie w kierunku ucznia ("losowo" rozstrzyga ta sama regula, ktora
                // ma lista), a po cwiczeniu w tym, w ktorym uczen ja zostawil.
                kierunekPoczatkowy = kierunekTrudnych ?: Trudne.kierunekDoListy(data.options.direction),
                daSieCwiczyc = { trudne ->
                    doRundyPisanej(listOf(trudne.entry), trudne.kierunek, data.options.systemKeyboard).isNotEmpty()
                },
                onCwicz = { trudne ->
                    // Jedno slowo do poprawki gramy w malym towarzystwie. Samo wracaloby na
                    // plansze, gdy tylko zgasnie jego odpowiedz, i uczen wpisywalby je z pamieci
                    // chwili. W towarzystwie wraca po slowach, ktore jeszcze czekaja; ile to
                    // naprawde daje, mowi SLOW_W_CWICZENIU.
                    // Do rundy ida tylko slowa, ktore da sie wpisac (patrz doRundyPisanej): runda
                    // cwiczenia konczy sie dopiero odpowiedziami, wiec slowo nie do wpisania
                    // trzymaloby w niej ucznia bez konca.
                    mixSet = BuiltInSets.randomMix().let { mix ->
                        mix.copy(
                            title = str.hardWords,
                            entries = doRundyPisanej(
                                (listOf(trudne.entry) + mix.entries).distinct(),
                                trudne.kierunek,
                                data.options.systemKeyboard,
                            ).take(SLOW_W_CWICZENIU),
                        )
                    }
                    kierunekTrudnych = trudne.kierunek
                    // Cwiczenie trudnego slowa to NIE jest krok sesji (plan = null) - inaczej
                    // odpowiedzi z niego doliczalyby sie do dzisiejszej trasy. Gra sie je
                    // w kierunku listy, na ktora uczen patrzy: to w nim to slowo jest trudne.
                    rodzajRundy(
                        spokojna = true,
                        skonczona = true,
                        kierunek = trudne.kierunek,
                        powrot = PowrotZRundy.TrudneSlowa,
                        plan = null,
                    )
                    nrRundy += 1
                    push(Screen.Play(BuiltInSets.MIX_ID, GameMode.CLASSIC))
                },
                onCwiczWszystkie = { lista ->
                    // Cala lista jest w jednym kierunku, wiec wystarczy zapytac pierwsze slowo.
                    val kierunekListy = lista.firstOrNull()?.kierunek
                    mixSet = BuiltInSets.randomMix().copy(
                        title = str.hardWords,
                        entries = doRundyPisanej(
                            lista.map { it.entry },
                            kierunekListy ?: Direction.TERM_TO_DEF,
                            data.options.systemKeyboard,
                        ).take(20),
                    )
                    kierunekTrudnych = kierunekListy
                    rodzajRundy(
                        spokojna = true,
                        skonczona = true,
                        kierunek = kierunekListy,
                        powrot = PowrotZRundy.TrudneSlowa,
                        plan = null,
                    )
                    nrRundy += 1
                    push(Screen.Play(BuiltInSets.MIX_ID, GameMode.CLASSIC))
                },
            )

            Screen.DzisiejszaSesja -> {
                // Kierunek losowy to USTAWIENIE, nie kierunek — sesja musi go rozstrzygnac,
                // zanim ulozy plan (Sesja.zaplanuj wprost tego pilnuje).
                val kierunek = if (data.options.direction == Direction.RANDOM) {
                    Direction.TERM_TO_DEF
                } else {
                    data.options.direction
                }
                // Slownik sesji to slowa, na ktore runda umie przyjac odpowiedz. Rundy sesji
                // koncza sie dopiero odpowiedziami, wiec slowo, ktorego nie da sie wpisac
                // klawiatura ucznia (patrz doRundyPisanej), nie wchodzi na trase: runda z nim nie
                // konczylaby sie nigdy, a licznik dnia czekalby na nie do wieczora.
                val idki = remember(data.sets, kierunek, data.options.systemKeyboard) {
                    doRundyPisanej(data.sets.flatMap { it.entries }, kierunek, data.options.systemKeyboard)
                        .map { it.id }.filter { it.isNotBlank() }
                }
                // Plan bierze sie z TRASY zapisanej w stanie sesji, a nie z biezacego harmonogramu:
                // slowo odpowiedziane w rundzie nie znika z trasy i nic nowego na nia nie wchodzi
                // (patrz Sesja.planNaDzis). Na swiezo plan powstaje tylko wtedy, gdy dzisiejszej
                // sesji jeszcze nie ma.
                val plan = remember(data.sesja, data.progress, idki, kierunek, dzisiaj) {
                    Sesja.planNaDzis(data.sesja, data.progress, idki, kierunek, dzisiaj)
                }
                var stanSesji by remember(plan) {
                    mutableStateOf(Sesja.wznow(data.sesja, plan, zegar))
                }
                // WZNOWIONA mowi o chwili WEJSCIA na ekran: czy czekala tu sesja, w ktorej uczen
                // cos juz zrobil. Liczona raz, bo inaczej zapalalaby sie po pierwszym DALEJ.
                val wznowiona = remember(dzisiaj) { Sesja.czyWznawialna(data.sesja, dzisiaj) }
                DzisiejszaSesjaScreen(
                    jezyk = data.options.uiLanguage,
                    plan = plan,
                    stan = stanSesji,
                    // "Jutro" i "za N dni" licza sie od dnia, ktory naprawde trwa: dzien aplikacji
                    // stoi na trasie w miejscu, a druga runda mogla juz pojsc po polnocy.
                    podsumowanie = Sesja.podsumuj(plan, stanSesji, data.progress, Srs.dayOf(zegar)),
                    czasNaKoniec = Sesja.czasNaKoniec(stanSesji, plan, zegar),
                    wznowiona = wznowiona,
                    // Przerwanie ZAPISUJE stan: brief wymaga, zeby przerwa nie kasowala nauki.
                    // Sesji nietknietej nie ma po co zapisywac: zapis zamrozilby trase od samego
                    // obejrzenia ekranu, a uczen niczego jeszcze na niej nie zrobil. Stan, ktory
                    // lezy juz w zapisie co do pola (kazdy krok zapisuje sie od razu), tez nie
                    // idzie drugi raz na dysk.
                    onPrzerwij = {
                        if (Sesja.czyRuszona(stanSesji) && stanSesji != repo.load().sesja) {
                            repo.setSesja(stanSesji)
                            refresh()
                        }
                        pop()
                    },
                    onKrok = { krok ->
                        if (krok.rodzaj == RodzajKroku.POWTORKA || krok.rodzaj == RodzajKroku.GRA) {
                            val cele = krok.cele.toSet()
                            // To samo slowo bywa w kilku zestawach naraz; na plansze idzie raz.
                            val wpisy = data.sets.flatMap { it.entries }
                                .filter { it.id in cele }
                                .distinctBy { it.id }
                            // Trasa z zapisu ma wlasny kierunek, a slownik sesji odsiano wyzej dla
                            // kierunku z ustawien. Gdy uczen zmienil go w ciagu dnia, te dwa sie
                            // roznia, wiec o tym, co da sie wpisac, pytamy jeszcze raz, juz dla
                            // kierunku, w ktorym runda naprawde pojdzie.
                            val doWpisania = doRundyPisanej(wpisy, plan.kierunek, data.options.systemKeyboard)
                            // Runda sesji bez nowych slow idzie do rankingu, wiec w WYNIKACH i przy
                            // udostepnieniu ma sie nazywac jak sesja, a nie jak losowy miks.
                            mixSet = BuiltInSets.randomMix()
                                .copy(title = str.dailyMenu, entries = doWpisania.take(20))
                            // Runda sesji konczy sie sama po przerobieniu slow kroku, jest spokojna
                            // tam, gdzie plan tak mowi, i idzie w kierunku planu. Plan jedzie razem
                            // z nia: bez niego zapiszProbe nie wie, ktore slowo bylo powtorka,
                            // a ktore nowe, i sesja nie policzy niczego.
                            rodzajRundy(
                                spokojna = krok.spokojny,
                                skonczona = true,
                                kierunek = plan.kierunek,
                                powrot = PowrotZRundy.DzisiejszaSesja(stanSesji.krok),
                                plan = plan,
                            )
                            // Od tego zapisu sesja jest zaczeta, a jej trasa zamrozona.
                            repo.setSesja(stanSesji)
                            nrRundy += 1
                            push(Screen.Play(BuiltInSets.MIX_ID, GameMode.CLASSIC))
                        } else {
                            stanSesji = Sesja.dalej(stanSesji, plan)
                            repo.setSesja(stanSesji)
                            refresh()
                        }
                    },
                    // refresh() po zapisie, bo `data.sesja` to zrodlo planu i stanu przy nastepnym
                    // wejsciu na ekran: bez niego krok pominiety przyciskiem DALEJ wracal jako
                    // biezacy, gdy uczen wyszedl systemowym "wstecz" i otworzyl sesje ponownie.
                    onDalej = {
                        stanSesji = Sesja.dalej(stanSesji, plan)
                        repo.setSesja(stanSesji)
                        refresh()
                    },
                    onZakoncz = {
                        stanSesji = Sesja.zakoncz(stanSesji, plan)
                        // Skonczona sesja przestaje byc "przerwana" — inaczej jutro proponowaloby
                        // sie wznowienie czegos, co juz sie domknelo.
                        repo.setSesja(null)
                        refresh()
                        pop()
                    },
                )
            }

            Screen.Sets, is ZestawyPoZapisie -> {
                // Wejscie do edytora zostawia pod nim zwykla liste: plakietka "ZAPISANO" ma
                // zniknac, gdy uczen opusci ekran, a nie wrocic po kazdym "wstecz" z edytora.
                val doEdytora: (String?) -> Unit = { id ->
                    replaceTop(Screen.Sets)
                    push(Screen.Editor(id))
                }
                SetsScreen(
                    str = str,
                    sets = data.sets,
                    onBack = { pop() },
                    onCreate = { doEdytora(null) },
                    onEdit = { set -> doEdytora(set.id) },
                    onDelete = { set ->
                        // Szkic skasowanego zestawu nie ma juz do czego wrocic.
                        if (repo.deleteSet(set.id)) repo.szkice.usun(set.id)
                        refresh()
                    },
                    zapisany = (s as? ZestawyPoZapisie)?.idZestawu,
                    // Plik szkicow czytamy raz na wejscie i po kazdej zmianie listy, nie przy
                    // kazdym rysowaniu.
                    szkice = remember(s, data.sets) { repo.szkice.zestawyZeSzkicem() },
                )
            }

            is Screen.Editor -> {
                val otwierany = s.setId?.let { id -> data.sets.firstOrNull { it.id == id } }
                SetEditorScreen(
                    str = str,
                    existing = otwierany,
                    onBack = { pop() },
                    onSave = { set ->
                        // Zestaw z katalogu edytor oddaje jako KOPIE, czyli nowy zestaw wlasny;
                        // jej pierwszy zapis kopiuje tez postep slow oryginalu.
                        val zapisany = if (otwierany?.builtIn == true) {
                            repo.zapiszKopieZestawu(set)
                        } else {
                            repo.upsertSet(set)
                        }
                        refresh()
                        // Edytor zamykamy TYLKO po udanym zapisie. Wczesniej zamykal sie zawsze,
                        // a wpisany zestaw istnial wylacznie w nim: przy pelnej pamieci telefonu
                        // uczen wracal na liste bez zestawu i bez ani jednego wpisanego wiersza.
                        if (zapisany) {
                            val podEdytorem = stack.dropLast(1)
                            stack = if (podEdytorem.lastOrNull() == Screen.Sets) {
                                podEdytorem.dropLast(1) + ZestawyPoZapisie(set.id)
                            } else {
                                podEdytorem
                            }
                        }
                        zapisany
                    },
                    szkice = repo.szkice,
                )
            }

            Screen.Privacy -> PrivacyScreen(str = str, onBack = { pop() })

            Screen.VoiceTest -> EkranTestuMowy(str = str, onBack = { pop() })
            Screen.RawMic -> EkranTestuMikrofonu(str = str, onBack = { pop() })

            Screen.Options -> OptionsScreen(
                str = str,
                onPrivacy = { push(Screen.Privacy) },
                onVoiceTest = { push(Screen.VoiceTest) },
                onRawMic = { push(Screen.RawMic) },
                options = data.options,
                dzienKalendarza = dzienKalendarza,
                onBack = { pop() },
                onChange = { o: Options -> repo.setOptions(o); refresh() },
            )

            Screen.Achievements -> {
                val katalog = remember { SampleData.builtInSets() }
                AchievementsScreen(
                    str = str,
                    data = data,
                    karta = Nagrody.stanKarty(data.dorobek, data.options, dzisiaj, dzienKalendarza),
                    liczniki = remember(data) { Odznaki.liczniki(data, katalog) },
                    slownik = remember(data, dzisiaj) {
                        Podsumowanie.dzialu(
                            data.progress, katalog.flatMap { z -> z.entries.map { it.id } },
                            kierunekNauki(data.options), dzisiaj,
                        )
                    },
                    nowe = odznakiDoPokazania,
                    onBack = { pop() },
                )
            }

            Screen.Scores -> ScoresScreen(
                str = str,
                data = data,
                onBack = { pop() },
            )
        }

        // Nad kazdym ekranem, bo zapis pada niezaleznie od tego, gdzie uczen wtedy jest.
        // Na dole, zeby nie zaslaniac planszy ani nagłowka z zyciami.
        //
        // Wyjatek: tryby gry dostaja ten komunikat parametrem i pokazuja go same. Ich ekran
        // wyniku ma przyciski przypiete do dolu okna, wiec karta stad lezala dokladnie na nich:
        // przy pelnym dysku pierwszy nieudany zapis wychodzi na jaw wlasnie po rundzie i uczen
        // nie widzial ani JESZCZE RAZ, ani wyjscia. O tym, czy stoi plansza, czy wynik, wie tylko
        // ekran gry.
        val komunikatWGrze = screen is Screen.Play
        if (bladZapisu && !komunikatWGrze) {
            InfoCard(
                str.saveFailed,
                Modifier
                    .align(Alignment.BottomCenter)
                    .padding(12.dp),
            )
        }
    }
}

/** Kierunek, w ktorym liczy sie postep: "losowo" to ustawienie, a nie kierunek. */
private fun kierunekNauki(o: Options): Direction =
    if (o.direction == Direction.RANDOM) Direction.TERM_TO_DEF else o.direction

private fun dzienZKalendarza(zegar: Clock): Int {
    val teraz = zegar.nowMs()
    return Kalendarz.dzienLokalny(teraz, przesuniecieStrefyMs(teraz))
}

/** Slad jednej rundy dla bloku nagrod. Po [zamknij] punkt wyjscia przesuwa sie na JESZCZE RAZ. */
private class SladNagrody(private var przed: SaveData) {
    val proby = ArrayList<Attempt>()
    val wplywy = ArrayList<Wplyw>()
    var wynik by mutableStateOf<WynikNagrody?>(null)
        private set

    fun zamknij(po: SaveData, rekord: ScoreRecord, oWynik: Boolean, dzien: Int) {
        wynik = WynikNagrody(
            nagroda = Nagrody.roznica(przed, po, wplywy.toList(), if (oWynik) rekord else null, dzien),
            proby = proby.toList(),
            xpPrzed = przed.dorobek.xp,
            rekord = rekord,
            oWynik = oWynik,
            postep = po.progress,
            dzien = dzien,
        )
        przed = po
        proby.clear()
        wplywy.clear()
    }
}

private class WynikNagrody(
    val nagroda: NagrodaRundy,
    val proby: List<Attempt>,
    val xpPrzed: Int,
    val rekord: ScoreRecord,
    val oWynik: Boolean,
    val postep: Map<String, WordProgress>,
    val dzien: Int,
)

/** Liczby na menu: karta gracza i dwa podpisy, liczone z tych samych regul, co ekrany za nimi. */
internal fun stanMenu(data: SaveData, dzisiaj: Int, dzienKalendarza: Int): StanMenu {
    val lang = data.options.uiLanguage
    val kierunek = kierunekNauki(data.options)
    val idki = doRundyPisanej(data.sets.flatMap { it.entries }, kierunek, data.options.systemKeyboard)
        .map { it.id }.filter { it.isNotBlank() }
    val plan = Sesja.planNaDzis(data.sesja, data.progress, idki, kierunek, dzisiaj)
    val d = data.dorobek
    // Karta "nowe w tej wersji" jest dla kogos, kto uczyl sie juz wczesniej. Przed pierwszym
    // zaliczeniem punkty i odznaki moga pochodzic tylko z zalozenia ksiegi przy aktualizacji;
    // liczba gier i sam postep rosna takze nowemu uczniowi, ktory jeszcze niczego nie zaliczyl.
    val dawnyGracz = d.dzien == WordProgress.NO_DAY &&
        (d.xp > 0 || d.odznaki.values.any { it == Odznaki.DZIEN_SPRZED_KSIEGI })
    return StanMenu(
        karta = Nagrody.stanKarty(d, data.options, dzisiaj, dzienKalendarza),
        podpisSesji = Podpisy.sesji(
            plan,
            saNieznane = idki.any { Srs.key(it, kierunek) !in data.progress },
            naJutro = Podpisy.naJutro(data.progress, idki, kierunek, dzisiaj),
            lang = lang,
            krok = data.sesja?.takeIf { !it.zakonczona && it.dzien == dzisiaj }?.krok ?: 0,
        ),
        podpisTrudnych = Podpisy.trudnych(
            Trudne.zbierz(data.sets, data.progress, Trudne.kierunekDoListy(data.options.direction), dzisiaj).size,
            lang,
        ),
        noweOdznaki = d.odznakiNowe.size,
        xpNaStart = if (dawnyGracz) d.xp else null,
    )
}

/**
 * Ile slow ma runda cwiczenia JEDNEGO trudnego slowa: ono samo i kilka z losowej mieszanki.
 *
 * Runda cwiczenia jest skonczona, czyli trwa, dopoki uczen nie odpowie na kazde slowo. Dawne
 * dwadziescia (wypelniacz dla rundy bez konca) znaczyloby dzis kilka minut i dziewietnascie
 * obcych hasel do zaliczenia po to, zeby poprawic jedno. Szesc daje krotka runde.
 *
 * Trudne slowo, ktore doszlo do dziala, wraca po slowach, ktore jeszcze czekaja na wyjscie,
 * a nigdy wczesniej, niz zgasnie jego odpowiedz na planszy (tego pilnuje silnik). Towarzystwo
 * nie gwarantuje wiec dlugiej przerwy: gdy uczen odpowiedzial juz na wszystkie pozostale slowa,
 * trudne wraca zaraz po zgaszeniu odpowiedzi.
 */
private const val SLOW_W_CWICZENIU = 6

internal fun List<WordSet>.playable(): List<WordSet> =
    // Wiersz jest grywalny tylko, gdy OBIE strony po normalizacji nie sa puste — inaczej
    // silnik dostalby haslo bez akceptowanej odpowiedzi (samo interpunkcja) i utknal.
    filter { set ->
        set.entries.any {
            com.matura.app.game.Matching.normalize(it.term).isNotEmpty() &&
                com.matura.app.game.Matching.normalize(it.definition).isNotEmpty()
        }
    }
