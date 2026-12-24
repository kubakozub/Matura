package com.matura.app.ui

import com.matura.app.platform.currentTimeMillis

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.matura.app.game.Crate
import com.matura.app.game.FlashKind
import com.matura.app.game.GameConfig
import com.matura.app.game.GameEngine
import com.matura.app.game.GameSnapshot
import com.matura.app.game.LearningEvent
import com.matura.app.game.Reveal
import com.matura.app.game.Matching
import com.matura.app.game.Monster
import com.matura.app.game.SubmitResult
import com.matura.app.game.VoiceMatch
import com.matura.app.learn.Attempt
import com.matura.app.learn.Srs
import com.matura.app.model.Direction
import com.matura.app.model.Entry
import com.matura.app.model.Options
import com.matura.app.model.ScoreRecord
import com.matura.app.model.TaskKind
import com.matura.app.model.UiLanguage
import com.matura.app.model.WordProgress
import com.matura.app.model.WordSet
import com.matura.app.platform.BuildInfo as BuildConfig
import kotlinx.coroutines.delay
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

// ---- napisy i reguly ekranu ------------------------------------------------

/** Lokalna tablica napisow — [Str] jest plikiem wspolnym i nie wolno go rozszerzac. */
private fun t(pl: String, en: String, lang: UiLanguage) = if (lang == UiLanguage.PL) pl else en

/**
 * Co pasek ma powiedziec o mikrofonie JEZYKIEM GRACZA.
 *
 * Wczesniej w podpisie stal tryb silnika ("na urzadzeniu" / "online"). Uczen nie ma z tego nic:
 * to informacja o naszej implementacji, a nie o tym, czy juz mowic, czy jeszcze czekac. Nazwy
 * silnikow i kody bledow zostaja tam, gdzie sa naprawde potrzebne — w nakladce diagnostycznej
 * pod dlugim przytrzymaniem paska.
 *
 * Stan bierzemy z [VoiceInput.stan], czyli z tych samych flag, ktore steruja nasluchem. Osobne
 * pole "co teraz pokazac" trzeba by zerowac w kazdej sciezce wyjscia i rozjechaloby sie
 * z rzeczywistoscia dokladnie wtedy, gdy uczen patrzy na pasek i pyta, czemu mikrofon milczy.
 */
fun opisStanuMikrofonu(stan: VoiceStan, lang: UiLanguage): String = when (stan) {
    VoiceStan.BEZCZYNNY -> t("mikrofon gotowy", "microphone ready", lang)
    VoiceStan.URUCHAMIANIE -> t("uruchamiam mikrofon…", "starting the microphone…", lang)
    VoiceStan.NASLUCH -> t("słucham — mów teraz", "listening — speak now", lang)
    VoiceStan.PONOWIENIE -> t("ponawiam nasłuch…", "retrying…", lang)
    VoiceStan.BLAD -> t("brak dostępu do mikrofonu", "no microphone access", lang)
}

/**
 * Czy wolno teraz wstrzymac runde "z urzedu" — po awarii drogi glosowej albo przy zejsciu
 * aplikacji w tlo.
 */
fun wstrzymacRunde(paused: Boolean, gameOver: Boolean): Boolean = !paused && !gameOver

/**
 * Czy potworek, ktory doszedl do dziala, ma byc pokazany jako STRATA: drgniecie planszy i ton
 * bledu.
 *
 * Silnik zglasza [FlashKind.LIFE_LOST] takze w rundzie spokojnej, chociaz zycia tam nie ubywa
 * (nie dostal osobnej wartosci, zeby nie ruszac dzwiekow). Runda spokojna obiecuje uczniowi,
 * ze za nieznane slowo nic nie traci, wiec ekran nie moze w tej samej chwili trzasc plansza
 * i grac tonu porazki. Jedyna informacja zwrotna jest wtedy pokazana odpowiedz.
 */
fun czyStrata(flash: FlashKind?, calm: Boolean): Boolean = flash == FlashKind.LIFE_LOST && !calm

/**
 * Podpis po awarii drogi glosowej (wyczerpana drabinka silnikow, brak okna systemowego).
 */
fun podpisAwariiMikrofonu(lang: UiLanguage): String =
    t("Mikrofon zawiódł — wpisz odpowiedź", "Mic failed — type your answer", lang)

/**
 * Podpis po odmowie zgody na mikrofon.
 */
fun podpisBrakuMikrofonu(lang: UiLanguage): String =
    t("Bez mikrofonu — wpisz odpowiedź", "No mic — type your answer", lang)

private class FrameHolder(
    var snap: GameSnapshot,
    var monsterIds: List<Long> = emptyList(),
    var crateIds: List<Long> = emptyList(),
)

private fun sameBoardIds(
    monsters: List<Monster>,
    crates: List<Crate>,
    prevM: List<Long>,
    prevC: List<Long>,
): Boolean {
    if (monsters.size != prevM.size || crates.size != prevC.size) return false
    for (i in monsters.indices) if (monsters[i].id != prevM[i]) return false
    for (i in crates.indices) if (crates[i].id != prevC[i]) return false
    return true
}

@Composable
fun PlayScreen(
    set: WordSet,
    options: Options,
    str: Str,
    playerName: String,
    onExit: () -> Unit,
    onFinished: (ScoreRecord) -> Unit,
    onOptionsChange: (Options) -> Unit = {},
    progress: Map<String, WordProgress> = emptyMap(),
    today: Int = Srs.dayOf(currentTimeMillis()),
    /** JESZCZE RAZ, tuz przed nowa runda: App ustala wtedy jej dzien ([today]) na nowo. */
    onJeszczeRaz: () -> Unit = {},
    /**
     * RUNDA SPOKOJNA (GameConfig.calm): potworek przy dziale nie zabiera zycia i nie konczy
     * rundy. Ekran nie rysuje wtedy serc i nie robi z przepuszczonego slowa straty (bez
     * drgniecia planszy i bez tonu bledu): informacja zwrotna to pokazana odpowiedz.
     */
    calm: Boolean = false,
    /**
     * RUNDA SKONCZONA (GameConfig.finite): zamyka sie sama, gdy kazde slowo dostalo poprawna
     * odpowiedz. W rogu planszy stoi wtedy licznik zaliczonych slow.
     */
    finite: Boolean = false,
    /**
     * Runda zamknela sie sama, bo uczen odpowiedzial na wszystko (GameSnapshot.completed).
     * Wolane raz na runde, tuz przed [onFinished]; po koncu zyc i po wyjsciu w polowie nie
     * jest wolane wcale. Osobne od [onFinished], bo rekord gry nie mowi, DLACZEGO runda sie
     * skonczyla, a od tego zalezy, czy trasa sesji idzie dalej.
     */
    onCompleted: () -> Unit = {},
    /**
     * Runda jest krokiem czegos wiekszego (dzienna sesja, cwiczenie trudnych slow): glownym
     * przyciskiem ekranu wyniku jest wtedy [continueLabel] i to wolajacy decyduje, dokad
     * prowadzi. JESZCZE RAZ schodzi na drugie miejsce, a DO MENU znika, bo z takiej rundy
     * nie wraca sie do menu. null zostawia zwykly uklad: JESZCZE RAZ i DO MENU.
     */
    onContinue: (() -> Unit)? = null,
    continueLabel: String = str.next,
    /**
     * Komunikat aplikacji, ktory ma byc widoczny nad runda (dzis: nieudany zapis); null, gdy nie
     * ma czego pokazywac. Aplikacja kladzie go zwykle karta u dolu okna, nad kazdym ekranem. Tu
     * oddaje go ekranowi gry, bo tylko on wie, czy na ekranie stoi plansza, czy wynik: w trakcie
     * rundy karta lezy tam, gdzie dotad, a po rundzie nad przyciskami wyniku, a nie na nich.
     */
    uwaga: String? = null,
    onAttempt: (Attempt) -> Unit,
    onPopraw: ((List<Entry>) -> Unit)? = null,
    /**
     * Blok nagrod za te runde (punkty nauki, cel dnia, seria, odznaki); sklada go App, bo tylko
     * ona zna dorobek. Rysowany dopiero po zgloszeniu rundy, wiec nie pokaze liczb sprzed zapisu.
     */
    nagroda: (@Composable () -> Unit)? = null,
) {
    var restarts by remember { mutableIntStateOf(0) }
    // Systemowy back = czyste wyjscie (bez cichego gubienia rundy na SetPick).
    BackHandler { onExit() }
    val engine = remember(set.id, set.entries, restarts, options.lives, options.direction, options.speed, calm, finite) {
        GameEngine(
            set = set,
            config = GameConfig(
                lives = options.lives,
                direction = options.direction,
                speed = options.speed,
                // progress i today CELOWO nie sa kluczami remember. Plan rundy ma stac w
                // miejscu od pierwszego do ostatniego potworka; gdyby byly kluczami, kazda
                // poprawna odpowiedz (a wiec zapis postepu i nowa mapa) tworzylaby NOWY
                // silnik i kasowala trwajaca gre.
                progress = progress,
                today = today,
                calm = calm,
                finite = finite,
            ),
        )
    }

    val slad = rememberSladRundy(restarts, progress, today, onAttempt)

    // Stan klatki czytany WYLACZNIE wewnatrz Canvas — ruch potworkow 60/120 Hz nie rekomponuje
    // paska glosu ani 31 klawiszy klawiatury.
    val frameHolder = remember(engine) { FrameHolder(engine.snapshot()) }
    val frameTick = remember(engine) { mutableIntStateOf(0) }
    val muzzleState = remember(engine) { mutableFloatStateOf(0f) }

    var typedState by remember(engine) { mutableStateOf(engine.typed) }
    var cursorState by remember(engine) { mutableIntStateOf(engine.cursor) }
    var flashState by remember(engine) { mutableStateOf<FlashKind?>(null) }
    var gameOverState by remember(engine) { mutableStateOf(engine.gameOver) }
    var endSnap by remember(engine) { mutableStateOf<GameSnapshot?>(if (engine.gameOver) frameHolder.snap else null) }
    // Odkryta odpowiedz dla czytnika ekranu. Osobny stan, bo Canvas czyta klatke poza kompozycja.
    var odkrycie by remember(engine) { mutableStateOf<String?>(null) }
    var paused by remember(engine) { mutableStateOf(false) }
    var reported by remember(engine) { mutableStateOf(false) }

    // Zbior (znormalizowany prompt, czy TERM_TO_DEF) obecny na planszy — zmienia sie tylko przy
    // spawnie albo trafieniu (co kilka sekund), a nie w kazdej klatce.
    var boardTargets by remember(engine) { mutableStateOf<List<Pair<String, Boolean>>>(emptyList()) }
    var boardMonsterAnswers by remember(engine) { mutableStateOf<List<String>>(emptyList()) }

    val sprites = rememberSprites()
    val bgCache = remember { TiledBackgroundCache() }
    val font = rememberPixelFont()
    val sfx = remember { Sfx() }
    DisposableEffect(Unit) { onDispose { sfx.release() } }

    var lastFlash by remember(engine) { mutableStateOf<FlashKind?>(null) }

    fun syncInput() {
        if (typedState != engine.typed) typedState = engine.typed
        if (cursorState != engine.cursor) cursorState = engine.cursor
    }

    fun syncBoardIfChanged(live: GameSnapshot) {
        if (!sameBoardIds(live.monsters, live.crates, frameHolder.monsterIds, frameHolder.crateIds)) {
            frameHolder.monsterIds = live.monsters.map { it.id }
            frameHolder.crateIds = live.crates.map { it.id }
            boardMonsterAnswers = live.monsters.flatMap { it.answers }
            boardTargets = buildList {
                for (m in live.monsters) add(Matching.normalize(m.prompt) to (m.direction == Direction.TERM_TO_DEF))
                for (c in live.crates) add(Matching.normalize(c.prompt) to (c.direction == Direction.TERM_TO_DEF))
            }.distinct()
        }
    }

    fun zapiszProbe(zdarzenie: LearningEvent) {
        slad.zanotuj(
            Attempt(
                entryId = zdarzenie.entryId,
                direction = zdarzenie.direction,
                task = TaskKind.PRZYPOMNIENIE,
                outcome = zdarzenie.outcome,
                id = zdarzenie.entryId + "#" + currentTimeMillis() + "#" + zdarzenie.nr,
            )
        )
    }

    LaunchedEffect(engine, paused, gameOverState) {
        if (paused || gameOverState) return@LaunchedEffect
        var last = 0L
        while (true) {
            withFrameNanos { now ->
                if (last != 0L) {
                    val dt = ((now - last) / 1_000_000_000.0).toFloat().coerceIn(0f, 0.05f)
                    engine.tick(dt)
                    if (muzzleState.floatValue > 0f) {
                        muzzleState.floatValue = (muzzleState.floatValue - dt).coerceAtLeast(0f)
                    }
                }
                last = now
                val live = engine.snapshot()
                frameHolder.snap = live
                frameTick.intValue++
                syncInput()
                if (flashState != live.flash) flashState = live.flash
                syncBoardIfChanged(live)
                val opis = live.reveal?.let { it.prompt + ": " + it.solution }
                if (opis != odkrycie) odkrycie = opis
                if (live.gameOver && !gameOverState) {
                    endSnap = live
                    gameOverState = true
                }
            }
            for (p in engine.takeLearningEvents()) zapiszProbe(p)
        }
    }

    LaunchedEffect(flashState) {
        val f = flashState
        // Ton bledu jest tonem straty, a runda spokojna strat nie ma (patrz [czyStrata]).
        val bezStraty = f == FlashKind.LIFE_LOST && !czyStrata(f, calm)
        if (f != null && f != lastFlash && !bezStraty) sfx.play(f, options.soundEnabled)
        lastFlash = f
    }

    LaunchedEffect(gameOverState) {
        if (gameOverState && !reported) {
            reported = true
            // Klatka, ktora konczy gre, przerywa petle zegara, zanim ta zdazy oddac zdarzenia
            // nauki. Bez tego slowo, ktore zabralo ostatnie zycie, nie trafialo do harmonogramu.
            for (p in engine.takeLearningEvents()) zapiszProbe(p)
            val finalSnap = endSnap ?: engine.snapshot().also { endSnap = it }
            if (finalSnap.completed) onCompleted()
            onFinished(
                ScoreRecord(
                    playerName = playerName,
                    setTitle = set.title,
                    score = finalSnap.score,
                    level = finalSnap.level,
                    bestStreak = finalSnap.bestStreak,
                    kills = finalSnap.kills,
                    playedAt = currentTimeMillis(),
                )
            )
        }
    }

    val theme = textureTheme(options.texture)

    fun submit() {
        if (paused) return
        val r = engine.submit()
        if (r is SubmitResult.Fired) muzzleState.floatValue = 0.11f
        val live = engine.snapshot()
        frameHolder.snap = live
        frameTick.intValue++
        syncInput()
        if (flashState != live.flash) flashState = live.flash
        syncBoardIfChanged(live)
        if (live.gameOver && !gameOverState) {
            endSnap = live
            gameOverState = true
        }
        for (p in engine.takeLearningEvents()) zapiszProbe(p)
    }

    // ---- tryb glosowy -------------------------------------------------------
    val voice = rememberGlos()
    val lang = options.uiLanguage
    var voiceMsg by remember(engine) { mutableStateOf("") }
    var lastSpoken by remember(engine) { mutableStateOf("") }
    var lastSpokenWypowiedz by remember(engine) { mutableIntStateOf(0) }
    var oknoWypowiedz by remember(engine) { mutableIntStateOf(0) }
    var jezykNasluchuPolski by remember(engine) { mutableStateOf(true) }

    // Jezyk stron bierzemy z ZESTAWU, a nie z kolumny: zestaw ucznia z zamienionymi stronami byl
    // dotad sluchany w jezyku pytania, wiec zadna odpowiedz glosem nie trafiala.
    val haslaPolskie = remember(set) { stronaPolska(true, set.termLanguage, set.definitionLanguage) }
    val tlumaczeniaPolskie = remember(set) { stronaPolska(false, set.termLanguage, set.definitionLanguage) }
    // Zamkniety slownik glosu to CALY zestaw. Listy buduja sie raz: cele pamietaja postacie, z
    // ktorych liczy sie podobienstwo.
    fun wierszeGlosu(polskie: Boolean): List<VoiceMatch.Target> = set.entries.flatMap { e ->
        buildList {
            if (haslaPolskie == polskie) add(e.term)
            if (tlumaczeniaPolskie == polskie) add(e.definition)
        }
    }.map { VoiceMatch.Target(0, Matching.acceptedAnswers(it)) }
    val wierszePolskie = remember(set) { wierszeGlosu(true) }
    val wierszeAngielskie = remember(set) { wierszeGlosu(false) }
    val polskieOdpowiedzi = remember(set) { wierszePolskie.flatMap { it.answers }.toSet() }
    val angielskieOdpowiedzi = remember(set) { wierszeAngielskie.flatMap { it.answers }.toSet() }

    fun answeringPolish(): Boolean = when (options.direction) {
        Direction.DEF_TO_TERM -> haslaPolskie
        Direction.TERM_TO_DEF -> tlumaczeniaPolskie
        Direction.RANDOM -> {
            val onBoard = engine.snapshot().monsters.flatMap { it.answers }
            odpowiedziPoPolsku(onBoard, polskieOdpowiedzi, angielskieOdpowiedzi)
                ?: wygladaPoPolsku(onBoard)
        }
    }

    fun biasingWords(): List<String> = buildList {
        for (e in set.entries) {
            when (options.direction) {
                Direction.DEF_TO_TERM -> add(e.term)
                Direction.TERM_TO_DEF -> add(e.definition)
                Direction.RANDOM -> { add(e.term); add(e.definition) }
            }
        }
    }.map { it.trim() }.filter { it.length > 1 }.distinct()

    // Surowe slowa docelowe obecnych na planszy potworkow i skrzyn (z zachowaniem polskich znakow
    // diakrytycznych dla gramatyki Vosk).
    val rawBoardWords = remember(set, boardTargets) {
        if (boardTargets.isEmpty()) emptyList()
        else buildList {
            for ((promptNorm, wprzod) in boardTargets) {
                for (e in set.entries) {
                    val p = if (wprzod) e.term else e.definition
                    if (Matching.normalize(p) == promptNorm) {
                        add((if (wprzod) e.definition else e.term).trim())
                    }
                }
            }
        }.filter { it.length > 1 }.distinct()
    }

    fun onHeard(alternatives: List<String>, isFinal: Boolean, wypowiedz: Int) {
        if (paused) return
        // Wypowiedz, ktora juz zaliczyla slowo, nie ma nic do dodania. Jej wynik koncowy przychodzi,
        // gdy potworka nie ma juz na planszy, i zamienial zielony znaczek na "uslyszalem, ale nie to".
        if (!zaliczycWypowiedz("", lastSpoken, wypowiedz, lastSpokenWypowiedz)) return
        val live = engine.snapshot()
        if (live.gameOver) return
        val board = live.monsters.map { VoiceMatch.Target(it.id, it.answers) } +
            live.crates.map { VoiceMatch.Target(it.id, it.answers) }
        if (board.isEmpty()) return
        val decyzja = VoiceMatch.decide(
            alternatives, board,
            others = if (jezykNasluchuPolski) wierszePolskie else wierszeAngielskie,
            polish = jezykNasluchuPolski,
            isFinal = isFinal,
        )
        val answer = decyzja.answer
        if (answer == null) {
            if (isFinal) voiceMsg = t("\u201E", "\u201C", lang) + alternatives.first().trim() + "\u201D"
            return
        }
        lastSpoken = answer
        lastSpokenWypowiedz = wypowiedz
        engine.setTyped(answer)
        syncInput()
        submit()
        voiceMsg = "\u2713 " + answer
        voice.zaliczono(answer, board.firstOrNull { it.id == decyzja.targetId }?.answers.orEmpty())
    }

    fun startVoice() {
        voiceMsg = ""
        jezykNasluchuPolski = answeringPolish()
        voice.start(
            language = if (jezykNasluchuPolski) "pl-PL" else "en-US",
            // Silnik systemowy dostaje podpowiedzi RAZ, na caly nasluch, wiec potrzebuje calego
            // zestawu, a nie tylko slow, ktore staly na planszy w chwili dotkniecia mikrofonu.
            // Slowa z planszy ida pierwsze, bo silniki ucinaja dluga liste od konca. Gramatyke
            // offline zaweza do planszy ustawSlownik nizej.
            biasing = (rawBoardWords + biasingWords()).distinct(),
            kierunek = options.direction.name,
            onHeard = { alternatywy, koncowy -> onHeard(alternatywy, koncowy, voice.wypowiedz) },
        )
    }

    LaunchedEffect(str) {
        voice.tekstCiszy = str.micSilentHint
        voice.tekstInnySilnik = str.voiceOtherEngine
        voice.tekstBrakMowy = str.voiceNoSpeech
        voice.tekstBrakSieci = str.voiceNoNetwork
        voice.tekstBrakPakietuJezyka = str.voiceNoLanguagePack
        voice.tekstBrakPakietu = str.voiceNoPack
        voice.tekstSilnikMilczy = str.voiceEngineSilent
        voice.tekstGlosNiedostepny = str.voiceUnavailable
        voice.tekstJezykPolski = str.voiceLangPolish
        voice.tekstJezykAngielski = str.voiceLangEnglish
        voice.tekstBrakZgody = str.voiceNoPermission
        voice.tekstBrakModeluOnDevice = str.voiceNoOfflinePack
        voice.tekstPrzygotowanie = str.voskPreparing
        voice.tekstBrakModelu = str.voskUnavailable
        voice.tekstMalaPamiec = str.voskLowMemory
        voice.tekstPrzelacznik = str.micPrivacyToggle
    }

    // Zaweza gramatyke wariantu offline (Vosk) do aktualnych celow na planszy.
    LaunchedEffect(rawBoardWords, voice.listening, paused) {
        if (voice.listening && !paused) {
            voice.ustawSlownik(rawBoardWords.ifEmpty { biasingWords() })
        }
    }

    val glosyPlanszy = if (options.direction == Direction.RANDOM) {
        policzStrony(boardMonsterAnswers, polskieOdpowiedzi, angielskieOdpowiedzi)
    } else null
    LaunchedEffect(glosyPlanszy, voice.listening, paused) {
        val glosy = glosyPlanszy ?: return@LaunchedEffect
        if (!voice.listening || paused) return@LaunchedEffect
        if (!zmienicJezykNasluchu(jezykNasluchuPolski, glosy)) return@LaunchedEffect
        val polski = !jezykNasluchuPolski
        val tag = if (polski) "pl-PL" else "en-US"
        if (!voice.przelaczJezyk(tag)) {
            delay(ODSTEP_JEZYKA_MS)
            if (!voice.listening || paused || !voice.przelaczJezyk(tag)) return@LaunchedEffect
        }
        jezykNasluchuPolski = polski
    }

    /** Awaryjne przejscie na klawiature telefonu — tylko na te rozgrywke, bez zapisu w opcjach. */
    var klawiaturaTymczasowa by remember { mutableStateOf(false) }
    var nasluchPrzedDiagnostyka by remember { mutableStateOf(false) }
    fun klawiaturaAwaryjna(podpis: String = str.voiceKeyboardAuto, zapisz: Boolean = false) {
        if (zapisz && !options.systemKeyboard) onOptionsChange(options.copy(systemKeyboard = true))
        else if (!options.systemKeyboard) klawiaturaTymczasowa = true
        voiceMsg = podpis
    }

    var pauzaOdAwarii by remember(engine) { mutableStateOf(false) }
    fun bezpiecznaPrzerwa() {
        if (wstrzymacRunde(paused, engine.gameOver)) { paused = true; pauzaOdAwarii = true }
    }
    fun wznowPoAwarii() {
        if (pauzaOdAwarii) { pauzaOdAwarii = false; paused = false }
    }

    val podpisAwarii = podpisAwariiMikrofonu(lang)
    val podpisBezMikrofonu = podpisBrakuMikrofonu(lang)

    var pauzaOdOkna by remember { mutableStateOf(false) }
    val okno = rememberOknoMowy { slowa, kod ->
        if (pauzaOdOkna) { paused = false; pauzaOdOkna = false }
        if (!slowa.isNullOrEmpty()) {
            oknoWypowiedz -= 1
            onHeard(slowa.toList(), true, oknoWypowiedz)
        } else {
            voiceMsg = str.voiceDialogNoResult + " " + kod
        }
    }

    fun oknoSystemowe() {
        jezykNasluchuPolski = answeringPolish()
        if (!paused) { paused = true; pauzaOdOkna = true }
        try { okno.otworz(if (jezykNasluchuPolski) "pl-PL" else "en-US", str.speakNow) } catch (_: Throwable) {
            if (pauzaOdOkna) { paused = false; pauzaOdOkna = false }
            bezpiecznaPrzerwa()
            klawiaturaAwaryjna(podpisAwarii)
        }
    }

    fun awaryjnie() {
        if (voice.oknoDostepne) oknoSystemowe()
        else { bezpiecznaPrzerwa(); klawiaturaAwaryjna(podpisAwarii) }
    }

    val uprawnienia = rememberUprawnieniaMikrofonu()
    var ustawieniaPrzyDotknieciu by remember { mutableStateOf(false) }
    var ustawieniaOtwarte by remember { mutableStateOf(false) }
    var uzasadnieniePrzed by remember { mutableStateOf(false) }
    var prosbyOZgode by remember { mutableStateOf(0) }

    fun zgodaNaMikrofon(): Boolean = uprawnienia.jest()

    fun odmowaMikrofonu() {
        if (zgodaNaMikrofon()) { awaryjnie(); return }
        val uzasadnienie = uprawnienia.uzasadnienie()
        val uzasadnieniePo = uzasadnienie == true
        val trwala = uzasadnienie != null && !uzasadnieniePo && (uzasadnieniePrzed || prosbyOZgode >= 2)
        bezpiecznaPrzerwa()
        if (trwala) {
            ustawieniaPrzyDotknieciu = true
            ustawieniaOtwarte = false
            voiceMsg = str.micDeniedSettings
        } else {
            voiceMsg = podpisBezMikrofonu
        }
    }

    fun otworzUstawienia() {
        ustawieniaOtwarte = true
        try {
            uprawnienia.otworzUstawienia()
        } catch (_: Throwable) { voiceMsg = str.micDeniedSettings }
    }

    // Pod systemowym pytaniem o mikrofon plansza musi stac: aktywnosc jest wtedy tylko
    // przyslonieta (nie ma ON_STOP), wiec potworki szly dalej i uczen tracil zycie, czytajac okno.
    var pauzaOdZgody by remember(engine) { mutableStateOf(false) }
    val micPermission = rememberProsbaOZgode { granted ->
        if (pauzaOdZgody) { pauzaOdZgody = false; paused = false }
        when {
            !granted -> odmowaMikrofonu()
            wznowicPoZgodzie(true, paused, engine.gameOver) -> startVoice()
            else -> voiceMsg = ""
        }
    }

    fun toggleVoice() {
        if (voice.listening) { voice.stop(PowodStop.DOTKNIECIE); voiceMsg = ""; return }
        if (paused) { voiceMsg = str.voicePaused; return }
        voice.refresh()
        val zgoda = zgodaNaMikrofon()
        if (zgoda && ustawieniaPrzyDotknieciu) { ustawieniaPrzyDotknieciu = false; ustawieniaOtwarte = false }
        when (VoicePolicy.path(zgoda, ustawieniaPrzyDotknieciu, voice.maSilnik, voice.oknoDostepne, ustawieniaOtwarte)) {
            VoicePath.OPEN_SETTINGS -> otworzUstawienia()
            VoicePath.REQUEST_PERMISSION -> {
                uzasadnieniePrzed = uprawnienia.uzasadnienie() == true
                prosbyOZgode += 1
                if (wstrzymacRunde(paused, engine.gameOver)) { paused = true; pauzaOdZgody = true }
                micPermission()
            }
            VoicePath.ENGINE -> startVoice()
            VoicePath.SYSTEM_DIALOG -> oknoSystemowe()
            VoicePath.KEYBOARD -> klawiaturaAwaryjna(
                if (ustawieniaOtwarte) str.micDeniedSettings else str.voiceKeyboardAuto,
                zapisz = true,
            )
        }
    }

    val awaryjnieNow by rememberUpdatedState({ awaryjnie() })
    val odmowaNow by rememberUpdatedState({ odmowaMikrofonu() })
    DisposableEffect(voice) {
        voice.onExhausted = { awaryjnieNow() }
        voice.onBrakZgody = { odmowaNow() }
        onDispose { voice.onExhausted = null; voice.onBrakZgody = null }
    }

    LaunchedEffect(paused, gameOverState) {
        if ((paused || gameOverState) && voice.listening) { voice.stop(PowodStop.PAUZA); voiceMsg = "" }
    }

    val wTlo by rememberUpdatedState({
        if (voice.listening) { voice.stop(PowodStop.TLO); voiceMsg = "" }
        if (wstrzymacRunde(paused, engine.gameOver)) paused = true
    })
    val wlascicielCyklu = LocalLifecycleOwner.current
    DisposableEffect(wlascicielCyklu) {
        val obserwator = LifecycleEventObserver { _, zdarzenie ->
            if (zdarzenie == Lifecycle.Event.ON_STOP) wTlo()
        }
        wlascicielCyklu.lifecycle.addObserver(obserwator)
        onDispose { wlascicielCyklu.lifecycle.removeObserver(obserwator) }
    }

    var diagnostyka by remember { mutableStateOf<String?>(null) }
    var pauzaOdDiagnostyki by remember { mutableStateOf(false) }
    fun pokazDiagnostyke() {
        if (!BuildConfig.DEBUG) return
        diagnostyka = voice.diagnostyka()
        nasluchPrzedDiagnostyka = voice.listening
        if (!paused) { paused = true; pauzaOdDiagnostyki = true }
    }
    fun zamknijDiagnostyke() {
        diagnostyka = null
        if (pauzaOdDiagnostyki) { paused = false; pauzaOdDiagnostyki = false }
        if (nasluchPrzedDiagnostyka) { nasluchPrzedDiagnostyka = false; startVoice() }
    }

    // Runda spokojna jest NAUKA takze wtedy, gdy uczen nie ma jeszcze zadnej historii: jej wynik
    // nie idzie do rankingu, wiec REKORD bylby nieprawda.
    val podpisTrybu = if (engine.plannedLearning || calm) t("NAUKA", "STUDY", lang) else t("REKORD", "SCORE", lang)

    val podpisPaska = when {
        voiceMsg.isNotEmpty() -> voiceMsg
        voice.status.isNotEmpty() -> voice.status
        voice.maSilnik || voice.listening -> opisStanuMikrofonu(voice.stan, lang)
        else -> ""
    }

    // KONIEC RUNDY: ekran wyniku stoi ZAMIAST planszy, paska glosu i klawiatury, a nie nad nimi:
    // klawisze pod nakladka zostawaly pod palcem i w drzewie czytnika ekranu.
    if (gameOverState) {
        WynikRundyKlasycznej(
            snap = endSnap ?: frameHolder.snap,
            str = str,
            slad = slad,
            set = set,
            options = options,
            today = today,
            onPopraw = onPopraw,
            onAgain = { onJeszczeRaz(); restarts++ },
            onMenu = onExit,
            onContinue = onContinue,
            continueLabel = continueLabel,
            uwaga = uwaga,
            nagroda = nagroda.takeIf { reported },
        )
        return
    }

    @Composable
    fun PlayField(modifier: Modifier) {
        Box(
            modifier
                .padding(5.dp)
                .border(3.dp, Palette.Ink)
        ) {
            // Odkryta odpowiedz jest rysunkiem na Canvasie: bez opisu czytnik ekranu jej nie widzi.
            val opisPlanszy = odkrycie?.let { o -> Modifier.semantics { contentDescription = o } } ?: Modifier
            Canvas(Modifier.fillMaxSize().then(opisPlanszy)) {
                // Odczyt frameTick i muzzleState tylko w fazie rysowania.
                frameTick.intValue
                val live = frameHolder.snap
                drawField(
                    snap = live,
                    highlighted = engine.highlightedIds(),
                    highlightedCrates = engine.highlightedCrateIds(),
                    theme = theme,
                    sprites = sprites,
                    bgCache = bgCache,
                    font = font,
                    options = options,
                    muzzle = muzzleState.floatValue,
                    modeLabel = podpisTrybu,
                )
            }

            if (!engine.isPlayable) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Box(
                        Modifier
                            .background(Palette.Ink)
                            .border(3.dp, Palette.SurfaceHigh)
                            .padding(14.dp)
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            PixelText(
                                str.emptySetWarning,
                                color = Palette.Danger,
                                glyphHeight = 9.dp,
                                maxWidthDp = 240.dp,
                                font = font,
                            )
                            Spacer(Modifier.height(14.dp))
                            MenuButton(str.toMenu, onClick = onExit)
                        }
                    }
                }
            }

            // Gorne przyciski planszy: widoczny Wroc (konieczny m.in. na iOS bez sprzetowego Back)
            // oraz Pauza/Wznow — oba maja pelne cele dotyku >= 48x48 dp.
            Row(
                Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    Modifier
                        .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                        .background(Palette.Ink.copy(alpha = 0.78f))
                        .border(2.dp, Palette.SurfaceHigh)
                        .clickable { onExit() }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    PixelImage(pixel(Px.icon_back), Modifier.size(13.dp))
                    Spacer(Modifier.width(6.dp))
                    PixelText(str.back, color = Palette.Bone, glyphHeight = 8.dp, font = font)
                }

                Row(
                    Modifier
                        .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                        .background(Palette.Ink.copy(alpha = 0.78f))
                        .border(2.dp, Palette.SurfaceHigh)
                        .clickable { paused = !paused; if (!paused) pauzaOdAwarii = false }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    PixelImage(pixel(Px.icon_pause), Modifier.size(13.dp))
                    Spacer(Modifier.width(7.dp))
                    PixelText(
                        if (paused) str.resume else str.pause,
                        color = Palette.Bone,
                        glyphHeight = 8.dp,
                        font = font,
                    )
                }
            }
        }
    }

    @Composable
    fun ControlsPane(answerBarHeight: Dp, modifier: Modifier = Modifier) {
        Column(modifier, verticalArrangement = Arrangement.Bottom) {
            AnswerBar(typedState, cursorState, font, height = answerBarHeight)

            VoiceBar(
                listening = voice.listening,
                mode = voice.mode,
                message = podpisPaska,
                onDiagnostyka = if (BuildConfig.DEBUG) ({ pokazDiagnostyke() }) else null,
                str = str,
                onToggle = { toggleVoice() },
                dialogAvailable = voice.oknoDostepne,
                hasEngine = voice.maSilnik,
            )

            if (options.systemKeyboard || klawiaturaTymczasowa) {
                // Stan pola trzymamy z kompozycja klawiatury. Pole skladane co klatke z samego
                // tekstu gubilo ja i system zaczynal wpis od nowa po kazdej literze: dyktowanie
                // Gboarda urywalo sie albo wpisywalo pierwsze slowo dwa razy.
                var pole by remember { mutableStateOf(TextFieldValue(typedState, TextRange(typedState.length))) }
                if (pole.text != typedState) pole = TextFieldValue(typedState, TextRange(typedState.length))
                val fokus = remember { FocusRequester() }
                LaunchedEffect(Unit) { runCatching { fokus.requestFocus() } }
                BasicTextField(
                    value = pole,
                    onValueChange = { nowa ->
                        wznowPoAwarii()
                        if (paused) return@BasicTextField
                        val czyste = nowa.text
                            .filter {
                                it.isLetterOrDigit() || it == ' ' || it == '-' || it == '\'' || it == '\u2019'
                            }
                            .take(GameEngine.MAX_TYPED)
                        if (czyste != engine.typed) {
                            engine.setTyped(czyste)
                            syncInput()
                        }
                        pole = if (czyste == nowa.text) nowa else TextFieldValue(czyste, TextRange(czyste.length))
                    },
                    singleLine = true,
                    textStyle = TextStyle(color = Palette.Ink, fontSize = 22.sp, textAlign = TextAlign.Center),
                    cursorBrush = androidx.compose.ui.graphics.SolidColor(Palette.Accent),
                    keyboardOptions = KeyboardOptions(
                        autoCorrectEnabled = false,
                        capitalization = KeyboardCapitalization.None,
                        imeAction = ImeAction.Done,
                    ),
                    keyboardActions = KeyboardActions(onDone = { submit() }),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                        .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                        .focusRequester(fokus),
                    decorationBox = { innerTextField ->
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp)
                                .background(Palette.Bone)
                                .border(3.dp, Palette.Ink)
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            innerTextField()
                        }
                    },
                )
            } else {
                GameKeyboard(
                    opisy = opisyKlawiszy(str),
                    onChar = { c ->
                        wznowPoAwarii()
                        if (!paused) {
                            engine.type(c)
                            syncInput()
                            sfx.key(options.soundEnabled)
                        }
                    },
                    onBackspace = {
                        wznowPoAwarii()
                        if (!paused) {
                            engine.backspace()
                            syncInput()
                        }
                    },
                    onEnter = { wznowPoAwarii(); submit() },
                    onSpace = {
                        wznowPoAwarii()
                        if (!paused) {
                            engine.type(' ')
                            syncInput()
                        }
                    },
                    onLeft = { engine.cursorLeft(); syncInput() },
                    onRight = { engine.cursorRight(); syncInput() },
                )
            }
        }
    }

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .background(Palette.Background)
    ) {
        val landscape = maxWidth > maxHeight
        if (landscape) {
            val barH = if (maxHeight < 420.dp) 48.dp else 60.dp
            Row(Modifier.fillMaxSize()) {
                PlayField(Modifier.weight(1f).fillMaxHeight())
                ControlsPane(
                    answerBarHeight = barH,
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                )
            }
        } else {
            Column(Modifier.fillMaxSize()) {
                PlayField(Modifier.weight(1f).fillMaxWidth())
                ControlsPane(
                    answerBarHeight = 64.dp,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        // Komunikat aplikacji (nieudany zapis) nad klawiatura, zeby nie zaslaniac planszy ani serc.
        if (uwaga != null) {
            InfoCard(uwaga, Modifier.align(Alignment.BottomCenter).padding(12.dp))
        }

        diagnostyka?.let { tekst ->
            DiagnosticsOverlay(tekst, str, font, onClose = { zamknijDiagnostyke() })
        }
    }
}

@Composable
private fun AnswerBar(typed: String, cursor: Int, font: PixelFont, height: Dp = 64.dp) {
    Box(
        Modifier
            .fillMaxWidth()
            .height(height)
            .background(Palette.Bone)
            .border(3.dp, Palette.Ink),
        contentAlignment = Alignment.Center,
    ) {
        val safe = cursor.coerceIn(0, typed.length)
        val gh = (if (typed.length <= 16) 17f else (272f / (typed.length + 1)).coerceAtLeast(9f)).dp
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (safe > 0) {
                PixelText(
                    typed.substring(0, safe),
                    color = Palette.Ink,
                    outline = null,
                    glyphHeight = gh,
                    font = font,
                )
            }
            PixelText("_", opis = null, color = Palette.AccentDim, outline = null, glyphHeight = gh, font = font)
            if (safe < typed.length) {
                PixelText(
                    typed.substring(safe),
                    color = Palette.Ink,
                    outline = null,
                    glyphHeight = gh,
                    font = font,
                )
            }
        }
    }
}

/**
 * Wynik rundy klasycznej: dwa zakonczenia na jednym ukladzie ([EkranWyniku]).
 *
 * Koniec zyc zostaje przy czaszce i czerwonym KONIEC GRY. Runda skonczona, ktora zamknela sie
 * sama, dostaje puchar i wlasny tytul: uczen, ktory odpowiedzial na wszystko, nie moze zobaczyc
 * ekranu porazki. Pod punktami najpierw nagroda, potem slowa do powtorki i podsumowanie nauki.
 */
@Composable
private fun WynikRundyKlasycznej(
    snap: GameSnapshot,
    str: Str,
    slad: SladRundy,
    set: WordSet,
    options: Options,
    today: Int,
    onPopraw: ((List<Entry>) -> Unit)?,
    onAgain: () -> Unit,
    onMenu: () -> Unit,
    onContinue: (() -> Unit)?,
    continueLabel: String,
    uwaga: String?,
    nagroda: (@Composable () -> Unit)?,
) {
    val jeszczeRaz = PrzyciskWyniku(str.playAgain, onAgain)
    val naglowek = if (snap.completed) {
        NaglowekKonca(Px.icon_trophy, str.roundComplete, Palette.Accent)
    } else {
        naglowekKonca(str)
    }
    EkranWyniku(
        ikona = pixel(naglowek.ikona),
        tytul = naglowek.tytul,
        kolorTytulu = naglowek.kolor,
        punkty = snap.score,
        opisPunktow = str.score + " " + snap.score,
        glowny = if (onContinue != null) PrzyciskWyniku(continueLabel, onContinue) else jeszczeRaz,
        drugi = if (onContinue != null) jeszczeRaz else PrzyciskWyniku(str.toMenu, onMenu),
        uwaga = uwaga,
        podPunktami = { szerokosc ->
            PixelText(
                "LVL ${snap.level}  ${str.killsLabel} ${snap.kills}  x${snap.bestStreak}",
                color = Palette.Muted,
                glyphHeight = 9.dp,
                maxWidthDp = szerokosc,
                // Skroty z planszy (LVL, x5) czytane na glos nic nie znacza, wiec czytnik dostaje
                // te same trzy liczby z pelnymi nazwami.
                opis = str.level + " " + snap.level + ", " + str.killsLabel + " " + snap.kills +
                    ", " + str.bestStreakLabel + " " + snap.bestStreak,
            )
        },
    ) {
        nagroda?.invoke()
        ListaDoPowtorki(snap.missedWords, str)
        BlokNaukiPoRundzie(
            slad = slad,
            set = set,
            options = options,
            today = today,
            str = str,
            onPopraw = onPopraw,
            zListaSlow = false,
        )
    }
}

@Composable
private fun DiagnosticsOverlay(text: String, str: Str, font: PixelFont, onClose: () -> Unit) {
    Box(
        Modifier
            .fillMaxSize()
            .background(Palette.Ink.copy(alpha = 0.86f))
            .padding(12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .background(Palette.Surface)
                .border(3.dp, Palette.SurfaceHigh)
                .padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            PixelText(str.voiceDiagnostics, color = Palette.Accent, glyphHeight = 9.dp, font = font)
            Spacer(Modifier.height(10.dp))
            SelectionContainer {
                Text(
                    text,
                    color = Palette.Bone,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 240.dp)
                        .verticalScroll(rememberScrollState()),
                )
            }
            Spacer(Modifier.height(10.dp))
            Text(
                str.voiceTestWhere,
                color = Palette.Muted,
                fontSize = 11.sp,
            )
            Spacer(Modifier.height(12.dp))
            GhostButton(str.back, onClick = onClose)
        }
    }
}

// ---- drawing ---------------------------------------------------------------

private fun DrawScope.drawField(
    snap: GameSnapshot,
    highlighted: Set<Long>,
    highlightedCrates: Set<Long>,
    theme: FieldTheme,
    sprites: Sprites,
    bgCache: TiledBackgroundCache,
    font: PixelFont,
    options: Options,
    muzzle: Float,
    modeLabel: String,
) {
    val w = size.width
    val h = size.height
    val unit = min(w, h)
    val fs = (unit * 0.0065f).roundToInt().coerceAtLeast(1).toFloat()

    clipRect {
        bgCache.draw(
            target = this,
            texture = options.texture,
            fieldColor = theme.field,
            tiles = sprites.tiles(options.texture),
            approxSize = (unit * 0.11f).coerceAtLeast(24f),
        )
    }

    // Not in a calm round: nothing is lost there, so nothing shakes (see czyStrata).
    val shake = if (czyStrata(snap.flash, snap.calm)) unit * 0.006f else 0f

    translate(
        left = if (shake > 0f) (snap.elapsed * 97f % 2f - 1f) * shake else 0f,
        top = if (shake > 0f) (snap.elapsed * 61f % 2f - 1f) * shake else 0f,
    ) {
        fun px(x: Float) = x * w
        fun py(y: Float) = y * h

        val cx = px(GameEngine.CANNON_X)
        val cy = py(GameEngine.CANNON_Y)

        val aim = snap.monsters
            .filter { highlighted.isEmpty() || it.id in highlighted }
            .minByOrNull { hypot(px(it.x) - cx, py(it.y) - cy) }
        val aimAngle = if (aim != null) {
            stopnie(atan2((py(aim.y) - cy).toDouble(), (px(aim.x) - cx).toDouble())).toFloat()
        } else 0f

        for (c in snap.corpses) {
            val art = sprites.art(c.spawnLevel, c.variant)
            drawSprite(
                art.death, px(c.x), py(c.y), unit * 0.105f,
                alpha = (c.ttl / GameEngine.DEATH_FRAME_TIME).coerceIn(0f, 1f),
            )
        }

        // Where the words stand, for the one part of the HUD that gives way to them (drawHud).
        val labels = ArrayList<Rect>(snap.crates.size + snap.monsters.size)

        for (c in snap.crates) {
            val x = px(c.x)
            val y = py(c.y)
            val hgt = unit * 0.085f
            val blink = if (c.ttl < 4f) (if ((c.ttl * 6f).toInt() % 2 == 0) 0.4f else 1f) else 1f
            drawSprite(sprites.crateAmmo, x, y, hgt, alpha = blink)
            labels += drawCentredLabel(
                font, c.prompt, x, y - hgt * 0.62f, fs * 0.85f,
                if (c.id in highlightedCrates) Palette.Accent else theme.hudInk,
                clampToCanvas = true,
            )
        }

        for (m in snap.monsters) {
            val x = px(m.x)
            val y = py(m.y)
            val hgt = unit * 0.105f
            val art = sprites.art(m.spawnLevel, m.variant)
            drawSprite(sprites.walkFrame(art, snap.elapsed, (m.id % 2).toInt()), x, y, hgt)
            if (m.armored) {
                drawSprite(sprites.armorFor(m.spawnLevel, m.variant), x, y + hgt * 0.14f, hgt * 0.30f)
            }
            if (m.hitFlash > 0f) {
                drawSprite(sprites.hitFlash, x, y, hgt * 1.05f, alpha = (m.hitFlash / 0.18f).coerceIn(0f, 1f))
            }
            labels += drawCentredLabel(
                font, m.prompt, x, y - hgt * 0.62f, fs,
                if (m.id in highlighted) Palette.Accent else theme.hudInk,
                clampToCanvas = true,
            )
        }

        drawTurret(cx, cy, unit, aimAngle, sprites, muzzle)

        for (p in snap.projectiles) {
            val target = snap.monsters.firstOrNull { it.id == p.targetId } ?: continue
            val x = px(p.x)
            val y = py(p.y)
            val a = stopnie(
                atan2((py(target.y) - y).toDouble(), (px(target.x) - x).toDouble())
            ).toFloat()
            val sprite = if (p.heavy) sprites.bulletMid else sprites.bulletBasic
            val hgt = unit * (if (p.heavy) 0.048f else 0.038f)
            rotate(degrees = a, pivot = Offset(x, y)) { drawSprite(sprite, x, y, hgt) }
        }

        drawHud(snap, w, h, unit, fs, sprites, font, modeLabel, labels)

        if (snap.levelUpBanner > 0f) {
            val alpha = (snap.levelUpBanner / GameEngine.LEVEL_BANNER_TIME).coerceIn(0f, 1f)
            val bh = unit * 0.075f
            val by = h * 0.28f
            drawSprite(sprites.bannerLevelUp, w / 2f, by, bh, alpha = alpha)
            drawCentredLabel(font, "LVL ${snap.level}", w / 2f, by + bh * 0.18f, fs, Palette.Ink, outline = null)
        }
    }

    // Outside the shake and after everything else: this is text to be read, so it stands still
    // and nothing is drawn over it.
    snap.reveal?.let { drawReveal(it, font, unit, fs) }
}

/** How long before it disappears the revealed answer starts to fade, in seconds. */
private const val REVEAL_FADE = 0.5f

/**
 * How far from the middle of the board the pause button reaches, with a little air. The button
 * is a composable laid over the canvas, so the HUD drawn on the canvas cannot measure it: BACK and
 * the widest pause label ("Resume") with the gap between them take up to about 190 dp.
 */
private val PAUSE_BUTTON_REACH = 98.dp

/**
 * The answer the game was waiting for, shown for [GameEngine.REVEAL_TIME] after a monster has
 * reached the cannon: the prompt, and under it the solution in gold, on a dark plate.
 *
 * Without it the classic mode taught nothing on first contact: an unknown word walked in, took
 * a life and vanished, and the student never saw what it meant.
 *
 * WHERE: right BELOW the cannon. A monster's label is drawn above the monster, so the label of
 * the one that arrives next (the word the student is typing right now) sits level with the
 * cannon or above it. Measured on 60 simulated rounds per board size: a plate above the cannon
 * lay on the label of a monster less than six seconds from the cannon in 20 to 48 percent of
 * the frames it was visible, a plate below it in 0 to 2 percent. Below, the plate only crosses
 * the bodies of monsters coming from the lower lanes and now and then the tail of a far label.
 *
 * It keeps clear of the HUD: the two bottom corners hold the score and the level, so the plate
 * never goes lower than the row they stand in, and it is centred, away from both.
 *
 * Text longer than the canvas is drawn smaller, in whole steps, because the bitmap font only
 * stays sharp at integer scales. One that does not fit even at scale 1 is centred, as a long
 * monster label is.
 */
private fun DrawScope.drawReveal(reveal: Reveal, font: PixelFont, unit: Float, fs: Float) {
    val alpha = (reveal.ttl / REVEAL_FADE).coerceIn(0f, 1f)
    if (alpha <= 0f) return

    fun textWidth(scale: Float) =
        max(font.widthPx(reveal.prompt, scale), font.widthPx(reveal.solution, scale))
    fun plateWidth(scale: Float) = textWidth(scale) + 6f * scale

    // The plate may run from edge to edge: asking for a margin as well would drop a long answer
    // a whole size on a board where it fits.
    var scale = fs
    while (scale > 1f && plateWidth(scale) > size.width) scale -= 1f

    // Vertical rhythm in font pixels: accents reach 3 px above a glyph and ogonki 3 px below it,
    // so 4 px of padding keep every mark inside the plate. The lines stand 8 px apart: an
    // ogonek of the prompt and an accent of the answer then still have 2 px between them. With
    // less, the dot of "ż" in the answer hung right under the prompt and read as its ogonek.
    val glyph = PixelFont.GLYPH_H * scale
    val lineGap = 8f * scale
    val plateW = plateWidth(scale)
    val plateH = 4f * scale + glyph + lineGap + glyph + 4f * scale
    val left = clampToCanvas(size.width / 2f - plateW / 2f, plateW, 0f)
    // Bottom HUD row, same numbers as drawHud: the plate stops above it when the board is so
    // low that the two would meet.
    val gap = 2f * fs
    val hudTop = size.height - unit * 0.030f - unit * 0.048f
    val top = (size.height * GameEngine.CANNON_Y + unit * 0.058f)
        .coerceAtMost(hudTop - gap - plateH)
        .coerceAtLeast(gap)

    drawRect(
        color = Palette.Ink.copy(alpha = 0.80f * alpha),
        topLeft = Offset(left, top),
        size = Size(plateW, plateH),
    )
    drawRect(
        color = Palette.SurfaceHigh.copy(alpha = alpha),
        topLeft = Offset(left, top),
        size = Size(plateW, plateH),
        style = Stroke(width = scale),
    )

    val outline = Palette.Ink.copy(alpha = alpha)
    val promptY = top + 4f * scale
    drawPixelText(
        font, reveal.prompt,
        x = size.width / 2f - font.widthPx(reveal.prompt, scale) / 2f,
        y = promptY,
        scale = scale,
        color = Palette.Bone.copy(alpha = alpha),
        outline = outline,
    )
    drawPixelText(
        font, reveal.solution,
        x = size.width / 2f - font.widthPx(reveal.solution, scale) / 2f,
        y = promptY + glyph + lineGap,
        scale = scale,
        color = Palette.Gold.copy(alpha = alpha),
        outline = outline,
    )
}

/**
 * Keeps something [width] wide inside the canvas, [margin] away from both edges. Wider than
 * the canvas, it is centred instead, so that it runs off both sides evenly.
 */
private fun DrawScope.clampToCanvas(x: Float, width: Float, margin: Float): Float = when {
    width + 2 * margin >= size.width -> (size.width - width) / 2f   // dłuższe niż ekran
    else -> x.coerceIn(margin, size.width - width - margin)
}

private fun DrawScope.drawCentredLabel(
    font: PixelFont,
    text: String,
    cx: Float,
    bottomY: Float,
    scale: Float,
    color: Color,
    outline: Color? = Palette.Ink,
    clampToCanvas: Boolean = false,
): Rect {
    // A question wider than the board ("kolega ze szkoły, koleżanka ze szkoły") used to lose both
    // ends. It is drawn smaller instead, in whole steps, like the revealed answer.
    var s = scale
    if (clampToCanvas) while (s > 1f && font.widthPx(text, s) > size.width) s -= 1f
    val width = font.widthPx(text, s)
    var x = cx - width / 2f
    if (clampToCanvas) x = clampToCanvas(x, width, 2f * s)
    val top = bottomY - PixelFont.GLYPH_H * s
    drawPixelText(font = font, text = text, x = x, y = top, scale = s, color = color, outline = outline)
    // Accents and ogonki reach 3 font pixels above and below the glyph.
    return Rect(x, top - 3f * s, x + width, bottomY + 3f * s)
}

private fun DrawScope.drawTurret(
    cx: Float,
    cy: Float,
    unit: Float,
    angleDeg: Float,
    sprites: Sprites,
    muzzle: Float,
) {
    val barrelH = unit * 0.036f
    val baseH = unit * 0.072f
    drawSpriteRotatedFromPivot(
        sprite = sprites.turretBarrel,
        pivotX = cx, pivotY = cy,
        height = barrelH,
        angleDeg = angleDeg,
        inset = unit * 0.012f,
    )
    if (muzzle > 0f) {
        val a = radiany(angleDeg.toDouble())
        val reach = unit * 0.062f
        drawSprite(
            sprites.muzzleFlash,
            cx + (cos(a) * reach).toFloat(),
            cy + (sin(a) * reach).toFloat(),
            unit * 0.045f,
            alpha = (muzzle / 0.11f).coerceIn(0f, 1f),
        )
    }
    drawSprite(sprites.turretBase, cx, cy, baseH)
}

private fun DrawScope.drawHud(
    snap: GameSnapshot,
    w: Float,
    h: Float,
    unit: Float,
    fs: Float,
    sprites: Sprites,
    font: PixelFont,
    modeLabel: String,
    /** Where the words of monsters and crates stand in this frame. */
    labels: List<Rect>,
) {
    val pad = unit * 0.030f
    val iconH = unit * 0.048f
    val midY = pad + iconH / 2f
    val textTop = midY - PixelFont.GLYPH_H * fs / 2f

    // lives, top-left; more than 4 is a compact counter, so it never runs under the Back/Pause
    // buttons. A calm round takes no lives: hearts that can never empty would only promise
    // a penalty that does not exist, so they are not drawn at all.
    var leftEnd = pad
    if (!snap.calm) {
        val step = iconH + unit * 0.012f
        if (snap.maxLives <= 4) {
            for (i in 0 until snap.maxLives) {
                val sprite = if (i < snap.lives) sprites.heart else sprites.heartEmpty
                drawSprite(sprite, pad + iconH / 2f + i * step, midY, iconH)
            }
            leftEnd += snap.maxLives * step
        } else {
            val count = "${snap.lives}/${snap.maxLives}"
            drawSprite(sprites.heart, pad + iconH / 2f, midY, iconH)
            drawPixelText(font, count, pad + step, textTop, fs, Palette.Bone)
            leftEnd += step + font.widthPx(count, fs)
        }
    }

    // Progress of a finite round, in the same corner: how many words have had a correct answer
    // and how many there are. Both numbers are zero unless the round is finite.
    if (snap.targetsTotal > 0) {
        val textX = iconH + unit * 0.012f
        // The widest reading of this round decides the place, so the counter does not move
        // when 9/12 becomes 10/12.
        val width = textX + font.widthPx("${snap.targetsTotal}/${snap.targetsTotal}", fs)
        var x = pad
        var y = midY
        if (!snap.calm) {
            // With hearts on the board the counter stands on their row as long as it ends before
            // the buttons in the middle; otherwise it goes one row down.
            val beside = leftEnd + unit * 0.012f
            if (beside + width <= w / 2f - PAUSE_BUTTON_REACH.toPx()) x = beside
            else y += iconH + unit * 0.014f
        } else if (pad + width > w / 2f - PAUSE_BUTTON_REACH.toPx()) {
            y += iconH + unit * 0.014f
        }
        // The counter gives way to a word: digits drawn over a label left neither readable,
        // and the word is the one the student has to read to answer.
        val box = Rect(x, y - iconH / 2f, x + width, y + iconH / 2f)
        if (labels.none { it.overlaps(box) }) {
            drawSprite(sprites.iconTarget, x + iconH / 2f, y, iconH * 0.8f)
            drawPixelText(
                font, "${snap.targetsDone}/${snap.targetsTotal}",
                x + textX, y - PixelFont.GLYPH_H * fs / 2f, fs, Palette.Bone,
            )
        }
    }

    var rx = w - pad
    if (snap.heavyAmmo > 0) {
        val heavy = "×${snap.heavyAmmo}"
        rx -= font.widthPx(heavy, fs)
        drawPixelText(font, heavy, rx, textTop, fs, Palette.Gold)
        rx -= unit * 0.016f + iconH
        drawSprite(sprites.bulletMid, rx + iconH / 2f, midY, iconH)
    }

    // score, bottom-left
    val bottomMid = h - pad - iconH / 2f
    val bottomTop = bottomMid - PixelFont.GLYPH_H * fs / 2f
    drawSprite(sprites.coin, pad + iconH / 2f, bottomMid, iconH * 0.85f)
    val score = "${snap.score}"
    val scoreX = pad + iconH + unit * 0.012f
    drawPixelText(font, score, scoreX, bottomTop, fs, Palette.Bone)
    sprites.badge(snap.multiplier)?.let { badge ->
        drawSprite(
            badge,
            scoreX + font.widthPx(score, fs) + unit * 0.014f + iconH * 0.5f,
            bottomMid,
            iconH * 0.85f,
        )
    }

    // level, bottom-right
    val lvl = "LVL ${snap.level}"
    val lx = w - pad - font.widthPx(lvl, fs)
    drawPixelText(font, lvl, lx, bottomTop, fs, Palette.Gold)
    drawSprite(sprites.iconTarget, lx - unit * 0.014f - iconH * 0.45f, bottomMid, iconH * 0.8f)

    // Tryb rundy, dol-srodek.
    val modeScale = fs * 0.8f
    drawPixelText(
        font,
        modeLabel,
        w / 2f - font.widthPx(modeLabel, modeScale) / 2f,
        bottomMid - PixelFont.GLYPH_H * modeScale / 2f,
        modeScale,
        Palette.Muted,
    )
}

private fun stopnie(radiany: Double): Double = radiany * 57.29577951308232
private fun radiany(stopnie: Double): Double = stopnie * 0.017453292519943295
