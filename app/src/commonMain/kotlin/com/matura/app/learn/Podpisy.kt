package com.matura.app.learn

import com.matura.app.model.Direction
import com.matura.app.model.Entry
import com.matura.app.model.UiLanguage
import com.matura.app.model.WordProgress
import com.matura.app.model.WordSet

/**
 * Zdania o nauce skladane z policzonych liczb: podpisy menu, opis karty gracza i wiersze bloku
 * nagrod. Czyste funkcje, zeby test sprawdzal, ze zdanie powtarza te sama liczbe, co ksiega.
 *
 * Zasady tekstu: fakty bez ocen, bez poganiania i bez wyrzutow, bez procentow i prognoz; formy
 * neutralne wobec plci.
 */
object Podpisy {

    private fun t(lang: UiLanguage, pl: String, en: String) = if (lang == UiLanguage.PL) pl else en

    private val POWTORKI_PL = FormyLiczby("powtórka", "powtórki", "powtórek")
    private val POWTORKI_EN = FormyLiczby("review", "reviews", "reviews")
    private val NOWE_PL = FormyLiczby("nowe słowo", "nowe słowa", "nowych słów")
    private val NOWE_EN = FormyLiczby("new word", "new words", "new words")

    private fun powtorki(n: Int, lang: UiLanguage) =
        Podsumowanie.liczba(n, if (lang == UiLanguage.PL) POWTORKI_PL else POWTORKI_EN)

    private fun nowe(n: Int, lang: UiLanguage) =
        Podsumowanie.liczba(n, if (lang == UiLanguage.PL) NOWE_PL else NOWE_EN)

    /** Podpis przycisku dziennej sesji: co naprawde czeka dzis i ile to mniej wiecej potrwa. */
    fun sesji(plan: PlanSesji, saNieznane: Boolean, naJutro: Int, lang: UiLanguage): String {
        if (plan.pusty) {
            val dzis = t(lang, "Na dziś nic nie czeka.", "Nothing is due today.")
            if (naJutro <= 0) return dzis
            return dzis + " " + t(lang, "Na jutro: ", "For tomorrow: ") + powtorki(naJutro, lang) + "."
        }
        val minuty = ((plan.orientacyjneSekundy + 59) / 60).coerceAtLeast(1)
        val co = listOfNotNull(
            plan.powtorki.size.takeIf { it > 0 }?.let { powtorki(it, lang) },
            plan.nowe.size.takeIf { it > 0 }?.let { nowe(it, lang) },
        ).joinToString(t(lang, " i ", " and "))
        val zdanie = t(lang, "Na dziś: $co, ok. $minuty min", "Today: $co, about $minuty min")
        val pelna = plan.nowe.isEmpty() && plan.powtorki.size >= Sesja.MAKS_SLOW && saNieznane
        if (!pelna) return zdanie
        return zdanie + ". " + t(
            lang,
            "Sesja jest pełna powtórek. Po nowe słowa zajrzyj do GRAJ.",
            "The session is full of reviews. For new words go to PLAY.",
        )
    }

    /** Ile slow z historia czeka na jutro (razem z tymi, ktorych termin juz minal). */
    fun naJutro(
        progress: Map<String, WordProgress>,
        ids: Collection<String>,
        kierunek: Direction,
        dzien: Int,
    ): Int = ids.toSet().count { id -> progress[Srs.key(id, kierunek)]?.let { it.dueDay <= dzien + 1 } == true }

    /** Podpis "Trudnych slow"; null przy pustej liscie (zostaje staly opis przycisku). */
    fun trudnych(n: Int, lang: UiLanguage): String? =
        if (n <= 0) null else t(lang, "Słowa do powtórki: $n", "Words to review: $n")

    /** Pierwsze [ile] hasel katalogu bez historii w tym kierunku, w kolejnosci katalogu. */
    fun noweSlowa(
        katalog: List<WordSet>,
        progress: Map<String, WordProgress>,
        kierunek: Direction,
        ile: Int = 5,
    ): List<Entry> = katalog.asSequence()
        .flatMap { it.entries.asSequence() }
        .filter { it.id.isNotBlank() && Srs.key(it.id, kierunek) !in progress }
        .distinctBy { it.id }
        .take(ile)
        .toList()

    /** Karta gracza jednym zdaniem dla czytnika ekranu. */
    fun opisKarty(s: StanKarty, lang: UiLanguage, klikalna: Boolean): String {
        val pl = lang == UiLanguage.PL
        val czesci = ArrayList<String>()
        czesci += t(lang, "Etap ${s.etap.numer} z ${Etap.entries.size}: ", "Stage ${s.etap.numer} of ${Etap.entries.size}: ") +
            zdaniowo(if (pl) s.etap.pl else s.etap.en)
        czesci += Nagrody.nastepny(s.xp)?.let { t(lang, "${s.xp} z ${it.prog} XP", "${s.xp} of ${it.prog} XP") }
            ?: "${s.xp} XP"
        czesci += if (s.celZaliczony) {
            t(lang, "Cel dnia zaliczony: ${s.xpDzis} XP", "Daily goal done: ${s.xpDzis} XP")
        } else {
            t(lang, "Dziś ${s.xpDzis} z ${s.cel} XP", "Today ${s.xpDzis} of ${s.cel} XP")
        }
        czesci += t(lang, "Seria dni: ${s.seria}", "Day streak: ${s.seria}")
        czekanie(s.seriaCzeka, lang)?.let { czesci += it.removeSuffix(".") }
        s.odliczanie?.let { czesci += zdaniowo(if (pl) it.pl else it.en).removeSuffix("!") }
        if (klikalna) czesci += t(lang, "Otwórz osiągnięcia", "Open achievements")
        return czesci.joinToString(". ") + "."
    }

    /** "PRÓBNA MATURA" -> "Próbna matura": wersaliki czytnik potrafi literowac. */
    private fun zdaniowo(s: String): String = s.take(1) + s.drop(1).lowercase()

    /** Zdanie o serii, ktora przeczekuje opuszczony dzien; null, gdy nic nie czeka. */
    fun czekanie(dni: Int, lang: UiLanguage): String? = when {
        dni <= 0 -> null
        dni == 1 -> t(lang, "Wczoraj było wolne. Seria czeka.", "Yesterday was a day off. Your streak is waiting.")
        else -> t(lang, "Dwa dni wolnego. Seria czeka.", "Two days off. Your streak is waiting.")
    }

    // ---- blok nagrod po rundzie ----------------------------------------------------------

    /** Rozpisanie punktow: "Nowe z pamięci: 3 (+30 XP)". */
    fun rozpisanie(n: NagrodaRundy, lang: UiLanguage): List<String> = n.rozpisanie.map { p ->
        val nazwa = if (lang == UiLanguage.PL) p.rodzaj.pl else p.rodzaj.en
        if (p.xp > 0) "$nazwa: ${p.ile} (+${p.xp} XP)" else "$nazwa: ${p.ile}"
    }

    /** Zdania wyjasniajace, najwyzej trzy: czemu nie ma punktow, co z pomylkami, ktory limit. */
    fun wyjasnienia(n: NagrodaRundy, proby: List<Attempt>, lang: UiLanguage): List<String> {
        val out = ArrayList<String>()
        val sprawdzone = proby.any { it.outcome != Outcome.PRZERWANA }
        val dobre = proby.filter { it.outcome == Outcome.POPRAWNA }
        if (n.rozpisanie.isEmpty() && n.xp == 0) {
            if (!sprawdzone) {
                out += t(
                    lang,
                    "Ta runda nie sprawdziła żadnego słowa, więc XP stoi w miejscu.",
                    "This round checked no words, so XP did not move.",
                )
            } else if (dobre.isNotEmpty() && dobre.all { it.task == com.matura.app.model.TaskKind.ROZPOZNANIE }) {
                out += t(
                    lang,
                    "W trybach wyboru XP daje tylko pierwsze rozpoznanie nowego słowa. Wpisz te słowa jutro " +
                        "w KLASYCZNYM albo NA CZAS: wtedy dają więcej XP.",
                    "In choice modes only the first recognition of a new word gives XP. Type these words tomorrow " +
                        "in CLASSIC or TIME ATTACK: there they give more XP.",
                )
            } else if (dobre.isNotEmpty()) {
                out += t(
                    lang,
                    "Bez XP w tej rundzie: te słowa masz już dziś zaliczone albo ich termin jeszcze nie minął.",
                    "No XP this round: these words are already passed today or not due yet.",
                )
            }
        }
        if (proby.any { it.outcome in Podsumowanie.POMOC }) {
            out += t(
                lang,
                "Słowa z pomyłką albo pokazaną odpowiedzią zaliczysz najwcześniej jutro.",
                "Words you missed or were shown can be passed tomorrow at the earliest.",
            )
        }
        for (l in n.limity) out += if (lang == UiLanguage.PL) l.pl else l.en
        if (n.noweDzisPrzekroczone) {
            out += t(
                lang,
                "Dziś doszło już ${Nagrody.DUZO_NOWYCH} nowych słów. Wszystkie wrócą jutro, więc reszta może poczekać.",
                "That is already ${Nagrody.DUZO_NOWYCH} new words today. They all come back tomorrow, so the rest can wait.",
            )
        }
        return out.take(3)
    }

    /** Zdanie o celu dnia po rundzie. Gdy cel padl w TEJ rundzie, nazywa to juz naglowek nad nim. */
    fun celDnia(n: NagrodaRundy, lang: UiLanguage): String = when {
        n.celZaliczonyTeraz && !n.celZaliczony -> t(
            lang,
            "Cel zaliczony przed zmianą doby. W nowym dniu masz ${n.xpDzisPo} z ${n.cel} XP.",
            "Goal done before the day changed. In the new day you have ${n.xpDzisPo} of ${n.cel} XP.",
        )
        n.celZaliczonyTeraz && n.xpDzisPo > n.cel -> t(
            lang, "Cel to ${n.cel} XP, a masz już ${n.xpDzisPo}. Reszta to bonus.",
            "The goal is ${n.cel} XP and you have ${n.xpDzisPo}. The rest is a bonus.",
        )
        n.celZaliczonyTeraz -> t(lang, "${n.xpDzisPo} z ${n.cel} XP.", "${n.xpDzisPo} of ${n.cel} XP.")
        n.celZaliczony && n.xpDzisPo > n.cel -> t(
            lang,
            "Cel dnia ${n.cel} XP zaliczony. Dziś masz ${n.xpDzisPo} XP, reszta to bonus.",
            "Daily goal of ${n.cel} XP done. You have ${n.xpDzisPo} XP today, the rest is a bonus.",
        )
        n.celZaliczony -> t(lang, "Cel dnia zaliczony: ${n.xpDzisPo} XP.", "Daily goal done: ${n.xpDzisPo} XP.")
        // Cel obnizony w ciagu dnia: punktow jest dosc, ale ksiega zaliczy go nastepnym slowem.
        n.xpDzisPo >= n.cel -> t(
            lang, "Cel dnia zaliczy następne słowo.", "The next word you pass completes today's goal.",
        )
        else -> t(
            lang,
            "Do celu dnia brakuje ${n.cel - n.xpDzisPo} XP.",
            "${n.cel - n.xpDzisPo} XP to go for today's goal.",
        )
    }

    /** Co ta runda zrobila z seria dni; null, gdy dzien nie zostal w niej zaliczony. */
    fun seria(n: NagrodaRundy, lang: UiLanguage): String? = when {
        !n.celZaliczonyTeraz -> null
        n.pierwszyDzien -> t(lang, "Pierwszy dzień zaliczony.", "First day done.")
        n.nowaSeria -> t(
            lang,
            "Nowa seria, dzień 1. Dni nauki razem: ${n.dniNauki}.",
            "New streak, day 1. Study days in total: ${n.dniNauki}.",
        )
        n.wolneUzyte > 0 -> t(
            lang,
            "Dzień wolny wykorzystany. Seria trwa: ${n.seriaPo}.",
            "A day off was used. The streak goes on: ${n.seriaPo}.",
        )
        else -> t(lang, "Seria dni: ${n.seriaPo}.", "Day streak: ${n.seriaPo}.")
    }
}
