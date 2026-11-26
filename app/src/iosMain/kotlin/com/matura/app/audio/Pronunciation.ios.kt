package com.matura.app.audio

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.serialization.json.Json
import platform.AVFAudio.AVAudioPlayer
import platform.AVFAudio.AVAudioSession
import platform.AVFAudio.AVAudioSessionCategoryOptionAllowBluetooth
import platform.AVFAudio.AVAudioSessionCategoryOptionAllowBluetoothA2DP
import platform.AVFAudio.AVAudioSessionCategoryOptionDefaultToSpeaker
import platform.AVFAudio.AVAudioSessionCategoryOptionMixWithOthers
import platform.AVFAudio.AVAudioSessionCategoryPlayAndRecord
import platform.AVFAudio.AVAudioSessionCategoryPlayback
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
 * Gdy nagrania brak w paczce (np. wlasny zestaw ucznia albo przed pierwsza konwersja),
 * slowo czyta AVSpeechSynthesizer, zamiast milczec.
 */
@OptIn(ExperimentalForeignApi::class)
actual class Pronunciation internal constructor() {

    private var player: AVAudioPlayer? = null
    private var synteza: AVSpeechSynthesizer? = null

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
        SesjaAudio.przygotuj(nagrywanie = false)
        val p = AVAudioPlayer(contentsOfURL = NSURL.fileURLWithPath(sciezka), error = null)
        player = p
        p.prepareToPlay()
        p.play()
    }.getOrDefault(false)

    private fun czytaj(word: String) {
        runCatching {
            stop()
            SesjaAudio.przygotuj(nagrywanie = false)
            val wypowiedz = AVSpeechUtterance.speechUtteranceWithString(word)
            wypowiedz.voice = AVSpeechSynthesisVoice.voiceWithLanguage("en-GB")
                ?: AVSpeechSynthesisVoice.voiceWithLanguage("en-US")
            val s = synteza ?: AVSpeechSynthesizer().also { synteza = it }
            s.stopSpeakingAtBoundary(AVSpeechBoundary.AVSpeechBoundaryImmediate)
            s.speakUtterance(wypowiedz)
        }
    }

    actual fun stop() {
        runCatching { player?.stop() }
        player = null
        runCatching { synteza?.stopSpeakingAtBoundary(AVSpeechBoundary.AVSpeechBoundaryImmediate) }
    }

    actual fun release() {
        stop()
        synteza = null
    }
}

@Composable
actual fun rememberPronunciation(): Pronunciation = remember { Pronunciation() }

/**
 * Konfiguracja i reaktywacja sesji audio iOS.
 *
 * iOS sam dezaktywuje AVAudioSession po rozmowie telefonicznej, Siri, alarmie i po powrocie z tla,
 * wiec `setActive(true)` musimy wolac za kazdym razem (a nie raz na cale zycie procesu).
 * Do samego odtwarzania wymowy uzywamy `Playback`, a `PlayAndRecord` (z obsluga mikrofonow
 * Bluetooth / AirPods oraz glosnika telefonu) wlaczamy dopiero wtedy, gdy startuje nagrywanie.
 */
@OptIn(ExperimentalForeignApi::class)
object SesjaAudio {
    fun przygotuj(nagrywanie: Boolean = false): Boolean {
        val sesja = AVAudioSession.sharedInstance()
        return runCatching {
            val okKategoria = if (nagrywanie) {
                sesja.setCategory(
                    AVAudioSessionCategoryPlayAndRecord,
                    withOptions = AVAudioSessionCategoryOptionDefaultToSpeaker or
                        AVAudioSessionCategoryOptionAllowBluetooth or
                        AVAudioSessionCategoryOptionAllowBluetoothA2DP or
                        AVAudioSessionCategoryOptionMixWithOthers,
                    error = null,
                )
            } else if (sesja.category != AVAudioSessionCategoryPlayAndRecord) {
                sesja.setCategory(
                    AVAudioSessionCategoryPlayback,
                    withOptions = AVAudioSessionCategoryOptionMixWithOthers,
                    error = null,
                )
            } else {
                true
            }
            val okAktywna = sesja.setActive(true, error = null)
            okKategoria && okAktywna
        }.getOrDefault(false)
    }
}
