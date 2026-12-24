package com.matura.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.matura.app.data.BuiltInSets
import com.matura.app.learn.Attempt
import com.matura.app.learn.KategoriaDzialu
import com.matura.app.learn.Podsumowanie
import com.matura.app.learn.PostepDzialu
import com.matura.app.learn.Srs
import com.matura.app.learn.TekstyDzialu
import com.matura.app.learn.TekstyRundy
import com.matura.app.learn.WynikRundy
import com.matura.app.model.Direction
import com.matura.app.model.Entry
import com.matura.app.model.Options
import com.matura.app.model.WordProgress
import com.matura.app.model.WordSet

/** Kolor segmentu paska proporcji. Zielen jest tylko dla utrwalonych — nagroda ma byc jedna. */
private fun kolorSegmentu(kategoria: KategoriaDzialu): Color = when (kategoria) {
    KategoriaDzialu.NOWE -> Palette.Dim
    KategoriaDzialu.DO_POWTORKI -> Palette.Gold
    KategoriaDzialu.W_NAUCE -> Palette.Cyan
    KategoriaDzialu.UTRWALONE -> Palette.Accent
}

/** Kolor plakietki z tekstem — na tle Palette.Ink Palette.Muted trzyma kontrast WCAG AA (5,33:1). */
private fun kolorPlakietki(kategoria: KategoriaDzialu): Color = when (kategoria) {
    KategoriaDzialu.NOWE -> Palette.Muted
    KategoriaDzialu.DO_POWTORKI -> Palette.Gold
    KategoriaDzialu.W_NAUCE -> Palette.Cyan
    KategoriaDzialu.UTRWALONE -> Palette.Accent
}

/**
 * Ślad jednej rundy dla [PodsumowanieRundy], kluczowany licznikiem restartu ("JESZCZE RAZ").
 *
 * Liczy [po] lokalnie przez [Srs.applyTo] równolegle z przekazaniem próby do [onAttempt]:
 *  - ekran nadal nie zna [com.matura.app.data.Repository] i działa w testach bez dysku,
 *  - pierwsza klatka KONIEC GRY widzi gotowe [po] zanim LaunchedEffect zdąży zawołać onFinished,
 *  - przy "JESZCZE RAZ" ([kluczRundy] rośnie) nowe [przed] bierze świeży stan po poprzedniej rundzie.
 */
class SladRundy internal constructor(
    val przed: Map<String, WordProgress>,
    poStart: Map<String, WordProgress>,
    private val dzis: Int,
    private val onAttempt: () -> ((Attempt) -> Unit),
) {
    var po by mutableStateOf(poStart)
        private set
    val proby = mutableStateListOf<Attempt>()
    var poprawkaPominieta by mutableStateOf(false)

    fun zanotuj(proba: Attempt) {
        proby += proba
        if (proba.entryId.isNotBlank() && proba.direction != Direction.RANDOM) {
            po = Srs.applyTo(po, proba, dzis)
        }
        onAttempt()(proba)
    }
}

@Composable
fun rememberSladRundy(
    kluczRundy: Any,
    progress: Map<String, WordProgress>,
    today: Int,
    onAttempt: (Attempt) -> Unit,
): SladRundy {
    val aktualnyZapis by rememberUpdatedState(onAttempt)
    var ostatniePo by remember { mutableStateOf(progress) }
    val startRundy = if (progress !== ostatniePo && progress.size > ostatniePo.size) progress else ostatniePo
    return remember(kluczRundy) {
        SladRundy(
            przed = startRundy,
            poStart = startRundy,
            dzis = today,
            onAttempt = { aktualnyZapis },
        )
    }.also { ostatniePo = it.po }
}

/**
 * Wspolne wyliczenie i wyswietlenie [PodsumowanieRundy] dla ekranu koncowego dowolnego z 4 trybow.
 */
@Composable
fun BlokNaukiPoRundzie(
    slad: SladRundy,
    set: WordSet,
    options: Options,
    today: Int,
    str: Str,
    onPopraw: ((List<Entry>) -> Unit)? = null,
    modifier: Modifier = Modifier,
    /** Falsz, gdy ekran pokazal juz te same slowa wlasna lista (tryb klasyczny). */
    zListaSlow: Boolean = true,
) {
    val zakres = remember(set) { set.entries.map { it.id } }
    val wynik = Podsumowanie.rundy(
        proby = slad.proby,
        przed = slad.przed,
        po = slad.po,
        zakres = zakres,
        kierunek = options.direction,
        dzis = today,
    )
    val postep = if (set.id == BuiltInSets.MIX_ID) {
        null
    } else {
        Podsumowanie.dzialu(
            progress = slad.po,
            entryIds = zakres,
            kierunek = options.direction,
            dzis = today,
        )
    }
    val wpisyPoprawki = if (slad.poprawkaPominieta || onPopraw == null || wynik.doPoprawki.isEmpty()) {
        emptyList()
    } else {
        val mapa = remember(set) { set.entries.associateBy { it.id } }
        wynik.doPoprawki.mapNotNull { mapa[it] }
    }
    // Pytanie RAZEM z odpowiedzia, w kierunku, w ktorym padlo: to jest chwila, w ktorej uczen
    // chce wiedziec, jak bylo dobrze, a sama lista pytan tylko przypominala o pomylce.
    val etykietyPoprawki = wpisyPoprawki.map { e ->
        val kierunek = slad.proby.lastOrNull { it.entryId == e.id }?.direction ?: options.direction
        if (kierunek == Direction.DEF_TO_TERM) "${e.definition} = ${e.term}" else "${e.term} = ${e.definition}"
    }

    // Poprawka jest runda pisana. Gdy zadnego z tych slow nie da sie wpisac, zostaja same pary
    // slow do powtorki: przycisk ruszalby runde, w ktorej nie ma czego zagrac.
    val daSiePoprawic = onPopraw != null &&
        doRundyPisanej(wpisyPoprawki, kierunekPoprawki(options), options.systemKeyboard).isNotEmpty()

    PodsumowanieRundy(
        wynik = wynik,
        teksty = str.tekstyRundy(),
        naglowek = str.roundSummaryHeader,
        modifier = modifier,
        postep = postep,
        tekstyDzialu = str.tekstyDzialu(),
        slowaDoPoprawki = etykietyPoprawki,
        pokazSlowa = zListaSlow,
        naglowekPoprawki = if (daSiePoprawic) str.roundRetryHeader else str.toReview,
        etykietaPoprawki = str.roundRetryStart,
        etykietaPominiecia = str.roundRetrySkip,
        onPopraw = if (daSiePoprawic) ({ onPopraw?.invoke(wpisyPoprawki) }) else null,
        onPomin = if (wpisyPoprawki.isNotEmpty() && onPopraw != null) ({ slad.poprawkaPominieta = true }) else null,
    )
}

/**
 * Blok "co ta runda zrobila dla nauki", do postawienia OBOK wyniku gry na ekranie koncowym.
 *
 * To jest KOMPONENT, a nie ekran: nie ma wlasnego tla na caly ekran, nie zna repozytorium i
 * niczego nie zapisuje. Wolajacy podaje policzone liczby ([Podsumowanie.rundy],
 * [Podsumowanie.dzialu]) i gotowe teksty w swoim jezyku — dzieki temu ten sam blok wchodzi we
 * wszystkie cztery tryby, a kazdy z nich zachowuje swoj wlasny uklad punktow i przyciskow.
 */
@Composable
fun PodsumowanieRundy(
    wynik: WynikRundy,
    teksty: TekstyRundy,
    naglowek: String,
    modifier: Modifier = Modifier,
    postep: PostepDzialu? = null,
    tekstyDzialu: TekstyDzialu? = null,
    slowaDoPoprawki: List<String> = emptyList(),
    naglowekPoprawki: String = "",
    etykietaPoprawki: String = "",
    etykietaPominiecia: String = "",
    onPopraw: (() -> Unit)? = null,
    onPomin: (() -> Unit)? = null,
    pokazSlowa: Boolean = true,
) {
    Column(
        modifier
            .fillMaxWidth()
            .background(Palette.Surface)
            .border(2.dp, Palette.SurfaceHigh)
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        PixelText(naglowek, color = Palette.Accent, glyphHeight = 9.dp)
        Spacer(Modifier.height(9.dp))

        Podsumowanie.linie(wynik, teksty).forEachIndexed { i, linia ->
            if (i > 0) Spacer(Modifier.height(5.dp))
            Text(linia, color = Palette.Bone, fontSize = 13.sp, lineHeight = 18.sp)
        }

        if (postep != null && tekstyDzialu != null && postep.wszystkie > 0) {
            Spacer(Modifier.height(13.dp))
            PostepDzialuBlok(postep, tekstyDzialu)
        }

        if (slowaDoPoprawki.isNotEmpty() &&
            (onPopraw != null || pokazSlowa) &&
            onPomin != null &&
            etykietaPoprawki.isNotBlank() &&
            etykietaPominiecia.isNotBlank()
        ) {
            Spacer(Modifier.height(13.dp))
            PoprawkaBlok(
                slowa = if (pokazSlowa) slowaDoPoprawki else emptyList(),
                naglowek = naglowekPoprawki,
                etykietaPoprawki = etykietaPoprawki,
                etykietaPominiecia = etykietaPominiecia,
                onPopraw = onPopraw,
                onPomin = onPomin,
            )
        }
    }
}

@Composable
private fun PostepDzialuBlok(postep: PostepDzialu, teksty: TekstyDzialu) {
    PixelText(teksty.naglowek, color = Palette.Muted, glyphHeight = 8.dp)
    Spacer(Modifier.height(7.dp))

    PasekDzialu(postep)

    Spacer(Modifier.height(8.dp))
    Row(Modifier.fillMaxWidth()) {
        Pill("${teksty.nowe} ${postep.nowe}", kolorPlakietki(KategoriaDzialu.NOWE))
        Spacer(Modifier.width(8.dp))
        Pill("${teksty.wNauce} ${postep.wNauce}", kolorPlakietki(KategoriaDzialu.W_NAUCE))
    }
    Spacer(Modifier.height(6.dp))
    Row(Modifier.fillMaxWidth()) {
        Pill("${teksty.doPowtorki} ${postep.doPowtorki}", kolorPlakietki(KategoriaDzialu.DO_POWTORKI))
        Spacer(Modifier.width(8.dp))
        Pill("${teksty.utrwalone} ${postep.utrwalone}", kolorPlakietki(KategoriaDzialu.UTRWALONE))
    }
}

/** Cztery segmenty dzialu. Utrwalone od lewej: pasek ma ROSNAC od poczatku, jak kazdy pasek postepu. */
@Composable
internal fun PasekDzialu(postep: PostepDzialu, modifier: Modifier = Modifier, wysokosc: Dp = 10.dp) {
    Row(
        modifier
            .fillMaxWidth()
            .height(wysokosc)
            .border(2.dp, Palette.Ink)
    ) {
        Segment(postep.utrwalone, KategoriaDzialu.UTRWALONE)
        Segment(postep.wNauce, KategoriaDzialu.W_NAUCE)
        Segment(postep.doPowtorki, KategoriaDzialu.DO_POWTORKI)
        Segment(postep.nowe, KategoriaDzialu.NOWE)
    }
}

@Composable
private fun RowScope.Segment(ile: Int, kategoria: KategoriaDzialu) {
    if (ile > 0) {
        Box(
            Modifier
                .weight(ile.toFloat())
                .fillMaxHeight()
                .background(kolorSegmentu(kategoria))
        )
    }
}

@Composable
private fun PoprawkaBlok(
    slowa: List<String>,
    naglowek: String,
    etykietaPoprawki: String,
    etykietaPominiecia: String,
    onPopraw: (() -> Unit)?,
    onPomin: () -> Unit,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .background(Palette.Ink)
            .border(2.dp, Palette.Gold)
            .padding(horizontal = 11.dp, vertical = 10.dp)
    ) {
        PixelText(naglowek, color = Palette.Gold, glyphHeight = 8.dp)
        Spacer(Modifier.height(6.dp))
        slowa.forEachIndexed { i, para ->
            if (i > 0) Spacer(Modifier.height(4.dp))
            Text(para, color = Palette.Bone, fontSize = 14.sp, lineHeight = 19.sp)
        }
        if (onPopraw == null) return@Column
        Spacer(Modifier.height(11.dp))
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            PrimaryButton(etykietaPoprawki, Modifier.weight(1f), onClick = onPopraw)
            Spacer(Modifier.width(10.dp))
            GhostButton(etykietaPominiecia, Modifier.weight(1f), onClick = onPomin)
        }
    }
}
