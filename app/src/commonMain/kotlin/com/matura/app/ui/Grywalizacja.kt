package com.matura.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.matura.app.game.FlashKind
import com.matura.app.learn.Attempt
import com.matura.app.learn.Etap
import com.matura.app.learn.GrupaOdznak
import com.matura.app.learn.Liczniki
import com.matura.app.learn.NagrodaRundy
import com.matura.app.learn.Nagrody
import com.matura.app.learn.Odznaka
import com.matura.app.learn.Odznaki
import com.matura.app.learn.Podpisy
import com.matura.app.learn.PostepDzialu
import com.matura.app.learn.RodzinaOdznak
import com.matura.app.learn.StanKarty
import com.matura.app.model.Dorobek
import com.matura.app.model.SaveData
import com.matura.app.model.UiLanguage
import androidx.compose.ui.semantics.stateDescription
import com.matura.app.model.WordProgress

// Punkty nauki maja ZAWSZE kolor Cyan i wlasna strzalke, punkty gry ZAWSZE zloto i monete: to dwie rozne
// liczby i uczen ma je odroznic bez czytania podpisu.

private fun ring(stan: Int): Obraz = when (stan) {
    0 -> Px.ring_00
    1 -> Px.ring_01
    2 -> Px.ring_02
    3 -> Px.ring_03
    else -> Px.ring_04
}

private fun Etap.tytul(lang: UiLanguage) = if (lang == UiLanguage.PL) pl else en
private fun Odznaka.tytul(lang: UiLanguage) = if (lang == UiLanguage.PL) tytulPl else tytulEn
private fun Odznaka.opis(lang: UiLanguage) = if (lang == UiLanguage.PL) opisPl else opisEn

/** Pasek postepu; [od] rozne od [ile] daje jednorazowe dojscie paska do nowej wartosci. */
@Composable
fun PasekXp(
    ile: Int,
    zIlu: Int,
    modifier: Modifier = Modifier,
    kolor: Color = Palette.Cyan,
    wysokosc: Dp = 10.dp,
    od: Int = ile,
) {
    val cel = (ile.toFloat() / zIlu.coerceAtLeast(1)).coerceIn(0f, 1f)
    val start = (od.toFloat() / zIlu.coerceAtLeast(1)).coerceIn(0f, 1f)
    val postep = remember { Animatable(start) }
    LaunchedEffect(cel) { if (postep.value != cel) postep.animateTo(cel, tween(700)) }
    Box(
        modifier
            .fillMaxWidth()
            .height(wysokosc)
            .background(Palette.Ink)
            .border(2.dp, Palette.SurfaceHigh)
            .padding(2.dp)
    ) {
        Box(Modifier.fillMaxWidth(postep.value).fillMaxHeight().background(kolor))
    }
}

/** Suma XP i prog nastepnego etapu: ten sam zapis w menu, w profilu i po rundzie. */
private fun licznikXp(xp: Int): String = Nagrody.nastepny(xp)?.let { "$xp / ${it.prog} XP" } ?: "$xp XP"

/**
 * Karta gracza: etap, punkty nauki, cel dnia, seria i odliczanie. W menu jest jednym przyciskiem
 * do OSIAGNIEC, w profilu naglowkiem bez klikania. Dla czytnika ekranu to jedno zdanie.
 */
@Composable
fun KartaGracza(s: StanKarty, lang: UiLanguage, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) {
    val str = remember(lang) { GryStr(lang) }
    val zdanie = Podpisy.opisKarty(s, lang, onClick != null)
    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .background(Palette.Surface)
            .border(3.dp, if (s.celZaliczony) Palette.Gold else Palette.SurfaceHigh)
            .then(if (onClick != null) Modifier.clickable(role = Role.Button) { onClick() } else Modifier)
            .semantics(mergeDescendants = true) { contentDescription = zdanie }
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        val szer = maxWidth
        Column(Modifier.fillMaxWidth().clearAndSetSemantics { }) {
            s.odliczanie?.let { o ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PixelImage(pixel(Px.icon_clock), Modifier.size(14.dp))
                    Spacer(Modifier.width(7.dp))
                    PixelText(if (lang == UiLanguage.PL) o.pl else o.en, glyphHeight = 8.dp, maxWidthDp = szer - 21.dp)
                }
                Spacer(Modifier.height(9.dp))
            }
            PixelText(str.etap(s.etap.numer, Etap.entries.size), color = Palette.Muted, glyphHeight = 8.dp)
            Spacer(Modifier.height(3.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                PixelImage(pixel(Px.icon_xp), Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                val okrazenia = if (s.okrazenie > 1) " ×${s.okrazenie}" else ""
                PixelText(s.etap.tytul(lang) + okrazenia, glyphHeight = 11.dp, maxWidthDp = szer - 26.dp)
            }
            Spacer(Modifier.height(7.dp))
            PasekXp(s.pasek.first, s.pasek.second)
            Spacer(Modifier.height(4.dp))
            PixelText(
                licznikXp(s.xp),
                color = Palette.Cyan,
                glyphHeight = 8.dp,
            )
            Spacer(Modifier.height(9.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                PixelImage(pixel(ring(s.pierscien)), Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                PixelText(
                    str.dzis(s.xpDzis, s.cel, s.celZaliczony),
                    color = if (s.celZaliczony) Palette.Accent else Palette.Bone,
                    glyphHeight = 9.dp,
                )
                if (s.celZaliczony) {
                    Spacer(Modifier.width(8.dp))
                    PixelImage(pixel(Px.checkmark), Modifier.size(14.dp))
                }
            }
            Spacer(Modifier.height(7.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                PixelImage(pixel(Px.combo_flame), Modifier.size(18.dp), alpha = if (s.celZaliczony) 1f else 0.45f)
                Spacer(Modifier.width(8.dp))
                PixelText(str.seria(s.seria), glyphHeight = 9.dp, maxWidthDp = szer - 26.dp)
            }
            Podpisy.czekanie(s.seriaCzeka, lang)?.let {
                Spacer(Modifier.height(4.dp))
                Text(it, color = Palette.Muted, fontSize = 12.sp, lineHeight = 16.sp)
            }
        }
    }
}

// ---- wynik rundy -------------------------------------------------------------------------

/** Ramka jednego bloku pod wynikiem. */
@Composable
private fun Blok(ramka: Color = Palette.SurfaceHigh, tresc: @Composable (Dp) -> Unit) {
    BoxWithConstraints(
        Modifier
            .fillMaxWidth()
            .background(Palette.Surface)
            .border(2.dp, ramka)
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        val szer = maxWidth
        Column(Modifier.fillMaxWidth()) { tresc(szer) }
    }
}

/**
 * Co runda dala nauce: punkty z rozpisaniem, cel dnia, seria, nowy etap i odznaki, a przy grze
 * o wynik takze rekord i UDOSTEPNIJ. Wszystkie liczby sa roznica dwoch zapisow
 * ([Nagrody.roznica]); ekran niczego nie dolicza.
 */
@Composable
fun NagrodaRundyBlok(
    n: NagrodaRundy,
    proby: List<Attempt>,
    xpPrzed: Int,
    lang: UiLanguage,
    dzwiek: Boolean,
    onNoweSlowa: (() -> Unit)? = null,
    onUdostepnij: (() -> Unit)? = null,
    /** Postep po rundzie i jej dzien: z nich wynika, czemu slowo nie dalo punktow. */
    postep: Map<String, WordProgress> = emptyMap(),
    dzien: Int = WordProgress.NO_DAY,
) {
    val str = remember(lang) { GryStr(lang) }
    // Jeden krotki sygnal, tylko gdy jest co swietowac.
    if (n.nowyEtap || n.odznaki.isNotEmpty()) {
        val sfx = remember { Sfx() }
        DisposableEffect(Unit) {
            sfx.play(FlashKind.CRATE, dzwiek)
            onDispose { sfx.release() }
        }
    }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        val poprzedni = n.poprzedniRekord
        if (n.rekord && poprzedni != null) {
            Blok(ramka = Palette.Gold) { szer ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PixelImage(pixel(Px.crown), Modifier.size(24.dp))
                    Spacer(Modifier.width(10.dp))
                    PixelText(str.nowyRekord, color = Palette.Gold, glyphHeight = 13.dp, maxWidthDp = szer - 34.dp)
                }
                Spacer(Modifier.height(6.dp))
                Zdanie(str.poprzedniRekord(poprzedni))
            }
        }

        if (n.nowyEtap || n.noweOkrazenie) {
            Blok(ramka = Palette.Gold) { szer ->
                PixelText(str.nowyEtap, color = Palette.Gold, glyphHeight = 9.dp)
                Spacer(Modifier.height(7.dp))
                val okrazenia = if (n.okrazeniePo > 1) " ×${n.okrazeniePo}" else ""
                PixelText(n.etapPo.tytul(lang) + okrazenia, glyphHeight = 15.dp, maxWidthDp = szer)
            }
        }

        Blok { szer ->
            PixelText(str.nauka, color = Palette.Accent, glyphHeight = 9.dp)
            if (n.xp > 0) {
                Spacer(Modifier.height(9.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PixelImage(pixel(Px.icon_xp), Modifier.size(22.dp))
                    Spacer(Modifier.width(9.dp))
                    PixelText("+${n.xp} XP", color = Palette.Cyan, glyphHeight = 18.dp)
                }
                Spacer(Modifier.height(8.dp))
                val (ile, zIlu) = Nagrody.pasekEtapu(xpPrzed + n.xp)
                PasekXp(ile, zIlu, od = if (n.nowyEtap || n.noweOkrazenie) 0 else ile - n.xp)
                Spacer(Modifier.height(4.dp))
                PixelText(
                    str.etap(n.etapPo.numer, Etap.entries.size) + "  " + licznikXp(xpPrzed + n.xp),
                    color = Palette.Muted, glyphHeight = 8.dp, maxWidthDp = szer,
                )
            }
            for (wiersz in Podpisy.rozpisanie(n, lang) + Podpisy.wyjasnienia(n, proby, lang, postep, dzien)) {
                Spacer(Modifier.height(6.dp))
                Zdanie(wiersz)
            }

            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                PixelImage(
                    pixel(ring(Nagrody.pierscien(n.xpDzisPo, n.cel, n.celZaliczony))),
                    Modifier.size(20.dp),
                )
                Spacer(Modifier.width(9.dp))
                Column {
                    if (n.celZaliczonyTeraz && n.celZaliczony) {
                        PixelText(str.dzisZrobione, color = Palette.Accent, glyphHeight = 9.dp, maxWidthDp = szer - 29.dp)
                        Spacer(Modifier.height(3.dp))
                    }
                    Zdanie(Podpisy.celDnia(n, lang), Palette.Bone)
                }
            }
            Podpisy.seria(n, lang)?.let {
                Spacer(Modifier.height(9.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PixelImage(pixel(Px.combo_flame), Modifier.size(20.dp))
                    Spacer(Modifier.width(9.dp))
                    Zdanie(it, Palette.Bone)
                }
            }
            if (n.wolneDodane > 0) {
                Spacer(Modifier.height(8.dp))
                Pill(str.dzienWolny, Palette.Accent)
            }
            if (onNoweSlowa != null && !n.celZaliczony) {
                Spacer(Modifier.height(12.dp))
                GhostButton(str.noweSlowa, Modifier.fillMaxWidth(), onClick = onNoweSlowa)
                Spacer(Modifier.height(5.dp))
                Zdanie(str.noweSlowaOpis)
            }
        }

        if (n.odznaki.isNotEmpty()) {
            Blok(ramka = Palette.Gold) { szer ->
                PixelText(str.noweOdznakiNaglowek(n.odznaki.size), color = Palette.Gold, glyphHeight = 9.dp)
                for (o in n.odznaki.take(3)) {
                    Spacer(Modifier.height(10.dp))
                    Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}) {
                        PixelImage(pixel(medal(o)), Modifier.size(26.dp))
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            PixelText(o.tytul(lang), glyphHeight = 10.dp, maxWidthDp = szer - 36.dp)
                            Spacer(Modifier.height(3.dp))
                            Zdanie(o.opis(lang))
                        }
                    }
                }
                if (n.odznaki.size > 3) {
                    Spacer(Modifier.height(8.dp))
                    Zdanie(str.wiecejOdznak(n.odznaki.size - 3))
                }
            }
        }

        if (onUdostepnij != null) GhostButton(str.udostepnij, Modifier.fillMaxWidth(), onClick = onUdostepnij)
    }
}

@Composable
private fun Zdanie(tekst: String, kolor: Color = Palette.Muted) {
    Text(tekst, color = kolor, fontSize = 13.sp, lineHeight = 18.sp)
}

/** Medal stopnia w jego rodzinie: braz, srebro, zloto, korona. Stopien zawsze stoi tez slowami. */
private fun medal(o: Odznaka): Obraz = when (Odznaki.stopnie(o.rodzina).indexOf(o)) {
    0 -> Px.medal_bronze
    1 -> Px.medal_silver
    2 -> Px.medal_gold
    else -> Px.crown
}

// ---- profil (OSIAGNIECIA) ----------------------------------------------------------------

/**
 * Profil: karta gracza, liczby, slownik, odznaki z droga do nastepnego stopnia, etapy i zasady.
 *
 * @param nowe odznaki, ktorych uczen jeszcze nie widzial, z chwili WEJSCIA na ekran: samo
 *   otwarcie je potwierdza, a plakietka NOWA ma zostac do wyjscia.
 */
@Composable
fun AchievementsScreen(
    str: Str,
    data: SaveData,
    karta: StanKarty,
    liczniki: Liczniki,
    slownik: PostepDzialu,
    nowe: Set<String> = emptySet(),
    onBack: () -> Unit,
) {
    val lang = str.lang
    val g = remember(lang) { GryStr(lang) }
    var zasady by remember { mutableStateOf(false) }
    val dorobek = data.dorobek
    ScreenScaffold(str.achievements, onBack, str.back) {
        LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                KartaGracza(karta, lang)
                Spacer(Modifier.height(8.dp))
                Zdanie(
                    Nagrody.nastepny(karta.xp)
                        ?.let { g.nastepnyEtap(it.tytul(lang), Nagrody.doNastepnego(karta.xp)) }
                        ?: g.najwyzszyEtap,
                )
            }
            item {
                Blok {
                    StatRow(g.dniNauki, "${dorobek.dniNauki}", pixel(Px.icon_clock))
                    StatRow(g.rekordSerii, "${dorobek.rekordSerii}", pixel(Px.combo_flame))
                    StatRow(g.dniWolne, "${dorobek.wolne.coerceIn(0, Nagrody.MAX_WOLNYCH)}", pixel(Px.ring_00))
                    StatRow(g.poznane, "${liczniki.poznane} / ${slownik.wszystkie}", pixel(Px.icon_star))
                    StatRow(g.utrwalone, "${liczniki.utrwalone}", pixel(Px.checkmark))
                    StatRow(g.powtorki, "${liczniki.powtorki}", pixel(Px.icon_xp))
                }
            }
            item {
                Naglowek(g.slownik)
                PasekDzialu(slownik)
                Spacer(Modifier.height(6.dp))
                Zdanie(g.podpisPostepu(slownik.utrwalone, slownik.wNauce, slownik.doPowtorki, slownik.nowe))
            }
            for (grupa in GrupaOdznak.entries) {
                item { Naglowek(if (lang == UiLanguage.PL) "${g.odznaki}: ${grupa.pl}" else "${g.odznaki}: ${grupa.en}") }
                items(RodzinaOdznak.entries.filter { it.grupa == grupa }) { r ->
                    WierszOdznaki(r, dorobek, liczniki, nowe, lang, g)
                }
            }
            item {
                Naglowek(g.statystykiGry)
                Blok {
                    StatRow(str.gamesPlayed, "${data.profile.gamesPlayed}", pixel(Px.icon_clock))
                    StatRow(str.totalKills, "${data.profile.totalKills}", pixel(Px.skull))
                    StatRow(str.bestScore, "${data.profile.bestScore}", pixel(Px.coin))
                    StatRow(g.seriaWGrze, "${data.profile.bestStreak}", pixel(Px.badge_x3))
                }
            }
            item { Naglowek(g.etapy) }
            items(Etap.entries.toList()) { e -> WierszEtapu(e, karta.etap, lang) }
            item {
                Spacer(Modifier.height(8.dp))
                Row(
                    Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .background(Palette.Surface)
                        .border(3.dp, Palette.SurfaceHigh)
                        .clickable(role = Role.Button) { zasady = !zasady }
                        .semantics { stateDescription = g.zasadyStan(zasady) }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PixelText(g.zasady, glyphHeight = 11.dp, modifier = Modifier.weight(1f))
                    PixelText(if (zasady) "-" else "+", color = Palette.Accent, glyphHeight = 13.dp, opis = null)
                }
                if (zasady) {
                    Blok {
                        g.zasadyTekst.forEachIndexed { i, akapit ->
                            if (i > 0) Spacer(Modifier.height(10.dp))
                            Zdanie(akapit)
                        }
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun Naglowek(tekst: String) {
    Spacer(Modifier.height(12.dp))
    PixelText(tekst, color = Palette.Accent, glyphHeight = 10.dp, maxWidthDp = 280.dp)
    Spacer(Modifier.height(8.dp))
}

@Composable
private fun WierszOdznaki(
    r: RodzinaOdznak,
    d: Dorobek,
    l: Liczniki,
    nowe: Set<String>,
    lang: UiLanguage,
    g: GryStr,
) {
    val stopnie = Odznaki.stopnie(r)
    val zdobyte = stopnie.filter { Odznaki.zdobyta(it, d) }
    val najwyzsza = zdobyte.lastOrNull()
    val nastepna = Odznaki.nastepna(r, d)
    val pokazana = najwyzsza ?: stopnie.first()
    val cel = nastepna ?: stopnie.last()
    val ile = if (nastepna == null) cel.cel else Odznaki.postep(cel, l)
    val opis = (nastepna ?: pokazana).opis(lang)
    val jestNowa = zdobyte.any { it.name in nowe }
    val zdanie = (if (jestNowa) g.nowa.lowercase().replaceFirstChar { it.uppercase() } + ": " else "") +
        pokazana.tytul(lang) + ", " + g.stopien(zdobyte.size, stopnie.size).lowercase() +
        ": $ile / ${cel.cel}. " + opis
    BoxWithConstraints(
        Modifier
            .fillMaxWidth()
            .background(if (najwyzsza != null) Palette.Surface else Palette.Surface.copy(alpha = 0.55f))
            .border(2.dp, if (najwyzsza != null) Palette.SurfaceHigh else Palette.Ink)
            .semantics(mergeDescendants = true) { contentDescription = zdanie }
            .padding(12.dp)
    ) {
        val szer = maxWidth - 42.dp
        Row(Modifier.clearAndSetSemantics { }) {
            val ikona = najwyzsza?.let(::medal) ?: ring(Nagrody.pierscien(ile, cel.cel, false))
            PixelImage(pixel(ikona), Modifier.size(30.dp))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                PixelText(
                    pokazana.tytul(lang),
                    color = if (najwyzsza != null) Palette.Bone else Palette.Muted,
                    glyphHeight = 10.dp,
                    maxWidthDp = szer,
                )
                Spacer(Modifier.height(4.dp))
                Text(opis, color = Palette.Muted, fontSize = 12.sp, lineHeight = 16.sp)
                Spacer(Modifier.height(7.dp))
                PasekXp(ile, cel.cel, kolor = if (nastepna == null) Palette.Gold else Palette.Accent, wysokosc = 8.dp)
                Spacer(Modifier.height(5.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PixelText("$ile / ${cel.cel}", glyphHeight = 8.dp)
                    Spacer(Modifier.width(12.dp))
                    PixelText(g.stopien(zdobyte.size, stopnie.size), color = Palette.Muted, glyphHeight = 8.dp)
                }
                if (jestNowa) {
                    Spacer(Modifier.height(7.dp))
                    Pill(g.nowa, Palette.Gold)
                }
            }
        }
    }
}

@Composable
private fun WierszEtapu(e: Etap, obecny: Etap, lang: UiLanguage) {
    val biezacy = e == obecny
    Row(
        Modifier
            .fillMaxWidth()
            .background(if (biezacy) Palette.Surface else Color.Transparent)
            .border(2.dp, if (biezacy) Palette.Gold else Color.Transparent)
            .semantics(mergeDescendants = true) {}
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val ikona = when {
            biezacy -> Px.icon_target
            e.ordinal < obecny.ordinal -> Px.checkmark
            else -> Px.lock
        }
        PixelImage(pixel(ikona), Modifier.size(16.dp), alpha = if (e.ordinal > obecny.ordinal) 0.6f else 1f)
        Spacer(Modifier.width(10.dp))
        PixelText(
            e.tytul(lang),
            color = if (e.ordinal > obecny.ordinal) Palette.Muted else Palette.Bone,
            glyphHeight = 9.dp,
            modifier = Modifier.weight(1f),
        )
        PixelText("${e.prog} XP", color = Palette.Muted, glyphHeight = 8.dp)
    }
}
