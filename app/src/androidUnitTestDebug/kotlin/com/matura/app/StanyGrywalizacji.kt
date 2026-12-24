package com.matura.app

import androidx.compose.runtime.Composable
import com.matura.app.data.BuiltInSets
import com.matura.app.data.SampleData
import com.matura.app.learn.Nagrody
import com.matura.app.learn.Odznaki
import com.matura.app.learn.Podsumowanie
import com.matura.app.learn.Srs
import com.matura.app.model.Direction
import com.matura.app.model.Dorobek
import com.matura.app.model.Options
import com.matura.app.model.Profile
import com.matura.app.model.SaveData
import com.matura.app.model.UiLanguage
import com.matura.app.model.WordProgress
import com.matura.app.ui.AchievementsScreen
import com.matura.app.ui.Str
import com.matura.app.ui.stanMenu

/** Trzy zapisy do ogladania i mierzenia ekranow: nowy uczen, uczen w toku i uczen z dluga seria. */
internal object StanyGrywalizacji {
    /** 24 grudnia 2026: do domyslnej matury (6 maja 2027) zostaja 133 dni. */
    const val DZIEN = 20_811

    private fun postep(ile: Int, box: Int, od: Int = 0, termin: Int): Map<String, WordProgress> =
        SampleData.builtInSets().flatMap { it.entries }.drop(od).take(ile).associate {
            Srs.key(it.id, Direction.TERM_TO_DEF) to
                WordProgress(box = box, dueDay = termin, mistakes = if (od == 0) 2 else 0)
        }

    /** Odznaki z tych samych regul, co w aplikacji; wpisane recznie moglyby przeczyc liczbom obok. */
    private fun SaveData.zOdznakami(): SaveData = copy(
        dorobek = Odznaki.odblokuj(dorobek, Odznaki.liczniki(this, SampleData.builtInSets()), DZIEN - 1, poCichu = true),
    )

    val nowy = SaveData(profile = Profile(name = "Ola"), sets = BuiltInSets.all())

    val wToku = nowy.copy(
        profile = Profile("Ola", gamesPlayed = 7, totalKills = 120, bestScore = 640, bestStreak = 7),
        progress = postep(12, 1, termin = DZIEN) + postep(20, 3, od = 12, termin = DZIEN + 4),
        dorobek = Dorobek(xp = 460, dzien = DZIEN, xpDzis = 25, seria = 4, seriaDzien = DZIEN - 1, rekordSerii = 6, dniNauki = 9),
    ).zOdznakami().let { it.copy(dorobek = it.dorobek.copy(odznakiNowe = setOf("SLOWA_25"))) }

    val dlugaSeria = nowy.copy(
        profile = Profile("Aleksandra", gamesPlayed = 212, totalKills = 3120, bestScore = 4210, bestStreak = 64),
        progress = postep(180, 4, termin = DZIEN + 20),
        dorobek = Dorobek(
            xp = 5230, dzien = DZIEN, xpDzis = 85, seria = 41, seriaDzien = DZIEN, wolne = 2,
            rekordSerii = 41, dniNauki = 58,
        ),
        options = Options(celDnia = 60),
    ).zOdznakami()

    fun menu(d: SaveData) = stanMenu(d, DZIEN, DZIEN)
    fun karta(d: SaveData) = Nagrody.stanKarty(d.dorobek, d.options, DZIEN, DZIEN)

    @Composable
    fun Osiagniecia(d: SaveData = wToku) = AchievementsScreen(
        str = Str(UiLanguage.PL),
        data = d,
        karta = karta(d),
        liczniki = Odznaki.liczniki(d, SampleData.builtInSets()),
        slownik = Podsumowanie.dzialu(
            d.progress, SampleData.builtInSets().flatMap { z -> z.entries.map { it.id } }, Direction.TERM_TO_DEF, DZIEN,
        ),
        nowe = d.dorobek.odznakiNowe,
        onBack = {},
    )
}
