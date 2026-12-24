package com.matura.app.ui

import com.matura.app.model.UiLanguage

/**
 * Teksty grywalizacji. Jezyk wchodzi wprost, jak w SesjaStr. Napisy oznaczone (P) rysuje czcionka
 * pikselowa: bez nawiasow, procentu, cudzyslowow, srednika i znaku rownosci.
 */
class GryStr(val lang: UiLanguage) {
    private fun t(pl: String, en: String) = if (lang == UiLanguage.PL) pl else en

    // ---- karta gracza (P)
    fun etap(nr: Int, z: Int) = t("ETAP $nr Z $z", "STAGE $nr OF $z")
    fun dzis(xp: Int, cel: Int, zaliczony: Boolean) =
        if (zaliczony) t("DZIŚ: $xp XP", "TODAY: $xp XP") else t("DZIŚ: $xp / $cel XP", "TODAY: $xp / $cel XP")
    fun seria(n: Int) = if (n > 0) t("SERIA DNI: $n", "DAY STREAK: $n") else t("ZACZNIJ SERIĘ DNI", "START A DAY STREAK")
    fun noweOdznaki(n: Int) = t("NOWE: $n", "NEW: $n")
    fun powitanieXp(xp: Int) = t(
        "Nowe w tej wersji: punkty nauki (XP), etapy, cel dnia, seria dni i odznaki za naukę. " +
            "Dotychczasowa nauka jest już policzona: $xp XP.",
        "New in this version: study points (XP), stages, a daily goal, a day streak and badges for learning. " +
            "What you have learned so far is already counted: $xp XP.",
    )
    val dzisZrobione get() = t("CEL DNIA ZALICZONY", "DAILY GOAL DONE")

    // ---- blok nagrod
    val nauka get() = t("PUNKTY NAUKI", "STUDY POINTS")
    val nowyEtap get() = t("NOWY ETAP", "NEW STAGE")
    fun noweOdznakiNaglowek(n: Int) = if (n == 1) t("NOWA ODZNAKA", "NEW BADGE") else t("NOWE ODZNAKI: $n", "NEW BADGES: $n")
    fun wiecejOdznak(n: Int) = t("Więcej w OSIĄGNIĘCIACH: $n.", "More in ACHIEVEMENTS: $n.")
    val dzienWolny get() = t("+1 DZIEŃ WOLNY", "+1 DAY OFF")
    val nowyRekord get() = t("NOWY REKORD", "NEW RECORD")
    fun poprzedniRekord(n: Int) =
        t("Poprzedni najlepszy wynik w tym trybie: $n pkt.", "Previous best in this mode: $n pts.")
    val noweSlowa get() = t("NOWE SŁOWA", "NEW WORDS")
    val noweSlowaOpis get() = t("5 nowych słów, spokojna runda.", "5 new words, a calm round.")
    val udostepnij get() = t("UDOSTĘPNIJ", "SHARE")

    // ---- profil
    val slownik get() = t("SŁOWNIK", "DICTIONARY")
    val odznaki get() = t("ODZNAKI", "BADGES")
    val etapy get() = t("ETAPY", "STAGES")
    val zasady get() = t("ZASADY", "RULES")
    fun stopien(nr: Int, z: Int) = t("ODZNAKA $nr Z $z", "BADGE $nr OF $z")
    val nowa get() = t("NOWA", "NEW")
    fun nastepnyEtap(tytul: String, xp: Int) =
        t("Następny etap: $tytul, brakuje $xp XP.", "Next stage: $tytul, $xp XP to go.")
    val najwyzszyEtap get() = t("Najwyższy etap. Kolejne okrążenie co 2500 XP.", "Top stage. A new lap every 2500 XP.")
    val dniNauki get() = t("Dni nauki", "Study days")
    val rekordSerii get() = t("Najdłuższa seria dni", "Longest day streak")
    val dniWolne get() = t("Dni wolne w zapasie", "Days off in reserve")
    val poznane get() = t("Słowa poznane", "Words met")
    val utrwalone get() = t("Utrwalone choć raz", "Consolidated at least once")
    val powtorki get() = t("Powtórki w terminie", "On-time reviews")
    val seriaWGrze get() = t("Najdłuższa seria w grze", "Best in-game streak")
    val statystykiGry get() = t("GRA", "GAME")
    /** Najpierw to, co uczen ma zrobic; zer nie wypisujemy, bo tylko zaslaniaja reszte. */
    fun podpisPostepu(u: Int, w: Int, d: Int, n: Int): String = listOf(
        d to t("do powtórki", "due"), u to t("utrwalone", "consolidated"),
        w to t("w nauce", "learning"), n to t("nowe", "new"),
    ).filter { it.first > 0 }.joinToString(", ") { (ile, co) -> "$co $ile" }
        .replaceFirstChar { it.uppercase() }

    // ---- opcje nauki
    val naglowekOpcji get() = t("NAUKA", "STUDY")
    val celDnia get() = t("Cel dnia", "Daily goal")
    val celDniaOpis get() = t(
        "30 XP to mniej więcej trzy nowe słowa z pamięci albo sześć powtórek w terminie. Nowy cel liczy się od " +
            "najbliższego zaliczonego słowa. Zmiana celu nie cofa zaliczonego dnia.",
        "30 XP is roughly three new words from memory or six on-time reviews. A new goal applies from the next " +
            "word you pass. A day already counted stays counted.",
    )
    fun zasadyStan(rozwiniete: Boolean) =
        if (rozwiniete) t("rozwinięte", "expanded") else t("zwinięte", "collapsed")
    val odliczanie get() = t("Odliczanie do matury", "Exam countdown")
    val dataMatury get() = t("Data matury", "Exam date")
    val dzien get() = t("Dzień", "Day")
    val miesiac get() = t("Miesiąc", "Month")

    /** Skrot, bo pelny "październik" nie miesci sie miedzy przyciskami na waskim telefonie. */
    fun skrotMiesiaca(nr: Int): String = t(
        "sty lut mar kwi maj cze lip sie wrz paź lis gru", "Jan Feb Mar Apr May Jun Jul Aug Sep Oct Nov Dec",
    ).split(' ')[nr - 1]
    val rok get() = t("Rok", "Year")
    fun mniej(co: String) = t("$co: mniej", "$co: less")
    fun wiecej(co: String) = t("$co: więcej", "$co: more")
    val dataMaturyOpis get() = t(
        "Domyślnie: pisemny angielski na poziomie podstawowym, 6 maja 2027. Zdajesz w innym terminie? Ustaw swoją datę.",
        "Default: the written basic-level English exam, 6 May 2027. Sitting it on another day? Set your own date.",
    )
    val dataMinela get() = t(
        "Ta data już minęła. Ustaw nową, jeśli chcesz dalej odliczać.",
        "That date has passed. Set a new one to keep counting.",
    )

    // ---- zasady (czcionka systemowa)
    val zasadyTekst: List<String> get() = if (lang == UiLanguage.PL) ZASADY_PL else ZASADY_EN

    private companion object {
        val ZASADY_PL = listOf(
            "XP jest tylko za naukę. Słowo wpisane albo powiedziane z pamięci: pierwsze zaliczenie 10 XP, pierwsza " +
                "powtórka po przerwie (co najmniej dzień później) 20 XP, pierwsze utrwalenie (kolejna powtórka co " +
                "najmniej 3 dni później) 30 XP, każda następna powtórka w terminie 5 XP. Rozpoznanie nowego słowa " +
                "w trybach wyboru (WIELOKROTNY WYBÓR, PRAWDA / FAŁSZ): 3 XP, najwyżej 5 słów dziennie. Własne " +
                "zestawy i słowa zmienione w edytorze: XP za najwyżej 10 słów dziennie.",
            "To samo słowo daje XP raz dziennie, osobno w każdym kierunku tłumaczenia, i tylko wtedy, gdy czekało " +
                "na sprawdzenie, a tego dnia nie było przy nim pomyłki ani pokazanej odpowiedzi. Punkty z gry to " +
                "osobna liczba: liczą też szybkość i celność, więc XP nie dają. Etap pokazuje włożoną pracę. " +
                "Nie jest prognozą wyniku matury.",
            "Seria dni liczy dni z zaliczonym celem dnia. Dzień przerwy niczego w nauce nie kasuje: słowa po prostu " +
                "czekają. Opuszczony dzień pokrywa dzień wolny z zapasu: zaczynasz z jednym, za każde 7 dni serii " +
                "dochodzi kolejny (najwyżej 2), a zużywa się sam. Doba w grze zmienia się o 1:00 w nocy czasu " +
                "polskiego (latem o 2:00). Według tej samej doby wracają powtórki.",
            "Postęp jest zapisany tylko na tym telefonie. Po odinstalowaniu gry albo zmianie telefonu zaczyna się od zera.",
        )
        val ZASADY_EN = listOf(
            "XP comes from learning only. A word typed or spoken from memory: first pass 10 XP, first review after a " +
                "break (at least a day later) 20 XP, first consolidation (another review at least 3 days later) 30 XP, " +
                "every later on-time review 5 XP. Recognising a new word in a choice mode (MULTIPLE CHOICE, " +
                "TRUE / FALSE): 3 XP, for at most 5 words a day. Your own sets and words changed in the editor: XP " +
                "for at most 10 words a day.",
            "A word pays once a day, separately for each translation direction, and only when it was due and you " +
                "needed no help with it that day. Game points are a separate number: they also reward speed and aim, " +
                "so they give no XP. Your stage shows the work you have put in. It is not a forecast of your exam result.",
            "The day streak counts days with the daily goal met. A missed day erases nothing you have learned: the " +
                "words simply wait. A missed day is covered by a day off from your reserve: you start with one, earn " +
                "another for every 7 streak days (2 at most), and it is spent automatically. The game day changes at " +
                "1:00 a.m. Polish time (2:00 in summer). Reviews come back by the same clock.",
            "Progress is stored on this phone only. Uninstalling the game or changing phones starts it from zero.",
        )
    }
}
