package com.matura.app.ui

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.semantics.Role
import com.matura.app.learn.Kalendarz
import com.matura.app.learn.Nagrody
import com.matura.app.learn.Podsumowanie
import com.matura.app.learn.PostepDzialu
import com.matura.app.learn.StanKarty
import com.matura.app.model.WordProgress
import com.matura.app.platform.przesuniecieStrefyMs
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.stateDescription
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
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
import com.matura.app.data.SzkicZestawu
import com.matura.app.data.SzkiceZestawow
import com.matura.app.data.WierszSzkicu
import com.matura.app.learn.EntryId
import com.matura.app.model.WordSet
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.foundation.selection.toggleable
import androidx.compose.runtime.mutableIntStateOf
import com.matura.app.game.Matching

// ---- shared input ----------------------------------------------------------

/**
 * @param opis nazwa pola dla czytnika ekranu. Pole tekstowe ma w semantyce tylko swoja tresc,
 *   wiec bez nazwy TalkBack czytal "pole edycji" i nic wiecej, takze przy pustym polu.
 * @param blad co jest z polem nie tak, gdy trzeba je poprawic. Ramka zmienia wtedy kolor, a
 *   czytnik ekranu dostaje tresc bledu: sam kolor nikomu, kto go nie widzi, nic nie mowi.
 */
@Composable
fun FieldInput(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String = "",
    modifier: Modifier = Modifier,
    fontSize: Int = 14,
    opis: String? = null,
    blad: String? = null,
) {
    // Ramka i odstepy sa DEKORACJA pola, a nie pudelkiem wokol niego. Dzieki temu cale pole
    // jest jednym celem dotyku o wysokosci 48 dp: wczesniej dotkniecie marginesu nie robilo
    // nic, a klikalna byla sama linia tekstu, czyli okolo 17 dp.
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = true,
        textStyle = TextStyle(color = Palette.Bone, fontSize = fontSize.sp),
        cursorBrush = SolidColor(Palette.Accent),
        modifier = modifier
            .defaultMinSize(minWidth = MIN_CEL_DOTYKU, minHeight = MIN_CEL_DOTYKU)
            .background(Palette.Ink)
            .border(2.dp, if (blad != null) Palette.Danger else Palette.SurfaceHigh)
            .semantics {
                if (opis != null) contentDescription = opis
                if (blad != null) error(blad)
            },
        decorationBox = { pole ->
            Box(
                Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (value.isEmpty() && placeholder.isNotEmpty()) {
                    Text(placeholder, color = Palette.Muted, fontSize = fontSize.sp)
                }
                pole()
            }
        },
    )
}

// ---- start -----------------------------------------------------------------

@Composable
fun StartScreen(
    str: Str,
    profile: Profile,
    onPlayAnonymously: (String) -> Unit,
    odliczanie: String? = null,
) {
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
        if (odliczanie != null) {
            Spacer(Modifier.height(10.dp))
            PixelText(odliczanie, color = Palette.Cyan, glyphHeight = 9.dp)
        }
        Spacer(Modifier.height(30.dp))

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

        PrimaryButton(str.zacznijGre, modifier = Modifier.fillMaxWidth()) {
            onPlayAnonymously(name.ifBlank { str.defaultPlayerName })
        }
        Spacer(Modifier.height(16.dp))
        InfoCard(str.offlineNote)
    }
}

// ---- menu ------------------------------------------------------------------

/** To, co menu pokazuje z nauki. Same policzone wartosci; menu niczego nie liczy. */
data class StanMenu(
    val karta: StanKarty,
    val podpisSesji: String,
    val podpisTrudnych: String?,
    /** Odznaki, ktorych uczen jeszcze nie widzial. */
    val noweOdznaki: Int = 0,
    /** Punkty policzone z dawnej nauki; nie null tylko do pierwszego zaliczenia po aktualizacji. */
    val xpNaStart: Int? = null,
)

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
    stan: StanMenu? = null,
) {
    val g = remember(str.lang) { GryStr(str.lang) }
    val gracz: @Composable () -> Unit = {
        PixelImage(pixel(Px.logo_matura), Modifier.fillMaxWidth(0.62f).height(48.dp))
        Spacer(Modifier.height(6.dp))
        PixelText(profile.name, color = Palette.Muted, glyphHeight = 10.dp)
        Spacer(Modifier.height(12.dp))
        if (stan != null) {
            KartaGracza(stan.karta, str.lang, onClick = onAchievements)
            Spacer(Modifier.height(8.dp))
            if (stan.xpNaStart != null) {
                InfoCard(g.powitanieXp(stan.xpNaStart))
                Spacer(Modifier.height(8.dp))
            }
        }
    }
    val przyciski: @Composable () -> Unit = {
        // JEDNA rzecz na dzis stoi najwyzej i jest jedynym zielonym przyciskiem. Przedtem osiem
        // jednakowych belek mowilo uczniowi, ze wszystko jest rownie wazne.
        PrzyciskDnia(str.dailyMenu, stan?.podpisSesji ?: str.dailyMenuDesc, onDaily)
        MenuButton(str.play, subtitle = str.playMenuDesc, icon = pixel(Px.mode_classic), onClick = onPlay)
        MenuButton(
            str.hardWordsMenu, subtitle = stan?.podpisTrudnych ?: str.hardWordsMenuDesc,
            icon = pixel(Px.crate_ammo), onClick = onHardWords,
        )
        Spacer(Modifier.height(4.dp))
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val nowe = stan?.noweOdznaki ?: 0
            Kafel(
                str.achievements, Px.medal_gold, onAchievements, Modifier.weight(1f),
                plakietka = if (nowe > 0) g.noweOdznaki(nowe) else null,
            )
            Kafel(str.scores, Px.icon_trophy, onScores, Modifier.weight(1f))
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Kafel(str.sets, Px.icon_edit, onSets, Modifier.weight(1f))
            Kafel(str.options, Px.icon_settings, onOptions, Modifier.weight(1f))
        }
        if (onExit != null) {
            Spacer(Modifier.height(10.dp))
            GhostButton(str.exit, Modifier.fillMaxWidth(), onClick = onExit)
        }
        Spacer(Modifier.height(12.dp))
    }
    // Menu przewija sie takze na duzej czcionce i niskim ekranie. W poziomie karta stoi obok
    // przyciskow, a na tablecie kolumna nie rozciaga sie od krawedzi do krawedzi.
    BoxWithConstraints(
        Modifier.fillMaxSize().background(Palette.Background),
        contentAlignment = Alignment.TopCenter,
    ) {
        if (maxWidth > maxHeight && maxWidth >= 560.dp) {
            Row(
                Modifier.widthIn(max = 960.dp).fillMaxSize().padding(horizontal = 18.dp),
                horizontalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                Column(
                    Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()).padding(vertical = 14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) { gracz() }
                Column(
                    Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()).padding(vertical = 14.dp),
                ) { przyciski() }
            }
        } else {
            Column(
                Modifier
                    .widthIn(max = 520.dp)
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 18.dp, vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                gracz()
                przyciski()
            }
        }
    }
}

/** Glowny przycisk menu: dzisiejsza sesja z podpisem, co na dzis czeka. */
@Composable
private fun PrzyciskDnia(etykieta: String, podpis: String, onClick: () -> Unit) {
    BoxWithConstraints(
        Modifier
            .fillMaxWidth()
            .padding(bottom = 4.dp)
            .background(Palette.AccentDim)
            .padding(bottom = 5.dp)
            .background(Palette.Accent)
            .border(3.dp, Palette.Ink)
            .clickable(role = Role.Button) { onClick() }
            .padding(horizontal = 14.dp, vertical = 14.dp)
    ) {
        val szer = maxWidth - 50.dp
        Row(verticalAlignment = Alignment.CenterVertically) {
            PixelImage(pixel(Px.icon_target), Modifier.size(36.dp))
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                // Na waskim telefonie duzy napis lamal sie na dwa wiersze i spychal GRAJ pod krawedz.
                PixelText(
                    etykieta, color = Palette.Ink, outline = null,
                    glyphHeight = if (szer < 250.dp) 10.dp else 13.dp, maxWidthDp = szer,
                )
                Spacer(Modifier.height(5.dp))
                Text(podpis, color = Palette.Ink, fontSize = 13.sp, lineHeight = 17.sp)
            }
        }
    }
}

/** Maly kafel menu dla rzeczy, po ktore siega sie rzadziej: ikona nad napisem. */
@Composable
private fun Kafel(
    etykieta: String,
    ikona: Obraz,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    plakietka: String? = null,
) {
    Column(
        modifier
            .fillMaxHeight()
            .defaultMinSize(minHeight = 72.dp)
            .background(Palette.Surface)
            .border(3.dp, if (plakietka != null) Palette.Gold else Palette.SurfaceHigh)
            .clickable(role = Role.Button) { onClick() }
            .padding(horizontal = 6.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        PixelImage(pixel(ikona), Modifier.size(24.dp))
        Spacer(Modifier.height(7.dp))
        PixelText(etykieta, glyphHeight = 9.dp)
        if (plakietka != null) {
            Spacer(Modifier.height(5.dp))
            PixelText(plakietka, color = Palette.Gold, glyphHeight = 8.dp)
        }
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
 * Zestawy zebrane w dzialy, w kolejnosci katalogu. Zestaw bez tematu w tytule trafia do grupy
 * [bezDzialu], zawsze na koncu. Wspolne dla wyboru zestawu do gry i dla listy ZESTAWY, zeby
 * dzial i jego numer znaczyly w obu miejscach to samo.
 */
private fun List<WordSet>.wDzialach(bezDzialu: String): List<Pair<String, List<WordSet>>> =
    groupBy { it.category ?: bezDzialu }
        .toList()
        .sortedBy { (name, _) -> if (name == bezDzialu) 1 else 0 }

/**
 * Numeracja jak w repetytorium: zakres tematyczny CKE ma ustalona kolejnosc, wiec numer niesie
 * informacje. Grupa bez dzialu go nie ma.
 */
private fun etykietaDzialu(indeks: Int, nazwa: String, bezDzialu: String): String =
    if (nazwa == bezDzialu) nazwa else "${indeks + 1}. $nazwa"

private fun opisDzialu(str: Str, zestawy: List<WordSet>): String =
    "${str.setsCount(zestawy.size)} · ${str.entriesCount(zestawy.sumOf { it.entries.size })}"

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
    progress: Map<String, WordProgress> = emptyMap(),
    kierunek: Direction = Direction.TERM_TO_DEF,
    dzis: Int = 0,
) {
    val g = remember(str.lang) { GryStr(str.lang) }
    // Postep pokazujemy dopiero, gdy jest co pokazac: cztery zera pod kazdym dzialem na nowym
    // telefonie bylyby szumem.
    fun postep(wpisy: List<Entry>): PostepDzialu? =
        Podsumowanie.dzialu(progress, wpisy.map { it.id }, kierunek, dzis).takeIf { it.nowe < it.wszystkie }
    fun podpis(p: PostepDzialu?) = p?.let { g.podpisPostepu(it.utrwalone, it.wNauce, it.doPowtorki, it.nowe) }
    val usable = sets.playable()
    var folder by remember { mutableStateOf<String?>(null) }
    val groups = remember(usable, str.ownSets) { usable.wDzialach(bezDzialu = str.ownSets) }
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
                itemsIndexed(groups, key = { _, it -> it.first }) { i, (name, list) ->
                    val p = remember(list, progress, kierunek, dzis) { postep(list.flatMap { it.entries }) }
                    MenuButton(
                        postep = p,
                        podpisPostepu = podpis(p),
                        label = etykietaDzialu(i, name, bezDzialu = str.ownSets),
                        subtitle = opisDzialu(str, list),
                        icon = pixel(topicIcon(name)),
                        onClick = { folder = name },
                    )
                }
            } else {
                items(open, key = { it.id }) { set ->
                    val p = remember(set, progress, kierunek, dzis) { postep(set.entries) }
                    MenuButton(
                        postep = p,
                        podpisPostepu = podpis(p),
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

/**
 * Lista zestawow pokazana TUZ PO zapisie w edytorze: przewija sie do zapisanego zestawu i
 * oznacza go plakietka "ZAPISANO". Wczesniej nowy zestaw ladowal pod 102 kartami katalogu, a
 * lista otwierala sie od gory, wiec wygladalo to tak, jakby nic sie nie zapisalo.
 *
 * Osobny wpis na stosie nawigacji, a nie stan trzymany obok: lista i edytor to dwie galezie
 * nawigacji (App.kt), zadna nie przezywa drugiej, a stos jest jedynym, co maja wspolne.
 * Wyjscie z listy zdejmuje ten wpis ze stosu i plakietka znika razem z nim.
 */
data class ZestawyPoZapisie(val idZestawu: String) : Screen

/** Znaczniki dla testow ekranu: ZAPISZ jest w edytorze dwa razy, w karcie u gory i w stopce. */
internal const val TAG_EDYTOR_ZAPISZ = "edytor-zapisz"
internal const val TAG_EDYTOR_KARTA_ZAPISZ = "edytor-karta-zapisz"

@Composable
fun SetsScreen(
    str: Str,
    sets: List<WordSet>,
    onBack: () -> Unit,
    onCreate: () -> Unit,
    onEdit: (WordSet) -> Unit,
    onDelete: (WordSet) -> Unit,
    zapisany: String? = null,
    szkice: Set<String?> = emptySet(),
) {
    var pendingDelete by remember { mutableStateOf<String?>(null) }
    // Wlasne zestawy stoja PIERWSZE, od najnowszego. Przy jednej plaskiej liscie w kolejnosci
    // zapisu uczen musial przewinac caly katalog, zeby zobaczyc to, co sam wpisal.
    val wlasne = remember(sets) {
        sets.filterNot { it.builtIn }.asReversed().sortedByDescending { it.createdAt }
    }
    val katalog = remember(sets, str.catalogueOther) {
        sets.filter { it.builtIn }.wDzialach(bezDzialu = str.catalogueOther)
    }
    var otwartyDzial by remember { mutableStateOf<String?>(null) }
    // Jak w wyborze dzialu: systemowe "wstecz" najpierw zwija otwarty dzial.
    BackHandler(enabled = otwartyDzial != null) { otwartyDzial = null }

    val lista = rememberLazyListState()
    LaunchedEffect(zapisany) {
        // Pozycja 0 to naglowek, zestawy wlasne stoja od 1. Przewijamy o jedna pozycje
        // wczesniej, zeby zapisany zestaw mial nad soba sasiada albo naglowek, a nie krawedz.
        val nr = wlasne.indexOfFirst { it.id == zapisany }
        if (nr > 0) lista.scrollToItem(nr)
    }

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
                Column {
                    PixelText(str.createSet, color = Palette.Ink, outline = null, glyphHeight = 11.dp)
                    // Szkic nowego zestawu nie ma karty na liscie, wiec bez tej linii uczen
                    // po restarcie gry nie mialby skad wiedziec, ze jego wiersze czekaja.
                    if (null in szkice) {
                        Text(str.unfinishedDraft, color = Palette.Ink, fontSize = 12.sp)
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            LazyColumn(Modifier.fillMaxSize(), state = lista) {
                item(key = "naglowek-wlasne") { NaglowekSekcji(str.mySets) }
                if (wlasne.isEmpty()) {
                    item(key = "brak-wlasnych") { InfoCard(str.noOwnSets) }
                }
                items(wlasne, key = { it.id }) { set ->
                    val armed = pendingDelete == set.id
                    KartaZestawu(
                        str = str,
                        set = set,
                        tytul = set.title,
                        zapisany = set.id == zapisany,
                        szkic = set.id in szkice,
                    ) {
                        PrzyciskKarty(Px.icon_edit, str.edit) { onEdit(set) }
                        Spacer(Modifier.width(8.dp))
                        PrzyciskKarty(
                            ikona = Px.icon_trash,
                            napis = if (armed) str.confirmDelete else str.delete,
                            kolor = if (armed) Palette.Ink else Palette.Danger,
                            obrys = if (armed) null else Palette.Ink,
                            tlo = if (armed) Palette.Danger else Palette.Surface,
                            ramka = Palette.Danger,
                        ) {
                            // dwa tapniecia: pierwsze uzbraja, drugie kasuje
                            if (armed) {
                                onDelete(set)
                                pendingDelete = null
                            } else {
                                pendingDelete = set.id
                            }
                        }
                    }
                }
                if (wlasne.isNotEmpty()) {
                    item(key = "o-kasowaniu") {
                        Spacer(Modifier.height(6.dp))
                        InfoCard(str.deleteHint)
                    }
                }

                item(key = "naglowek-katalog") {
                    Spacer(Modifier.height(20.dp))
                    NaglowekSekcji(str.catalogue)
                    Text(str.catalogueNote, color = Palette.Muted, fontSize = 12.sp, lineHeight = 17.sp)
                    Spacer(Modifier.height(8.dp))
                }
                katalog.forEachIndexed { i, (nazwa, zestawy) ->
                    item(key = "dzial:$nazwa") {
                        NaglowekDzialu(
                            str = str,
                            etykieta = etykietaDzialu(i, nazwa, bezDzialu = str.catalogueOther),
                            nazwa = nazwa,
                            zestawy = zestawy,
                            otwarty = otwartyDzial == nazwa,
                            szkic = zestawy.any { it.id in szkice },
                        ) { otwartyDzial = if (otwartyDzial == nazwa) null else nazwa }
                    }
                    if (otwartyDzial == nazwa) {
                        items(zestawy, key = { it.id }) { set ->
                            // Wciecie pokazuje, ze karty naleza do rozwinietego dzialu.
                            Box(Modifier.padding(start = 10.dp)) {
                                KartaZestawu(
                                    str = str,
                                    set = set,
                                    tytul = set.shortTitle,
                                    zapisany = false,
                                    szkic = set.id in szkice,
                                ) {
                                    // Zestaw z katalogu jest tylko do odczytu: edytor otwiera
                                    // jego KOPIE, a napis mowi to, zanim uczen dotknie przycisku.
                                    PrzyciskKarty(Px.icon_plus, str.copyToMine) { onEdit(set) }
                                }
                            }
                        }
                    }
                }
                item(key = "koniec") { Spacer(Modifier.height(24.dp)) }
            }
        }
    }
}

@Composable
private fun NaglowekSekcji(tekst: String) {
    PixelText(tekst, color = Palette.Accent, glyphHeight = 10.dp)
    Spacer(Modifier.height(7.dp))
}

/**
 * Dzial katalogu na liscie zestawow: zwiniety albo rozwiniety w miejscu. Wyglada jak
 * [MenuButton], ale stan mowi tez czytnikowi ekranu, a znak "+" i "-" jest tylko dla oka.
 */
@Composable
private fun NaglowekDzialu(
    str: Str,
    etykieta: String,
    nazwa: String,
    zestawy: List<WordSet>,
    otwarty: Boolean,
    szkic: Boolean,
    onClick: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .background(Palette.Surface)
            .border(3.dp, Palette.SurfaceHigh)
            .clickable { onClick() }
            .semantics { stateDescription = if (otwarty) str.topicExpanded else str.topicCollapsed }
            .padding(horizontal = 14.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PixelImage(pixel(topicIcon(nazwa)), Modifier.size(26.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            PixelText(etykieta, color = Palette.Bone, glyphHeight = 11.dp, maxWidthDp = 200.dp)
            Spacer(Modifier.height(4.dp))
            Text(opisDzialu(str, zestawy), color = Palette.Muted, fontSize = 12.sp, lineHeight = 16.sp)
        }
        if (szkic) {
            Spacer(Modifier.width(8.dp))
            Pill(str.draftPill, Palette.Gold)
        }
        Spacer(Modifier.width(8.dp))
        PixelText(if (otwarty) "-" else "+", color = Palette.Muted, glyphHeight = 11.dp, opis = null)
    }
}

@Composable
private fun KartaZestawu(
    str: Str,
    set: WordSet,
    tytul: String,
    zapisany: Boolean,
    szkic: Boolean,
    przyciski: @Composable () -> Unit,
) {
    Box(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .background(Palette.Surface)
            .border(3.dp, if (zapisany) Palette.Accent else Palette.SurfaceHigh)
            .padding(14.dp)
    ) {
        Column(Modifier.fillMaxWidth()) {
            // Plakietki stoja NAD tytulem, a nie obok: tytul zawija sie na 220 dp i na waskim
            // ekranie plakietka obok niego ladowala na literach.
            if (zapisany || szkic) {
                Row {
                    if (zapisany) Pill(str.savedPill, Palette.Accent)
                    if (zapisany && szkic) Spacer(Modifier.width(6.dp))
                    if (szkic) Pill(str.draftPill, Palette.Gold)
                }
                Spacer(Modifier.height(7.dp))
            }
            PixelText(tytul, color = Palette.Bone, glyphHeight = 11.dp, maxWidthDp = 220.dp)
            Spacer(Modifier.height(5.dp))
            Text(
                "${str.entriesCount(set.entries.size)} · ${str.playsCount(set.timesPlayed)} · " +
                    "${set.termLanguage} → ${set.definitionLanguage}",
                color = Palette.Muted,
                fontSize = 11.sp,
            )
            Spacer(Modifier.height(11.dp))
            Row { przyciski() }
        }
    }
}

@Composable
private fun PrzyciskKarty(
    ikona: Obraz,
    napis: String,
    kolor: Color = Palette.Bone,
    obrys: Color? = Palette.Ink,
    tlo: Color = Palette.Surface,
    ramka: Color = Palette.SurfaceHigh,
    onClick: () -> Unit,
) {
    Row(
        Modifier
            .defaultMinSize(minHeight = MIN_CEL_DOTYKU)
            .background(tlo)
            .border(3.dp, ramka)
            .clickable { onClick() }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PixelImage(pixel(ikona), Modifier.size(14.dp))
        Spacer(Modifier.width(7.dp))
        PixelText(napis, color = kolor, outline = obrys, glyphHeight = 10.dp)
    }
}

// ---- set editor ------------------------------------------------------------

/** Ile po ostatniej zmianie szkic idzie na dysk: dosc dlugo, zeby nie pisac po kazdej literze. */
private const val SZKIC_PO_MS = 1_000L

/**
 * Jeden wiersz edytora. [klucz] rozroznia wiersze na ekranie (pole trzyma kursor przy SWOIM
 * wierszu, kiedy sasiedni znika), a [id] to identyfikator wpisu, z ktorego wiersz powstal:
 * dzieki niemu zapis wie, ze poprawiony wiersz to dalej to samo slowo, a wiersz dopisany w
 * miejsce skasowanego juz nie.
 */
private data class WierszEdytora(
    val klucz: Int,
    val haslo: String,
    val tlumaczenie: String,
    val id: String = "",
)

private val WierszEdytora.pusty get() = haslo.isBlank() && tlumaczenie.isBlank()

/** Czy strona ma co porownac z odpowiedzia: "€" i "?" po normalizacji sa puste. */
private fun maSlowo(strona: String) = Matching.normalize(strona).isNotEmpty()

/** Wiersz, ktory idzie do zestawu. "€ = euro" tez: w jedna strone gra umie o niego zapytac. */
private val WierszEdytora.pelny
    get() = haslo.isNotBlank() && tlumaczenie.isNotBlank() && (maSlowo(haslo) || maSlowo(tlumaczenie))

/** Ta sama regula, po ktorej zestaw trafia do GRAJ (List.playable): wystarczy jeden taki wiersz. */
private val WierszEdytora.zeSlowami get() = maSlowo(haslo) && maSlowo(tlumaczenie)

/** Wszystko, co uczen wpisal w edytorze. Osobna klasa, zeby szkic dalo sie wczytac jednym ruchem. */
private class StanEdytora(poczatek: SzkicZestawu) {
    var tytul by mutableStateOf("")
    var jezykHasel by mutableStateOf("")
    var jezykTlumaczen by mutableStateOf("")
    val wiersze = mutableStateListOf<WierszEdytora>()
    private var nastepnyKlucz = 0

    init {
        wczytaj(poczatek)
    }

    fun nowyWiersz(haslo: String = "", tlumaczenie: String = "", id: String = "") =
        WierszEdytora(nastepnyKlucz++, haslo, tlumaczenie, id)

    fun wczytaj(szkic: SzkicZestawu) {
        tytul = szkic.tytul
        jezykHasel = szkic.jezykHasel
        jezykTlumaczen = szkic.jezykTlumaczen
        wiersze.clear()
        wiersze.addAll(szkic.wiersze.map { nowyWiersz(it.haslo, it.tlumaczenie, it.id) })
        if (wiersze.isEmpty()) wiersze.add(nowyWiersz())
    }

    fun szkic(idZestawu: String?) = SzkicZestawu(
        idZestawu = idZestawu,
        tytul = tytul,
        jezykHasel = jezykHasel,
        jezykTlumaczen = jezykTlumaczen,
        wiersze = wiersze.map { WierszSzkicu(it.haslo, it.tlumaczenie, it.id) },
    )
}

/** Co stoi na gorze edytora zamiast okna dialogowego (aplikacja nie ma ani jednego). */
private enum class KartaEdytora { BRAK, NIEZAPISANE, NIEPELNE, PUSTY, BEZ_SLOW, BLAD_ZAPISU }

/** Skasowany wiersz do cofniecia: jego numer z ekranu i wiersze sprzed skasowania. */
private class Cofniecie(val numer: Int, val poprzednie: List<WierszEdytora>)

/**
 * Tresc, z ktora edytor startuje. Zestaw z katalogu otwiera sie jako KOPIA: nowy zestaw wlasny
 * z wierszami oryginalu (i ich identyfikatorami, po ktorych zapis skopiuje postep).
 */
private fun trescOtwarcia(existing: WordSet?, str: Str): SzkicZestawu {
    val pusteWiersze = List(5) { WierszSzkicu() }
    if (existing == null) return SzkicZestawu(null, "", "English", "Polski", pusteWiersze)
    return SzkicZestawu(
        idZestawu = existing.id,
        // W tytule kopii kropka srodkowa staje sie lacznikiem. Dzial zestawu wynika z tytulu
        // (WordSet.category), wiec z kropka kopia trafialaby w GRAJ do dzialu katalogu zamiast
        // do "Moich zestawow". Font bitmapowy i tak rysuje oba znaki tak samo.
        tytul = if (existing.builtIn) {
            existing.title.replace('·', '-') + " " + str.copySuffix
        } else {
            existing.title
        },
        jezykHasel = existing.termLanguage,
        jezykTlumaczen = existing.definitionLanguage,
        wiersze = existing.entries
            .map { WierszSzkicu(it.term, it.definition, it.id) }
            .ifEmpty { pusteWiersze },
    )
}

/**
 * Edytor zestawu. Zasada, ktorej pilnuje caly ten ekran: nic, co uczen wpisal, nie znika po
 * cichu. Stad karta przy wyjsciu z niezapisanymi zmianami, pytanie o wiersze wypelnione w
 * polowie, pozostanie na ekranie po nieudanym zapisie, szkic na dysku i cofanie skasowanego
 * wiersza.
 *
 * @param onSave zwraca, czy zestaw naprawde trafil na dysk. Edytor zamyka wolajacy, i tylko
 *   wtedy, gdy zapis sie udal.
 * @param szkice gdzie trzymac szkic na wypadek ubicia aplikacji; null wylacza szkice (podglady).
 */
@Composable
fun SetEditorScreen(
    str: Str,
    existing: WordSet?,
    onBack: () -> Unit,
    onSave: (WordSet) -> Boolean,
    szkice: SzkiceZestawow? = null,
) {
    val kopia = existing?.builtIn == true
    val idSzkicu = existing?.id
    val otwarty = remember { trescOtwarcia(existing, str) }
    val trescOtwarta = remember { otwarty.tresc() }
    val stan = remember { StanEdytora(otwarty) }

    var karta by remember { mutableStateOf(KartaEdytora.BRAK) }
    // Klucze wierszy, ktore przy probie zapisu nie byly pelne. Same te wiersze sa
    // czerwone: wiersz dopisywany pozniej jest w polowie pusty tylko dlatego, ze uczen go pisze.
    var oznaczone by remember { mutableStateOf(emptySet<Int>()) }
    var cofniecie by remember { mutableStateOf<Cofniecie?>(null) }
    // Szkic z poprzedniego razu. Dopoki uczen nie zdecyduje, edytor nie pokazuje pol: wpisanie
    // czegokolwiek nadpisaloby na dysku szkic, o ktory wlasnie pytamy.
    var oferowany by remember {
        mutableStateOf(szkice?.wczytaj(idSzkicu)?.takeIf { it.tresc() != trescOtwarta })
    }

    val biezacy = stan.szkic(idSzkicu)
    val zmieniony = biezacy.tresc() != trescOtwarta
    // Wiersze z jedna strona, jako pozycje na liscie. Funkcja, bo pyta o nie takze dotkniecie
    // przycisku, a ono ma widziec stan z chwili dotkniecia.
    fun niepelneWiersze() = stan.wiersze.indices.filter { !stan.wiersze[it].pusty && !stan.wiersze[it].pelny }
    val niepelne = niepelneWiersze()

    val lista = rememberLazyListState()
    val zakres = rememberCoroutineScope()
    // Numer proby zapisu, bo druga proba bez zmian stawia TE SAMA karte: bez niego lista zostawala
    // na dole i ZAPISZ wygladal na martwy.
    var probaZapisu by remember { mutableIntStateOf(0) }
    LaunchedEffect(karta, probaZapisu) {
        // Karta stoi na gorze listy, a uczen bywa wtedy przy trzydziestym wierszu.
        if (karta != KartaEdytora.BRAK) lista.scrollToItem(0)
    }
    // Zestaw jest juz na dysku, a szkic skasowany. Zapis szkicu, ktory czekal w tym czasie na swoja
    // sekunde, nie moze go przywrocic.
    var zapisany by remember { mutableStateOf(false) }

    if (szkice != null && oferowany == null) {
        // Szkic idzie na dysk chwile po ostatniej zmianie i tylko wtedy, gdy rozni sie od tego,
        // co zostalo otwarte. Gdy uczen wrocil do stanu wyjsciowego, stary szkic znika: inaczej
        // nastepne otwarcie proponowaloby przywrocenie czegos, co sam cofnal.
        LaunchedEffect(biezacy) {
            delay(SZKIC_PO_MS)
            if (zapisany) return@LaunchedEffect
            if (zmieniony) szkice.zapisz(biezacy) else szkice.usun(idSzkicu)
        }
        // Zejscie w tlo zapisuje od razu: system moze ubic gre, zanim minie sekunda, a uczen
        // wychodzi z edytora najczesciej wlasnie po to, zeby sprawdzic slowo w slowniku.
        val wlasciciel = LocalLifecycleOwner.current
        val naStop by rememberUpdatedState {
            when {
                zapisany -> Unit
                zmieniony -> szkice.zapisz(biezacy)
                else -> szkice.usun(idSzkicu)
            }
        }
        DisposableEffect(wlasciciel) {
            val obserwator = LifecycleEventObserver { _, zdarzenie ->
                if (zdarzenie == Lifecycle.Event.ON_STOP) naStop()
            }
            wlasciciel.lifecycle.addObserver(obserwator)
            onDispose { wlasciciel.lifecycle.removeObserver(obserwator) }
        }
    }

    /** Kazda zmiana tresci: karta i pasek cofania dotyczyly stanu sprzed niej, wiec znikaja. */
    fun zmien(zmiana: () -> Unit) {
        zmiana()
        karta = KartaEdytora.BRAK
        cofniecie = null
    }

    /**
     * Do zestawu ida tylko wiersze pelne: na tym, ze kazdy wpis ma obie strony, stoja wszystkie
     * tryby gry i plan dnia. Wiersz z jedna strona nie odpada jednak po cichu: zapis staje i
     * pyta, a uczen sam wybiera, czy go uzupelni, czy zapisze bez niego.
     */
    fun zapisz(bezNiepelnych: Boolean = false) {
        // Drugie dotkniecie, ktore czekalo na koniec zapisu, zapisaloby drugi taki sam zestaw.
        if (zapisany) return
        val pelne = stan.wiersze.filter { it.pelny }
        probaZapisu++
        when {
            niepelneWiersze().isNotEmpty() && !bezNiepelnych -> {
                oznaczone = niepelneWiersze().map { stan.wiersze[it].klucz }.toSet()
                karta = KartaEdytora.NIEPELNE
            }
            pelne.isEmpty() -> karta = KartaEdytora.PUSTY
            // Taki zestaw zapisywal sie, a w GRAJ go nie bylo i nic nie mowilo, dlaczego.
            pelne.none { it.zeSlowami } -> karta = KartaEdytora.BEZ_SLOW
            else -> {
                // Zestaw wlasny, ktory edytor poprawia; null przy nowym zestawie i przy kopii.
                val poprawiany = existing?.takeUnless { kopia }
                val teraz = currentTimeMillis()
                val zestaw = WordSet(
                    id = poprawiany?.id ?: "user-$teraz",
                    title = stan.tytul.trim().ifBlank { str.untitledSet },
                    termLanguage = stan.jezykHasel.trim().ifBlank { "?" },
                    definitionLanguage = stan.jezykTlumaczen.trim().ifBlank { "?" },
                    entries = pelne.map {
                        // Kopia oddaje identyfikatory katalogu: po nich Repository kopiuje
                        // postep i samo nadaje wlasne. W zestawie wlasnym nowy wiersz dostaje
                        // identyfikator juz tutaj, zeby zapis nie dopasowal go po numerze
                        // wiersza do slowa, ktore uczen przed chwila skasowal.
                        val id = if (kopia) it.id else it.id.ifBlank { EntryId.newUserId() }
                        Entry(it.haslo.trim(), it.tlumaczenie.trim(), id)
                    },
                    builtIn = false,
                    createdAt = poprawiany?.createdAt ?: teraz,
                    timesPlayed = poprawiany?.timesPlayed ?: 0,
                )
                if (onSave(zestaw)) {
                    zapisany = true
                    szkice?.usun(idSzkicu)
                } else {
                    karta = KartaEdytora.BLAD_ZAPISU
                }
            }
        }
    }

    // Wstecz (przycisk i gest systemu) nie wychodzi z niezapisanymi zmianami. Przy otwartej
    // karcie wstecz ja zamyka, tak jak zamyka sie okno: wyjsc bez zapisu mozna tylko przyciskiem.
    fun wstecz() {
        when {
            oferowany != null -> onBack()
            stan.szkic(idSzkicu).tresc() == trescOtwarta -> {
                // Uczen sam wrocil do stanu wyjsciowego: szkic sprzed cofniecia nie ma czekac
                // na nastepne otwarcie, a wyjscie nie da mu sekundy na skasowanie sie.
                szkice?.usun(idSzkicu)
                onBack()
            }
            karta == KartaEdytora.NIEZAPISANE -> karta = KartaEdytora.BRAK
            else -> karta = KartaEdytora.NIEZAPISANE
        }
    }
    BackHandler { wstecz() }

    val naglowek = when {
        existing == null -> str.createSet
        kopia -> str.copySet
        else -> str.editSet
    }
    ScreenScaffold(naglowek, { wstecz() }, str.back) {
        val szkic = oferowany
        if (szkic != null) {
            KomunikatEdytora(
                tekst = str.draftFound,
                dopisek = str.draftSummary(szkic.tytul, szkic.tresc().wiersze.size),
                ramka = Palette.Accent,
            ) {
                PrimaryButton(str.restoreDraft, Modifier.fillMaxWidth()) {
                    // Identyfikator wiersza ma sens tylko wtedy, gdy dalej wskazuje wpis tego
                    // zestawu; inaczej wiersz jest po prostu nowy.
                    val znane = existing?.entries?.map { it.id }?.toSet().orEmpty()
                    stan.wczytaj(
                        szkic.copy(wiersze = szkic.wiersze.map { if (it.id in znane) it else it.copy(id = "") }),
                    )
                    oferowany = null
                }
                Spacer(Modifier.height(8.dp))
                GhostButton(str.discardDraft, Modifier.fillMaxWidth()) {
                    szkice?.usun(idSzkicu)
                    oferowany = null
                }
            }
            return@ScreenScaffold
        }

        // Stale pozycje listy: 0 karta, 1 tytul, 2 jezyki, wiersze od 3. Przewijanie do wiersza
        // liczy od tej trojki.
        LazyColumn(Modifier.fillMaxSize(), state = lista) {
            item(key = "karta") {
                when {
                    karta == KartaEdytora.NIEZAPISANE -> KomunikatEdytora(str.unsavedChanges, Palette.Gold) {
                        PrimaryButton(str.save, Modifier.fillMaxWidth().testTag(TAG_EDYTOR_KARTA_ZAPISZ)) {
                            zapisz()
                        }
                        Spacer(Modifier.height(8.dp))
                        GhostButton(str.discardChanges, Modifier.fillMaxWidth()) {
                            szkice?.usun(idSzkicu)
                            onBack()
                        }
                        Spacer(Modifier.height(8.dp))
                        GhostButton(str.backToEditing, Modifier.fillMaxWidth()) {
                            karta = KartaEdytora.BRAK
                        }
                    }
                    karta == KartaEdytora.NIEPELNE && niepelne.isNotEmpty() -> {
                        val saPelne = stan.wiersze.any { it.pelny }
                        KomunikatEdytora(
                            tekst = str.incompleteRows(niepelne.map { it + 1 }),
                            dopisek = if (saPelne) null else str.needTwoEntries,
                            ramka = Palette.Danger,
                        ) {
                            PrimaryButton(str.fillInRows, Modifier.fillMaxWidth()) {
                                karta = KartaEdytora.BRAK
                                // Do pierwszego z nich, z jednym wierszem zapasu nad nim.
                                val pierwszy = niepelneWiersze().firstOrNull() ?: 0
                                zakres.launch { lista.scrollToItem(2 + pierwszy) }
                            }
                            if (saPelne) {
                                Spacer(Modifier.height(8.dp))
                                GhostButton(str.saveWithoutRows(niepelne.size), Modifier.fillMaxWidth()) {
                                    zapisz(bezNiepelnych = true)
                                }
                            }
                        }
                    }
                    karta == KartaEdytora.PUSTY -> KomunikatEdytora(str.needTwoEntries, Palette.Danger) {}
                    karta == KartaEdytora.BEZ_SLOW -> KomunikatEdytora(str.needWordRow, Palette.Danger) {}
                    karta == KartaEdytora.BLAD_ZAPISU -> KomunikatEdytora(str.setNotSaved, Palette.Danger) {
                        PrimaryButton(str.save, Modifier.fillMaxWidth().testTag(TAG_EDYTOR_KARTA_ZAPISZ)) {
                            zapisz()
                        }
                    }
                }
            }
            item(key = "tytul") {
                if (kopia) {
                    InfoCard(str.copyNote)
                    Spacer(Modifier.height(12.dp))
                }
                Text(str.setTitle, color = Palette.Muted, fontSize = 12.sp)
                Spacer(Modifier.height(5.dp))
                FieldInput(
                    stan.tytul, { zmien { stan.tytul = it } },
                    placeholder = "...", modifier = Modifier.fillMaxWidth(), fontSize = 16,
                    opis = str.setTitle,
                )
                Spacer(Modifier.height(14.dp))
            }
            item(key = "jezyki") {
                Row(verticalAlignment = Alignment.Bottom) {
                    Column(Modifier.weight(1f)) {
                        PixelText(str.terms, color = Palette.Accent, glyphHeight = 9.dp)
                        Spacer(Modifier.height(4.dp))
                        FieldInput(
                            stan.jezykHasel, { zmien { stan.jezykHasel = it } },
                            modifier = Modifier.fillMaxWidth(), fontSize = 12,
                            opis = str.termLanguage,
                        )
                    }
                    if (kopia) {
                        // Kopia z katalogu nie zamienia stron: postep kopiuje sie przy zapisie
                        // kierunek w kierunek. Strony zamienia sie w zapisanym zestawie wlasnym.
                        Spacer(Modifier.width(7.dp))
                    } else {
                        Box(
                            Modifier
                                .padding(horizontal = 7.dp)
                                .defaultMinSize(minWidth = MIN_CEL_DOTYKU, minHeight = MIN_CEL_DOTYKU)
                                .background(Palette.Surface)
                                .border(2.dp, Palette.SurfaceHigh)
                                .clickable(role = Role.Button) {
                                    zmien {
                                        val t = stan.jezykHasel
                                        stan.jezykHasel = stan.jezykTlumaczen
                                        stan.jezykTlumaczen = t
                                        for (i in stan.wiersze.indices) {
                                            val w = stan.wiersze[i]
                                            stan.wiersze[i] =
                                                w.copy(haslo = w.tlumaczenie, tlumaczenie = w.haslo)
                                        }
                                    }
                                }
                                .semantics { contentDescription = str.swapLanguages },
                            contentAlignment = Alignment.Center,
                        ) {
                            // Zwykla czcionka: bitmapowa nie ma "<" ani ">" (podstawia "/"), wiec
                            // przycisk zamiany stron czytal sie jako "//". Sam znak nic nie mowi
                            // czytnikowi ekranu, dlatego nazwe niesie przycisk, a znak jest dla oka.
                            Text(
                                "⇄",
                                color = Palette.Bone,
                                fontSize = 20.sp,
                                modifier = Modifier.clearAndSetSemantics { },
                            )
                        }
                    }
                    Column(Modifier.weight(1f)) {
                        PixelText(str.definitions, color = Palette.Accent, glyphHeight = 9.dp)
                        Spacer(Modifier.height(4.dp))
                        FieldInput(
                            stan.jezykTlumaczen, { zmien { stan.jezykTlumaczen = it } },
                            modifier = Modifier.fillMaxWidth(), fontSize = 12,
                            opis = str.definitionLanguage,
                        )
                    }
                }
                if (!kopia) {
                    Spacer(Modifier.height(5.dp))
                    Text(str.swapLanguages, color = Palette.Muted, fontSize = 10.sp)
                }
                Spacer(Modifier.height(12.dp))
            }

            itemsIndexed(stan.wiersze, key = { _, w -> w.klucz }) { index, wiersz ->
                PasekCofania(str, cofniecie?.takeIf { it.numer == index + 1 }) {
                    stan.wiersze.clear()
                    stan.wiersze.addAll(it.poprzednie)
                    cofniecie = null
                }
                // Wiersz szukamy po kluczu, a nie po numerze z chwili rysowania: numer zmienia
                // sie, gdy znika wiersz nad nim.
                fun zmienWiersz(zmiana: (WierszEdytora) -> WierszEdytora) = zmien {
                    val i = stan.wiersze.indexOfFirst { it.klucz == wiersz.klucz }
                    if (i >= 0) stan.wiersze[i] = zmiana(stan.wiersze[i])
                }
                WierszPol(
                    str = str,
                    numer = index + 1,
                    wiersz = wiersz,
                    oznacz = wiersz.klucz in oznaczone,
                    onHaslo = { tekst -> zmienWiersz { it.copy(haslo = tekst) } },
                    onTlumaczenie = { tekst -> zmienWiersz { it.copy(tlumaczenie = tekst) } },
                    onUsun = {
                        val i = stan.wiersze.indexOfFirst { it.klucz == wiersz.klucz }
                        if (i >= 0) {
                            val przed = stan.wiersze.toList()
                            val usuniety = stan.wiersze.removeAt(i)
                            // Ostatniego wiersza nie ma czym zastapic, wiec zostaje po nim pusty.
                            if (stan.wiersze.isEmpty()) stan.wiersze.add(stan.nowyWiersz())
                            karta = KartaEdytora.BRAK
                            // Kasowanie jest natychmiastowe, ale wiersz z tekstem da sie cofnac,
                            // dopoki uczen nie zrobi nastepnej zmiany.
                            cofniecie = if (usuniety.pusty) null else Cofniecie(i + 1, przed)
                        }
                    },
                )
            }

            item(key = "stopka") {
                PasekCofania(str, cofniecie?.takeIf { it.numer > stan.wiersze.size }) {
                    stan.wiersze.clear()
                    stan.wiersze.addAll(it.poprzednie)
                    cofniecie = null
                }
                Spacer(Modifier.height(10.dp))
                GhostButton(str.addRow) { zmien { stan.wiersze.add(stan.nowyWiersz()) } }
                Spacer(Modifier.height(10.dp))
                InfoCard(str.commaHint)
                Spacer(Modifier.height(14.dp))
                PrimaryButton(str.save, Modifier.fillMaxWidth().testTag(TAG_EDYTOR_ZAPISZ)) { zapisz() }
                // Po nieudanym zapisie App rysuje na dole ekranu ogolny komunikat. Zapas miejsca
                // pozwala wtedy przewinac ZAPISZ ponad niego.
                Spacer(Modifier.height(if (karta == KartaEdytora.BLAD_ZAPISU) 140.dp else 40.dp))
            }
        }
    }
}

/** Karta na gorze edytora: komunikat i przyciski pod nim, jeden pod drugim. */
@Composable
private fun KomunikatEdytora(
    tekst: String,
    ramka: Color,
    dopisek: String? = null,
    przyciski: @Composable () -> Unit,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .background(Palette.Surface)
            .border(3.dp, ramka)
            .padding(12.dp)
    ) {
        Text(
            tekst,
            color = Palette.Bone,
            fontSize = 14.sp,
            lineHeight = 19.sp,
            // Karta pojawia sie sama, po dotknieciu czegos innego: czytnik ekranu ma ja oglosic.
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
        if (dopisek != null) {
            Spacer(Modifier.height(4.dp))
            Text(dopisek, color = Palette.Muted, fontSize = 12.sp, lineHeight = 17.sp)
        }
        Spacer(Modifier.height(10.dp))
        przyciski()
    }
    Spacer(Modifier.height(12.dp))
}

@Composable
private fun PasekCofania(str: Str, cofniecie: Cofniecie?, onCofnij: (Cofniecie) -> Unit) {
    if (cofniecie == null) return
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp)
            .background(Palette.Surface)
            .border(2.dp, Palette.SurfaceHigh)
            .padding(start = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            str.rowDeleted(cofniecie.numer),
            color = Palette.Bone,
            fontSize = 13.sp,
            modifier = Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
        )
        GhostButton(str.undo) { onCofnij(cofniecie) }
    }
}

@Composable
private fun WierszPol(
    str: Str,
    numer: Int,
    wiersz: WierszEdytora,
    oznacz: Boolean,
    onHaslo: (String) -> Unit,
    onTlumaczenie: (String) -> Unit,
    onUsun: () -> Unit,
) {
    // Oznaczamy dopiero po probie zapisu: w trakcie pisania kazdy wiersz jest przez chwile
    // wypelniony w polowie i czerwona ramka przy kazdej literze tylko by przeszkadzala.
    fun blad(strona: String, druga: String, brak: String): String? = when {
        !oznacz || wiersz.pusty || wiersz.pelny -> null
        strona.isBlank() -> brak
        druga.isBlank() -> null
        else -> str.onlySymbols
    }
    val bladHasla = blad(wiersz.haslo, wiersz.tlumaczenie, str.missingTerm)
    val bladTlumaczenia = blad(wiersz.tlumaczenie, wiersz.haslo, str.missingDefinition)
    Column(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "$numer",
                color = Palette.Muted,
                fontSize = 11.sp,
                modifier = Modifier.width(20.dp),
            )
            FieldInput(
                wiersz.haslo, onHaslo, modifier = Modifier.weight(1f),
                opis = str.termLabel(numer), blad = bladHasla,
            )
            Spacer(Modifier.width(6.dp))
            FieldInput(
                wiersz.tlumaczenie, onTlumaczenie, modifier = Modifier.weight(1f),
                opis = str.definitionLabel(numer),
                blad = bladTlumaczenia,
            )
            Box(
                Modifier
                    .size(MIN_CEL_DOTYKU)
                    .clickable(role = Role.Button) { onUsun() }
                    .semantics { contentDescription = str.deleteRow(numer) },
                contentAlignment = Alignment.Center,
            ) {
                PixelImage(pixel(Px.cross), Modifier.size(15.dp))
            }
        }
        (bladHasla ?: bladTlumaczenia)?.let { opisBledu ->
            // Napis obok czerwonej ramki: sam kolor nie mowi, czego brakuje, a czesc uczniow
            // czerwieni od szarosci nie odroznia.
            Text(
                opisBledu,
                color = Palette.Danger,
                fontSize = 12.sp,
                modifier = Modifier.padding(start = 20.dp, top = 2.dp),
            )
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
    /** Lokalny dzien z kalendarza: tylko do zdania, ze ustawiona data matury juz minela. */
    dzienKalendarza: Int = Kalendarz.dzienLokalny(currentTimeMillis(), przesuniecieStrefyMs(currentTimeMillis())),
) {
    ScreenScaffold(str.options, onBack, str.back) {
        LazyColumn(Modifier.fillMaxSize()) {
            item { OpcjeNauki(options, str.lang, dzienKalendarza, onChange) }
            item {
                OptionRow(
                    str.sound,
                    icon = if (options.soundEnabled) Px.icon_sound_on else Px.icon_sound_off,
                ) {
                    Toggle(options.soundEnabled, str.sound) { onChange(options.copy(soundEnabled = it)) }
                }
                OptionRow(
                    str.systemKeyboard,
                    icon = Px.icon_settings,
                    subtitle = str.systemKeyboardHint,
                ) {
                    Toggle(options.systemKeyboard, str.systemKeyboard) { onChange(options.copy(systemKeyboard = it)) }
                }
                OptionRow(str.lives, icon = Px.heart) {
                    Stepper(options.lives, 1, 9, str.lives, str.lang) { onChange(options.copy(lives = it)) }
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

/** Cel dnia i data matury. Osobny komponent, zeby dalo sie go obejrzec i przetestowac samego. */
@Composable
internal fun OpcjeNauki(options: Options, lang: UiLanguage, dzienKalendarza: Int, onChange: (Options) -> Unit) {
    val g = remember(lang) { GryStr(lang) }
    val cel = Nagrody.celDnia(options.celDnia)
    Column(Modifier.fillMaxWidth()) {
        OptionRow(g.celDnia, icon = Px.ring_04) {
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Nagrody.CELE_DNIA.forEach { c -> ChoiceChip("$c XP", cel == c) { onChange(options.copy(celDnia = c)) } }
            }
        }
        InfoCard(g.celDniaOpis)
        OptionRow(g.odliczanie, icon = Px.icon_clock) {
            Toggle(options.odliczanie, g.odliczanie) { onChange(options.copy(odliczanie = it)) }
        }
        if (options.odliczanie) {
            val data = Kalendarz.data(options.maturaDzien)
            fun ustaw(rok: Int, miesiac: Int, dzien: Int) =
                onChange(options.copy(maturaDzien = Kalendarz.dzienEpoki(Kalendarz.popraw(rok, miesiac, dzien))))
            OptionRow(g.dzien, icon = Px.icon_target) {
                Stepper(data.dzien, 1, Kalendarz.dniWMiesiacu(data.rok, data.miesiac), g.dzien, lang) {
                    ustaw(data.rok, data.miesiac, it)
                }
            }
            OptionRow(g.miesiac, icon = Px.icon_target) {
                Stepper(data.miesiac, 1, 12, g.miesiac, lang, napis = g.skrotMiesiaca(data.miesiac)) { ustaw(data.rok, it, data.dzien) }
            }
            OptionRow(g.rok, icon = Px.icon_target) {
                Stepper(data.rok, 2026, 2032, g.rok, lang) { ustaw(it, data.miesiac, data.dzien) }
            }
            InfoCard(if (options.maturaDzien < dzienKalendarza) g.dataMinela else g.dataMaturyOpis)
        }
        Spacer(Modifier.height(14.dp))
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
private fun Toggle(on: Boolean, nazwa: String, onChange: (Boolean) -> Unit) {
    Box(
        Modifier
            .defaultMinSize(minWidth = MIN_CEL_DOTYKU, minHeight = MIN_CEL_DOTYKU)
            .background(if (on) Palette.Accent else Palette.Surface)
            .border(2.dp, Palette.Ink)
            // Samo "ON" nie mowi czytnikowi ekranu, co jest wlaczone, a stan niesie rola przelacznika.
            .toggleable(value = on, role = Role.Switch, onValueChange = onChange)
            .semantics { contentDescription = nazwa }
            .padding(horizontal = 16.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center,
    ) {
        PixelText(
            if (on) "ON" else "OFF",
            color = if (on) Palette.Ink else Palette.Muted, outline = null, glyphHeight = 9.dp, opis = null,
        )
    }
}

@Composable
private fun Stepper(
    value: Int,
    min: Int,
    max: Int,
    co: String,
    lang: UiLanguage,
    napis: String = "$value",
    onChange: (Int) -> Unit,
) {
    val g = remember(lang) { GryStr(lang) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        StepButton("-", g.mniej(co)) { if (value > min) onChange(value - 1) }
        PixelText(napis, color = Palette.Bone, glyphHeight = 13.dp, modifier = Modifier.padding(horizontal = 14.dp))
        StepButton("+", g.wiecej(co)) { if (value < max) onChange(value + 1) }
    }
}

/** [opis] dla czytnika ekranu: sam znak "+" przy czterech licznikach nie mowi, co rosnie. */
@Composable
private fun StepButton(label: String, opis: String, onClick: () -> Unit) {
    Box(
        Modifier
            .defaultMinSize(minWidth = MIN_CEL_DOTYKU, minHeight = MIN_CEL_DOTYKU)
            .background(Palette.Surface)
            .border(2.dp, Palette.SurfaceHigh)
            .clickable { onClick() }
            .semantics { contentDescription = opis }
            .padding(horizontal = 12.dp, vertical = 5.dp),
        contentAlignment = Alignment.Center,
    ) {
        PixelText(label, color = Palette.Bone, glyphHeight = 13.dp, opis = null)
    }
}

@Composable
private fun ChoiceChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .defaultMinSize(minWidth = MIN_CEL_DOTYKU, minHeight = MIN_CEL_DOTYKU)
            .background(if (selected) Palette.Accent else Palette.Surface)
            .border(2.dp, if (selected) Palette.Ink else Palette.SurfaceHigh)
            // selectable, a nie clickable: wybor byl widac tylko po kolorze, wiec czytnik
            // ekranu czytal "TRAWA, NOC, PIASEK" i nie mowil, ktore z nich jest ustawione.
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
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
            // Jak w ChoiceChip: stan wyboru idzie do czytnika ekranu, nie tylko do oka.
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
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
