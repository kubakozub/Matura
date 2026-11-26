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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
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
 * TRYB "NA CZAS" (TIME ATTACK).
 */
@Composable
fun TimeAttackScreen(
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

    var round by remember { mutableIntStateOf(0) }
    val slad = rememberSladRundy(round, progress, today, onAttempt)

    val seed = remember(round) { nanoTime().toInt() }

    val questions = remember(set.id, set.entries, options.direction, round, seed) {
        buildQuestions(set, options.direction, seed = seed, progress = slad.przed, today = today)
    }

    if (questions.isEmpty()) {
        EmptySetNotice(str = str, lang = lang, onExit = onExit)
        return
    }

    val totalTime = timeBudgetFor(options.speed)

    var qIndex by remember(round) { mutableIntStateOf(0) }
    var typed by remember(round) { mutableStateOf("") }
    var cursor by remember(round) { mutableIntStateOf(0) }
    var score by remember(round) { mutableIntStateOf(0) }
    var streak by remember(round) { mutableIntStateOf(0) }
    var bestStreak by remember(round) { mutableIntStateOf(0) }
    var correct by remember(round) { mutableIntStateOf(0) }
    var skipped by remember(round) { mutableIntStateOf(0) }
    var timeLeft by remember(round) { mutableFloatStateOf(totalTime) }
    var finished by remember(round) { mutableStateOf(false) }
    var reported by remember(round) { mutableStateOf(false) }

    var flashColor by remember(round) { mutableStateOf<Color?>(null) }
    var flashTtl by remember(round) { mutableFloatStateOf(0f) }
    var delta by remember(round) { mutableStateOf("") }
    var deltaColor by remember(round) { mutableStateOf(Palette.Accent) }
    var deltaTtl by remember(round) { mutableFloatStateOf(0f) }
    var hint by remember(round) { mutableStateOf("") }
    var hintTtl by remember(round) { mutableFloatStateOf(0f) }
    var wrongCount by remember(round) { mutableIntStateOf(0) }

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

    val question = questions[qIndex % questions.size]

    LaunchedEffect(round, finished, aktywna) {
        if (finished || !aktywna) return@LaunchedEffect
        var last = 0L
        while (true) {
            withFrameNanos { now ->
                if (last != 0L) {
                    val dt = ((now - last) / 1_000_000_000.0).toFloat().coerceIn(0f, 0.05f)
                    timeLeft -= dt
                    if (flashTtl > 0f) flashTtl = (flashTtl - dt).coerceAtLeast(0f)
                    if (deltaTtl > 0f) deltaTtl = (deltaTtl - dt).coerceAtLeast(0f)
                    if (hintTtl > 0f) hintTtl = (hintTtl - dt).coerceAtLeast(0f)
                    if (timeLeft <= 0f) {
                        timeLeft = 0f
                        finished = true
                    }
                }
                last = now
            }
        }
    }

    LaunchedEffect(round, finished) {
        if (finished && !reported) {
            reported = true
            onFinished(
                ScoreRecord(
                    playerName = playerName,
                    setTitle = set.title,
                    score = score,
                    level = 1 + correct / 10,
                    bestStreak = bestStreak,
                    kills = correct,
                    playedAt = currentTimeMillis(),
                    mode = GameMode.TIME_ATTACK,
                )
            )
        }
    }

    fun nextQuestion() {
        qIndex = (qIndex + 1) % questions.size
        typed = ""
        cursor = 0
        hint = ""
        hintTtl = 0f
        wrongCount = 0
    }

    fun adjustTime(seconds: Float, label: String, color: Color) {
        timeLeft = (timeLeft + seconds).coerceIn(0f, totalTime)
        delta = label
        deltaColor = color
        deltaTtl = 1.1f
    }

    fun zapiszProbe(q: TaQuestion, wynik: TaWynik) {
        probaWpisania(q.entryId, q.termToDef, wynik, currentTimeMillis())?.let(slad::zanotuj)
    }

    fun submit() {
        if (finished || typed.isBlank()) return
        if (Matching.isExactMatch(typed, question.answers)) {
            zapiszProbe(question, TaWynik.TRAFIONE)
            streak += 1
            if (streak > bestStreak) bestStreak = streak
            correct += 1
            score += POINTS_PER_HIT * multiplierFor(streak)
            flashColor = Palette.Accent
            flashTtl = 0.22f
            sfx.play(FlashKind.HIT, options.soundEnabled)
            if (questions.size > 1) {
                adjustTime(BONUS_HIT, "+${BONUS_HIT.toInt()}s", Palette.Accent)
            }
            nextQuestion()
        } else {
            zapiszProbe(question, TaWynik.POMYLKA)
            streak = 0
            flashColor = Palette.Danger
            flashTtl = 0.22f
            sfx.play(FlashKind.MISS, options.soundEnabled)
            adjustTime(PENALTY_MISS, "${PENALTY_MISS.toInt()}s", Palette.Danger)
            wrongCount += 1
            if (wrongCount >= 2) {
                hint = question.reveal
                hintTtl = 2.0f
            }
        }
    }

    fun skip() {
        if (finished) return
        zapiszProbe(question, TaWynik.POMINIETE)
        skipped += 1
        streak = 0
        flashColor = Palette.Gold
        flashTtl = 0.22f
        sfx.play(FlashKind.LIFE_LOST, options.soundEnabled)
        adjustTime(PENALTY_SKIP, "${PENALTY_SKIP.toInt()}s", Palette.Gold)
        val reveal = question.reveal
        nextQuestion()
        hint = reveal
        hintTtl = 2.0f
    }

    if (finished) {
        ResultScreen(
            lang = lang,
            str = str,
            score = score,
            correct = correct,
            skipped = skipped,
            bestStreak = bestStreak,
            level = 1 + correct / 10,
            slad = slad,
            set = set,
            options = options,
            today = today,
            onPopraw = onPopraw,
            onAgain = { round += 1 },
            onMenu = onExit,
        )
        return
    }

    val deltaVisible by remember { derivedStateOf { deltaTtl > 0f } }
    val hintVisible by remember { derivedStateOf { hintTtl > 0f } }
    val flashActive by remember { derivedStateOf { flashTtl > 0f } }

    @Composable
    fun InputSection(modifier: Modifier = Modifier) {
        Column(modifier, verticalArrangement = Arrangement.Bottom) {
            if (!options.systemKeyboard) {
                AnswerField(typed = typed, cursor = cursor)
            }

            SkipBar(lang = lang, onSkip = { skip() })

            if (options.systemKeyboard) {
                val fokus = remember { FocusRequester() }
                LaunchedEffect(Unit) { runCatching { fokus.requestFocus() } }
                BasicTextField(
                    value = TextFieldValue(typed, TextRange(typed.length)),
                    onValueChange = { nowa ->
                        val czyste = nowa.text
                            .filter {
                                it.isLetterOrDigit() || it == ' ' || it == '-' || it == '\'' || it == '\u2019'
                            }
                            .take(MAX_INPUT)
                        typed = czyste
                        cursor = czyste.length
                    },
                    singleLine = true,
                    textStyle = TextStyle(color = Palette.Ink, fontSize = 20.sp, textAlign = TextAlign.Center),
                    cursorBrush = androidx.compose.ui.graphics.SolidColor(Palette.Accent),
                    keyboardOptions = KeyboardOptions(
                        autoCorrectEnabled = false,
                        capitalization = KeyboardCapitalization.None,
                        imeAction = ImeAction.Done,
                    ),
                    keyboardActions = KeyboardActions(onDone = { submit() }),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                        .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                        .focusRequester(fokus),
                    decorationBox = { innerTextField ->
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp)
                                .background(Palette.Bone)
                                .border(3.dp, Palette.Ink)
                                .padding(horizontal = 12.dp, vertical = 10.dp),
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
                        if (typed.length < MAX_INPUT) {
                            val safe = cursor.coerceIn(0, typed.length)
                            typed = typed.substring(0, safe) + c + typed.substring(safe)
                            cursor = safe + 1
                            sfx.key(options.soundEnabled)
                        }
                    },
                    onBackspace = {
                        val safe = cursor.coerceIn(0, typed.length)
                        if (safe > 0) {
                            typed = typed.substring(0, safe - 1) + typed.substring(safe)
                            cursor = safe - 1
                        }
                    },
                    onEnter = { submit() },
                    onSpace = {
                        val safe = cursor.coerceIn(0, typed.length)
                        if (typed.length < MAX_INPUT && safe > 0 && typed.getOrNull(safe - 1) != ' ') {
                            typed = typed.substring(0, safe) + ' ' + typed.substring(safe)
                            cursor = safe + 1
                        }
                    },
                    onLeft = { cursor = (cursor - 1).coerceAtLeast(0) },
                    onRight = { cursor = (cursor + 1).coerceAtMost(typed.length) },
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
            Row(Modifier.fillMaxSize()) {
                Column(Modifier.weight(1f).fillMaxHeight()) {
                    TimeAttackHud(
                        timeLeftProvider = { timeLeft },
                        totalTime = totalTime,
                        score = score,
                        streak = streak,
                        delta = delta,
                        deltaColor = deltaColor,
                        deltaVisible = deltaVisible,
                        lang = lang,
                        backLabel = str.back,
                        onQuit = onExit,
                    )
                    Box(
                        Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        PromptPanel(
                            prompt = question.prompt,
                            hint = if (hintVisible) hint else null,
                            lang = lang,
                        )
                        val fc = flashColor
                        if (fc != null && flashActive) {
                            Canvas(Modifier.fillMaxSize()) {
                                val alpha = 0.22f * (flashTtl / 0.22f).coerceIn(0f, 1f)
                                if (alpha > 0f) drawRect(color = fc.copy(alpha = alpha))
                            }
                        }
                    }
                }
                InputSection(Modifier.weight(1f).fillMaxHeight())
            }
        } else {
            Column(Modifier.fillMaxSize()) {
                TimeAttackHud(
                    timeLeftProvider = { timeLeft },
                    totalTime = totalTime,
                    score = score,
                    streak = streak,
                    delta = delta,
                    deltaColor = deltaColor,
                    deltaVisible = deltaVisible,
                    lang = lang,
                    backLabel = str.back,
                    onQuit = onExit,
                )

                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    PromptPanel(
                        prompt = question.prompt,
                        hint = if (hintVisible) hint else null,
                        lang = lang,
                    )
                    val fc = flashColor
                    if (fc != null && flashActive) {
                        Canvas(Modifier.fillMaxSize()) {
                            val alpha = 0.22f * (flashTtl / 0.22f).coerceIn(0f, 1f)
                            if (alpha > 0f) drawRect(color = fc.copy(alpha = alpha))
                        }
                    }
                }

                InputSection(Modifier.fillMaxWidth())
            }
        }
    }
}

private const val POINTS_PER_HIT = 10
private const val BONUS_HIT = 2f
private const val PENALTY_MISS = -3f
private const val PENALTY_SKIP = -5f
private const val MAX_INPUT = 120

private fun timeBudgetFor(tempo: Speed): Float = when (tempo) {
    Speed.SLOW -> 120f
    Speed.NORMAL -> 90f
    Speed.FAST -> 60f
}

private fun multiplierFor(streak: Int): Int = when {
    streak >= 9 -> 5
    streak >= 6 -> 3
    streak >= 3 -> 2
    else -> 1
}

private fun badgeFor(multiplier: Int): Obraz? = when (multiplier) {
    5 -> Px.badge_x5
    3 -> Px.badge_x3
    2 -> Px.badge_x2
    else -> null
}

private fun t(pl: String, en: String, lang: UiLanguage) = if (lang == UiLanguage.PL) pl else en

private data class TaQuestion(
    val entryId: String,
    val termToDef: Boolean,
    val prompt: String,
    val answers: List<String>,
    val reveal: String,
)

internal enum class TaWynik { TRAFIONE, POMYLKA, POMINIETE }

internal fun probaWpisania(
    entryId: String,
    termToDef: Boolean,
    wynik: TaWynik,
    nowMs: Long,
): Attempt? {
    if (entryId.isBlank()) return null
    val outcome = when (wynik) {
        TaWynik.TRAFIONE -> Outcome.POPRAWNA
        TaWynik.POMYLKA -> Outcome.BLEDNA
        TaWynik.POMINIETE -> Outcome.POKAZANA
    }
    return Attempt(
        entryId = entryId,
        direction = if (termToDef) Direction.TERM_TO_DEF else Direction.DEF_TO_TERM,
        task = TaskKind.PRZYPOMNIENIE,
        outcome = outcome,
        id = "$entryId#$nowMs",
    )
}

private fun buildQuestions(
    set: WordSet,
    direction: Direction,
    seed: Int,
    progress: Map<String, WordProgress> = emptyMap(),
    today: Int = 0,
): List<TaQuestion> {
    val random = Random(seed)
    val out = ArrayList<TaQuestion>(set.entries.size)
    for (e in set.entries) {
        val termPrompt = e.term.trim()
        val defPrompt = e.definition.trim()
        val termToDef = TaQuestion(
            e.id,
            true,
            termPrompt,
            Matching.answersForPrompt(set.entries, termPrompt, true).toList(),
            defPrompt,
        )
        val defToTerm = TaQuestion(
            e.id,
            false,
            defPrompt,
            Matching.answersForPrompt(set.entries, defPrompt, false).toList(),
            termPrompt,
        )
        out += when (direction) {
            Direction.TERM_TO_DEF -> termToDef
            Direction.DEF_TO_TERM -> defToTerm
            Direction.RANDOM -> if (random.nextBoolean()) termToDef else defToTerm
        }
    }
    val valid = out.filter { it.prompt.isNotBlank() && it.answers.isNotEmpty() }.shuffled(random)
    if (progress.isEmpty()) return valid
    val (zalegle, reszta) = valid.partition { q ->
        q.entryId.isNotBlank() &&
            Srs.isDue(
                Srs.progressOf(
                    progress,
                    q.entryId,
                    if (q.termToDef) Direction.TERM_TO_DEF else Direction.DEF_TO_TERM,
                ),
                today,
            )
    }
    return zalegle + reszta
}

@Composable
private fun TimeAttackHud(
    timeLeftProvider: () -> Float,
    totalTime: Float,
    score: Int,
    streak: Int,
    delta: String,
    deltaColor: Color,
    deltaVisible: Boolean,
    lang: UiLanguage,
    backLabel: String,
    onQuit: () -> Unit,
) {
    val seconds by remember {
        derivedStateOf { ceil(timeLeftProvider()).toInt().coerceAtLeast(0) }
    }
    val halfTick by remember {
        derivedStateOf {
            val tl = timeLeftProvider()
            if (tl > 10f) -1 else (tl * 2f).toInt()
        }
    }
    val low = halfTick >= 0
    val blinkOn = !low || (halfTick % 2 == 0)
    val clockColor = when {
        low && blinkOn -> Palette.Danger
        low -> Palette.Gold
        else -> Palette.Bone
    }
    val multiplier = multiplierFor(streak)

    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .background(Palette.Surface)
            .border(3.dp, Palette.Ink)
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                    .background(Palette.Ink)
                    .border(2.dp, Palette.SurfaceHigh)
                    .semantics { contentDescription = backLabel }
                    .clickable { onQuit() }
                    .padding(horizontal = 7.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                PixelImage(pixel(Px.icon_back), Modifier.size(14.dp))
            }

            Spacer(Modifier.width(10.dp))

            PixelImage(pixel(Px.icon_clock), Modifier.size(20.dp))
            Spacer(Modifier.width(6.dp))
            PixelText("$seconds", color = clockColor, glyphHeight = 18.dp)
            Spacer(Modifier.width(3.dp))
            PixelText("s", color = Palette.Muted, glyphHeight = 9.dp)

            Spacer(Modifier.weight(1f))

            if (deltaVisible && delta.isNotEmpty()) {
                PixelText(delta, color = deltaColor, glyphHeight = 12.dp)
                Spacer(Modifier.width(8.dp))
            }
            PixelImage(pixel(Px.coin), Modifier.size(18.dp))
            Spacer(Modifier.width(5.dp))
            PixelText("$score", color = Palette.Gold, glyphHeight = 14.dp)
        }

        Spacer(Modifier.height(8.dp))

        Box(
            Modifier
                .fillMaxWidth()
                .height(10.dp)
                .background(Palette.Ink)
                .border(2.dp, Palette.SurfaceHigh)
                .padding(2.dp)
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val tl = timeLeftProvider()
                val f = if (totalTime <= 0f) 0f else (tl / totalTime).coerceIn(0f, 1f)
                if (f > 0f) {
                    drawRect(
                        color = if (tl <= 10f) Palette.Danger else Palette.Accent,
                        size = Size(size.width * f, size.height),
                    )
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            PixelImage(pixel(Px.icon_star), Modifier.size(15.dp))
            Spacer(Modifier.width(6.dp))
            PixelText(
                t("SERIA $streak", "STREAK $streak", lang),
                color = if (streak > 0) Palette.Cyan else Palette.Muted,
                glyphHeight = 9.dp,
            )
            Spacer(Modifier.weight(1f))
            val badge = badgeFor(multiplier)
            if (badge != null) {
                PixelImage(pixel(badge), Modifier.size(24.dp))
            } else {
                PixelText("x1", color = Palette.Muted, glyphHeight = 9.dp)
            }
        }
    }
}

@Composable
private fun PromptPanel(prompt: String, hint: String?, lang: UiLanguage) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val textWidth = maxWidth - 36.dp
        Column(
            Modifier
                .fillMaxWidth()
                .background(Palette.Surface)
                .border(3.dp, Palette.Ink)
                .padding(horizontal = 16.dp, vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            PixelText(
                t("PRZETŁUMACZ", "TRANSLATE", lang),
                color = Palette.Muted,
                glyphHeight = 8.dp,
            )
            Spacer(Modifier.height(12.dp))
            PixelText(
                prompt.uppercase(),
                color = Palette.Bone,
                glyphHeight = 17.dp,
                maxWidthDp = textWidth,
            )
            if (hint != null) {
                Spacer(Modifier.height(14.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PixelImage(pixel(Px.cross), Modifier.size(13.dp))
                    Spacer(Modifier.width(7.dp))
                    Text(
                        hint,
                        color = Palette.Danger,
                        fontSize = 13.sp,
                        lineHeight = 17.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun AnswerField(typed: String, cursor: Int) {
    BoxWithConstraints(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp)
    ) {
        val textWidth = maxWidth - 24.dp
        Box(
            Modifier
                .fillMaxWidth()
                .background(Palette.Bone)
                .border(3.dp, Palette.Ink)
                .padding(horizontal = 12.dp, vertical = 12.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            val safe = cursor.coerceIn(0, typed.length)
            val display = typed.substring(0, safe) + "_" + typed.substring(safe)
            PixelText(
                display,
                color = Palette.Ink,
                outline = null,
                glyphHeight = 16.dp,
                maxWidthDp = textWidth,
            )
        }
    }
}

@Composable
private fun SkipBar(lang: UiLanguage, onSkip: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
            PixelImage(pixel(Px.icon_target), Modifier.size(14.dp))
            Spacer(Modifier.width(7.dp))
            Text(
                t("ENTER = zatwierdź", "ENTER = submit", lang),
                color = Palette.Muted,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(10.dp))
        Box(
            Modifier
                .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                .background(Palette.Surface)
                .border(3.dp, Palette.SurfaceHigh)
                .clickable { onSkip() }
                .padding(horizontal = 14.dp, vertical = 9.dp),
            contentAlignment = Alignment.Center,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                PixelText(t("POMIŃ", "SKIP", lang), color = Palette.Bone, glyphHeight = 10.dp)
                Spacer(Modifier.width(8.dp))
                PixelText("-5s", color = Palette.Danger, glyphHeight = 9.dp)
            }
        }
    }
}

@Composable
private fun ResultScreen(
    lang: UiLanguage,
    str: Str,
    score: Int,
    correct: Int,
    skipped: Int,
    bestStreak: Int,
    level: Int,
    slad: SladRundy,
    set: WordSet,
    options: Options,
    today: Int,
    onPopraw: ((List<Entry>) -> Unit)?,
    onAgain: () -> Unit,
    onMenu: () -> Unit,
) {
    val medal: ImageBitmap? = when {
        correct >= 25 -> pixel(Px.medal_gold)
        correct >= 15 -> pixel(Px.medal_silver)
        correct >= 8 -> pixel(Px.medal_bronze)
        else -> null
    }

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .background(Palette.Background)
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
                    PixelImage(medal ?: pixel(Px.icon_clock), Modifier.size(46.dp))
                    Spacer(Modifier.height(10.dp))
                    PixelText(
                        t("KONIEC CZASU", "TIME'S UP", lang),
                        color = Palette.Danger,
                        glyphHeight = 15.dp,
                        maxWidthDp = 280.dp,
                    )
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
                            .border(3.dp, Palette.Ink)
                            .padding(horizontal = 13.dp, vertical = 6.dp)
                    ) {
                        StatRow(label = t("Poprawne odpowiedzi", "Correct answers", lang), value = "$correct", icon = pixel(Px.checkmark))
                        StatRow(label = t("Pominięte", "Skipped", lang), value = "$skipped", icon = pixel(Px.cross))
                        StatRow(label = str.bestStreakLabel, value = "$bestStreak", icon = pixel(Px.icon_star))
                        StatRow(label = str.level, value = "$level", icon = pixel(Px.icon_trophy))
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
                    PixelImage(medal ?: pixel(Px.icon_clock), Modifier.size(50.dp))
                    Spacer(Modifier.height(12.dp))
                    PixelText(
                        t("KONIEC CZASU", "TIME'S UP", lang),
                        color = Palette.Danger,
                        glyphHeight = 17.dp,
                        maxWidthDp = 300.dp,
                    )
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
                            .border(3.dp, Palette.Ink)
                            .padding(horizontal = 14.dp, vertical = 6.dp)
                    ) {
                        StatRow(label = t("Poprawne odpowiedzi", "Correct answers", lang), value = "$correct", icon = pixel(Px.checkmark))
                        StatRow(label = t("Pominięte", "Skipped", lang), value = "$skipped", icon = pixel(Px.cross))
                        StatRow(label = str.bestStreakLabel, value = "$bestStreak", icon = pixel(Px.icon_star))
                        StatRow(label = str.level, value = "$level", icon = pixel(Px.icon_trophy))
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
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PrimaryButton(t("JESZCZE RAZ", "PLAY AGAIN", lang), Modifier.weight(1f), onClick = onAgain)
                    GhostButton(t("DO MENU", "TO MENU", lang), Modifier.weight(1f), onClick = onMenu)
                }
            }
        }
    }
}

@Composable
private fun EmptySetNotice(str: Str, lang: UiLanguage, onExit: () -> Unit) {
    ScreenScaffold(
        title = t("NA CZAS", "TIME ATTACK", lang),
        onBack = onExit,
        backLabel = str.back,
    ) {
        Column(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                PixelImage(pixel(Px.lock), Modifier.size(22.dp))
                Spacer(Modifier.width(10.dp))
                PixelText(
                    t("BRAK HASEŁ", "NO ENTRIES", lang),
                    color = Palette.Danger,
                    glyphHeight = 12.dp,
                )
            }
            Spacer(Modifier.height(12.dp))
            InfoCard(
                t(
                    "Ten zestaw nie ma ani jednego kompletnego hasła. Dodaj przynajmniej jeden " +
                        "wiersz z hasłem i tłumaczeniem, a potem wróć tu na wyścig z czasem.",
                    "This set has no complete entry. Add at least one row with a term and its " +
                        "translation, then come back and race the clock.",
                    lang,
                )
            )
            Spacer(Modifier.height(18.dp))
            PrimaryButton(t("DO MENU", "TO MENU", lang), onClick = onExit)
        }
    }
}
