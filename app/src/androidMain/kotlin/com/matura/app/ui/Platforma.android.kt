package com.matura.app.ui

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.imageResource
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat

/*
 * Androidowe strony granicy z ui/Platforma.kt. Tresc kazdej funkcji to kod, ktory do 0.9.18
 * siedzial bezposrednio w PlayScreen / Screens / Sprites — przeniesiony bez zmian zachowania.
 */

@Composable
actual fun BackHandler(enabled: Boolean, onBack: () -> Unit) {
    androidx.activity.compose.BackHandler(enabled = enabled, onBack = onBack)
}

@Composable
actual fun obraz(o: Obraz): ImageBitmap = ImageBitmap.imageResource(androidDrawable(o.nazwa))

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
        // "(0)" = okno zamkniete bez danych, "(0/0)" = okno zwrocilo pusta liste.
        val kod = "(" + wynik.resultCode + (if (wynik.data == null) ")" else "/0)")
        onWynik(slowa?.toList(), kod)
    }
    return remember(launcher) {
        OknoMowy { jezyk, podpowiedz ->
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

@Composable
actual fun EkranTestuMowy(str: Str, onBack: () -> Unit) = VoiceTestScreen(str = str, onBack = onBack)

@Composable
actual fun EkranTestuMikrofonu(str: Str, onBack: () -> Unit) = RawMicTestScreen(str = str, onBack = onBack)

@Composable
actual fun rememberOtworzAdres(): (String) -> Unit {
    val context = LocalContext.current
    val ctx by rememberUpdatedState(context)
    return remember {
        { adres ->
            // Przegladarke otwiera system, wiec brak uprawnienia INTERNET nie przeszkadza.
            runCatching {
                ctx.startActivity(
                    Intent(Intent.ACTION_VIEW, Uri.parse(adres)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
        }
    }
}

/**
 * Activity spod LocalContext. Compose potrafi owinac je w ContextWrapper, wiec schodzimy
 * po lancuchu baseContext; null, gdy kontekst nie nalezy do zadnego Activity (podglad, test).
 */
internal fun Context.znajdzActivity(): Activity? {
    var c: Context? = this
    while (c is ContextWrapper) {
        if (c is Activity) return c
        c = c.baseContext
    }
    return null
}
