package com.matura.app.ui

import com.matura.app.platform.Zamek
import com.matura.app.platform.currentTimeMillis

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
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
    data object RawMic : Screen
    data object TrudneSlowa : Screen
    data object DzisiejszaSesja : Screen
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

    fun nastepneLubZakoncz(): (() -> Boolean)? = zamek.podZamkiem {
        if (zadania.isEmpty()) {
            wToku = false
            null
        } else {
            zadania.removeFirst()
        }
    }

    fun oproznijWszystko(): Boolean {
        var wszystkoOk = true
        while (true) {
            val zad = zamek.podZamkiem {
                if (zadania.isEmpty()) null else zadania.removeFirst()
            } ?: break
            if (!zad()) wszystkoOk = false
        }
        return wszystkoOk
    }
}

@Composable
/**
 * @param onExitApp przycisk WYJDZ w menu; null = brak przycisku (iOS: aplikacja nie zamyka sie sama).
 */
fun MaturaApp(repo: Repository, onExitApp: (() -> Unit)?) {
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

    var bladZapisu by remember { mutableStateOf(false) }

    fun refresh() {
        kolejkaZapisu.oproznijWszystko()
        data = repo.load()
        bladZapisu = repo.lastSaveError != null
    }

    // Dzien harmonogramu odswiezamy po powrocie do aplikacji z tla poza aktywna rozgrywka i sesja,
    // zeby aplikacja otwarta po polnocy pokazywala aktualne powtorki, ale nie przestawiala planu w locie.
    var dzisiaj by remember { mutableIntStateOf(Srs.dayOf(currentTimeMillis())) }
    val wlascicielCyklu = LocalLifecycleOwner.current
    DisposableEffect(wlascicielCyklu, screen) {
        val obs = LifecycleEventObserver { _, ev ->
            if (ev == Lifecycle.Event.ON_RESUME &&
                screen !is Screen.Play &&
                screen != Screen.DzisiejszaSesja
            ) {
                dzisiaj = Srs.dayOf(currentTimeMillis())
            }
        }
        wlascicielCyklu.lifecycle.addObserver(obs)
        onDispose { wlascicielCyklu.lifecycle.removeObserver(obs) }
    }

    val wymowa = rememberPronunciation()
    DisposableEffect(wymowa) { onDispose { wymowa.release() } }
    val zegar = remember { Clock { currentTimeMillis() } }

    var rundaSpokojna by remember { mutableStateOf(false) }
    var celPokonanych by remember { mutableIntStateOf(0) }
    var kluczPoprawki by remember { mutableIntStateOf(0) }
    var planSesji by remember { mutableStateOf<PlanSesji?>(null) }
    // Trwaly plan na czas dzisiejszej sesji: krok 2 (GRA) dostaje dokladnie te same hasla co
    // krok 1 (POWTORKA), zamiast losowac nowa piatke po tym jak krok 1 przesunal dueDay.
    var aktywnyPlanSesji by remember { mutableStateOf<PlanSesji?>(null) }

    BackHandler(enabled = stack.size > 1) { pop() }

    Box(
        Modifier
            .fillMaxSize()
            .background(Palette.Background)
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
            )

            Screen.Menu -> MenuScreen(
                str = str,
                profile = data.profile,
                onDaily = {
                    rundaSpokojna = false
                    celPokonanych = 0
                    planSesji = null
                    push(Screen.DzisiejszaSesja)
                },
                onHardWords = {
                    rundaSpokojna = false
                    celPokonanych = 0
                    planSesji = null
                    push(Screen.TrudneSlowa)
                },
                onPlay = {
                    rundaSpokojna = false
                    celPokonanych = 0
                    planSesji = null
                    push(Screen.SetPick)
                },
                onSets = { push(Screen.Sets) },
                onOptions = { push(Screen.Options) },
                onAchievements = { push(Screen.Achievements) },
                onScores = { push(Screen.Scores) },
                onExit = onExitApp,
            )

            Screen.SetPick -> SetPickScreen(
                str = str,
                sets = data.sets,
                onBack = { pop() },
                onPick = { set ->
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
                    val poprzedni = stack.getOrNull(stack.lastIndex - 1)
                    val exit: () -> Unit = {
                        kolejkaZapisu.oproznijWszystko()
                        rundaSpokojna = false
                        celPokonanych = 0
                        planSesji = null
                        refresh()
                        if (poprzedni == Screen.DzisiejszaSesja || poprzedni == Screen.TrudneSlowa) {
                            pop()
                        } else {
                            stack = listOf(Screen.Menu)
                        }
                    }

                    val zapiszProbe: (Attempt) -> Unit = { proba ->
                        val chwila = currentTimeMillis()
                        val plan = planSesji
                        val startuj = kolejkaZapisu.dodaj {
                            repo.recordAttempt(
                                proba,
                                chwila,
                                if (plan == null) null else { stan ->
                                    Sesja.zaliczOdpowiedz(stan, plan, proba.entryId, proba.outcome)
                                },
                            )
                        }
                        if (startuj) {
                            zakresTla.launch(Dispatchers.Default) {
                                while (true) {
                                    val zad = kolejkaZapisu.nastepneLubZakoncz() ?: break
                                    zad()
                                    val blad = repo.lastSaveError != null
                                    withContext(Dispatchers.Main) {
                                        bladZapisu = blad
                                    }
                                }
                            }
                        }
                    }

                    val dzienRundy = remember(s.setId, s.mode, kluczPoprawki) {
                        Srs.dayOf(currentTimeMillis())
                    }
                    val finish: (ScoreRecord) -> Unit = { record ->
                        kolejkaZapisu.oproznijWszystko()
                        repo.recordGame(record.copy(mode = s.mode), set.id)
                        val plan = planSesji
                        if (plan != null) {
                            val biezacyStan = Sesja.wznow(repo.load().sesja, plan, zegar)
                            repo.setSesja(Sesja.dalej(biezacyStan, plan))
                            planSesji = null
                        }
                        refresh()
                    }
                    val rozpocznijPoprawke: (List<Entry>) -> Unit = { wpisy ->
                        if (wpisy.isNotEmpty()) {
                            kolejkaZapisu.oproznijWszystko()
                            val unikalne = wpisy.distinctBy { it.id.ifBlank { it.term + "|" + it.definition } }
                            mixSet = WordSet(
                                id = BuiltInSets.MIX_ID,
                                title = str.roundRetryHeader,
                                entries = unikalne,
                                builtIn = true,
                            )
                            rundaSpokojna = true
                            celPokonanych = (unikalne.size * 2).coerceIn(2, 10)
                            planSesji = null
                            refresh()
                            kluczPoprawki += 1
                            replaceTop(Screen.Play(BuiltInSets.MIX_ID, GameMode.CLASSIC))
                        }
                    }
                    val opcjeRundy =
                        if (rundaSpokojna) data.options.copy(lives = maxOf(data.options.lives, 9))
                        else data.options

                    key(s.setId, s.mode, kluczPoprawki) {
                        when (s.mode) {
                            GameMode.CLASSIC -> PlayScreen(
                                set = set,
                                options = opcjeRundy,
                                str = str,
                                playerName = data.profile.name,
                                onExit = exit,
                                onFinished = finish,
                                onOptionsChange = { o: Options -> repo.setOptions(o); refresh() },
                                progress = data.progress,
                                today = dzienRundy,
                                onAttempt = zapiszProbe,
                                targetKills = celPokonanych,
                                onPopraw = rozpocznijPoprawke,
                            )
                            GameMode.TRUE_FALSE -> TrueFalseScreen(
                                set = set,
                                options = opcjeRundy,
                                str = str,
                                playerName = data.profile.name,
                                onExit = exit,
                                onFinished = finish,
                                onAttempt = zapiszProbe,
                                progress = data.progress,
                                today = dzienRundy,
                                onPopraw = rozpocznijPoprawke,
                            )
                            GameMode.MULTIPLE_CHOICE -> MultipleChoiceScreen(
                                set = set,
                                options = opcjeRundy,
                                str = str,
                                playerName = data.profile.name,
                                onExit = exit,
                                onFinished = finish,
                                onAttempt = zapiszProbe,
                                progress = data.progress,
                                today = dzienRundy,
                                onPopraw = rozpocznijPoprawke,
                            )
                            GameMode.TIME_ATTACK -> TimeAttackScreen(
                                set = set,
                                options = opcjeRundy,
                                str = str,
                                playerName = data.profile.name,
                                onExit = exit,
                                onFinished = finish,
                                onAttempt = zapiszProbe,
                                progress = data.progress,
                                today = dzienRundy,
                                onPopraw = rozpocznijPoprawke,
                            )
                        }
                    }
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
                    pustoBrakHistorii = str.hardEmptyNoHistory,
                    pustoNicTrudnego = str.hardEmptyNothingHard,
                ),
                zestawy = data.sets,
                postep = data.progress,
                dzis = dzisiaj,
                onBack = { pop() },
                onWymowa = { slowo -> wymowa.play(slowo, data.options.soundEnabled) },
                onCwicz = { trudne ->
                    val wypelniacz = BuiltInSets.randomMix(8).entries
                    val wpisy = (listOf(trudne.entry) + wypelniacz)
                        .distinctBy { it.id.ifBlank { it.term + "|" + it.definition } }
                        .take(8)
                    mixSet = WordSet(
                        id = BuiltInSets.MIX_ID,
                        title = str.hardWords,
                        entries = wpisy,
                        builtIn = true,
                    )
                    rundaSpokojna = true
                    celPokonanych = 8
                    planSesji = null
                    kluczPoprawki += 1
                    push(Screen.Play(BuiltInSets.MIX_ID, GameMode.CLASSIC))
                },
                onCwiczWszystkie = { lista ->
                    val wpisy = lista.map { it.entry }
                        .distinctBy { it.id.ifBlank { it.term + "|" + it.definition } }
                        .take(20)
                    mixSet = WordSet(
                        id = BuiltInSets.MIX_ID,
                        title = str.hardWords,
                        entries = wpisy,
                        builtIn = true,
                    )
                    rundaSpokojna = true
                    celPokonanych = (wpisy.size * 2).coerceIn(4, 24)
                    planSesji = null
                    kluczPoprawki += 1
                    push(Screen.Play(BuiltInSets.MIX_ID, GameMode.CLASSIC))
                },
            )

            Screen.DzisiejszaSesja -> {
                val kierunek = if (data.options.direction == Direction.RANDOM) {
                    Direction.TERM_TO_DEF
                } else {
                    data.options.direction
                }
                val idki = remember(data.sets) {
                    data.sets.flatMap { it.entries }.map { it.id }.filter { it.isNotBlank() }.distinct()
                }
                val plan = remember(idki, kierunek, dzisiaj, aktywnyPlanSesji) {
                    aktywnyPlanSesji?.takeIf { it.dzien == dzisiaj && it.kierunek == kierunek }
                        ?: Sesja.zaplanuj(data.progress, idki, kierunek, dzisiaj).also {
                            aktywnyPlanSesji = it
                        }
                }
                var stanSesji by remember(plan, data.sesja) {
                    mutableStateOf(Sesja.wznow(data.sesja, plan, zegar))
                }
                DzisiejszaSesjaScreen(
                    jezyk = data.options.uiLanguage,
                    plan = plan,
                    stan = stanSesji,
                    podsumowanie = Sesja.podsumuj(plan, stanSesji, data.progress, dzisiaj),
                    czasNaKoniec = Sesja.czasNaKoniec(stanSesji, plan, zegar),
                    wznowiona = Sesja.czyWznawialna(data.sesja, dzisiaj),
                    onPrzerwij = {
                        kolejkaZapisu.oproznijWszystko()
                        repo.setSesja(Sesja.przerwij(stanSesji))
                        refresh()
                        pop()
                    },
                    onKrok = { krok ->
                        if (krok.rodzaj == RodzajKroku.POWTORKA || krok.rodzaj == RodzajKroku.GRA) {
                            val cele = krok.cele.toSet()
                            val wpisy = data.sets.asSequence()
                                .flatMap { it.entries }
                                .filter { it.id in cele }
                                .distinctBy { it.id }
                                .take(20)
                                .toList()
                            mixSet = WordSet(
                                id = BuiltInSets.MIX_ID,
                                title = str.dailyMenu,
                                entries = wpisy,
                                builtIn = true,
                            )
                            rundaSpokojna = krok.spokojny
                            celPokonanych = (wpisy.size * 2).coerceIn(4, 24)
                            planSesji = plan
                            repo.setSesja(stanSesji)
                            kluczPoprawki += 1
                            push(Screen.Play(BuiltInSets.MIX_ID, GameMode.CLASSIC))
                        } else {
                            stanSesji = Sesja.dalej(stanSesji, plan)
                            repo.setSesja(stanSesji)
                        }
                    },
                    onDalej = {
                        kolejkaZapisu.oproznijWszystko()
                        stanSesji = Sesja.dalej(stanSesji, plan)
                        repo.setSesja(stanSesji)
                    },
                    onZakoncz = {
                        kolejkaZapisu.oproznijWszystko()
                        stanSesji = Sesja.zakoncz(stanSesji, plan)
                        aktywnyPlanSesji = null
                        repo.setSesja(null)
                        refresh()
                        pop()
                    },
                )
            }

            Screen.Sets -> SetsScreen(
                str = str,
                sets = data.sets,
                onBack = { pop() },
                onCreate = { push(Screen.Editor(null)) },
                onEdit = { set -> push(Screen.Editor(set.id)) },
                onDelete = { set -> repo.deleteSet(set.id); refresh() },
            )

            is Screen.Editor -> SetEditorScreen(
                str = str,
                existing = s.setId?.let { id -> data.sets.firstOrNull { it.id == id } },
                onBack = { pop() },
                onSave = { set -> repo.upsertSet(set); refresh(); pop() },
            )

            Screen.Privacy -> PrivacyScreen(str = str, onBack = { pop() })

            Screen.VoiceTest -> EkranTestuMowy(str = str, onBack = { pop() })
            Screen.RawMic -> EkranTestuMikrofonu(str = str, onBack = { pop() })

            Screen.Options -> OptionsScreen(
                str = str,
                onPrivacy = { push(Screen.Privacy) },
                onVoiceTest = { push(Screen.VoiceTest) },
                onRawMic = { push(Screen.RawMic) },
                options = data.options,
                onBack = { pop() },
                onChange = { o: Options -> repo.setOptions(o); refresh() },
            )

            Screen.Achievements -> AchievementsScreen(
                str = str,
                profile = data.profile,
                onBack = { pop() },
            )

            Screen.Scores -> ScoresScreen(
                str = str,
                data = data,
                onBack = { pop() },
            )
        }

        if (bladZapisu) {
            InfoCard(
                str.saveFailed,
                Modifier
                    .align(Alignment.BottomCenter)
                    .padding(12.dp),
            )
        }
    }
}

internal fun List<WordSet>.playable(): List<WordSet> =
    filter { set ->
        set.entries.any {
            Matching.normalize(it.term).isNotEmpty() &&
                Matching.normalize(it.definition).isNotEmpty()
        }
    }
