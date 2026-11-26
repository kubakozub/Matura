package com.matura.app.audio

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.serialization.json.Json
import platform.AVFAudio.AVAudioPlayer
import platform.AVFAudio.AVAudioSession
import platform.AVFAudio.AVAudioSessionCategoryOptionAllowBluetoothA2DP
import platform.AVFAudio.AVAudioSessionCategoryOptionDefaultToSpeaker
import platform.AVFAudio.AVAudioSessionCategoryOptionMixWithOthers
import platform.AVFAudio.AVAudioSessionCategoryPlayAndRecord
import platform.AVFAudio.AVSpeechBoundary
import platform.AVFAudio.AVSpeechSynthesisVoice
import platform.AVFAudio.AVSpeechSynthesizer
import platform.AVFAudio.AVSpeechUtterance
import platform.AVFAudio.setActive
import platform.Foundation.NSBundle
import platform.Foundation.NSString
import platform.Foundation.NSURL
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.stringWithContentsOfFile

/**
 * Wymowa na iOS. Nagrania leza w katalogu `audio` paczki aplikacji pod TYMI SAMYMI nazwami co
 * assets/audio na Androidzie, ale jako AAC (.m4a) — AVAudioPlayer nie odtwarza Ogg/Opus.
 * Konwersje robi tools/ios-audio.sh (ffmpeg); indeks slow -> plikow (index.json) jest wspolny.
 *
 * Inaczej niz na Androidzie: gdy nagrania brak w paczce (np. przed pierwsza konwersja),
 * slowo czyta AVSpeechSynthesizer, zamiast milczec.
 */
@OptIn(ExperimentalForeignApi::class)
actual class Pronunciation internal constructor() {

    private var player: AVAudioPlayer? = null
    private val synteza by lazy { AVSpeechSynthesizer() }

    /** slowo (male litery) -> nazwa pliku z assets/audio/index.json. */
    private val indeks: Map<String, String> by lazy {
        runCatching {
            val sciezka = NSBundle.mainBundle.pathForResource("index", "json", "audio") ?: return@runCatching emptyMap()
            val tekst = NSString.stringWithContentsOfFile(sciezka, NSUTF8StringEncoding, null) ?: return@runCatching emptyMap()
            Json.decodeFromString<Map<String, String>>(tekst).mapKeys { it.key.lowercase() }
        }.getOrDefault(emptyMap())
    }

    actual fun hasClip(word: String): Boolean = indeks.containsKey(word.trim().lowercase())

    actual fun play(word: String, enabled: Boolean) {
        if (!enabled) return
        val klucz = word.trim().lowercase()
        if (klucz.isEmpty()) return
        val plik = indeks[klucz]
        if (plik != null && zagrajNagranie(plik)) return
        czytaj(word)
    }

    private fun zagrajNagranie(plik: String): Boolean = runCatching {
        val sciezka = NSBundle.mainBundle.pathForResource(plik.substringBeforeLast('.'), "m4a", "audio")
            ?: return false
        stop()
        SesjaAudio.przygotuj()
        val p = AVAudioPlayer(contentsOfURL = NSURL.fileURLWithPath(sciezka), error = null)
        player = p
        p.prepareToPlay()
        p.play()
    }.getOrDefault(false)

    private fun czytaj(word: String) {
        runCatching {
            SesjaAudio.przygotuj()
            val wypowiedz = AVSpeechUtterance.speechUtteranceWithString(word)
            wypowiedz.voice = AVSpeechSynthesisVoice.voiceWithLanguage("en-GB")
            synteza.stopSpeakingAtBoundary(AVSpeechBoundary.AVSpeechBoundaryImmediate)
            synteza.speakUtterance(wypowiedz)
        }
    }

    actual fun stop() {
        runCatching { player?.stop() }
        player = null
    }

    actual fun release() {
        stop()
        runCatching { synteza.stopSpeakingAtBoundary(AVSpeechBoundary.AVSpeechBoundaryImmediate) }
    }
}

@Composable
actual fun rememberPronunciation(): Pronunciation = remember { Pronunciation() }

/**
 * Jedna kategoria sesji audio dla calej aplikacji: odtwarzanie (wymowa, dzwieki) i nagrywanie
 * (tryb glosowy) bez przelaczania w trakcie rundy. DefaultToSpeaker — bez tego PlayAndRecord
 * gra przez sluchawke rozmowna; MixWithOthers — nie ucisza muzyki ucznia.
 */
@OptIn(ExperimentalForeignApi::class)
object SesjaAudio {
    private var gotowa = false

    fun przygotuj() {
        if (gotowa) return
        val sesja = AVAudioSession.sharedInstance()
        runCatching {
            sesja.setCategory(
                AVAudioSessionCategoryPlayAndRecord,
                withOptions = AVAudioSessionCategoryOptionDefaultToSpeaker or
                    AVAudioSessionCategoryOptionAllowBluetoothA2DP or
                    AVAudioSessionCategoryOptionMixWithOthers,
                error = null,
            )
            sesja.setActive(true, error = null)
            gotowa = true
        }
    }
}
