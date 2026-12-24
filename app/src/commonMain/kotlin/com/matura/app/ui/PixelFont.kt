package com.matura.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Bitmap font from the asset pack (`font_8x8.png`, documented in `assets/font-layout.md`).
 *
 * Sheet geometry, taken verbatim from that document: 16x16 cells laid out 16 columns by
 * 6 rows, 93 glyphs, glyph field 5x7 at offset (5,4) inside its cell, glyph index
 * `row * 16 + col`, advance 6 px proportional. Diacritics live at y 1..3 and ogonki at
 * y 11..13, both inside the cell, so 16 px is a safe line height.
 *
 * The sheet is a single colour, so text is tinted with [ColorFilter.tint] and the
 * in-game outline is the same string drawn once at (+1,+1) underneath, as the pack
 * prescribes.
 */
class PixelFont(private val sheet: ImageBitmap) {

    /** Pamiec filtrow barwiacych — unika ~40 alokacji ColorFilter na klatke animacji planszy. */
    private val tints = HashMap<Color, ColorFilter>(16)

    companion object {
        const val CELL = 16
        const val OFFSET_X = 5
        const val OFFSET_Y = 4
        const val GLYPH_W = 5
        const val GLYPH_H = 7
        const val ADVANCE = 6
        const val ADVANCE_MONO = 8
        const val LINE_HEIGHT = 16

        /** Glyph order straight out of font-layout.md, row by row. */
        private const val ORDER =
            "ABCDEFGHIJKLMNOP" +
            "QRSTUVWXYZabcdef" +
            "ghijklmnopqrstuv" +
            "wxyz0123456789ĄĆ" +
            "ĘŁŃÓŚŹŻąćęłńóśźż" +
            ".,!?:/-_×∞ +'"

        private val INDEX: Map<Char, Int> =
            ORDER.withIndex().associate { (i, c) -> c to i }

        /**
         * Characters the sheet does not carry, mapped to the closest one it does.
         * Set titles use "·" and prose uses typographic dashes and quotes; without
         * this they would silently turn into blanks.
         */
        private val SUBSTITUTE: Map<Char, Char> = mapOf(
            '·' to '-', '•' to '-', '—' to '-', '–' to '-', '‑' to '-',
            '„' to ',', '”' to '\'', '“' to '\'', '"' to '\'', '\'' to '\'',
            '‚' to ',', '’' to '\'', '‘' to '\'',
            '(' to '/', ')' to '/', '[' to '/', ']' to '/',
            ';' to ',', '>' to '/', '<' to '/', '=' to '-',
            '&' to '-', '%' to '/', '#' to '-', '@' to '-', '*' to 'x',
            '∙' to '-', '…' to '.', '\t' to ' ',
        )

        val SUPPORTED: Set<Char> = ORDER.toSet()

        /**
         * Znaki spoza arkusza, ktore pisze sie literami arkusza, czasem dwiema. Sa tu te,
         * ktorych nie zalatwia rozklad na litere i akcent w [zapisZnaku]: ligatury, niemieckie
         * "ß", litery przekreslone, cudzyslowy ostrokatne, kreski i spacje o innych kodach.
         */
        private val ROZPISANE: Map<Char, String> = mapOf(
            'ß' to "ss", 'ẞ' to "SS", 'æ' to "ae", 'Æ' to "AE", 'œ' to "oe", 'Œ' to "OE",
            'ĳ' to "ij", 'Ĳ' to "IJ", 'ø' to "o", 'Ø' to "O", 'đ' to "d", 'Đ' to "D", 'ı' to "i",
            'ﬀ' to "ff", 'ﬁ' to "fi", 'ﬂ' to "fl", 'ﬃ' to "ffi", 'ﬄ' to "ffl",
            '«' to "'", '»' to "'", '‹' to "'", '›' to "'", '`' to "'", '´' to "'", '′' to "'",
            '‒' to "-", '―' to "-", '−' to "-", '¿' to "?", '¡' to "!",
            '\u00A0' to " ", '\u2009' to " ", '\u202F' to " ",
        )

        /** Wynik [zapisZnaku] dla znaku, ktorego nie da sie zapisac znakami arkusza. */
        private const val BEZ_ZAPISU = "\uFFFF"

        private fun naArkuszu(c: Char) = INDEX.containsKey(c) || SUBSTITUTE.containsKey(c)

        /**
         * Jak zapisac znak spoza arkusza jego znakami: "é" jako "e", "ß" jako "ss". Zwraca
         * [BEZ_ZAPISU], gdy sie nie da (cyrylica, emoji), a pusty napis dla samego akcentu,
         * ktory przyszedl osobnym znakiem.
         *
         * Wczesniej "ostatnia deska ratunku" probowala tylko drugiej wielkosci litery, wiec
         * kazdy znak z akcentem spoza polskich konczyl jako pusta kratka: "Zoë" jako "Zo ".
         */
        private fun zapisZnaku(c: Char): String {
            ROZPISANE[c]?.let { return it }
            for (inny in charArrayOf(c.lowercaseChar(), c.uppercaseChar())) {
                if (INDEX.containsKey(inny)) return inny.toString()
            }
            // Akcent zapisany osobnym znakiem (tekst rozlozony, np. wklejony z komputera Apple).
            if (c in '\u0300'..'\u036F') return ""
            BEZ_AKCENTU[c]?.let { return it.toString() }
            BEZ_AKCENTU[c.lowercaseChar()]?.let { return it.uppercaseChar().toString() }
            return BEZ_ZAPISU
        }

        /**
         * Litera lacinska z akcentem -> sama litera. Tablica, a nie rozklad Unicode: kod wspolny
         * z iOS nie ma java.text.Normalizer, a zakres jest zamkniety (jezyki szkolne i nazwiska).
         */
        private val BEZ_AKCENTU: Map<Char, Char> = buildMap {
            fun dodaj(litery: String, sama: Char) = litery.forEach { put(it, sama) }
            dodaj("àáâãäåāăǎạảấầẩẫậắằẳẵặ", 'a')
            dodaj("çćĉċč", 'c')
            dodaj("ďḑ", 'd')
            dodaj("èéêëēĕėěẹẻẽếềểễệ", 'e')
            dodaj("ĝğġģǧ", 'g')
            dodaj("ĥħ", 'h')
            dodaj("ìíîïĩīĭįǐỉị", 'i')
            dodaj("ĵ", 'j')
            dodaj("ķ", 'k')
            dodaj("ĺļľ", 'l')
            dodaj("ñńņň", 'n')
            dodaj("òóôõöōŏőǒơọỏốồổỗộớờởỡợ", 'o')
            dodaj("ŕŗř", 'r')
            dodaj("śŝşšș", 's')
            dodaj("ţťŧț", 't')
            dodaj("ùúûüũūŭůűųǔưụủứừửữự", 'u')
            dodaj("ŵ", 'w')
            dodaj("ýÿŷỳỵỷỹ", 'y')
            dodaj("źżž", 'z')
        }

        /**
         * [text] przepisany tak, zeby kazdy znak, ktory da sie narysowac, byl znakiem arkusza
         * albo mial w nim zamiennik. Znak nie do zapisania zostaje, jaki byl. Napis, ktory juz
         * sie miesci w arkuszu, wraca jako TEN SAM obiekt: tak wyglada kazdy napis wbudowany.
         */
        fun rozpisz(text: String): String {
            var i = 0
            while (i < text.length && (naArkuszu(text[i]) || text[i] == '\n')) i++
            if (i == text.length) return text
            val out = StringBuilder(text.length + 4).append(text, 0, i)
            while (i < text.length) {
                val c = text[i++]
                if (naArkuszu(c) || c == '\n') {
                    out.append(c)
                } else {
                    val zapis = zapisZnaku(c)
                    if (zapis == BEZ_ZAPISU) out.append(c) else out.append(zapis)
                }
            }
            return out.toString()
        }

        /**
         * Czy caly [text] da sie narysowac glifami arkusza. Gdy nie, [PixelText] rysuje go
         * czcionka systemu: napis z dziurami w miejscu liter jest gorszy niz napis inna czcionka.
         */
        fun daSieNarysowac(text: String): Boolean =
            text.all { naArkuszu(it) || it == '\n' || zapisZnaku(it) != BEZ_ZAPISU }
    }

    /** Expects a character of [rozpisz] text; anything the sheet cannot show is a blank cell. */
    private fun glyphIndex(c: Char): Int {
        INDEX[c]?.let { return it }
        SUBSTITUTE[c]?.let { s -> INDEX[s]?.let { return it } }
        return INDEX[' ']!!
    }

    fun advance(mono: Boolean) = if (mono) ADVANCE_MONO else ADVANCE

    /** Ink width of [text] in pixels at [scale]. */
    fun widthPx(text: String, scale: Float, mono: Boolean = false): Float {
        // Liczy sie dlugosc tego, co bedzie narysowane: "ß" to dwa glify.
        val glify = rozpisz(text).length
        if (glify == 0) return 0f
        return (glify * advance(mono) - (advance(mono) - GLYPH_W)) * scale
    }

    fun lineHeightPx(scale: Float) = LINE_HEIGHT * scale

    /**
     * Draws one line. [x] and [y] are the top-left of the *ink*, not of the cell, so
     * text lines up with other elements without the caller subtracting bearings.
     */
    fun DrawScope.draw(
        text: String,
        x: Float,
        y: Float,
        scale: Float,
        color: Color,
        mono: Boolean = false,
    ) {
        val cell = (CELL * scale).roundToInt()
        val step = advance(mono) * scale
        val tint = tints.getOrPut(color) { ColorFilter.tint(color, BlendMode.SrcIn) }
        var penX = x - OFFSET_X * scale
        val top = (y - OFFSET_Y * scale).roundToInt()
        for (ch in rozpisz(text)) {
            val i = glyphIndex(ch)
            if (ch != ' ') {
                val col = i % 16
                val row = i / 16
                drawImage(
                    image = sheet,
                    srcOffset = IntOffset(col * CELL, row * CELL),
                    srcSize = IntSize(CELL, CELL),
                    dstOffset = IntOffset(penX.roundToInt(), top),
                    dstSize = IntSize(cell, cell),
                    colorFilter = tint,
                    filterQuality = FilterQuality.None,
                )
            }
            penX += step
        }
    }

    /** Greedy word wrap to [maxWidth] pixels. Never splits a word unless it alone overflows. */
    fun wrap(text: String, maxWidth: Float, scale: Float, mono: Boolean = false): List<String> {
        if (maxWidth <= 0f) return listOf(text)
        val out = mutableListOf<String>()
        for (paragraph in rozpisz(text).split('\n')) {
            var line = StringBuilder()
            for (word in paragraph.split(' ')) {
                val candidate = if (line.isEmpty()) word else "$line $word"
                if (widthPx(candidate, scale, mono) <= maxWidth || line.isEmpty()) {
                    line = StringBuilder(candidate)
                } else {
                    out.add(line.toString())
                    line = StringBuilder(word)
                }
            }
            out.add(line.toString())
        }
        return out
    }
}

/** Draws [text] with the pack's prescribed outline: the same string at (+1,+1) underneath. */
fun DrawScope.drawPixelText(
    font: PixelFont,
    text: String,
    x: Float,
    y: Float,
    scale: Float,
    color: Color,
    outline: Color? = Palette.Ink,
    mono: Boolean = false,
) {
    with(font) {
        if (outline != null) draw(text, x + scale, y + scale, scale, outline, mono)
        draw(text, x, y, scale, color, mono)
    }
}

@Composable
fun rememberPixelFont(): PixelFont {
    val sheet = obraz(Px.font_8x8)
    return remember(sheet) { PixelFont(sheet) }
}

/**
 * Integer pixel scale for a requested glyph height. Pixel art only stays crisp at whole
 * multiples, so this rounds rather than using the exact density figure.
 */
@Composable
fun pixelScaleFor(glyphHeight: Dp): Float {
    val density = LocalDensity.current
    return with(density) {
        max(1, (glyphHeight.toPx() / PixelFont.GLYPH_H).roundToInt()).toFloat()
    }
}

/**
 * Text drawn with the bitmap font inside a normal Compose layout.
 *
 * [maxWidthDp] enables word wrapping; without it the text is a single line. Long prose
 * still reads better in the system font, so this is meant for labels, headings and
 * anything short enough to control.
 *
 * Napis, ktorego arkusz nie umie narysowac w calosci (imie cyrylica, emoji w tytule zestawu),
 * idzie CALY czcionka systemu: patrz [NapisCzcionkaSystemu].
 *
 * @param opis nazwa dla czytnika ekranu. Domyslnie sam [text], bo napis rysowany po Canvas
 *   nie trafia do semantyki i bez tego TalkBack czytal z przyciskow MENU samo "przycisk" —
 *   6 z 8 pozycji nie mialo ZADNEJ nazwy, a ostatnia nieopisana pozycja to WYJSCIE.
 *   `null` znaczy "glif czysto dekoracyjny, etykiete niesie rodzic" i sluzy do tego, zeby
 *   czytnik nie odczytywal tej samej rzeczy dwa razy.
 */
@Composable
fun PixelText(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Palette.Bone,
    outline: Color? = Palette.Ink,
    glyphHeight: Dp = 11.dp,
    mono: Boolean = false,
    maxWidthDp: Dp? = null,
    opis: String? = text,
    font: PixelFont = rememberPixelFont(),
) {
    val scale = pixelScaleFor(glyphHeight)
    val density = LocalDensity.current
    val maxWidthPx = maxWidthDp?.let { with(density) { it.toPx() } }
    val lines = remember(text, scale, maxWidthPx, mono) {
        if (maxWidthPx != null) font.wrap(text, maxWidthPx, scale, mono) else listOf(text)
    }
    val widthPx = lines.maxOfOrNull { font.widthPx(it, scale, mono) } ?: 0f
    val lineH = font.lineHeightPx(scale)
    val heightPx = lineH * lines.size
    val w = with(density) { (widthPx + scale * 2).toDp() }
    val h = with(density) { heightPx.toDp() }

    // Semantyka siedzi w JEDNYM miejscu, a nie przy kazdym z 92 wywolan: klikalny rodzic
    // (przycisk menu, klawisz, plakietka) scala semantyke dzieci, wiec opis napisu staje sie
    // nazwa przycisku. Dopisywanie go recznie przy kazdym wywolaniu skonczylo sie tym, ze
    // przez czternascie wersji nie dopisal go nikt.
    val semantyka = if (opis != null) Modifier.semantics { contentDescription = opis } else Modifier

    if (!remember(text) { PixelFont.daSieNarysowac(text) }) {
        NapisCzcionkaSystemu(text, modifier.then(semantyka), color, outline, scale, maxWidthDp)
        return
    }

    Canvas(modifier.then(semantyka).then(Modifier.size(w, h))) {
        lines.forEachIndexed { i, line ->
            drawPixelText(
                font = font,
                text = line,
                x = 0f,
                y = i * lineH + (lineH - PixelFont.GLYPH_H * scale) / 2f,
                scale = scale,
                color = color,
                outline = outline,
                mono = mono,
            )
        }
    }
}

/**
 * Zastepstwo dla [PixelText], gdy w napisie jest znak bez glifu i bez zamiennika.
 *
 * Arkusz ma 93 glify, a uczen wpisuje imie i wlasne zestawy czym chce. Znak spoza arkusza
 * rysowal sie jako pusta kratka, wiec "Олена" pod logo byla pusta linia, a czytnik ekranu i tak
 * dostawal pelny napis: widzacy i niewidomy uczen mieli na ekranie co innego. Jedna obca
 * litera wsrod pikselowych wygladalaby jak blad, dlatego zmienia sie caly napis.
 *
 * Jedna linia z wielokropkiem: napis jest tu gosciem w ukladzie liczonym pod staly rozmiar
 * glifu i nie moze go rozepchnac.
 */
@Composable
private fun NapisCzcionkaSystemu(
    text: String,
    modifier: Modifier,
    color: Color,
    outline: Color?,
    scale: Float,
    maxWidthDp: Dp?,
) {
    val density = LocalDensity.current
    // Ta sama wysokosc wiersza co w foncie bitmapowym, zeby nic pod napisem nie skoczylo.
    val wiersz = with(density) { (PixelFont.LINE_HEIGHT * scale).toDp() }
    // Wielka litera ma miec wysokosc glifu, a w czcionkach systemu to okolo 0,7 rozmiaru pisma.
    // Przeliczenie z pikseli omija skale czcionki systemu, tak samo jak omija ja glif.
    val pismo = with(density) { (PixelFont.GLYPH_H * scale / 0.7f).toSp() }
    val szerokosc = if (maxWidthDp != null) Modifier.widthIn(max = maxWidthDp) else Modifier
    Box(modifier.height(wiersz).then(szerokosc), contentAlignment = Alignment.CenterStart) {
        Text(
            text = text.replace('\n', ' '),
            color = color,
            fontFamily = FontFamily.Monospace,
            fontSize = pismo,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            // Obrys jak w foncie bitmapowym: ten sam napis o jeden piksel arkusza nizej i w prawo.
            style = TextStyle(shadow = outline?.let { Shadow(it, Offset(scale, scale), 0f) }),
            // Nazwe dla czytnika niesie rodzic, tak samo jak przy rysunku na Canvas.
            modifier = Modifier.clearAndSetSemantics { },
        )
    }
}
