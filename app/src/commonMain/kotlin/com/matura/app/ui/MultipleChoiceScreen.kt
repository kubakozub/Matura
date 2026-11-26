package com.matura.app.ui

import com.matura.app.platform.currentTimeMillis
import com.matura.app.platform.nanoTime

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.matura.app.game.FlashKind
import com.matura.app.game.Matching
import com.matura.app.learn.Attempt
import com.matura.app.learn.Outcome
import com.matura.app.learn.Srs
import com.matura.app.model.Direction
import com.matura.app.model.Entry
import com.matura.app.model.GameMode
import com.matura.app.model.Options
import com.matura.app.model.ScoreRecord
import com.matura.app.model.Speed
import com.matura.app.model.TaskKind
import com.matura.app.model.UiLanguage
import com.matura.app.model.WordProgress
import com.matura.app.model.WordSet
import kotlin.math.ceil
import kotlin.random.Random

/**
 * TRYB "MULTIPLE CHOICE" — wielokrotny wybór.
 */

private const val MIN_ENTRIES = 4
private const val CHOICE_COUNT = 4
private const val POINTS_PER_HIT = 10
private const val HITS_PER_LEVEL = 10
private const val TIMED_OUT = -1

private fun t(pl: String, en: String, lang: UiLanguage) = if (lang == UiLanguage.PL) pl else en

private fun timeLimitFor(tempo: Speed): Float = when (tempo) {
    Speed.SLOW -> 12f
    Speed.NORMAL -> 9f
    Speed.FAST -> 6f
}

private fun revealTimeFor(tempo: Speed): Float = when (tempo) {
    Speed.SLOW -> 1.7f
    Speed.NORMAL -> 1.35f
    Speed.FAST -> 1.05f
}

private fun multiplierFor(streak: Int): Int = when {
    streak >= 9 -> 5
    streak >= 6 -> 3
    streak >= 3 -> 2
    else -> 1
}

@Composable
private fun multiplierBadge(multiplier: Int) = when (multiplier) {
    2 -> pixel(Px.badge_x2)
    3 -> pixel(Px.badge_x3)
    5 -> pixel(Px.badge_x5)
    else -> null
}

private data class McQuestion(
    val entryId: String,
    val prompt: String,
    val correct: String,
    val choices: List<String>,
    val termToDef: Boolean,
) {
    val correctIndex: Int get() = choices.indexOf(correct)
}

internal fun probaAbcd(
    entryId: String,
    termToDef: Boolean,
    wybor: Int?,
    poprawny: Int,
    nowMs: Long,
): Attempt? {
    if (entryId.isBlank()) return null
    val outcome = when {
        wybor == null -> Outcome.POKAZANA
        wybor == poprawny -> Outcome.POPRAWNA
        else -> Outcome.BLEDNA
    }
    return Attempt(
        entryId = entryId,
        direction = if (termToDef) Direction.TERM_TO_DEF else Direction.DEF_TO_TERM,
        task = TaskKind.ROZPOZNANIE,
        outcome = outcome,
        id = "$entryId#$nowMs",
    )
}

private fun buildRound(
    entries: List<Entry>,
    direction: Direction,
    rng: Random,
    progress: Map<String, WordProgress> = emptyMap(),
    today: Int = 0,
): List<McQuestion> {
    val shuffled = entries.shuffled(rng)
    val order = if (progress.isEmpty()) {
        shuffled
    } else {
        val (zalegle, reszta) = shuffled.partition { e ->
            if (e.id.isBlank()) false
            else when (direction) {
                Direction.TERM_TO_DEF -> Srs.isDue(Srs.progressOf(progress, e.id, Direction.TERM_TO_DEF), today)
                Direction.DEF_TO_TERM -> Srs.isDue(Srs.progressOf(progress, e.id, Direction.DEF_TO_TERM), today)
                Direction.RANDOM ->
                    Srs.isDue(Srs.progressOf(progress, e.id, Direction.TERM_TO_DEF), today) ||
                        Srs.isDue(Srs.progressOf(progress, e.id, Direction.DEF_TO_TERM), today)
            }
        }
        zalegle + reszta
    }

    return order.mapNotNull { entry ->
        val termToDef = when (direction) {
            Direction.TERM_TO_DEF -> true
            Direction.DEF_TO_TERM -> false
            Direction.RANDOM -> rng.nextBoolean()
        }
        val prompt = (if (termToDef) entry.term else entry.definition).trim()
        val correct = (if (termToDef) entry.definition else entry.term).trim()
        val promptKey = Matching.normalize(prompt)

        val correctAnswers = Matching.answersForPrompt(entries, prompt, termToDef)

        val usedAnswerSets = ArrayList<Set<String>>()
        usedAnswerSets.add(correctAnswers)
        val distractors = ArrayList<String>(CHOICE_COUNT - 1)
        for (other in entries.shuffled(rng)) {
            if (distractors.size == CHOICE_COUNT - 1) break
            if (other === entry) continue
            val candidatePromptSide = if (termToDef) other.term else other.definition
            if (Matching.normalize(candidatePromptSide) == promptKey) continue
            val candidate = (if (termToDef) other.definition else other.term).trim()
            val candidateAnswers = Matching.acceptedAnswers(candidate).toSet()
            if (candidateAnswers.isEmpty()) continue
            if (usedAnswerSets.any { (it intersect candidateAnswers).isNotEmpty() }) continue
            usedAnswerSets.add(candidateAnswers)
            distractors.add(candidate)
        }

        if (distractors.size != CHOICE_COUNT - 1) return@mapNotNull null

        McQuestion(
            entryId = entry.id,
            prompt = prompt,
            correct = correct,
            choices = (distractors + correct).shuffled(rng),
            termToDef = termToDef,
        )
    }
}

private const val ROUND_BUILD_ATTEMPTS = 8

private fun buildNonEmptyRound(
    entries: List<Entry>,
    direction: Direction,
    rng: Random,
    progress: Map<String, WordProgress> = emptyMap(),
    today: Int = 0,
): List<McQuestion> {
    repeat(ROUND_BUILD_ATTEMPTS) {
        val round = buildRound(entries, direction, Random(rng.nextLong()), progress, today)
        if (round.isNotEmpty()) return round
    }
    return emptyList()
}

@Composable
fun MultipleChoiceScreen(
    set: WordSet,
    options: Options,
    str: Str,
    playerName: String,
    onExit: () -> Unit,
    onFinished: (ScoreRecord) -> Unit,
    onAttempt: (Attempt) -> Unit,
    progress: Map<String, WordProgress> = emptyMap(),
    today: Int = Srs.dayOf(currentTimeMillis()),
    onPopraw: ((List<Entry>) -> Unit)? = null,
) {
    val playable = remember(set.id, set.entries) {
        set.entries.filter {
            Matching.normalize(it.term).isNotEmpty() && Matching.normalize(it.definition).isNotEmpty()
        }
    }

    val probeRound = remember(set.id, playable, options.direction) {
        buildRound(playable, options.direction, Random(0))
    }

    if (probeRound.isEmpty()) {
        NotEnoughEntries(
            lang = options.uiLanguage,
            have = playable.size,
            backLabel = str.back,
            onExit = onExit,
        )
    } else {
        McGame(
            set = set,
            entries = playable,
            options = options,
            str = str,
            playerName = playerName,
            onExit = onExit,
            onFinished = onFinished,
            onAttempt = onAttempt,
            progress = progress,
            today = today,
            onPopraw = onPopraw,
        )
    }
}

@Composable
private fun NotEnoughEntries(
    lang: UiLanguage,
    have: Int,
    backLabel: String,
    onExit: () -> Unit,
) {
    ScreenScaffold(
        title = t("ZA MAŁO HASEŁ", "NOT ENOUGH", lang),
        onBack = onExit,
        backLabel = backLabel,
    ) {
        Column(Modifier.fillMaxWidth()) {
            Box(
                Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                PixelImage(pixel(Px.lock), Modifier.size(52.dp))
            }
            Spacer(Modifier.height(16.dp))
            InfoCard(
                t(
                    "Ten tryb potrzebuje co najmniej $MIN_ENTRIES haseł z tłumaczeniem — " +
                        "trzy z nich robią za błędne odpowiedzi. Ten zestaw ma ich $have. " +
                        "Dopisz brakujące wiersze w ZESTAWACH i wróć.",
                    "This mode needs at least $MIN_ENTRIES complete rows — three of them " +
                        "become the wrong answers. This set has $have. Add the missing rows " +
                        "under SETS and come back.",
                    lang,
                )
            )
            Spacer(Modifier.height(20.dp))
            PrimaryButton(
                label = t("DO MENU", "TO MENU", lang),
                modifier = Modifier.fillMaxWidth(),
                onClick = onExit,
            )
        }
    }
}

@Composable
private fun McGame(
    set: WordSet,
    entries: List<Entry>,
    options: Options,
    str: Str,
    playerName: String,
    onExit: () -> Unit,
    onFinished: (ScoreRecord) -> Unit,
    onAttempt: (Attempt) -> Unit,
    progress: Map<String, WordProgress>,
    today: Int,
    onPopraw: ((List<Entry>) -> Unit)?,
) {
    val lang = options.uiLanguage
    val maxLives = options.lives.coerceAtLeast(1)
    val timeLimit = timeLimitFor(options.speed)
    val revealTime = revealTimeFor(options.speed)

    var runId by remember { mutableIntStateOf(0) }
    val slad = rememberSladRundy(runId, progress, today, onAttempt)

    val rng = remember(runId) { Random(nanoTime()) }
    var round by remember(runId) { mutableStateOf(buildNonEmptyRound(entries, options.direction, rng, slad.przed, today)) }
    var index by remember(runId) { mutableIntStateOf(0) }
    var asked by remember(runId) { mutableIntStateOf(0) }

    var lives by remember(runId) { mutableIntStateOf(maxLives) }
    var score by remember(runId) { mutableIntStateOf(0) }
    var streak by remember(runId) { mutableIntStateOf(0) }
    var bestStreak by remember(runId) { mutableIntStateOf(0) }
    var hits by remember(runId) { mutableIntStateOf(0) }

    var revealed by remember(runId) { mutableStateOf<Int?>(null) }
    var lastGain by remember(runId) { mutableIntStateOf(0) }
    var gameOver by remember(runId) { mutableStateOf(false) }
    var reported by remember(runId) { mutableStateOf(false) }
    var timeLeft by remember(runId) { mutableFloatStateOf(timeLimit) }

    // Wstrzymanie odliczania przy zejsciu w tlo.
    val wlascicielCyklu = LocalLifecycleOwner.current
    var aktywna by remember(wlascicielCyklu) {
        mutableStateOf(wlascicielCyklu.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED))
    }
    DisposableEffect(wlascicielCyklu) {
        val obs = LifecycleEventObserver { _, ev ->
            when (ev) {
                Lifecycle.Event.ON_START, Lifecycle.Event.ON_RESUME -> aktywna = true
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> aktywna = false
                else -> Unit
            }
        }
        wlascicielCyklu.lifecycle.addObserver(obs)
        onDispose { wlascicielCyklu.lifecycle.removeObserver(obs) }
    }

    val sfx = remember { Sfx() }
    DisposableEffect(Unit) { onDispose { sfx.release() } }

    BackHandler { onExit() }

    LaunchedEffect(runId) {
        if (round.isEmpty() && !gameOver) gameOver = true
    }

    val question = round.getOrNull(index)
    val level = 1 + hits / HITS_PER_LEVEL

    fun resolve(choice: Int) {
        if (revealed != null || gameOver || question == null) return
        val correct = choice >= 0 && choice == question.correctIndex
        revealed = choice
        asked += 1
        probaAbcd(
            entryId = question.entryId,
            termToDef = question.termToDef,
            wybor = if (choice == TIMED_OUT) null else choice,
            poprawny = question.correctIndex,
            nowMs = currentTimeMillis(),
        )?.let(slad::zanotuj)
        if (correct) {
            streak += 1
            if (streak > bestStreak) bestStreak = streak
            hits += 1
            lastGain = POINTS_PER_HIT * multiplierFor(streak)
            score += lastGain
            sfx.play(FlashKind.HIT, options.soundEnabled)
        } else {
            streak = 0
            lastGain = 0
            lives = (lives - 1).coerceAtLeast(0)
            sfx.play(FlashKind.LIFE_LOST, options.soundEnabled)
        }
    }

    fun advance() {
        if (lives <= 0) {
            gameOver = true
            return
        }
        val next = index + 1
        if (next >= round.size) {
            val fresh = buildNonEmptyRound(entries, options.direction, rng, slad.po, today)
            if (fresh.isEmpty()) {
                gameOver = true
                return
            }
            round = fresh
            index = 0
        } else {
            index = next
        }
        revealed = null
        timeLeft = timeLimit
    }

    LaunchedEffect(runId, index, revealed, gameOver, aktywna) {
        if (gameOver || revealed != null || question == null || !aktywna) return@LaunchedEffect
        var last = 0L
        while (timeLeft > 0f) {
            withFrameNanos { now ->
                if (last != 0L) {
                    val dt = ((now - last) / 1_000_000_000.0).toFloat().coerceIn(0f, 0.25f)
                    timeLeft = (timeLeft - dt).coerceAtLeast(0f)
                }
                last = now
            }
        }
        resolve(TIMED_OUT)
    }

    LaunchedEffect(runId, index, revealed, aktywna) {
        if (revealed == null || !aktywna) return@LaunchedEffect
        var waited = 0f
        var last = 0L
        while (waited < revealTime) {
            withFrameNanos { now ->
                if (last != 0L) {
                    waited += ((now - last) / 1_000_000_000.0).toFloat().coerceIn(0f, 0.25f)
                }
                last = now
            }
        }
        advance()
    }

    LaunchedEffect(runId, gameOver) {
        if (gameOver && !reported) {
            reported = true
            onFinished(
                ScoreRecord(
                    playerName = playerName,
                    setTitle = set.title,
                    score = score,
                    level = level,
                    bestStreak = bestStreak,
                    kills = hits,
                    playedAt = currentTimeMillis(),
                    mode = GameMode.MULTIPLE_CHOICE,
                )
            )
        }
    }

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .background(Palette.Background)
    ) {
        val compactLandscape = maxWidth > maxHeight && maxHeight < 520.dp
        val textWidth: Dp = (if (compactLandscape) maxWidth / 2f - 44.dp else maxWidth - 56.dp).coerceIn(140.dp, 420.dp)

        if (gameOver) {
            McGameOver(
                lang = lang,
                str = str,
                setTitle = set.title,
                score = score,
                level = level,
                hits = hits,
                bestStreak = bestStreak,
                slad = slad,
                set = set,
                options = options,
                today = today,
                onPopraw = onPopraw,
                onAgain = { runId += 1 },
                onMenu = onExit,
            )
        } else if (question != null) {
            if (compactLandscape) {
                Row(
                    Modifier
                        .fillMaxSize()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Column(Modifier.weight(1f).fillMaxHeight()) {
                        McHud(
                            lives = lives,
                            maxLives = maxLives,
                            score = score,
                            level = level,
                            streak = streak,
                            backLabel = str.back,
                            onExit = onExit,
                        )
                        Spacer(Modifier.height(6.dp))
                        McTimerBar(timeLeftProvider = { timeLeft }, limit = timeLimit)
                        Spacer(Modifier.height(8.dp))
                        McPrompt(
                            question = question,
                            set = set,
                            lang = lang,
                            textWidth = textWidth,
                            modifier = Modifier.fillMaxWidth().weight(1f),
                        )
                        Spacer(Modifier.height(6.dp))
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            PixelText(
                                t("PYTANIE", "QUESTION", lang) + " ${asked + if (revealed == null) 1 else 0}",
                                color = Palette.Muted,
                                glyphHeight = 8.dp,
                            )
                            PixelText(
                                t("SERIA", "STREAK", lang) + " $streak",
                                color = if (streak >= 3) Palette.Accent else Palette.Muted,
                                glyphHeight = 8.dp,
                            )
                        }
                    }

                    Column(
                        Modifier
                            .weight(1.1f)
                            .fillMaxHeight()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.Center,
                    ) {
                        McFeedback(
                            lang = lang,
                            revealed = revealed,
                            question = question,
                            gain = lastGain,
                            multiplier = multiplierFor(streak),
                        )
                        Spacer(Modifier.height(4.dp))
                        question.choices.forEachIndexed { i, choice ->
                            McChoiceTile(
                                letter = ('A' + i).toString(),
                                text = choice,
                                state = tileState(revealed, i, question.correctIndex),
                                enabled = revealed == null,
                                onClick = { resolve(i) },
                            )
                            Spacer(Modifier.height(6.dp))
                        }
                    }
                }
            } else {
                Column(
                    Modifier
                        .fillMaxSize()
                        .padding(horizontal = 14.dp)
                ) {
                    Spacer(Modifier.height(12.dp))
                    McHud(
                        lives = lives,
                        maxLives = maxLives,
                        score = score,
                        level = level,
                        streak = streak,
                        backLabel = str.back,
                        onExit = onExit,
                    )
                    Spacer(Modifier.height(10.dp))
                    McTimerBar(timeLeftProvider = { timeLeft }, limit = timeLimit)
                    Spacer(Modifier.height(12.dp))

                    McPrompt(
                        question = question,
                        set = set,
                        lang = lang,
                        textWidth = textWidth,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    )

                    Spacer(Modifier.height(10.dp))
                    McFeedback(
                        lang = lang,
                        revealed = revealed,
                        question = question,
                        gain = lastGain,
                        multiplier = multiplierFor(streak),
                    )
                    Spacer(Modifier.height(6.dp))

                    question.choices.forEachIndexed { i, choice ->
                        McChoiceTile(
                            letter = ('A' + i).toString(),
                            text = choice,
                            state = tileState(revealed, i, question.correctIndex),
                            enabled = revealed == null,
                            onClick = { resolve(i) },
                        )
                        Spacer(Modifier.height(7.dp))
                    }

                    Spacer(Modifier.height(2.dp))
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(bottom = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        PixelText(
                            t("PYTANIE", "QUESTION", lang) + " ${asked + if (revealed == null) 1 else 0}",
                            color = Palette.Muted,
                            glyphHeight = 8.dp,
                        )
                        PixelText(
                            t("SERIA", "STREAK", lang) + " $streak",
                            color = if (streak >= 3) Palette.Accent else Palette.Muted,
                            glyphHeight = 8.dp,
                        )
                    }
                }
            }
        } else {
            Column(
                Modifier
                    .fillMaxSize()
                    .padding(horizontal = 18.dp, vertical = 22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                InfoCard(
                    t(
                        "Nie udało się ułożyć kolejnego pytania z tego zestawu. Wróć do menu.",
                        "Could not build another question from this set. Return to the menu.",
                        lang,
                    )
                )
                Spacer(Modifier.height(20.dp))
                MenuButton(str.toMenu, onClick = onExit)
            }
        }
    }
}

private enum class TileState { IDLE, CORRECT, WRONG, FADED }

private fun tileState(revealed: Int?, index: Int, correctIndex: Int): TileState = when {
    revealed == null -> TileState.IDLE
    index == correctIndex -> TileState.CORRECT
    index == revealed -> TileState.WRONG
    else -> TileState.FADED
}

@Composable
private fun McHud(
    lives: Int,
    maxLives: Int,
    score: Int,
    level: Int,
    streak: Int,
    backLabel: String,
    onExit: () -> Unit,
) {
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                Modifier
                    .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                    .background(Palette.Surface)
                    .border(2.dp, Palette.SurfaceHigh)
                    .clickable { onExit() }
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                PixelImage(pixel(Px.icon_back), Modifier.size(13.dp))
                Spacer(Modifier.width(6.dp))
                PixelText(backLabel, color = Palette.Bone, glyphHeight = 8.dp)
            }
            Spacer(Modifier.width(8.dp))
            if (maxLives <= 6) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    for (i in 0 until maxLives) {
                        PixelImage(
                            if (i < lives) pixel(Px.heart) else pixel(Px.heart_empty),
                            Modifier.size(17.dp),
                        )
                        if (i < maxLives - 1) Spacer(Modifier.width(3.dp))
                    }
                }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PixelImage(pixel(Px.heart), Modifier.size(17.dp))
                    Spacer(Modifier.width(6.dp))
                    PixelText("$lives/$maxLives", color = Palette.Bone, glyphHeight = 9.dp)
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                PixelImage(pixel(Px.coin), Modifier.size(17.dp))
                Spacer(Modifier.width(7.dp))
                PixelText("$score", color = Palette.Gold, glyphHeight = 13.dp)
                val badge = multiplierBadge(multiplierFor(streak))
                if (badge != null) {
                    Spacer(Modifier.width(8.dp))
                    PixelImage(badge, Modifier.size(19.dp))
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                PixelImage(pixel(Px.icon_target), Modifier.size(15.dp))
                Spacer(Modifier.width(6.dp))
                PixelText("LVL $level", color = Palette.Cyan, glyphHeight = 9.dp)
            }
        }
    }
}

@Composable
private fun McTimerBar(timeLeftProvider: () -> Float, limit: Float) {
    val seconds by remember(limit) {
        derivedStateOf { ceil(timeLeftProvider().toDouble()).toInt().coerceAtLeast(0) }
    }
    val tier by remember(limit) {
        derivedStateOf {
            val f = if (limit <= 0f) 0f else (timeLeftProvider() / limit).coerceIn(0f, 1f)
            when {
                f > 0.5f -> 2
                f > 0.25f -> 1
                else -> 0
            }
        }
    }
    val fill = when (tier) {
        2 -> Palette.Accent
        1 -> Palette.Gold
        else -> Palette.Danger
    }

    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        PixelImage(pixel(Px.icon_clock), Modifier.size(15.dp))
        Spacer(Modifier.width(8.dp))
        Box(
            Modifier
                .weight(1f)
                .height(14.dp)
                .background(Palette.Ink)
                .border(2.dp, Palette.SurfaceHigh)
                .padding(2.dp)
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val f = if (limit <= 0f) 0f else (timeLeftProvider() / limit).coerceIn(0f, 1f)
                if (f > 0f) {
                    val barColor = when {
                        f > 0.5f -> Palette.Accent
                        f > 0.25f -> Palette.Gold
                        else -> Palette.Danger
                    }
                    drawRect(color = barColor, size = Size(size.width * f, size.height))
                }
            }
        }
        Spacer(Modifier.width(8.dp))
        PixelText(
            "$seconds",
            color = fill,
            glyphHeight = 10.dp,
        )
    }
}

@Composable
private fun McPrompt(
    question: McQuestion,
    set: WordSet,
    lang: UiLanguage,
    textWidth: Dp,
    modifier: Modifier = Modifier,
) {
    val fromLang = if (question.termToDef) set.termLanguage else set.definitionLanguage
    val toLang = if (question.termToDef) set.definitionLanguage else set.termLanguage
    Box(
        modifier
            .background(Palette.Surface)
            .border(3.dp, Palette.Ink)
            .padding(horizontal = 13.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Pill("$fromLang / $toLang", Palette.Cyan)
            Spacer(Modifier.height(12.dp))
            if (question.prompt.length <= 20) {
                PixelText(
                    question.prompt,
                    color = Palette.Bone,
                    glyphHeight = 17.dp,
                    maxWidthDp = textWidth,
                )
            } else {
                Text(
                    question.prompt,
                    color = Palette.Bone,
                    fontSize = 17.sp,
                    lineHeight = 23.sp,
                    textAlign = TextAlign.Center,
                    maxLines = 5,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(10.dp))
            PixelText(
                t("WYBIERZ TŁUMACZENIE", "PICK THE TRANSLATION", lang),
                color = Palette.Muted,
                glyphHeight = 7.dp,
                maxWidthDp = textWidth,
            )
        }
    }
}

@Composable
private fun McFeedback(
    lang: UiLanguage,
    revealed: Int?,
    question: McQuestion,
    gain: Int,
    multiplier: Int,
) {
    Box(
        Modifier
            .fillMaxWidth()
            .height(22.dp),
        contentAlignment = Alignment.Center,
    ) {
        when {
            revealed == null -> Unit
            revealed == question.correctIndex -> Row(verticalAlignment = Alignment.CenterVertically) {
                PixelImage(pixel(Px.checkmark), Modifier.size(15.dp))
                Spacer(Modifier.width(7.dp))
                PixelText(t("DOBRZE", "CORRECT", lang), color = Palette.Accent, glyphHeight = 10.dp)
                Spacer(Modifier.width(9.dp))
                PixelImage(pixel(Px.coin), Modifier.size(14.dp))
                Spacer(Modifier.width(5.dp))
                PixelText("$gain", color = Palette.Gold, glyphHeight = 10.dp)
                if (multiplier > 1) {
                    Spacer(Modifier.width(7.dp))
                    multiplierBadge(multiplier)?.let { PixelImage(it, Modifier.size(17.dp)) }
                }
            }
            else -> Row(verticalAlignment = Alignment.CenterVertically) {
                PixelImage(pixel(Px.cross), Modifier.size(15.dp))
                Spacer(Modifier.width(7.dp))
                PixelText(
                    if (revealed == TIMED_OUT) t("CZAS MINĄŁ", "TIME UP", lang)
                    else t("ŹLE", "WRONG", lang),
                    color = Palette.Danger,
                    glyphHeight = 10.dp,
                )
            }
        }
    }
}

@Composable
private fun McChoiceTile(
    letter: String,
    text: String,
    state: TileState,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val fill = when (state) {
        TileState.IDLE -> Palette.Surface
        TileState.CORRECT -> Palette.Accent
        TileState.WRONG -> Palette.Danger
        TileState.FADED -> Palette.Surface
    }
    val borderColor = when (state) {
        TileState.IDLE -> Palette.SurfaceHigh
        TileState.CORRECT, TileState.WRONG -> Palette.Ink
        TileState.FADED -> Palette.SurfaceHigh
    }
    val ink: Color = when (state) {
        TileState.IDLE -> Palette.Bone
        TileState.CORRECT, TileState.WRONG -> Palette.Ink
        TileState.FADED -> Palette.Dim
    }
    val badgeFill = when (state) {
        TileState.CORRECT, TileState.WRONG -> Palette.Ink
        else -> Palette.SurfaceHigh
    }
    val badgeInk = when (state) {
        TileState.CORRECT -> Palette.Accent
        TileState.WRONG -> Palette.Danger
        TileState.FADED -> Palette.Dim
        else -> Palette.Bone
    }

    Box(
        Modifier
            .fillMaxWidth()
            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            .background(fill)
            .border(3.dp, borderColor)
            .then(if (enabled) Modifier.clickable { onClick() } else Modifier)
            .padding(horizontal = 10.dp, vertical = 10.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(24.dp)
                    .background(badgeFill),
                contentAlignment = Alignment.Center,
            ) {
                PixelText(letter, color = badgeInk, outline = null, glyphHeight = 10.dp)
            }
            Spacer(Modifier.width(11.dp))
            Text(
                text,
                color = ink,
                fontSize = 14.sp,
                lineHeight = 18.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (state == TileState.CORRECT || state == TileState.WRONG) {
                Spacer(Modifier.width(8.dp))
                PixelImage(
                    if (state == TileState.CORRECT) pixel(Px.checkmark) else pixel(Px.cross),
                    Modifier.size(17.dp),
                )
            }
        }
    }
}

@Composable
private fun McGameOver(
    lang: UiLanguage,
    str: Str,
    setTitle: String,
    score: Int,
    level: Int,
    hits: Int,
    bestStreak: Int,
    slad: SladRundy,
    set: WordSet,
    options: Options,
    today: Int,
    onPopraw: ((List<Entry>) -> Unit)?,
    onAgain: () -> Unit,
    onMenu: () -> Unit,
) {
    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 18.dp, vertical = 14.dp),
    ) {
        val wide = maxWidth > maxHeight && maxWidth >= 560.dp
        if (wide) {
            Row(
                Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(18.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(
                    Modifier.weight(1f).verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    PixelImage(pixel(Px.skull), Modifier.size(46.dp))
                    Spacer(Modifier.height(8.dp))
                    PixelText(str.gameOver, color = Palette.Danger, glyphHeight = 15.dp)
                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        PixelImage(pixel(Px.coin), Modifier.size(22.dp))
                        Spacer(Modifier.width(8.dp))
                        PixelText("$score", color = Palette.Gold, glyphHeight = 22.dp)
                    }
                    Spacer(Modifier.height(12.dp))
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .background(Palette.Surface)
                            .border(3.dp, Palette.Ink)
                            .padding(horizontal = 13.dp, vertical = 6.dp)
                    ) {
                        StatRow(label = t("Tryb", "Mode", lang), value = str.modeMultiple, icon = pixel(Px.mode_multiple))
                        StatRow(label = t("Zestaw", "Set", lang), value = setTitle, icon = pixel(Px.icon_star), stacked = true)
                        StatRow(label = str.level, value = "$level", icon = pixel(Px.icon_target))
                        StatRow(label = t("Poprawne odpowiedzi", "Correct answers", lang), value = "$hits", icon = pixel(Px.checkmark))
                        StatRow(label = str.bestStreakLabel, value = "$bestStreak", icon = pixel(Px.icon_trophy))
                    }
                    Spacer(Modifier.height(14.dp))
                    PrimaryButton(label = t("JESZCZE RAZ", "PLAY AGAIN", lang), modifier = Modifier.fillMaxWidth(), onClick = onAgain)
                    Spacer(Modifier.height(8.dp))
                    GhostButton(label = t("DO MENU", "TO MENU", lang), modifier = Modifier.fillMaxWidth(), onClick = onMenu)
                }
                Column(Modifier.weight(1.15f).verticalScroll(rememberScrollState())) {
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
                ) {
                    PixelImage(pixel(Px.skull), Modifier.size(50.dp))
                    Spacer(Modifier.height(10.dp))
                    PixelText(str.gameOver, color = Palette.Danger, glyphHeight = 17.dp)
                    Spacer(Modifier.height(14.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        PixelImage(pixel(Px.coin), Modifier.size(24.dp))
                        Spacer(Modifier.width(10.dp))
                        PixelText("$score", color = Palette.Gold, glyphHeight = 24.dp)
                    }
                    Spacer(Modifier.height(14.dp))
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .background(Palette.Surface)
                            .border(3.dp, Palette.Ink)
                            .padding(horizontal = 13.dp, vertical = 6.dp)
                    ) {
                        StatRow(label = t("Tryb", "Mode", lang), value = str.modeMultiple, icon = pixel(Px.mode_multiple))
                        StatRow(label = t("Zestaw", "Set", lang), value = setTitle, icon = pixel(Px.icon_star), stacked = true)
                        StatRow(label = str.level, value = "$level", icon = pixel(Px.icon_target))
                        StatRow(label = t("Poprawne odpowiedzi", "Correct answers", lang), value = "$hits", icon = pixel(Px.checkmark))
                        StatRow(label = str.bestStreakLabel, value = "$bestStreak", icon = pixel(Px.icon_trophy))
                    }
                    Spacer(Modifier.height(14.dp))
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
                    Modifier.fillMaxWidth().padding(top = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    PrimaryButton(label = t("JESZCZE RAZ", "PLAY AGAIN", lang), modifier = Modifier.weight(1f), onClick = onAgain)
                    GhostButton(label = t("DO MENU", "TO MENU", lang), modifier = Modifier.weight(1f), onClick = onMenu)
                }
            }
        }
    }
}
