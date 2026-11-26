package com.matura.app

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.matura.app.data.Repository
import com.matura.app.ui.MaturaApp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        // Android 15+ wymusza rysowanie od krawedzi do krawedzi. Aplikacja ma wylacznie ciemne tlo
        // (#0D0F1A), wiec jawnie wymuszamy jasne ikony paska stanu i nawigacji — domyslne
        // SystemBarStyle.auto w trybie jasnym telefonu dawalo czarne ikony na ciemnym tle.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        val repo = Repository(applicationContext)
        setContent {
            MaturaApp(repo = repo, onExitApp = { finish() })
        }
    }
}
