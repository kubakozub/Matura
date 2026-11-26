package com.matura.app.ui

import com.matura.app.platform.currentTimeMillis

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.matura.app.platform.BuildInfo as BuildConfig
import com.matura.app.model.Achievement
import com.matura.app.model.Direction
import com.matura.app.model.Entry
import com.matura.app.model.Options
import com.matura.app.model.Profile
import com.matura.app.model.SaveData
import com.matura.app.model.GameMode
import com.matura.app.model.Speed
import com.matura.app.model.Texture
import com.matura.app.model.UiLanguage
import com.matura.app.data.BuiltInSets
import com.matura.app.model.WordSet

// ---- shared input ----------------------------------------------------------

@Composable
fun FieldInput(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String = "",
    modifier: Modifier = Modifier,
    fontSize: Int = 14,
    opis: String? = null,
) {
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = true,
        textStyle = TextStyle(color = Palette.Bone, fontSize = fontSize.sp),
        cursorBrush = SolidColor(Palette.Accent),
        modifier = modifier
            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            .then(if (opis != null) Modifier.semantics { contentDescription = opis } else Modifier),
        decorationBox = { innerTextField ->
            Box(
                Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .background(Palette.Ink)
                    .border(2.dp, Palette.SurfaceHigh)
                    .padding(horizontal = 10.dp, vertical = 10.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (value.isEmpty() && placeholder.isNotEmpty()) {
                    Text(placeholder, color = Palette.Muted, fontSize = fontSize.sp)
                }
                innerTextField()
            }
        },
    )
}

// ---- start -----------------------------------------------------------------

@Composable
fun StartScreen(str: Str, profile: Profile, onPlayAnonymously: (String) -> Unit) {
    var name by remember { mutableStateOf(profile.name) }
    Column(
        Modifier
            .fillMaxSize()
            .background(Palette.Background)
            .verticalScroll(rememberScrollState())
            .padding(22.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        PixelImage(pixel(Px.logo_matura), Modifier.fillMaxWidth(0.85f).height(78.dp))
        Spacer(Modifier.height(8.dp))
        PixelText(str.appTagline, color = Palette.Muted, glyphHeight = 9.dp)
        Spacer(Modifier.height(38.dp))

        Column(Modifier.fillMaxWidth()) {
            Text(str.yourName, color = Palette.Muted, fontSize = 12.sp)
            Spacer(Modifier.height(6.dp))
            FieldInput(
                name,
                { name = it },
                placeholder = str.defaultPlayerName,
                modifier = Modifier.fillMaxWidth(),
                opis = str.yourName,
            )
        }
        Spacer(Modifier.height(20.dp))

        PrimaryButton(str.playAnonymously, modifier = Modifier.fillMaxWidth()) {
            onPlayAnonymously(name.ifBlank { str.defaultPlayerName })
        }
        Spacer(Modifier.height(16.dp))
        InfoCard(str.offlineNote)
    }
}

// ---- menu ------------------------------------------------------------------

@Composable
fun MenuScreen(
    str: Str,
    profile: Profile,
    onDaily: () -> Unit,
    onHardWords: () -> Unit,
    onPlay: () -> Unit,
    onSets: () -> Unit,
    onOptions: () -> Unit,
    onAchievements: () -> Unit,
    onScores: () -> Unit,
    /** null = brak przycisku WYJDZ (iOS). */
    onExit: (() -> Unit)?,
) {
    // Menu bylo JEDYNYM ekranem listowym bez przewijania. Szesc przyciskow miescilo sie
    // na typowym telefonie, ale osiem przy powiekszonej czcionce systemowej albo na niskim
    // ekranie zostaje po prostu UCIETE — bez paska, bez sygnalu, ze cos jest nizej.
    Column(
        Modifier
            .fillMaxSize()
            .background(Palette.Background)
            .verticalScroll(rememberScrollState())
            .padding(18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(12.dp))
        PixelImage(pixel(Px.logo_matura), Modifier.fillMaxWidth(0.7f).height(58.dp))
        Spacer(Modifier.height(6.dp))
        PixelText(profile.name, color = Palette.Muted, glyphHeight = 10.dp)
        Spacer(Modifier.height(22.dp))

        // Icons follow the asset pack's own menu mapping.
        // Nauka idzie PRZED gra o rekord: to sa wejscia "jednym dotknieciem do nauki",
        // a uczen, ktory ma dzis zaplanowane powtorki, ma je zobaczyc od razu.
        MenuButton(
            str.dailyMenu, subtitle = str.dailyMenuDesc,
            icon = pixel(Px.icon_target), onClick = onDaily,
        )
        MenuButton(
            str.hardWordsMenu, subtitle = str.hardWordsMenuDesc,
            icon = pixel(Px.medal_gold), onClick = onHardWords,
        )
        MenuButton(str.play, icon = pixel(Px.icon_target), onClick = onPlay)
        MenuButton(str.sets, icon = pixel(Px.mode_classic), onClick = onSets)
        MenuButton(str.options, icon = pixel(Px.icon_settings), onClick = onOptions)
        MenuButton(str.achievements, icon = pixel(Px.medal_gold), onClick = onAchievements)
        MenuButton(str.scores, icon = pixel(Px.icon_trophy), onClick = onScores)
        if (onExit != null) MenuButton(str.exit, icon = pixel(Px.cross), onClick = onExit)
    }
}

// ---- set picking -----------------------------------------------------------

/**
 * Ikona dzialu. Nazwy dzialow pochodza z tytulow zestawow (zakres tematyczny CKE),
 * a ikony z projektu Claude Design - dlatego mapowanie jest jawne, a nie po slugu:
 * "Miejsce zamieszkania" ma ikone domu, a nie "miejsca".
 */
private fun topicIcon(category: String): Obraz = when (category) {
    "Człowiek" -> Px.topic_czlowiek
    "Miejsce zamieszkania" -> Px.topic_dom
    "Edukacja" -> Px.topic_edukacja
    "Praca" -> Px.topic_praca
    "Życie prywatne" -> Px.topic_zycie
    "Żywienie" -> Px.topic_zywienie
    "Zakupy" -> Px.topic_zakupy
    "Podróże" -> Px.topic_podroze
    "Kultura" -> Px.topic_kultura
    "Sport" -> Px.topic_sport
    "Zdrowie" -> Px.topic_zdrowie
    "Nauka i technika" -> Px.topic_nauka
    "Przyroda" -> Px.topic_przyroda
    "Życie społeczne" -> Px.topic_spoleczne
    else -> Px.icon_star          // zestawy wlasne
}

/**
 * Wybor zestawu jest dwupoziomowy: najpierw temat (jak dzialy w repetytorium),
 * dopiero w nim zestawy. Przy 102 zestawach plaska lista byla nie do przejrzenia.
 * Poziom trzymamy w stanie ekranu, a nie na stosie nawigacji - dzieki temu
 * systemowe "wstecz" zamyka najpierw folder, i dopiero potem caly ekran.
 */
@Composable
fun SetPickScreen(
    str: Str,
    sets: List<WordSet>,
    onBack: () -> Unit,
    onPick: (WordSet) -> Unit,
) {
    val usable = sets.playable()
    var folder by remember { mutableStateOf<String?>(null) }
    val groups = remember(usable, str.ownSets) {
        usable.groupBy { it.category ?: str.ownSets }
            .toList()
            .sortedBy { (name, _) -> if (name == str.ownSets) 1 else 0 }   // wlasne na koncu
    }
    val open = folder?.let { name -> groups.firstOrNull { it.first == name }?.second }

    BackHandler(enabled = folder != null) { folder = null }

    ScreenScaffold(
        title = folder ?: str.chooseTopic,
        onBack = { if (folder != null) folder = null else onBack() },
        backLabel = str.back,
    ) {
        val star = pixel(Px.icon_star)
        LazyColumn(Modifier.fillMaxSize()) {
            if (usable.isEmpty()) {
                item { InfoCard(str.needTwoEntries) }
            } else if (open == null) {
                // Losowanie stoi PONAD folderami, bo nie nalezy do zadnego dzialu -
                // to powtorka przekrojowa, najblizsza temu, co jest na maturze.
                item {
                    MenuButton(
                        label = str.randomMix,
                        subtitle = str.randomMixDesc,
                        icon = star,
                        onClick = { onPick(BuiltInSets.randomMix()) },
                    )
                }
                // Numeracja jak w repetytorium: zakres tematyczny CKE ma ustalona
                // kolejnosc, wiec numer niesie informacje. Wlasne zestawy go nie maja.
                itemsIndexed(groups, key = { _, it -> it.first }) { i, (name, list) ->
                    MenuButton(
                        label = if (name == str.ownSets) name else "${i + 1}. $name",
                        subtitle = "${str.setsCount(list.size)} · ${str.entriesCount(list.sumOf { it.entries.size })}",
                        icon = pixel(topicIcon(name)),
                        onClick = { folder = name },
                    )
                }
            } else {
                items(open, key = { it.id }) { set ->
                    MenuButton(
                        label = set.shortTitle,
                        subtitle = "${str.entriesCount(set.entries.size)} · ${set.termLanguage} → ${set.definitionLanguage}",
                        icon = star,
                        trailing = if (set.builtIn) str.builtIn else null,
                        onClick = { onPick(set) },
                    )
                }
            }
            item { Spacer(Modifier.height(20.dp)) }
        }
    }
}

@Composable
fun ModePickScreen(
    str: Str,
    set: WordSet?,
    onBack: () -> Unit,
    onPickMode: (GameMode) -> Unit,
) {
    ScreenScaffold(str.chooseMode, onBack, str.back) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
        ) {
            if (set != null) {
                PixelText(set.title, color = Palette.Bone, glyphHeight = 11.dp, maxWidthDp = 300.dp)
                Spacer(Modifier.height(12.dp))
            }
            MenuButton(str.modeClassic, subtitle = str.classicDesc,
                icon = pixel(Px.mode_classic)) { onPickMode(GameMode.CLASSIC) }
            MenuButton(str.modeTrueFalse, subtitle = str.modeTrueFalseDesc,
                icon = pixel(Px.mode_truefalse)) { onPickMode(GameMode.TRUE_FALSE) }
            MenuButton(str.modeMultiple, subtitle = str.modeMultipleDesc,
                icon = pixel(Px.mode_multiple)) { onPickMode(GameMode.MULTIPLE_CHOICE) }
            MenuButton(str.modeTimeAttack, subtitle = str.modeTimeAttackDesc,
                icon = pixel(Px.mode_timeattack)) { onPickMode(GameMode.TIME_ATTACK) }
        }
    }
}

// ---- sets ------------------------------------------------------------------

@Composable
fun SetsScreen(
    str: Str,
    sets: List<WordSet>,
    onBack: () -> Unit,
    onCreate: () -> Unit,
    onEdit: (WordSet) -> Unit,
    onDelete: (WordSet) -> Unit,
) {
    var pendingDelete by remember { mutableStateOf<String?>(null) }
    ScreenScaffold(str.sets, onBack, str.back) {
        Column(Modifier.fillMaxSize()) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                    .background(Palette.AccentDim)
                    .padding(bottom = 4.dp)
                    .background(Palette.Accent)
                    .border(3.dp, Palette.Ink)
                    .clickable { onCreate() }
                    .padding(horizontal = 18.dp, vertical = 13.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                PixelImage(pixel(Px.icon_plus), Modifier.size(15.dp))
                Spacer(Modifier.width(9.dp))
                PixelText(str.createSet, color = Palette.Ink, outline = null, glyphHeight = 11.dp)
            }
            Spacer(Modifier.height(12.dp))
            LazyColumn(Modifier.fillMaxSize()) {
                items(sets, key = { it.id }) { set ->
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                            .background(Palette.Surface)
                            .border(3.dp, Palette.SurfaceHigh)
                            .padding(14.dp)
                    ) {
                        Column(Modifier.fillMaxWidth()) {
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                PixelText(
                                    set.title,
                                    color = Palette.Bone,
                                    glyphHeight = 11.dp,
                                    maxWidthDp = 220.dp,
                                    modifier = Modifier.weight(1f),
                                )
                                if (set.builtIn) Pill(str.builtIn, Palette.Accent)
                            }
                            Spacer(Modifier.height(5.dp))
                            Text(
                                "${str.entriesCount(set.entries.size)} · ${str.playsCount(set.timesPlayed)} · ${set.termLanguage} → ${set.definitionLanguage}",
                                color = Palette.Muted,
                                fontSize = 11.sp,
                            )
                            Spacer(Modifier.height(11.dp))
                            Row {
                                Row(
                                    Modifier
                                        .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                        .background(Palette.Surface)
                                        .border(3.dp, Palette.SurfaceHigh)
                                        .clickable { onEdit(set) }
                                        .padding(horizontal = 16.dp, vertical = 13.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center,
                                ) {
                                    PixelImage(pixel(Px.icon_edit), Modifier.size(14.dp))
                                    Spacer(Modifier.width(7.dp))
                                    PixelText(str.editSet, color = Palette.Bone, glyphHeight = 10.dp)
                                }
                                if (!set.builtIn) {
                                    Spacer(Modifier.width(8.dp))
                                    val armed = pendingDelete == set.id
                                    Box(
                                        Modifier
                                            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                            .background(if (armed) Palette.Danger else Palette.Surface)
                                            .border(3.dp, Palette.Danger)
                                            .clickable {
                                                // dwa tapniecia: pierwsze uzbraja, drugie kasuje
                                                if (armed) {
                                                    onDelete(set)
                                                    pendingDelete = null
                                                } else {
                                                    pendingDelete = set.id
                                                }
                                            }
                                            .padding(horizontal = 16.dp, vertical = 12.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            PixelImage(pixel(Px.icon_trash), Modifier.size(14.dp))
                                            Spacer(Modifier.width(7.dp))
                                            PixelText(
                                                if (armed) str.confirmDelete else str.delete,
                                                color = if (armed) Palette.Ink else Palette.Danger,
                                                outline = if (armed) null else Palette.Ink,
                                                glyphHeight = 10.dp,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                item {
                    Spacer(Modifier.height(10.dp))
                    InfoCard(str.deleteHint)
                    Spacer(Modifier.height(24.dp))
                }
            }
        }
    }
}

@Composable
fun SetEditorScreen(
    str: Str,
    existing: WordSet?,
    onBack: () -> Unit,
    onSave: (WordSet) -> Unit,
) {
    var title by remember { mutableStateOf(existing?.title ?: "") }
    var termLang by remember { mutableStateOf(existing?.termLanguage ?: "English") }
    var defLang by remember { mutableStateOf(existing?.definitionLanguage ?: "Polski") }
    val rows = remember {
        (existing?.entries?.takeIf { it.isNotEmpty() } ?: List(5) { Entry("", "") })
            .map { it.term to it.definition }
            .toMutableStateList()
    }
    var error by remember { mutableStateOf<String?>(null) }

    ScreenScaffold(if (existing == null) str.createSet else str.editSet, onBack, str.back) {
        LazyColumn(Modifier.fillMaxSize()) {
            item {
                Text(str.setTitle, color = Palette.Muted, fontSize = 12.sp)
                Spacer(Modifier.height(5.dp))
                FieldInput(
                    title,
                    { title = it },
                    placeholder = "...",
                    modifier = Modifier.fillMaxWidth(),
                    fontSize = 16,
                    opis = str.setTitle,
                )
                Spacer(Modifier.height(14.dp))
            }
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        PixelText(str.terms, color = Palette.Accent, glyphHeight = 9.dp)
                        Spacer(Modifier.height(4.dp))
                        FieldInput(
                            termLang,
                            { termLang = it },
                            modifier = Modifier.fillMaxWidth(),
                            fontSize = 12,
                            opis = str.termLanguageLabel,
                        )
                    }
                    Box(
                        Modifier
                            .padding(horizontal = 7.dp)
                            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                            .background(Palette.Surface)
                            .border(2.dp, Palette.SurfaceHigh)
                            .semantics { contentDescription = str.swapLanguages }
                            .clickable {
                                val t = termLang; termLang = defLang; defLang = t
                                for (i in rows.indices) rows[i] = rows[i].second to rows[i].first
                            }
                            .padding(horizontal = 9.dp, vertical = 9.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        // Zwykla czcionka: bitmapowa nie ma "<" ani ">" (podstawia "/"), wiec przycisk
                        // zamiany stron czytal sie jako "//".
                        Text("⇄", color = Palette.Bone, fontSize = 20.sp)
                    }
                    Column(Modifier.weight(1f)) {
                        PixelText(str.definitions, color = Palette.Accent, glyphHeight = 9.dp)
                        Spacer(Modifier.height(4.dp))
                        FieldInput(
                            defLang,
                            { defLang = it },
                            modifier = Modifier.fillMaxWidth(),
                            fontSize = 12,
                            opis = str.definitionLanguageLabel,
                        )
                    }
                }
                Spacer(Modifier.height(5.dp))
                Text(str.swapLanguages, color = Palette.Muted, fontSize = 10.sp)
                Spacer(Modifier.height(12.dp))
            }

            itemsIndexed(rows) { index, row ->
                val nr = index + 1
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "$nr",
                        color = Palette.Muted,
                        fontSize = 11.sp,
                        modifier = Modifier.width(20.dp),
                    )
                    FieldInput(
                        row.first,
                        { rows[index] = it to rows[index].second },
                        modifier = Modifier.weight(1f),
                        opis = str.rowTermLabel(nr),
                    )
                    Spacer(Modifier.width(6.dp))
                    FieldInput(
                        row.second,
                        { rows[index] = rows[index].first to it },
                        modifier = Modifier.weight(1f),
                        opis = str.rowDefinitionLabel(nr),
                    )
                    Spacer(Modifier.width(4.dp))
                    Box(
                        Modifier
                            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                            .semantics { contentDescription = str.deleteRowLabel(nr) }
                            .clickable { if (rows.size > 1) rows.removeAt(index) }
                            .padding(6.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        PixelImage(pixel(Px.cross), Modifier.size(15.dp))
                    }
                }
            }

            item {
                Spacer(Modifier.height(10.dp))
                GhostButton(str.addRow) { rows.add("" to "") }
                Spacer(Modifier.height(10.dp))
                InfoCard(str.commaHint)
                error?.let {
                    Spacer(Modifier.height(10.dp))
                    Text(it, color = Palette.Danger, fontSize = 12.sp)
                }
                Spacer(Modifier.height(14.dp))
                PrimaryButton(str.save, modifier = Modifier.fillMaxWidth()) {
                    val entries = rows
                        .map { Entry(it.first.trim(), it.second.trim()) }
                        .filter {
                            com.matura.app.game.Matching.normalize(it.term).isNotEmpty() &&
                                com.matura.app.game.Matching.normalize(it.definition).isNotEmpty()
                        }
                    if (entries.isEmpty()) {
                        error = str.needTwoEntries
                    } else {
                        onSave(
                            WordSet(
                                id = existing?.id ?: "user-${currentTimeMillis()}",
                                title = title.ifBlank { str.untitledSet },
                                termLanguage = termLang.ifBlank { "?" },
                                definitionLanguage = defLang.ifBlank { "?" },
                                entries = entries,
                                builtIn = existing?.builtIn ?: false,
                                createdAt = existing?.createdAt ?: currentTimeMillis(),
                                timesPlayed = existing?.timesPlayed ?: 0,
                            )
                        )
                    }
                }
                Spacer(Modifier.height(40.dp))
            }
        }
    }
}

// ---- options ---------------------------------------------------------------

@Composable
fun OptionsScreen(
    onPrivacy: () -> Unit = {},
    onVoiceTest: () -> Unit = {},
    onRawMic: () -> Unit = {},
    str: Str,
    options: Options,
    onBack: () -> Unit,
    onChange: (Options) -> Unit,
) {
    ScreenScaffold(str.options, onBack, str.back) {
        LazyColumn(Modifier.fillMaxSize()) {
            item {
                OptionRow(
                    str.sound,
                    icon = if (options.soundEnabled) Px.icon_sound_on else Px.icon_sound_off,
                ) {
                    Toggle(options.soundEnabled) { onChange(options.copy(soundEnabled = it)) }
                }
                OptionRow(
                    str.systemKeyboard,
                    icon = Px.icon_settings,
                    subtitle = str.systemKeyboardHint,
                ) {
                    Toggle(options.systemKeyboard) { onChange(options.copy(systemKeyboard = it)) }
                }
                OptionRow(str.lives, icon = Px.heart) {
                    Stepper(options.lives, 1, 9) { onChange(options.copy(lives = it)) }
                }
                OptionRow(str.texture, icon = Px.icon_palette) {
                    Row {
                        Texture.entries.forEach { t ->
                            ChoiceChip(
                                label = when (t) {
                                    Texture.CLASSIC -> str.textureGrass
                                    Texture.NIGHT -> str.textureNight
                                    Texture.DESERT -> str.textureSand
                                },
                                selected = options.texture == t,
                            ) { onChange(options.copy(texture = t)) }
                            Spacer(Modifier.width(5.dp))
                        }
                    }
                }
                OptionRow(str.speed, icon = Px.icon_speed) {
                    Row {
                        Speed.entries.forEach { s ->
                            ChoiceChip(
                                label = when (s) {
                                    Speed.SLOW -> str.speedSlow
                                    Speed.NORMAL -> str.speedNormal
                                    Speed.FAST -> str.speedFast
                                },
                                selected = options.speed == s,
                            ) { onChange(options.copy(speed = s)) }
                            Spacer(Modifier.width(5.dp))
                        }
                    }
                }
                OptionRow(str.language, icon = Px.icon_globe) {
                    Row {
                        UiLanguage.entries.forEach { l ->
                            ChoiceChip(l.name, options.uiLanguage == l) {
                                onChange(options.copy(uiLanguage = l))
                            }
                            Spacer(Modifier.width(5.dp))
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(str.direction, color = Palette.Muted, fontSize = 12.sp)
                Spacer(Modifier.height(7.dp))
                Column {
                    DirectionRow(str.dirTermToDef, options.direction == Direction.TERM_TO_DEF) {
                        onChange(options.copy(direction = Direction.TERM_TO_DEF))
                    }
                    DirectionRow(str.dirDefToTerm, options.direction == Direction.DEF_TO_TERM) {
                        onChange(options.copy(direction = Direction.DEF_TO_TERM))
                    }
                    DirectionRow(str.dirRandom, options.direction == Direction.RANDOM) {
                        onChange(options.copy(direction = Direction.RANDOM))
                    }
                }
                Spacer(Modifier.height(16.dp))
                OptionRow(str.privacy, icon = Px.icon_settings) {
                    GhostButton(str.privacyShow) { onPrivacy() }
                }
                // Test mowy stoi obok prywatnosci, a nie przy dzwieku: to nie jest ustawienie
                // gry, tylko narzedzie do jednego pytania — czemu mikrofon milczy na tym telefonie.
                // EKRANY DIAGNOSTYCZNE TYLKO W BUILDZIE DEBUG.
                //
                // Oba powstaly po to, zeby rozstrzygnac awarie mikrofonu na telefonie, ktorego
                // nie mamy w reku, i do tego sluza dalej — ale ich jezyk jest jezykiem raportu
                // (nazwy pakietow uslug, kody bledow SpeechRecognizer, dBFS, liczby probek),
                // a nie jezykiem ucznia przygotowujacego sie do matury. W wersji ze sklepu
                // OPCJE maja zawierac wylacznie to, czym uczen steruje.
                //
                // Kod ekranow zostaje w aplikacji i jest kompilowany w obu wariantach — znika
                // sama DROGA do nich. Dzieki temu nastepne zgloszenie o mikrofonie zalatwia
                // wyslanie buildu debug, a nie odtwarzanie skasowanych narzedzi.
                if (BuildConfig.DEBUG) {
                    OptionRow(str.voiceTest, icon = Px.icon_target) {
                        GhostButton(str.voiceTestOpen) { onVoiceTest() }
                    }

                    // Test surowego mikrofonu stoi TUZ POD testem mowy, bo odpowiada na pytanie,
                    // ktore tamten zadaje dopiero wtedy, gdy zadna konfiguracja nic nie rozpoznala:
                    // czy do aplikacji w ogole wchodzi dzwiek. Bez tej odpowiedzi raport z testu mowy
                    // nie odroznia zepsutego silnika od mikrofonu oddajacego same zera.
                    OptionRow(str.rawMic, icon = Px.icon_target) {
                        GhostButton(str.rawMicOpen) { onRawMic() }
                    }
                }
                Spacer(Modifier.height(16.dp))
                InfoCard(str.speedNote)
                Spacer(Modifier.height(10.dp))
                InfoCard(str.soundNote)
                Spacer(Modifier.height(30.dp))
            }
        }
    }
}

@Composable
private fun OptionRow(
    label: String,
    icon: Obraz,
    subtitle: String? = null,
    control: @Composable () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            Modifier.weight(1f).padding(end = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PixelImage(pixel(icon), Modifier.size(22.dp))
            Spacer(Modifier.width(10.dp))
            Column {
                Text(label, color = Palette.Bone, fontSize = 14.sp)
                if (subtitle != null) {
                    Spacer(Modifier.height(2.dp))
                    Text(subtitle, color = Palette.Muted, fontSize = 11.sp, lineHeight = 15.sp)
                }
            }
        }
        control()
    }
}

/**
 * Najmniejszy cel dotyku w OPCJACH.
 *
 * 48 dp to prog z wytycznych dostepnosci (Material, WCAG 2.5.5). Audyt przed wydaniem
 * 0.9.18 zmierzyl w OPCJACH 19 celow klikalnych i ZERO spelniajacych prog — najmniejszy
 * mial 31 x 28 dp, czyli polowe opuszka palca, przy 5 dp odstepu od sasiada.
 */
private val MIN_CEL_DOTYKU = 48.dp

@Composable
private fun Toggle(on: Boolean, onChange: (Boolean) -> Unit) {
    Box(
        Modifier
            .defaultMinSize(minWidth = MIN_CEL_DOTYKU, minHeight = MIN_CEL_DOTYKU)
            .background(if (on) Palette.Accent else Palette.Surface)
            .border(2.dp, Palette.Ink)
            .clickable { onChange(!on) }
            .padding(horizontal = 16.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center,
    ) {
        PixelText(if (on) "ON" else "OFF", color = if (on) Palette.Ink else Palette.Muted, outline = null, glyphHeight = 9.dp)
    }
}

@Composable
private fun Stepper(value: Int, min: Int, max: Int, onChange: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        StepButton("-") { if (value > min) onChange(value - 1) }
        PixelText("$value", color = Palette.Bone, glyphHeight = 13.dp, modifier = Modifier.padding(horizontal = 14.dp))
        StepButton("+") { if (value < max) onChange(value + 1) }
    }
}

@Composable
private fun StepButton(label: String, onClick: () -> Unit) {
    Box(
        Modifier
            .defaultMinSize(minWidth = MIN_CEL_DOTYKU, minHeight = MIN_CEL_DOTYKU)
            .background(Palette.Surface)
            .border(2.dp, Palette.SurfaceHigh)
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 5.dp),
        contentAlignment = Alignment.Center,
    ) {
        PixelText(label, color = Palette.Bone, glyphHeight = 13.dp)
    }
}

@Composable
private fun ChoiceChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .defaultMinSize(minWidth = MIN_CEL_DOTYKU, minHeight = MIN_CEL_DOTYKU)
            .background(if (selected) Palette.Accent else Palette.Surface)
            .border(2.dp, if (selected) Palette.Ink else Palette.SurfaceHigh)
            .clickable { onClick() }
            .padding(horizontal = 9.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        PixelText(label, color = if (selected) Palette.Ink else Palette.Muted, outline = null, glyphHeight = 8.dp)
    }
}

@Composable
private fun DirectionRow(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp)
            // Prog liczy sie dla PROSTOKATA KLIKALNEGO, wiec minimum musi stac PO odsunieciu
            // od sasiada: przed nim 3 dp marginesu wchodzilo w te 48 dp i klikalny wiersz
            // mial tylko 42 dp (zmierzone audytem).
            .defaultMinSize(minHeight = MIN_CEL_DOTYKU)
            .background(if (selected) Palette.Surface else Color.Transparent)
            .border(2.dp, if (selected) Palette.SurfaceHigh else Color.Transparent)
            .clickable { onClick() }
            .padding(horizontal = 11.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (selected) {
            PixelImage(pixel(Px.checkmark), Modifier.size(15.dp))
        } else {
            Spacer(Modifier.size(15.dp))
        }
        Spacer(Modifier.width(10.dp))
        Text(label, color = if (selected) Palette.Bone else Palette.Muted, fontSize = 13.sp)
    }
}

// ---- achievements ----------------------------------------------------------

@Composable
fun AchievementsScreen(str: Str, profile: Profile, onBack: () -> Unit) {
    ScreenScaffold(str.achievements, onBack, str.back) {
        val star = pixel(Px.icon_star)
        val lock = pixel(Px.lock)
        val isPl = str.lang == UiLanguage.PL
        LazyColumn(Modifier.fillMaxSize()) {
            item {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .background(Palette.Surface)
                        .border(3.dp, Palette.SurfaceHigh)
                        .padding(14.dp)
                ) {
                    Column {
                        StatRow(str.gamesPlayed, "${profile.gamesPlayed}", pixel(Px.icon_clock))
                        StatRow(str.totalKills, "${profile.totalKills}", pixel(Px.skull))
                        StatRow(str.bestScore, "${profile.bestScore}", pixel(Px.coin))
                        StatRow(str.bestStreakLabel, "${profile.bestStreak}", pixel(Px.badge_x3))
                    }
                }
                Spacer(Modifier.height(14.dp))
            }
            items(Achievement.entries.toList()) { a ->
                val got = a.unlockedBy(profile)
                Box(
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = 3.dp)
                        .background(if (got) Palette.Surface else Palette.Surface.copy(alpha = 0.45f))
                        .border(2.dp, if (got) Palette.SurfaceHigh else Palette.Ink)
                        .padding(12.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        PixelImage(if (got) star else lock, Modifier.size(22.dp), alpha = if (got) 1f else 0.6f)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            PixelText(
                                if (isPl) a.titlePl else a.titleEn,
                                color = if (got) Palette.Bone else Palette.Muted,
                                glyphHeight = 10.dp,
                                maxWidthDp = 200.dp,
                            )
                            Text(
                                if (isPl) a.descPl else a.descEn,
                                color = Palette.Muted,
                                fontSize = 11.sp,
                            )
                        }
                        if (got) Pill(str.unlocked, Palette.Accent)
                    }
                }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}

// ---- scores ----------------------------------------------------------------

@Composable
fun ScoresScreen(str: Str, data: SaveData, onBack: () -> Unit) {
    // Leaderboard lokalny — bez kont i logowania. Filtr po trybie gry.
    var filter by remember { mutableStateOf<GameMode?>(null) }
    ScreenScaffold(str.scores, onBack, str.back) {
        val topSet = data.sets.maxByOrNull { it.timesPlayed }
        val medals = listOf(
            pixel(Px.medal_gold),
            pixel(Px.medal_silver),
            pixel(Px.medal_bronze),
        )
        fun modeLabel(m: GameMode) = when (m) {
            GameMode.CLASSIC -> str.modeClassic
            GameMode.TRUE_FALSE -> str.modeTrueFalse
            GameMode.MULTIPLE_CHOICE -> str.modeMultiple
            GameMode.TIME_ATTACK -> str.modeTimeAttack
        }
        val visible = data.scores
            .filter { filter == null || it.mode == filter }
            .sortedByDescending { it.score }
            .take(25)

        LazyColumn(Modifier.fillMaxSize()) {
            item {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .background(Palette.Surface)
                        .border(3.dp, Palette.SurfaceHigh)
                        .padding(14.dp)
                ) {
                    Column {
                        StatRow(str.gamesPlayed, "${data.profile.gamesPlayed}", pixel(Px.icon_clock))
                        StatRow(str.bestScore, "${data.profile.bestScore}", pixel(Px.crown))
                        StatRow(
                            str.topSet,
                            if (topSet != null && topSet.timesPlayed > 0) topSet.title else "-",
                            pixel(Px.icon_trophy),
                            stacked = true,
                        )
                    }
                }
                Spacer(Modifier.height(14.dp))
                Row(
                    Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ChoiceChip(str.filterAll, filter == null) { filter = null }
                    Spacer(Modifier.width(5.dp))
                    GameMode.entries.forEach { m ->
                        ChoiceChip(modeLabel(m), filter == m) { filter = m }
                        Spacer(Modifier.width(5.dp))
                    }
                }
                Spacer(Modifier.height(14.dp))
                PixelText(str.bestRuns, color = Palette.Accent, glyphHeight = 10.dp)
                Spacer(Modifier.height(7.dp))
            }
            if (visible.isEmpty()) {
                item { InfoCard(str.noScores) }
            }
            itemsIndexed(visible) { i, s ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = 3.dp)
                        .background(Palette.Surface)
                        .border(2.dp, if (i == 0) Palette.Gold else Palette.SurfaceHigh)
                        .padding(11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (i < 3) {
                        PixelImage(medals[i], Modifier.size(24.dp))
                    } else {
                        PixelText("${i + 1}", color = Palette.Dim, glyphHeight = 9.dp, modifier = Modifier.width(24.dp))
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(s.setTitle, color = Palette.Bone, fontSize = 13.sp,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            "${modeLabel(s.mode)} · LVL ${s.level} · ${str.killsLabel} ${s.kills} · ${str.bestStreakLabel} ${s.bestStreak}",
                            color = Palette.Muted, fontSize = 10.sp,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    PixelText("${s.score}", color = Palette.Gold, glyphHeight = 13.dp)
                }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}

/**
 * Polityka prywatnosci w aplikacji. Google Play wymaga jej obecnosci takze POZA Konsola
 * ("a privacy policy link or text within the app itself"), a bez uprawnienia INTERNET
 * jedyna pewna droga jest tekst lokalny; przycisk otwiera pelna wersje w przegladarce
 * (robi to system, wiec brak uprawnienia do sieci nie przeszkadza).
 */
@Composable
fun PrivacyScreen(str: Str, onBack: () -> Unit) {
    val otworzAdres = rememberOtworzAdres()
    ScreenScaffold(str.privacy, onBack, str.back) {
        LazyColumn(Modifier.fillMaxSize()) {
            item {
                Text(
                    str.privacyBody,
                    color = Palette.Bone,
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                    modifier = Modifier.padding(vertical = 10.dp),
                )
                Spacer(Modifier.height(14.dp))
                GhostButton(str.privacyOpen) {
                    otworzAdres("https://matura.uk/polityka-prywatnosci")
                }
                Spacer(Modifier.height(30.dp))
            }
        }
    }
}
