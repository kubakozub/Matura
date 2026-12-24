package com.matura.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.painter.Painter
import com.matura.app.game.FlashKind

/**
 * Granica miedzy kodem wspolnym a systemem — WSZYSTKO, czego ekrany potrzebuja od Androida
 * albo iOS, a czego nie da sie napisac raz.
 *
 * Na Androidzie kazda deklaracja `actual` owija dokladnie ten sam kod, ktory byl w ekranach
 * do 0.9.18 (BackHandler z activity-compose, imageResource z res/drawable-nodpi, ToneGenerator,
 * Activity Result API dla zgody i okna mowy), wiec przeniesienie do kodu wspolnego nie zmienia
 * zachowania aplikacji ze sklepu.
 */

/** Systemowy gest/przycisk "wstecz". Na iOS nie ma przycisku wstecz — ekrany maja wlasne strzalki. */
@Composable
expect fun BackHandler(enabled: Boolean = true, onBack: () -> Unit)

/** Nazwa grafiki pikselowej (plik PNG bez rozszerzenia). Pelna lista w [Px]. */
data class Obraz(val nazwa: String)

/** Grafika w rozmiarze natywnym, bez skalowania gestosci — piksele rysuje sama gra. */
@Composable
expect fun obraz(o: Obraz): ImageBitmap

/** Odpowiednik painterResource(R.drawable.x) dla grafik pikselowych. */
@Composable
fun obrazPainter(o: Obraz): Painter {
    val img = obraz(o)
    return remember(img) { BitmapPainter(img, filterQuality = FilterQuality.None) }
}

/** Krotkie dzwieki gry (trafienie, pudlo, klawisz). */
expect class Sfx() {
    fun play(kind: FlashKind, enabled: Boolean)
    fun key(enabled: Boolean)
    fun release()
}

/** Silnik rozpoznawania mowy na czas ekranu gry; zwalniany przy wyjsciu z kompozycji. */
@Composable
expect fun rememberGlos(): Glos

/**
 * Zgoda na mikrofon i droga do ustawien aplikacji — wszystko poza samym okienkiem prosby
 * (to jest [rememberProsbaOZgode], bo musi zyc w kompozycji jako launcher wyniku).
 */
interface UprawnieniaMikrofonu {
    /** Czy aplikacja ma juz zgode na nagrywanie (i, na iOS, na rozpoznawanie mowy). */
    fun jest(): Boolean

    /**
     * Android: shouldShowRequestPermissionRationale. NULL, gdy nie ma czego zapytac (brak
     * Activity w podgladzie/tescie) — wtedy odmowa nigdy nie jest uznawana za trwala.
     */
    fun uzasadnienie(): Boolean?

    /** Otwiera ustawienia aplikacji. Rzuca wyjatek, gdy system odmowi. */
    fun otworzUstawienia()
}

@Composable
expect fun rememberUprawnieniaMikrofonu(): UprawnieniaMikrofonu

/** Systemowe okienko prosby o zgode na mikrofon; zwraca funkcje, ktora je pokazuje. */
@Composable
expect fun rememberProsbaOZgode(onWynik: (Boolean) -> Unit): () -> Unit

/**
 * Modalne okno systemowego rozpoznawania mowy (Android: RecognizerIntent). iOS takiego okna
 * nie ma — [otworz] rzuca wyjatek, a [Glos.oknoDostepne] jest tam zawsze false.
 */
fun interface OknoMowy {
    fun otworz(jezyk: String, podpowiedz: String)
}

/**
 * @param onWynik slowa rozpoznane w oknie (null/puste = brak wyniku) i kod diagnostyczny
 *        w nawiasie: "(0)" = okno zamkniete bez danych, "(-1/0)" = pusta lista.
 */
@Composable
expect fun rememberOknoMowy(onWynik: (slowa: List<String>?, kod: String) -> Unit): OknoMowy

/** OPCJE -> Test mowy (tylko build debug). */
@Composable
expect fun EkranTestuMowy(str: Str, onBack: () -> Unit)

/** OPCJE -> Test mikrofonu (tylko build debug). */
@Composable
expect fun EkranTestuMikrofonu(str: Str, onBack: () -> Unit)

/** Systemowe okno "Udostepnij" z samym tekstem; wysyla go aplikacja wybrana przez ucznia. */
@Composable
expect fun rememberUdostepnij(): (String) -> Unit

/** Otwiera adres w przegladarce systemowej (polityka prywatnosci). */
@Composable
expect fun rememberOtworzAdres(): (String) -> Unit
