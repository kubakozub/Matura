package com.matura.app.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Najkrotszy odstep miedzy przestawieniami jezyka silnika w trakcie rundy ([VoiceInput.przelaczJezyk]).
 *
 * Kazde przestawienie to cancel() + startListening(): bez odstepu seria trafien w trybie losowym
 * potrafi wywolac karuzele ERROR_RECOGNIZER_BUSY i migotanie paska miedzy "SŁUCHAM…" a podpisem.
 */
const val ODSTEP_JEZYKA_MS = 3_000L

/** Ktory silnik faktycznie obsluguje nasluch. */
enum class VoiceMode { UNAVAILABLE, ON_DEVICE, ONLINE }

/**
 * To, czego ekran gry potrzebuje od silnika mowy. Android: [VoiceInput] (SpeechRecognizer
 * z drabinka silnikow i strazniczkami ciszy). iOS: IosGlos (SFSpeechRecognizer).
 *
 * Teksty komunikatow ustawia ekran w jezyku interfejsu; silnik podstawia w nie argumenty
 * w miejsce "%s" (w kolejnosci).
 */
interface Glos {
    val mode: VoiceMode
    val listening: Boolean
    /** Ostatni komunikat silnika dla ucznia; pusty, gdy nie ma nic do powiedzenia. */
    val status: String
    /** Czy jest systemowe okno rozpoznawania (ostatnia deska przed klawiatura). */
    val oknoDostepne: Boolean
    /** Czy dotkniecie paska pojdzie do zwiazanego silnika. */
    val maSilnik: Boolean
    val stan: VoiceStan
    /** Numer przebiegu rozpoznawania — wynik czesciowy i koncowy jednej wypowiedzi maja ten sam. */
    val wypowiedz: Int

    var tekstCiszy: String
    var tekstInnySilnik: String
    var tekstBrakMowy: String
    var tekstBrakSieci: String
    var tekstBrakPakietuJezyka: String
    var tekstBrakPakietu: String
    var tekstSilnikMilczy: String
    var tekstGlosNiedostepny: String
    var tekstBrakZgody: String
    var tekstJezykPolski: String
    var tekstJezykAngielski: String
    var tekstBrakModeluOnDevice: String

    // Opcjonalne komunikaty dla wariantu offline (-Pvosk=true); w silnikach systemowych nic nie robia.
    var tekstPrzygotowanie: String
        get() = ""
        set(_) {}
    var tekstBrakModelu: String
        get() = ""
        set(_) {}
    var tekstMalaPamiec: String
        get() = ""
        set(_) {}
    var tekstPrzelacznik: String
        get() = ""
        set(_) {}

    /** Drabinka silnikow wyczerpana — ekran przechodzi na okno systemowe albo klawiature. */
    var onExhausted: (() -> Unit)?
    /** Silnik zglosil brak zgody na mikrofon. */
    var onBrakZgody: (() -> Unit)?

    fun refresh()
    fun diagnostyka(): String
    fun start(
        language: String,
        biasing: List<String>,
        kierunek: String = "",
        onHeard: (List<String>, Boolean) -> Unit,
    )
    /** Zmiana jezyka w trakcie nasluchu bez kasowania sesji. false = za wczesnie, sprobuj pozniej. */
    fun przelaczJezyk(nowy: String): Boolean
    /** Zaweza zamknieta gramatyke offline do slow obecnych na planszy; w silnikach swobodnych nic nie robi. */
    fun ustawSlownik(slowa: List<String>) {}
    /**
     * Ekran zaliczyl odpowiedz z biezacej wypowiedzi. Silnik, w ktorym jedna wypowiedz trwa przez
     * wiele slow (iOS), zaczyna wtedy nastepna; na Androidzie granice stawia cisza po slowie.
     *
     * @param odpowiedzi wszystkie odpowiedzi zaliczonego celu, patrz [resztaZaliczonej]
     */
    fun zaliczono(odpowiedz: String, odpowiedzi: List<String>) {}
    fun stop(powod: PowodStop = PowodStop.NIEZNANY)
    fun release()
}

// ---- UI --------------------------------------------------------------------

/**
 * Pasek trybu glosowego nad klawiatura. Przycisk zajmuje cala szerokosc, bo jest
 * alternatywa dla CALEJ klawiatury pod spodem, a nie jedna z jej opcji.
 *
 * Pasek jest ZAWSZE widoczny — takze bez silnika mowy. Do 0.9.6 znikal przy UNAVAILABLE
 * i uczen bez uslugi rozpoznawania nie mial nawet czego dotknac. Teraz kazde dotkniecie
 * prowadzi do jakiejs drogi glosu (silnik, okno systemowe, klawiatura telefonu), a podpis
 * pod przyciskiem mowi, ktora to bedzie.
 *
 * Pod przyciskiem leci JEDNA linia informacji zwrotnej: co uslyszal silnik albo
 * dlaczego nie strzelil. Bez niej nietrafiona wypowiedz wyglada jak awaria. Jedna linia
 * jest celowa: pasek nie ma stalej wysokosci, a pod nim siedzi klawiatura gry — gdyby podpis
 * rosl z komunikatem, klawisze skakalyby pod kciukami w trakcie rundy. Dluzsze teksty
 * (diagnostyka z przytrzymania) pokazuje ekran w nakladce nad plansza.
 *
 * [hasEngine] mowi, czy dotkniecie pojdzie do zwiazanego silnika (VoiceInput.maSilnik);
 * sam [mode] tego nie rozstrzyga (UNAVAILABLE z lista uslug, wyczerpana drabinka).
 */
@Composable
@OptIn(ExperimentalFoundationApi::class)
fun VoiceBar(
    listening: Boolean,
    mode: VoiceMode,
    message: String,
    str: Str,
    onToggle: () -> Unit,
    /**
     * Dlugie przytrzymanie = pelna diagnostyka glosu. NULL znaczy "nie ma takiego gestu" i tak
     * jest podawane w wydaniu: gest, ktory istnieje, poblyskuje wibracja i NIC nie robi, jest
     * gorszy od jego braku, bo przy okazji polyka zwykle dotkniecie i nie wlacza nasluchu.
     */
    onDiagnostyka: (() -> Unit)? = null,
    dialogAvailable: Boolean = false,
    hasEngine: Boolean = mode != VoiceMode.UNAVAILABLE,
) {
    val body = if (listening) Palette.Accent else Palette.Bone
    val shadow = if (listening) Palette.AccentDim else Palette.Muted

    androidx.compose.foundation.layout.Column(
        androidx.compose.ui.Modifier
            .fillMaxWidth()
            .padding(horizontal = 5.dp)
            .padding(top = 4.dp),
    ) {
        androidx.compose.foundation.layout.Box(
            androidx.compose.ui.Modifier
                .fillMaxWidth()
                .height(48.dp)
                .background(shadow)
                .padding(bottom = 4.dp)
                .background(body)
                .border(3.dp, Palette.Ink)
                // Dlugie przytrzymanie = pelna diagnostyka glosu. Ukryte przed uczniem,
                // dostepne od reki, gdy trzeba ustalic, czemu mikrofon milczy na danym telefonie.
                // W wydaniu onDiagnostyka jest NULL i combinedClickable nie przejmuje gestu:
                // dlugie przytrzymanie degraduje sie wtedy do zwyklego dotkniecia i wlacza
                // nasluch, zamiast zabrac uczniowi dotkniecie w zamian za nic.
                .combinedClickable(onLongClick = onDiagnostyka) { onToggle() },
            contentAlignment = androidx.compose.ui.Alignment.Center,
        ) {
            // Czysta czcionka (nie pixel-font): wielkie polskie znaki diakrytyczne (Ó, Ź, Ł)
            // w foncie 8px sa sciśniete i wygladaja zle. To jedyny przycisk z takimi znakami.
            Text(
                text = if (listening) str.listeningNow else str.speakAnswer,
                color = Palette.Ink,
                fontSize = 16.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = 1.5.sp,
                maxLines = 1,
            )
        }
        androidx.compose.foundation.layout.Row(
            androidx.compose.ui.Modifier.fillMaxWidth().padding(top = 3.dp),
            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
        ) {
            val label = when (VoicePolicy.label(listening, mode, message.isNotEmpty(), dialogAvailable, hasEngine)) {
                VoiceLabel.MESSAGE -> message
                VoiceLabel.ON_DEVICE -> str.voiceOnDevice
                VoiceLabel.ONLINE -> str.voiceOnline
                VoiceLabel.DIALOG -> str.voiceDialog
                VoiceLabel.KEYBOARD -> str.voiceKeyboardHint
            }
            Text(
                text = label,
                color = if (message.startsWith("✓")) Palette.Accent else Palette.Muted,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.Center,
                // Stala wysokosc paska: jedna linia, reszta w wielokropku. Teksty w Strings.kt
                // sa skrojone pod ~45 znakow, zeby na 360 dp nic nie trzeba bylo ucinac.
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
