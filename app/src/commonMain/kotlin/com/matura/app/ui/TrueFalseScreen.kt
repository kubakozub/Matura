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
import androidx.compose.ui.graphics.ImageBitmap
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
import kotlin.random.Random

/**
 * TRYB "PRAWDA / FAŁSZ".
 *
 * Ekran pokazuje hasło i JEDNĄ propozycję tłumaczenia. Gracz rozstrzyga, czy propozycja
 * pasuje. Mniej więcej połowa pytań jest prawdziwa, reszta ma tłumaczenie podmienione
 * z innego hasła w zbiorze — przy czym podmianka nigdy nie może być *także* poprawna.
 */

private fun t(pl: String, en: String, lang: UiLanguage) = if (lang == UiLanguage.PL) pl else en

private data class TfQuestion(
    val entryId: String,
    val termToDef: Boolean,
    val prompt: String,
    val shown: String,
    val correct: String,
    val isTrue: Boolean,
)

private enum class TfPhase { ASK, FEEDBACK, OVER }

internal enum class TfOutcome { RIGHT, WRONG, TIMEOUT }

internal fun probaPrawdaFalsz(
    entryId: String,
    termToDef: Boolean,
    wynik: TfOutcome,
    nowMs: Long,
): Attempt? {
    if (entryId.isBlank()) return null
    val outcome = when (wynik) {
        TfOutcome.RIGHT -> Outcome.POPRAWNA
        TfOutcome.WRONG -> Outcome.BLEDNA
        TfOutcome.TIMEOUT -> Outcome.POKAZANA
    }
    return Attempt(
        entryId = entryId,
        direction = if (termToDef) Direction.TERM_TO_DEF else Direction.DEF_TO_TERM,
        task = TaskKind.ROZPOZNANIE,
        outcome = outcome,
        id = "$entryId#$nowMs",
    )
}

private fun answerTime(tempo: Speed): Float = when (tempo) {
    Speed.SLOW -> 8f
    Speed.NORMAL -> 6f
    Speed.FAST -> 4f
}

private fun multiplierFor(streak: Int): Int = when {
    streak >= 9 -> 5
    streak >= 6 -> 3
    streak >= 3 -> 2
    else -> 1
}

private fun levelFor(correctCount: Int): Int = correctCount / 10 + 1

private fun buildQuestion(
    entries: List<Entry>,
    direction: Direction,
    rnd: Random,
    avoidPrompt: String?,
    progress: Map<String, WordProgress> = emptyMap(),
    today: Int = 0,
): TfQuestion? {
    if (entries.size < 2) return null

    val termToDef = when (direction) {
        Direction.TERM_TO_DEF -> true
        Direction.DEF_TO_TERM -> false
        Direction.RANDOM -> rnd.nextBoolean()
    }
    val dir = if (termToDef) Direction.TERM_TO_DEF else Direction.DEF_TO_TERM

    // Gdy podano historie SRS, preferujemy hasla zalegle (~75% szans, jesli takie sa).
    val dueIndices = if (progress.isNotEmpty()) {
        entries.indices.filter { i ->
            val e = entries[i]
            e.id.isNotBlank() && Srs.isDue(Srs.progressOf(progress, e.id, dir), today)
        }
    } else emptyList()

    val poolIndices = if (dueIndices.isNotEmpty() && rnd.nextInt(4) != 0) dueIndices else entries.indices.toList()

    var idx = poolIndices[rnd.nextInt(poolIndices.size)]
    if (avoidPrompt != null) {
        var tries = 0
        while (tries < 6) {
            val e = entries[idx]
            val p = (if (termToDef) e.term else e.definition).trim()
            if (p != avoidPrompt) break
            idx = poolIndices[rnd.nextInt(poolIndices.size)]
            tries++
        }
    }
    val entry = entries[idx]

    val prompt = (if (termToDef) entry.term else entry.definition).trim()
    val correct = (if (termToDef) entry.definition else entry.term).trim()
    if (prompt.isEmpty() || correct.isEmpty()) return null

    if (rnd.nextBoolean()) {
        return TfQuestion(entry.id, termToDef, prompt, correct, correct, isTrue = true)
    }

    val correctAnswers = Matching.answersForPrompt(entries, prompt, termToDef)
    val promptKey = Matching.normalize(prompt)
    for (j in entries.indices.shuffled(rnd)) {
        if (j == idx) continue
        val candPrompt = (if (termToDef) entries[j].term else entries[j].definition).trim()
        if (Matching.normalize(candPrompt) == promptKey) continue
        val cand = (if (termToDef) entries[j].definition else entries[j].term).trim()
        if (cand.isEmpty()) continue
        val candAnswers = Matching.acceptedAnswers(cand)
        if (candAnswers.isEmpty()) continue
        if (candAnswers.any { it in correctAnswers }) continue
        return TfQuestion(entry.id, termToDef, prompt, cand, correct, isTrue = false)
    }

    return TfQuestion(entry.id, termToDef, prompt, correct, correct, isTrue = true)
}

private fun hasFalseCandidate(entries: List<Entry>, entry: Entry, termToDef: Boolean): Boolean {
    val prompt = (if (termToDef) entry.term else entry.definition).trim()
    val correct = (if (termToDef) entry.definition else entry.term).trim()
    if (prompt.isEmpty() || correct.isEmpty()) return false
    val correctAnswers = Matching.answersForPrompt(entries, prompt, termToDef)
    val promptKey = Matching.normalize(prompt)
    for (other in entries) {
        if (other === entry) continue
        val candPrompt = (if (termToDef) other.term else other.definition).trim()
        if (Matching.normalize(candPrompt) == promptKey) continue
        val cand = (if (termToDef) other.definition else other.term).trim()
        if (cand.isEmpty()) continue
        val candAnswers = Matching.acceptedAnswers(cand)
        if (candAnswers.isEmpty()) continue
        if (candAnswers.none { it in correctAnswers }) return true
    }
    return false
}

@Composable
fun TrueFalseScreen(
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
    val lang = options.uiLanguage

    BackHandler { onExit() }

    val usable = remember(set.id, set.entries, options.direction) {
        val complete = set.entries.filter {
            Matching.normalize(it.term).isNotEmpty() && Matching.normalize(it.definition).isNotEmpty()
        }

        fun playable(pool: List<Entry>, entry: Entry): Boolean = when (options.direction) {
            Direction.TERM_TO_DEF -> hasFalseCandidate(pool, entry, termToDef = true)
            Direction.DEF_TO_TERM -> hasFalseCandidate(pool, entry, termToDef = false)
            Direction.RANDOM ->
                hasFalseCandidate(pool, entry, termToDef = true) &&
                    hasFalseCandidate(pool, entry, termToDef = false)
        }

        var current = complete
        while (true) {
            val next = current.filter { playable(current, it) }
            if (next.size == current.size) break
            current = next
        }
        current
    }

    if (usable.size < 2) {
        NotEnoughEntries(str, lang, onExit)
        return
    }

    var restarts by remember { mutableIntStateOf(0) }
    val slad = rememberSladRundy(restarts, progress, today, onAttempt)

    val maxLives = options.lives.coerceIn(1, 9)
    val limit = answerTime(options.speed)

    val rnd = remember(restarts) { Random(nanoTime()) }
    var score by remember(restarts) { mutableIntStateOf(0) }
    var lives by remember(restarts) { mutableIntStateOf(maxLives) }
    var streak by remember(restarts) { mutableIntStateOf(0) }
    var bestStreak by remember(restarts) { mutableIntStateOf(0) }
    var correctCount by remember(restarts) { mutableIntStateOf(0) }
    var qIndex by remember(restarts) { mutableIntStateOf(0) }
    var phase by remember(restarts) { mutableStateOf(TfPhase.ASK) }
    var outcome by remember(restarts) { mutableStateOf(TfOutcome.RIGHT) }
    var gained by remember(restarts) { mutableIntStateOf(0) }
    var leveledUp by remember(restarts) { mutableStateOf(false) }
    var timeLeft by remember(restarts) { mutableFloatStateOf(limit) }
    var reported by remember(restarts) { mutableStateOf(false) }
    var question by remember(restarts) {
        mutableStateOf(buildQuestion(usable, options.direction, rnd, null, progress, today))
    }

    // Wstrzymanie zegara przy zejsciu aplikacji w tlo (ON_PAUSE / ON_STOP).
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

    val level = levelFor(correctCount)

    fun settle(result: TfOutcome) {
        if (phase != TfPhase.ASK) return
        outcome = result
        question?.let { q ->
            probaPrawdaFalsz(q.entryId, q.termToDef, result, currentTimeMillis())
                ?.let(slad::zanotuj)
        }
        if (result == TfOutcome.RIGHT) {
            val before = levelFor(correctCount)
            streak += 1
            if (streak > bestStreak) bestStreak = streak
            correctCount += 1
            gained = 10 * multiplierFor(streak)
            score += gained
            leveledUp = levelFor(correctCount) > before
            sfx.play(if (leveledUp) FlashKind.CRATE else FlashKind.HIT, options.soundEnabled)
        } else {
            streak = 0
            gained = 0
            leveledUp = false
            lives -= 1
            sfx.play(FlashKind.LIFE_LOST, options.soundEnabled)
        }
        phase = TfPhase.FEEDBACK
    }

    fun advance() {
        if (lives <= 0) {
            phase = TfPhase.OVER
            return
        }
        val next = buildQuestion(usable, options.direction, rnd, question?.prompt, slad.po, today)
        if (next == null) {
            phase = TfPhase.OVER
            return
        }
        question = next
        qIndex += 1
        timeLeft = limit
        phase = TfPhase.ASK
    }

    LaunchedEffect(restarts, qIndex, phase, aktywna) {
        if (phase != TfPhase.ASK || !aktywna) return@LaunchedEffect
        var last = 0L
        while (true) {
            withFrameNanos { now ->
                if (last != 0L) {
                    val dt = ((now - last) / 1_000_000_000.0).toFloat().coerceIn(0f, 0.05f)
                    timeLeft = (timeLeft - dt).coerceAtLeast(0f)
                }
                last = now
            }
            if (timeLeft <= 0f) {
                settle(TfOutcome.TIMEOUT)
                break
            }
        }
    }

    LaunchedEffect(restarts, qIndex, phase, aktywna) {
        if (phase != TfPhase.FEEDBACK || !aktywna) return@LaunchedEffect
        val hold = if (outcome == TfOutcome.RIGHT) 0.75f else 1.35f
        var last = 0L
        var elapsed = 0f
        while (elapsed < hold) {
            withFrameNanos { now ->
                if (last != 0L) {
                    elapsed += ((now - last) / 1_000_000_000.0).toFloat().coerceIn(0f, 0.05f)
                }
                last = now
            }
        }
        advance()
    }

    LaunchedEffect(restarts, phase) {
        if (phase == TfPhase.OVER && !reported) {
            reported = true
            onFinished(
                ScoreRecord(
                    playerName = playerName,
                    setTitle = set.title,
                    score = score,
                    level = level,
                    bestStreak = bestStreak,
                    kills = correctCount,
                    playedAt = currentTimeMillis(),
                    mode = GameMode.TRUE_FALSE,
                )
            )
        }
    }

    ScreenScaffold(
        title = t("PRAWDA / FAŁSZ", "TRUE / FALSE", lang),
        onBack = onExit,
        backLabel = str.back,
    ) {
        if (phase == TfPhase.OVER) {
            TfGameOver(
                score = score,
                level = level,
                correctCount = correctCount,
                bestStreak = bestStreak,
                lang = lang,
                str = str,
                slad = slad,
                set = set,
                options = options,
                today = today,
                onPopraw = onPopraw,
                onAgain = { restarts += 1 },
                onMenu = onExit,
            )
            return@ScreenScaffold
        }

        val q = question ?: return@ScreenScaffold

        BoxWithConstraints(Modifier.fillMaxSize()) {
            val compactLandscape = maxWidth > maxHeight && maxHeight < 480.dp
            if (compactLandscape) {
                Row(
                    Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(Modifier.weight(1.2f).fillMaxHeight().padding(bottom = 10.dp)) {
                        QuestionPanel(q = q, phase = phase, outcome = outcome, gained = gained, leveledUp = leveledUp, lang = lang)
                    }
                    Column(
                        Modifier.weight(1f).fillMaxHeight().padding(bottom = 10.dp),
                        verticalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column {
                            TfHud(lives = lives, maxLives = maxLives, score = score, level = level, streak = streak, lang = lang)
                            Spacer(Modifier.height(8.dp))
                            TimeBar(fractionProvider = { if (limit <= 0f) 0f else timeLeft / limit })
                        }
                        Row(Modifier.fillMaxWidth()) {
                            AnswerButton(
                                label = t("PRAWDA", "TRUE", lang),
                                icon = pixel(Px.checkmark),
                                face = Palette.Accent,
                                shadow = Palette.AccentDim,
                                enabled = phase == TfPhase.ASK,
                                modifier = Modifier.weight(1f),
                                onClick = { settle(if (q.isTrue) TfOutcome.RIGHT else TfOutcome.WRONG) },
                            )
                            Spacer(Modifier.width(10.dp))
                            AnswerButton(
                                label = t("FAŁSZ", "FALSE", lang),
                                icon = pixel(Px.cross),
                                face = Palette.Danger,
                                shadow = Palette.Ink,
                                enabled = phase == TfPhase.ASK,
                                modifier = Modifier.weight(1f),
                                onClick = { settle(if (q.isTrue) TfOutcome.WRONG else TfOutcome.RIGHT) },
                            )
                        }
                    }
                }
            } else {
                Column(Modifier.fillMaxSize()) {
                    TfHud(
                        lives = lives,
                        maxLives = maxLives,
                        score = score,
                        level = level,
                        streak = streak,
                        lang = lang,
                    )
                    Spacer(Modifier.height(10.dp))

                    TimeBar(fractionProvider = { if (limit <= 0f) 0f else timeLeft / limit })
                    Spacer(Modifier.height(12.dp))

                    Box(Modifier.weight(1f)) {
                        QuestionPanel(q = q, phase = phase, outcome = outcome, gained = gained, leveledUp = leveledUp, lang = lang)
                    }

                    Spacer(Modifier.height(12.dp))
                    Row(Modifier.fillMaxWidth()) {
                        AnswerButton(
                            label = t("PRAWDA", "TRUE", lang),
                            icon = pixel(Px.checkmark),
                            face = Palette.Accent,
                            shadow = Palette.AccentDim,
                            enabled = phase == TfPhase.ASK,
                            modifier = Modifier.weight(1f),
                            onClick = { settle(if (q.isTrue) TfOutcome.RIGHT else TfOutcome.WRONG) },
                        )
                        Spacer(Modifier.width(10.dp))
                        AnswerButton(
                            label = t("FAŁSZ", "FALSE", lang),
                            icon = pixel(Px.cross),
                            face = Palette.Danger,
                            shadow = Palette.Ink,
                            enabled = phase == TfPhase.ASK,
                            modifier = Modifier.weight(1f),
                            onClick = { settle(if (q.isTrue) TfOutcome.WRONG else TfOutcome.RIGHT) },
                        )
                    }
                    Spacer(Modifier.height(16.dp))
                }
            }
        }
    }
}

@Composable
private fun TfHud(
    lives: Int,
    maxLives: Int,
    score: Int,
    level: Int,
    streak: Int,
    lang: UiLanguage,
) {
    val heart = pixel(Px.heart)
    val heartEmpty = pixel(Px.heart_empty)
    val multiplier = multiplierFor(streak)

    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        if (maxLives <= 6) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                for (i in 0 until maxLives) {
                    PixelImage(if (i < lives) heart else heartEmpty, Modifier.size(17.dp))
                    Spacer(Modifier.width(3.dp))
                }
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                PixelImage(heart, Modifier.size(17.dp))
                Spacer(Modifier.width(6.dp))
                PixelText("$lives/$maxLives", color = Palette.Bone, glyphHeight = 9.dp)
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            PixelImage(pixel(Px.coin), Modifier.size(17.dp))
            Spacer(Modifier.width(6.dp))
            PixelText("$score", color = Palette.Gold, glyphHeight = 13.dp)
        }
    }

    Spacer(Modifier.height(8.dp))

    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Pill("LVL $level", Palette.Cyan)
        Row(verticalAlignment = Alignment.CenterVertically) {
            val badge: ImageBitmap? = when (multiplier) {
                5 -> pixel(Px.badge_x5)
                3 -> pixel(Px.badge_x3)
                2 -> pixel(Px.badge_x2)
                else -> null
            }
            if (badge != null) {
                PixelImage(badge, Modifier.size(22.dp))
                Spacer(Modifier.width(7.dp))
            }
            PixelText(
                "${t("SERIA", "STREAK", lang)} $streak",
                color = if (streak >= 3) Palette.Accent else Palette.Muted,
                glyphHeight = 9.dp,
            )
        }
    }
}

@Composable
private fun TimeBar(fractionProvider: () -> Float) {
    Box(
        Modifier
            .fillMaxWidth()
            .height(15.dp)
            .background(Palette.Ink)
            .border(2.dp, Palette.SurfaceHigh)
            .padding(3.dp)
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val f = fractionProvider().coerceIn(0f, 1f)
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
}

@Composable
private fun QuestionPanel(
    q: TfQuestion,
    phase: TfPhase,
    outcome: TfOutcome,
    gained: Int,
    leveledUp: Boolean,
    lang: UiLanguage,
) {
    Box(
        Modifier
            .fillMaxSize()
            .background(Palette.Surface)
            .border(3.dp, Palette.Ink)
            .padding(14.dp)
    ) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val inner = maxWidth
            Column(
                Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                PixelText(
                    t("CZY TO ZNACZY?", "DOES IT MEAN?", lang),
                    color = Palette.Muted,
                    glyphHeight = 8.dp,
                    maxWidthDp = inner,
                )
                Spacer(Modifier.height(14.dp))

                PixelText(
                    q.prompt,
                    color = Palette.Bone,
                    glyphHeight = glyphFor(q.prompt, big = true),
                    maxWidthDp = inner,
                )

                Spacer(Modifier.height(12.dp))
                Box(
                    Modifier
                        .width(70.dp)
                        .height(2.dp)
                        .background(Palette.SurfaceHigh)
                )
                Spacer(Modifier.height(12.dp))

                PixelText(
                    q.shown,
                    color = Palette.Accent,
                    glyphHeight = glyphFor(q.shown, big = false),
                    maxWidthDp = inner,
                )
            }

            if (phase == TfPhase.FEEDBACK) {
                Feedback(q = q, outcome = outcome, gained = gained, leveledUp = leveledUp, lang = lang, inner = inner)
            }
        }
    }
}

private fun glyphFor(text: String, big: Boolean): Dp = when {
    text.length <= 12 -> if (big) 24.dp else 19.dp
    text.length <= 24 -> if (big) 18.dp else 15.dp
    text.length <= 44 -> if (big) 14.dp else 12.dp
    else -> if (big) 11.dp else 10.dp
}

@Composable
private fun Feedback(
    q: TfQuestion,
    outcome: TfOutcome,
    gained: Int,
    leveledUp: Boolean,
    lang: UiLanguage,
    inner: Dp,
) {
    val right = outcome == TfOutcome.RIGHT
    Box(
        Modifier
            .fillMaxSize()
            .background(Palette.Surface.copy(alpha = 0.94f)),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            PixelImage(
                pixel(if (right) Px.checkmark else Px.cross),
                Modifier.size(52.dp),
            )
            Spacer(Modifier.height(12.dp))
            PixelText(
                when (outcome) {
                    TfOutcome.RIGHT -> t("DOBRZE!", "CORRECT!", lang)
                    TfOutcome.WRONG -> t("ŹLE!", "WRONG!", lang)
                    TfOutcome.TIMEOUT -> t("ZA WOLNO!", "TOO SLOW!", lang)
                },
                color = if (right) Palette.Accent else Palette.Danger,
                glyphHeight = 17.dp,
                maxWidthDp = inner,
            )
            if (right && gained > 0) {
                Spacer(Modifier.height(9.dp))
                PixelText("+$gained", color = Palette.Gold, glyphHeight = 13.dp)
            }
            if (!right) {
                Spacer(Modifier.height(10.dp))
                Text(
                    "${t("Poprawna odpowiedź", "Correct answer", lang)}: ${q.correct}",
                    color = Palette.Muted,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    textAlign = TextAlign.Center,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.width(inner),
                )
            }
            if (leveledUp) {
                Spacer(Modifier.height(12.dp))
                PixelImage(pixel(Px.banner_levelup), Modifier.width(inner.coerceAtMost(190.dp)))
            }
        }
    }
}

@Composable
private fun AnswerButton(
    label: String,
    icon: ImageBitmap,
    face: Color,
    shadow: Color,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Box(
        modifier
            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            .background(shadow)
            .padding(bottom = 4.dp)
            .background(if (enabled) face else Palette.Dim)
            .border(3.dp, Palette.Ink)
            .then(if (enabled) Modifier.clickable { onClick() } else Modifier)
            .padding(horizontal = 8.dp, vertical = 13.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            PixelImage(icon, Modifier.size(22.dp), alpha = if (enabled) 1f else 0.5f)
            Spacer(Modifier.height(7.dp))
            PixelText(label, color = Palette.Ink, outline = null, glyphHeight = 11.dp)
        }
    }
}

@Composable
private fun TfGameOver(
    score: Int,
    level: Int,
    correctCount: Int,
    bestStreak: Int,
    lang: UiLanguage,
    str: Str,
    slad: SladRundy,
    set: WordSet,
    options: Options,
    today: Int,
    onPopraw: ((List<Entry>) -> Unit)?,
    onAgain: () -> Unit,
    onMenu: () -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth > maxHeight && maxWidth >= 560.dp
        if (wide) {
            Row(
                Modifier.fillMaxSize().padding(bottom = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(
                    Modifier.weight(1f).verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    PixelImage(pixel(Px.skull), Modifier.size(46.dp))
                    Spacer(Modifier.height(8.dp))
                    PixelText(t("KONIEC GRY", "GAME OVER", lang), color = Palette.Danger, glyphHeight = 15.dp)
                    Spacer(Modifier.height(12.dp))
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
                            .border(2.dp, Palette.Ink)
                            .padding(horizontal = 12.dp, vertical = 4.dp)
                    ) {
                        StatRow(t("Poziom", "Level", lang), "$level", icon = pixel(Px.icon_star))
                        StatRow(t("Poprawne odpowiedzi", "Correct answers", lang), "$correctCount", icon = pixel(Px.icon_target))
                        StatRow(t("Najdłuższa seria", "Best streak", lang), "$bestStreak", icon = pixel(Px.icon_trophy))
                    }
                    Spacer(Modifier.height(14.dp))
                    PrimaryButton(t("JESZCZE RAZ", "PLAY AGAIN", lang), Modifier.fillMaxWidth(), onClick = onAgain)
                    Spacer(Modifier.height(8.dp))
                    GhostButton(t("DO MENU", "TO MENU", lang), Modifier.fillMaxWidth(), onClick = onMenu)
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
                Modifier.fillMaxSize().padding(bottom = 12.dp),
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
                    Spacer(Modifier.height(6.dp))
                    PixelImage(pixel(Px.skull), Modifier.size(50.dp))
                    Spacer(Modifier.height(10.dp))
                    PixelText(t("KONIEC GRY", "GAME OVER", lang), color = Palette.Danger, glyphHeight = 17.dp)
                    Spacer(Modifier.height(14.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        PixelImage(pixel(Px.coin), Modifier.size(24.dp))
                        Spacer(Modifier.width(9.dp))
                        PixelText("$score", color = Palette.Gold, glyphHeight = 24.dp)
                    }
                    Spacer(Modifier.height(14.dp))

                    Column(
                        Modifier
                            .fillMaxWidth()
                            .background(Palette.Surface)
                            .border(2.dp, Palette.Ink)
                            .padding(horizontal = 14.dp, vertical = 6.dp)
                    ) {
                        StatRow(t("Poziom", "Level", lang), "$level", icon = pixel(Px.icon_star))
                        StatRow(t("Poprawne odpowiedzi", "Correct answers", lang), "$correctCount", icon = pixel(Px.icon_target))
                        StatRow(t("Najdłuższa seria", "Best streak", lang), "$bestStreak", icon = pixel(Px.icon_trophy))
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
                    PrimaryButton(t("JESZCZE RAZ", "PLAY AGAIN", lang), Modifier.weight(1f), onClick = onAgain)
                    GhostButton(t("DO MENU", "TO MENU", lang), Modifier.weight(1f), onClick = onMenu)
                }
            }
        }
    }
}

@Composable
private fun NotEnoughEntries(str: Str, lang: UiLanguage, onExit: () -> Unit) {
    ScreenScaffold(
        title = t("PRAWDA / FAŁSZ", "TRUE / FALSE", lang),
        onBack = onExit,
        backLabel = str.back,
    ) {
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.height(40.dp))
            PixelImage(pixel(Px.lock), Modifier.size(44.dp))
            Spacer(Modifier.height(16.dp))
            PixelText(t("ZA MAŁO HASEŁ", "NOT ENOUGH ENTRIES", lang), color = Palette.Gold, glyphHeight = 13.dp)
            Spacer(Modifier.height(14.dp))
            InfoCard(
                t(
                    "Ten tryb podmienia tłumaczenia między hasłami, więc potrzebuje co najmniej dwóch " +
                        "wypełnionych wierszy. Uzupełnij zestaw w ZESTAWACH i wróć.",
                    "This mode swaps translations between entries, so it needs at least two complete rows. " +
                        "Fill the set in under SETS and come back.",
                    lang,
                )
            )
            Spacer(Modifier.height(20.dp))
            PrimaryButton(t("DO MENU", "TO MENU", lang), Modifier.fillMaxWidth(), onClick = onExit)
        }
    }
}
