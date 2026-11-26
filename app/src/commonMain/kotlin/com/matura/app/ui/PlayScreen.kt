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
    onAttempt: (Attempt) -> Unit,
    targetKills: Int = 0,
    onPopraw: ((List<Entry>) -> Unit)? = null,
) {
    var restarts by remember { mutableIntStateOf(0) }
    // Systemowy back = czyste wyjscie (bez cichego gubienia rundy na SetPick).
    BackHandler { onExit() }
    val engine = remember(set.id, set.entries, restarts, options.lives, options.direction, options.speed, targetKills) {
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
                targetKills = targetKills,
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
        if (f != null && f != lastFlash) sfx.play(f, options.soundEnabled)
        lastFlash = f
    }

    LaunchedEffect(gameOverState) {
        if (gameOverState && !reported) {
            reported = true
            val finalSnap = endSnap ?: engine.snapshot().also { endSnap = it }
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

    val polskieOdpowiedzi = remember(set) {
        set.entries.flatMap { Matching.acceptedAnswers(it.definition) }.toSet()
    }
    val angielskieOdpowiedzi = remember(set) {
        set.entries.flatMap { Matching.acceptedAnswers(it.term) }.toSet()
    }

    fun answeringPolish(): Boolean = when (options.direction) {
        Direction.DEF_TO_TERM -> false
        Direction.TERM_TO_DEF -> true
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
        val live = engine.snapshot()
        if (live.gameOver) return
        val board = (live.monsters.flatMap { it.answers } + live.crates.flatMap { it.answers }).distinct()
        if (board.isEmpty()) return
        val result = VoiceMatch.match(alternatives, board, jezykNasluchuPolski)
        if (!isFinal && result.best.score < 0.9) return
        if (!result.accepted) {
            if (isFinal) voiceMsg = t("\u201E", "\u201C", lang) + alternatives.first().trim() + "\u201D"
            return
        }
        val answer = result.best.answer ?: return
        if (!zaliczycWypowiedz(answer, lastSpoken, wypowiedz, lastSpokenWypowiedz)) return
        lastSpoken = answer
        lastSpokenWypowiedz = wypowiedz
        engine.setTyped(answer)
        syncInput()
        submit()
        voiceMsg = "\u2713 " + answer
    }

    fun startVoice() {
        voiceMsg = ""
        jezykNasluchuPolski = answeringPolish()
        voice.start(
            language = if (jezykNasluchuPolski) "pl-PL" else "en-US",
            biasing = rawBoardWords.ifEmpty { biasingWords() },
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

    val micPermission = rememberProsbaOZgode { granted ->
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

    val podpisTrybu = if (engine.plannedLearning) t("NAUKA", "STUDY", lang) else t("REKORD", "SCORE", lang)

    val podpisPaska = when {
        voiceMsg.isNotEmpty() -> voiceMsg
        voice.status.isNotEmpty() -> voice.status
        voice.maSilnik || voice.listening -> opisStanuMikrofonu(voice.stan, lang)
        else -> ""
    }

    @Composable
    fun PlayField(modifier: Modifier) {
        Box(
            modifier
                .padding(5.dp)
                .border(3.dp, Palette.Ink)
        ) {
            Canvas(Modifier.fillMaxSize()) {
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
                val fokus = remember { FocusRequester() }
                LaunchedEffect(Unit) { runCatching { fokus.requestFocus() } }
                BasicTextField(
                    value = TextFieldValue(typedState, TextRange(typedState.length)),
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

        if (gameOverState) {
            val finalSnap = endSnap ?: frameHolder.snap
            GameOverOverlay(
                snap = finalSnap,
                str = str,
                lang = lang,
                sprites = sprites,
                font = font,
                slad = slad,
                set = set,
                options = options,
                today = today,
                onPopraw = onPopraw,
                onAgain = { restarts++ },
                onMenu = onExit,
            )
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

@Composable
private fun GameOverOverlay(
    snap: GameSnapshot,
    str: Str,
    lang: UiLanguage,
    sprites: Sprites,
    font: PixelFont,
    slad: SladRundy,
    set: WordSet,
    options: Options,
    today: Int,
    onPopraw: ((List<Entry>) -> Unit)?,
    onAgain: () -> Unit,
    onMenu: () -> Unit,
) {
    val ikona = if (snap.roundCleared) Px.icon_trophy else Px.skull
    val naglowek = if (snap.roundCleared) str.roundComplete else str.gameOver
    val kolorNaglowka = if (snap.roundCleared) Palette.Accent else Palette.Danger
    val seriaEtykieta = t("SERIA", "STREAK", lang)

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .background(Palette.Ink.copy(alpha = 0.92f))
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        val wide = maxWidth > maxHeight && maxWidth >= 560.dp
        if (wide) {
            Row(
                Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(18.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(
                    Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    PixelImage(pixel(ikona), Modifier.size(48.dp))
                    Spacer(Modifier.height(10.dp))
                    PixelText(naglowek, color = kolorNaglowka, glyphHeight = 15.dp, font = font)
                    Spacer(Modifier.height(12.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        PixelImage(sprites.coin, Modifier.size(24.dp))
                        Spacer(Modifier.width(8.dp))
                        PixelText("${snap.score}", color = Palette.Gold, glyphHeight = 22.dp, font = font)
                    }
                    Spacer(Modifier.height(10.dp))
                    PixelText(
                        "LVL ${snap.level}  ${str.killsLabel} ${snap.kills}  $seriaEtykieta ${snap.bestStreak}",
                        color = Palette.Muted,
                        glyphHeight = 8.dp,
                        font = font,
                    )
                    Spacer(Modifier.height(18.dp))
                    PrimaryButton(str.playAgain, Modifier.fillMaxWidth(), onClick = onAgain)
                    Spacer(Modifier.height(10.dp))
                    GhostButton(str.toMenu, Modifier.fillMaxWidth(), onClick = onMenu)
                }

                Column(
                    Modifier
                        .weight(1.15f)
                        .verticalScroll(rememberScrollState()),
                ) {
                    BlokNaukiPoRundzie(
                        slad = slad,
                        set = set,
                        options = options,
                        today = today,
                        str = str,
                        onPopraw = onPopraw,
                    )
                }
            }
        } else {
            Column(
                Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    PixelImage(pixel(ikona), Modifier.size(52.dp))
                    Spacer(Modifier.height(10.dp))
                    PixelText(naglowek, color = kolorNaglowka, glyphHeight = 16.dp, font = font)
                    Spacer(Modifier.height(12.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        PixelImage(sprites.coin, Modifier.size(24.dp))
                        Spacer(Modifier.width(9.dp))
                        PixelText("${snap.score}", color = Palette.Gold, glyphHeight = 24.dp, font = font)
                    }
                    Spacer(Modifier.height(10.dp))
                    PixelText(
                        "LVL ${snap.level}  ${str.killsLabel} ${snap.kills}  $seriaEtykieta ${snap.bestStreak}",
                        color = Palette.Muted,
                        glyphHeight = 8.dp,
                        font = font,
                    )
                    Spacer(Modifier.height(16.dp))
                    BlokNaukiPoRundzie(
                        slad = slad,
                        set = set,
                        options = options,
                        today = today,
                        str = str,
                        onPopraw = onPopraw,
                    )
                }

                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PrimaryButton(str.playAgain, Modifier.weight(1f), onClick = onAgain)
                    GhostButton(str.toMenu, Modifier.weight(1f), onClick = onMenu)
                }
            }
        }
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

    val shake = if (snap.flash == FlashKind.LIFE_LOST) unit * 0.006f else 0f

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

        for (c in snap.crates) {
            val x = px(c.x)
            val y = py(c.y)
            val hgt = unit * 0.085f
            val blink = if (c.ttl < 4f) (if ((c.ttl * 6f).toInt() % 2 == 0) 0.4f else 1f) else 1f
            drawSprite(sprites.crateAmmo, x, y, hgt, alpha = blink)
            drawCentredLabel(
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
            drawCentredLabel(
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

        drawHud(snap, w, h, unit, fs, sprites, font, modeLabel)

        if (snap.levelUpBanner > 0f) {
            val alpha = (snap.levelUpBanner / GameEngine.LEVEL_BANNER_TIME).coerceIn(0f, 1f)
            val bh = unit * 0.075f
            val by = h * 0.28f
            drawSprite(sprites.bannerLevelUp, w / 2f, by, bh, alpha = alpha)
            drawCentredLabel(font, "LVL ${snap.level}", w / 2f, by + bh * 0.18f, fs, Palette.Ink, outline = null)
        }
    }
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
) {
    val width = font.widthPx(text, scale)
    var x = cx - width / 2f
    if (clampToCanvas) {
        val margin = 2f * scale
        x = when {
            width + 2 * margin >= size.width -> (size.width - width) / 2f
            else -> x.coerceIn(margin, size.width - width - margin)
        }
    }
    drawPixelText(
        font = font,
        text = text,
        x = x,
        y = bottomY - PixelFont.GLYPH_H * scale,
        scale = scale,
        color = color,
        outline = outline,
    )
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
) {
    val pad = unit * 0.030f
    val iconH = unit * 0.048f
    val midY = pad + iconH / 2f
    val textTop = midY - PixelFont.GLYPH_H * fs / 2f

    // lives, top-left — dla >4 zyc zwarty licznik, zeby nie wchodzic pod srodkowe przyciski Wroc/Pauza.
    if (snap.maxLives <= 4) {
        for (i in 0 until snap.maxLives) {
            val sprite = if (i < snap.lives) sprites.heart else sprites.heartEmpty
            drawSprite(sprite, pad + iconH / 2f + i * (iconH + unit * 0.012f), midY, iconH)
        }
    } else {
        drawSprite(sprites.heart, pad + iconH / 2f, midY, iconH)
        drawPixelText(font, "${snap.lives}/${snap.maxLives}", pad + iconH + unit * 0.012f, textTop, fs, Palette.Bone)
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
