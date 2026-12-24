package com.matura.app.ui

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.Settings
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import java.util.concurrent.ConcurrentHashMap

/*
 * Androidowe strony granicy z ui/Platforma.kt.
 */

@Composable
actual fun BackHandler(enabled: Boolean, onBack: () -> Unit) {
    androidx.activity.compose.BackHandler(enabled = enabled, onBack = onBack)
}

/**
 * Pamiec zdekodowanych grafik pikselowych (wszystkie pochodza z `res/drawable-nodpi` i nie
 * zaleza od motywu ani gestosci). Eliminuje ~54 wywolania JNI `Resources.getValue` na klatke
 * przy rekompozycji ekranu gry (~70 kB alokacji na klatke).
 */
private val obrazyAndroid = ConcurrentHashMap<Int, ImageBitmap>(192)

@Composable
actual fun obraz(o: Obraz): ImageBitmap {
    val id = androidDrawable(o.nazwa)
    obrazyAndroid[id]?.let { return it }
    val appRes = LocalContext.current.applicationContext.resources
    return obrazyAndroid.getOrPut(id) {
        val opts = BitmapFactory.Options().apply { inScaled = false }
        BitmapFactory.decodeResource(appRes, id, opts)?.asImageBitmap() ?: ImageBitmap(1, 1)
    }
}

@Composable
actual fun rememberUprawnieniaMikrofonu(): UprawnieniaMikrofonu {
    val context = LocalContext.current
    return remember(context) {
        val activity = context.znajdzActivity()
        object : UprawnieniaMikrofonu {
            override fun jest(): Boolean = ContextCompat.checkSelfPermission(
                context, Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED

            override fun uzasadnienie(): Boolean? = activity?.let {
                ActivityCompat.shouldShowRequestPermissionRationale(it, Manifest.permission.RECORD_AUDIO)
            }

            override fun otworzUstawienia() {
                val i = Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:" + context.packageName),
                )
                if (activity != null) activity.startActivity(i)
                else context.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        }
    }
}

@Composable
actual fun rememberProsbaOZgode(onWynik: (Boolean) -> Unit): () -> Unit {
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission(), onWynik)
    return remember(launcher) { { launcher.launch(Manifest.permission.RECORD_AUDIO) } }
}

@Composable
actual fun rememberOknoMowy(onWynik: (slowa: List<String>?, kod: String) -> Unit): OknoMowy {
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { wynik ->
        val slowa = if (wynik.resultCode == Activity.RESULT_OK)
            wynik.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS) else null
        // "(0)" = okno zamkniete bez danych, "(-1/0)" = okno zwrocilo pusta liste, "(-1/N)" = N hipotez.
        val kod = "(" + wynik.resultCode + (if (wynik.data == null) ")" else "/${slowa?.size ?: 0})")
        onWynik(slowa?.toList(), kod)
    }
    // Jawny obiekt zamiast konwersji SAM z lambdy: lint (RememberReturnType) bral ostatnie
    // wyrazenie lambdy — launcher.launch(), czyli Unit — za wynik remember.
    return remember(launcher) {
        object : OknoMowy {
            override fun otworz(jezyk: String, podpowiedz: String) {
                val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, jezyk)
                    putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 6)
                    putExtra(RecognizerIntent.EXTRA_PROMPT, podpowiedz)
                }
                launcher.launch(i)
            }
        }
    }
}

@Composable
actual fun EkranTestuMowy(str: Str, onBack: () -> Unit) = VoiceTestScreen(str = str, onBack = onBack)

@Composable
actual fun EkranTestuMikrofonu(str: Str, onBack: () -> Unit) = RawMicTestScreen(str = str, onBack = onBack)

@Composable
actual fun rememberUdostepnij(): (String) -> Unit {
    val kontekst by rememberUpdatedState(LocalContext.current)
    return remember {
        { tekst ->
            runCatching {
                val wyslij = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, tekst)
                kontekst.startActivity(
                    Intent.createChooser(wyslij, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }
        }
    }
}

@Composable
actual fun rememberOtworzAdres(): (String) -> Unit {
    val kontekst by rememberUpdatedState(LocalContext.current)
    return remember {
        { adres ->
            runCatching {
                val i = Intent(Intent.ACTION_VIEW, Uri.parse(adres)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                kontekst.startActivity(i)
            }
        }
    }
}

private tailrec fun Context.znajdzActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.znajdzActivity()
    else -> null
}
