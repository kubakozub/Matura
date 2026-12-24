package com.matura.app.learn

import com.matura.app.model.UiLanguage

/** Tekst przycisku UDOSTEPNIJ. Bez nazwy gracza: wychodzi z telefonu, wiec niesie tylko wynik. */
object Udostepnianie {
    const val LINK = "https://play.google.com/store/apps/details?id=com.matura.app"

    private val TRAFIENIA_PL = FormyLiczby("trafienie", "trafienia", "trafień")
    private val TRAFIENIA_EN = FormyLiczby("hit", "hits", "hits")

    fun wynik(
        tryb: String,
        zestaw: String,
        punkty: Int,
        trafienia: Int,
        seria: Int,
        rekord: Boolean,
        odliczanie: Odliczanie?,
        lang: UiLanguage,
    ): String {
        val pl = lang == UiLanguage.PL
        val nowy = when {
            !rekord -> ""
            pl -> " (nowy rekord)"
            else -> " (new record)"
        }
        val pytanie = if (pl) "Pobijesz?" else "Can you beat it?"
        val ile = (odliczanie as? Odliczanie.Dni)?.ile ?: if (odliczanie == Odliczanie.Sto) Odliczanie.STO_DNI else null
        val matura = when {
            ile != null -> if (pl) "Do matury $ile dni. " else "$ile days until the matura. "
            odliczanie == Odliczanie.Jutro -> if (pl) "Matura jutro. " else "The matura is tomorrow. "
            odliczanie == Odliczanie.Dzis -> if (pl) "Matura dziś. " else "The matura is today. "
            else -> ""
        }
        return listOf(
            if (pl) "Matura Angielski: gra w słówka" else "Matura: an English vocabulary game",
            "$tryb, $zestaw",
            if (pl) "$punkty pkt$nowy, ${Podsumowanie.liczba(trafienia, TRAFIENIA_PL)}, seria $seria"
            else "$punkty pts$nowy, ${Podsumowanie.liczba(trafienia, TRAFIENIA_EN)}, streak $seria",
            matura + pytanie,
            LINK,
        ).joinToString("\n")
    }
}
