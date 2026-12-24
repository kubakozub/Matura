package com.matura.app.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.matura.app.data.doBajtow
import com.matura.app.platform.logW
import org.jetbrains.skia.Image
import platform.AVFAudio.AVAudioSession
import platform.AVFAudio.AVAudioSessionRecordPermissionDenied
import platform.AVFAudio.AVAudioSessionRecordPermissionGranted
import platform.Foundation.NSBundle
import platform.Foundation.NSData
import platform.Foundation.NSURL
import platform.Foundation.dataWithContentsOfFile
import platform.Speech.SFSpeechRecognizer
import platform.Speech.SFSpeechRecognizerAuthorizationStatus
import platform.CoreGraphics.CGRectMake
import platform.UIKit.UIActivityViewController
import platform.UIKit.UIApplication
import platform.UIKit.UIApplicationOpenSettingsURLString
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue
import kotlinx.cinterop.useContents
import platform.UIKit.popoverPresentationController

/* iOS-owe strony granicy z ui/Platforma.kt. */

/** iOS nie ma systemowego przycisku "wstecz" — kazdy ekran ma wlasna strzalke powrotu. */
@Composable
actual fun BackHandler(enabled: Boolean, onBack: () -> Unit) = Unit

private val obrazy = HashMap<String, ImageBitmap>()

/**
 * PNG z katalogu `drawable-nodpi` w paczce aplikacji (te same pliki co res/drawable-nodpi na Androidzie,
 * dolaczane przez iosApp/project.yml). Dekodowane raz, w rozmiarze natywnym — bez skalowania
 * gestosci, ktore rozmyloby grafike pikselowa.
 */
@Composable
actual fun obraz(o: Obraz): ImageBitmap = remember(o.nazwa) { zaladujObraz(o.nazwa) }

internal fun zaladujObraz(nazwa: String): ImageBitmap = obrazy.getOrPut(nazwa) {
    val sciezka = NSBundle.mainBundle.pathForResource(nazwa, "png", "drawable-nodpi")
    val dane = sciezka?.let { NSData.dataWithContentsOfFile(it) }
    if (dane == null) {
        logW("MaturaObrazy", "brak grafiki drawable-nodpi/$nazwa.png w paczce aplikacji")
        ImageBitmap(1, 1)
    } else {
        Image.makeFromEncoded(dane.doBajtow()).toComposeImageBitmap()
    }
}

internal fun naGlownym(blok: () -> Unit) = dispatch_async(dispatch_get_main_queue(), blok)

/** Zgoda na mikrofon I na rozpoznawanie mowy — iOS pyta o nie osobno, gra potrzebuje obu. */
internal fun zgodaNaGlos(): Boolean =
    AVAudioSession.sharedInstance().recordPermission == AVAudioSessionRecordPermissionGranted &&
        SFSpeechRecognizer.authorizationStatus() ==
        SFSpeechRecognizerAuthorizationStatus.SFSpeechRecognizerAuthorizationStatusAuthorized

@Composable
actual fun rememberUprawnieniaMikrofonu(): UprawnieniaMikrofonu = remember {
    object : UprawnieniaMikrofonu {
        override fun jest(): Boolean = zgodaNaGlos()

        /**
         * iOS pokazuje okienko zgody tylko raz: przed odmowa zwracamy true (mozna pytac),
         * a po pierwszej odmowie false — dzieki temu PlayScreen od razu kieruje ucznia do Ustawien,
         * zamiast wymagac kolejnego martwego dotkniecia.
         */
        override fun uzasadnienie(): Boolean? {
            val mic = AVAudioSession.sharedInstance().recordPermission
            val mowa = SFSpeechRecognizer.authorizationStatus()
            val odmowa = mic == AVAudioSessionRecordPermissionDenied ||
                mowa == SFSpeechRecognizerAuthorizationStatus.SFSpeechRecognizerAuthorizationStatusDenied ||
                mowa == SFSpeechRecognizerAuthorizationStatus.SFSpeechRecognizerAuthorizationStatusRestricted
            return !odmowa
        }

        override fun otworzUstawienia() {
            val url = NSURL.URLWithString(UIApplicationOpenSettingsURLString)
                ?: error("brak adresu ustawien")
            UIApplication.sharedApplication.openURL(url, emptyMap<Any?, Any>(), null)
        }
    }
}

@Composable
actual fun rememberProsbaOZgode(onWynik: (Boolean) -> Unit): () -> Unit {
    val wynik by rememberUpdatedState(onWynik)
    return remember {
        {
            AVAudioSession.sharedInstance().requestRecordPermission { mikrofon ->
                if (!mikrofon) {
                    naGlownym { wynik(false) }
                } else {
                    SFSpeechRecognizer.requestAuthorization { status ->
                        naGlownym {
                            wynik(status == SFSpeechRecognizerAuthorizationStatus.SFSpeechRecognizerAuthorizationStatusAuthorized)
                        }
                    }
                }
            }
        }
    }
}

/** iOS nie ma modalnego okna dyktowania; [Glos.oknoDostepne] jest false, wiec tu nie trafiamy. */
@Composable
actual fun rememberOknoMowy(onWynik: (slowa: List<String>?, kod: String) -> Unit): OknoMowy =
    remember { OknoMowy { _, _ -> throw UnsupportedOperationException("iOS: brak okna systemowego") } }

@Composable
actual fun EkranTestuMowy(str: Str, onBack: () -> Unit) = EkranNiedostepny(str.voiceTest, str, onBack)

@Composable
actual fun EkranTestuMikrofonu(str: Str, onBack: () -> Unit) = EkranNiedostepny(str.rawMic, str, onBack)

/** Ekrany diagnostyczne Androida (silniki SpeechRecognizer, AudioRecord) nie maja odpowiednika na iOS. */
@Composable
private fun EkranNiedostepny(tytul: String, str: Str, onBack: () -> Unit) {
    ScreenScaffold(tytul, onBack, str.back) {
        Column(Modifier.fillMaxSize().padding(16.dp)) {
            Text(
                str.iosDiagnosticsUnavailable,
                color = Palette.Bone,
                fontSize = 14.sp,
            )
        }
    }
}

@OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)
@Composable
actual fun rememberUdostepnij(): (String) -> Unit = remember {
    { tekst ->
        val ekran = UIApplication.sharedApplication.keyWindow?.rootViewController
        if (ekran != null) {
            val okno = UIActivityViewController(activityItems = listOf(tekst), applicationActivities = null)
            // Na iPadzie to okno jest dymkiem i bez punktu zaczepienia UIKit konczy aplikacje
            // wyjatkiem. Na iPhonie popoverPresentationController jest nullem.
            okno.popoverPresentationController?.let { dymek ->
                dymek.sourceView = ekran.view
                dymek.sourceRect = ekran.view.bounds.useContents {
                    CGRectMake(origin.x + size.width / 2, origin.y + size.height / 2, 1.0, 1.0)
                }
                dymek.permittedArrowDirections = 0u
            }
            ekran.presentViewController(okno, animated = true, completion = null)
        }
    }
}

@Composable
actual fun rememberOtworzAdres(): (String) -> Unit {
    val uri = LocalUriHandler.current
    return remember(uri) { { adres -> runCatching { uri.openUri(adres) } } }
}
