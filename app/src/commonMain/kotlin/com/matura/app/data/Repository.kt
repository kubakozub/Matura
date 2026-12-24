package com.matura.app.data

import com.matura.app.learn.Attempt
import com.matura.app.learn.Doliczenie
import com.matura.app.learn.EntryId
import com.matura.app.learn.Nagrody
import com.matura.app.learn.Odznaki
import com.matura.app.learn.Srs
import com.matura.app.learn.Wplyw
import com.matura.app.learn.Zaliczenie
import com.matura.app.model.Direction
import com.matura.app.model.Entry
import com.matura.app.model.Profile
import com.matura.app.model.Options
import com.matura.app.model.SaveData
import com.matura.app.model.ScoreRecord
import com.matura.app.model.WordProgress
import com.matura.app.model.WordSet
import com.matura.app.platform.currentTimeMillis
import com.matura.app.platform.logW
import kotlinx.serialization.json.Json
import kotlin.concurrent.Volatile
import com.matura.app.platform.Synchronizowane
import com.matura.app.platform.Zamek

/**
 * Local persistence. Everything is one JSON document in the app's private files
 * directory: the design document's accounts, shared sets and global leaderboards
 * need a server, which this build deliberately does not have, so "play anonymously"
 * is the only path and all data stays on the device.
 *
 * Zapis idzie przez plik tymczasowy i zmiane nazwy, bo File.writeText nadpisuje w
 * miejscu: przerwanie w polowie (system ubija aplikacje, konczy sie bateria) zostawialo
 * obciety JSON, ktory przy nastepnym starcie nie parsowal sie i po cichu cofal ucznia
 * do danych domyslnych — z calym postepem i wlasnymi zestawami w srodku.
 *
 * Katalog jest wstrzykiwany, zeby test jednostkowy mial wlasny (Context.filesDir wymaga
 * emulatora albo Robolectrica, a te testy maja byc zwyklym JVM-em). Operacje na plikach ida
 * przez [PlikiZapisu]: Android — java.io z fsync (PlikiJvm, `Repository(File)`), iOS — POSIX.
 *
 * Kopia [BACKUP_NAME] to ostatnia wersja, ktora w calosci trafila na dysk — jedyne wejscie
 * awaryjne, gdy glowny plik padnie.
 */
class Repository(private val pliki: PlikiZapisu) {

    private val json = Json {
        // Zwarty zapis. Dokument jest przepisywany CALY po kazdej odpowiedzi, a wciecia
        // kosztowaly w nim wiecej niz dane: zmierzone na pelnym katalogu (102 zestawy,
        // 2084 wpisy) 376 824 B z prettyPrint wobec 153 650 B bez — 223 174 B zapisu z
        // fsync na kazda odpowiedz, za samo formatowanie. Czytelnosc przy recznym
        // odzyskiwaniu danych nie ginie: to dalej JSON, tylko w jednej linii.
        //
        // Reszta dokumentu (153 149 B) to tresc zestawow wbudowanych. Zostaje w pliku, bo
        // trzyma tez licznik rozgrywek kazdego zestawu, a nowe brzmienie slownika wnosi do
        // niej migracja ([odswiezZestawyWbudowane]). Dane samego ucznia to 501 B.
        prettyPrint = false
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    @Volatile
    private var cache: SaveData? = null

    /**
     * Slownik gry DOLACZONY DO APLIKACJI, a nie zestawy z zapisu: te uczen moze otworzyc
     * w edytorze, skrocic albo dopisac do nich wlasne wiersze. Po katalogu z aplikacji licza
     * sie odznaki za slowa ([Odznaki.liczniki]) i po nim poznajemy slowo "wlasne" przy
     * dziennym limicie punktow. Leniwie i raz na instancje: SampleData.builtInSets() sklada
     * ponad dwa tysiace wpisow od nowa przy kazdym wywolaniu, a pytamy po kazdej odpowiedzi.
     */
    private val katalog: List<WordSet> by lazy { SampleData.builtInSets() }

    private val idKatalogu: Set<String> by lazy {
        val out = HashSet<String>()
        for (set in katalog) for (e in set.entries) if (e.id.isNotBlank()) out += e.id
        out
    }

    /**
     * Wyjatek z ostatniego nieudanego zapisu; null, gdy ostatni zapis sie udal.
     *
     * Swiadomie zwykle pole, a nie obserwowalny strumien: pakiet data nie ma dzis ani
     * korutyn, ani Compose, wiec StateFlow albo mutableStateOf wciagalyby tu zaleznosc,
     * ktorej w tej warstwie nie ma. UI i tak po KAZDEJ zmianie wola load() (App.refresh()),
     * wiec przy okazji moze zajrzec tutaj. [save] dodatkowo zwraca false, dla wolajacych,
     * ktorzy chca zareagowac natychmiast.
     */
    @Volatile
    var lastSaveError: Throwable? = null
        private set

    private val zamek = Zamek()

    @Synchronizowane
    fun load(): SaveData = zamek.podZamkiem {
        cache?.let { return@podZamkiem it }

        val data = readBestAvailable()

        val withBuiltIns = if (data.sets.none { it.builtIn }) {
            data.copy(sets = SampleData.builtInSets() + data.sets)
        } else data

        val migrated = migrate(withBuiltIns)
        cache = migrated
        migrated
    }

    /**
     * @return true, gdy dane naprawde wyladowaly na dysku.
     *
     * Cache aktualizujemy DOPIERO po udanym zapisie. Wczesniej bylo odwrotnie, wiec po
     * nieudanym zapisie pamiec twierdzila, ze dane sa utrwalone: ekran pokazywal stan,
     * ktorego na dysku nie bylo, az do restartu aplikacji.
     */
    @Synchronizowane
    fun save(data: SaveData): Boolean = zamek.podZamkiem {
        val text = try {
            json.encodeToString(SaveData.serializer(), data)
        } catch (e: Exception) {
            fail("nie udalo sie zserializowac zapisu", e)
            return@podZamkiem false
        }
        try {
            writeAtomically(text)
            cache = data
            lastSaveError = null
            true
        } catch (e: Exception) {
            fail("nie udalo sie zapisac $FILE_NAME", e)
            false
        }
    }

    /** @return to, co [save] — false oznacza, ze zmiana NIE przetrwa restartu. */
    fun update(block: (SaveData) -> SaveData): Boolean = save(block(load()))

    /**
     * Zapis zestawu z ZACHOWANIEM tozsamosci wpisow.
     *
     * Edytor sklada liste wpisow z wierszy ekranu (Screens.kt). Wiersz, ktory otworzyl, oddaje
     * z jego identyfikatorem, ale wolajacy, ktory tego nie robi, przysyla wpisy bez
     * identyfikatorow. Gdyby zapisac taki zestaw wprost, kazde otwarcie i zapisanie wlasnego
     * zestawu, nawet bez zmiany, kasowaloby cala nauke w nim zawarta.
     * Dopasowanie do poprzedniej wersji robi EntryId.reconcile; tam tez opisane sa jego granice.
     *
     * W zestawie WLASNYM tym samym zapisem idzie tez postep po zamianie kolumn: patrz
     * [postepPoZamianieKolumn].
     */
    fun upsertSet(set: WordSet) = update { d -> zZapisanymZestawem(d, set) }

    /** Stan nauki jednego celu; brak wpisu znaczy "pudelko 0", a nie blad. */
    /** Zapis albo skasowanie przerwanej sesji. null konczy sesje. */
    fun setSesja(stan: com.matura.app.learn.StanSesji?): Boolean = save(load().copy(sesja = stan))

    fun progressOf(entryId: String, direction: Direction): WordProgress =
        Srs.progressOf(load().progress, entryId, direction)

    /**
     * Zapisuje wynik jednej proby. Czas wchodzi PARAMETREM, bo caly harmonogram ma byc
     * testowalny na granicy doby — patrz [Srs].
     *
     * @param sladWSesji co ta odpowiedz znaczy dla trwajacej dziennej sesji; null, gdy runda
     *   nie zostala uruchomiona z sesji. Slad idzie TYM SAMYM zapisem co postep, bo osobne
     *   wywolanie [setSesja] podwajaloby liczbe zapisow calego dokumentu po kazdej odpowiedzi.
     *   Regula, co sie liczy, zostaje w [com.matura.app.learn.Sesja] — tutaj wchodzi wynikiem.
     *
     * To jest tez JEDYNE miejsce, w ktorym rosnie dorobek ucznia ([SaveData.dorobek]): punkty
     * nauki, cel dnia i seria. Dorobek idzie tym samym zapisem co postep, z dwoch powodow.
     * Pierwszy jest ten sam, co przy sladzie sesji: jeden zapis calego dokumentu na odpowiedz.
     * Drugi: przy dwoch zapisach przerwanie miedzy nimi zostawialoby awans bez punktow albo
     * punkty bez awansu, a dorobek ma sie zgadzac z harmonogramem co do slowa. Nieudany zapis
     * nie zostawia punktow takze w pamieci, bo [save] rusza cache dopiero po sukcesie.
     *
     * @param naWplyw dostaje to, co proba zrobila w ksiedze ([Wplyw]), i TYLKO po udanym
     *   zapisie; takze wtedy, gdy dzienny limit zabral zaliczeniu punkty (xp rowne zero).
     *   Proba bez zaliczenia nie wola go wcale. Ekran gry zbiera z tego rozpisanie rundy
     *   ([Nagrody.roznica]), wiec rozpisanie nie moze wyprzedzic dysku. Stoi na koncu listy
     *   parametrow: slad sesji podaje sie odtad w nawiasie albo po nazwie, nie lambda za
     *   nawiasem.
     *
     * @return to, co [save]; true takze wtedy, gdy proba niczego nie zmienila (przerwana proba,
     *   kolejne trafienie tego samego dnia) — wtedy nie ma po co ruszac dysku.
     */
    @Synchronizowane
    fun recordAttempt(
        attempt: Attempt,
        nowMs: Long,
        sladWSesji: ((com.matura.app.learn.StanSesji) -> com.matura.app.learn.StanSesji)? = null,
        naWplyw: ((Wplyw) -> Unit)? = null,
    ): Boolean = zamek.podZamkiem {
        val przed = load()
        val dzien = Srs.dayOf(nowMs)
        val po = Srs.applyTo(przed.progress, attempt, dzien)
        val sesjaPrzed = przed.sesja
        val sesjaPo =
            if (sesjaPrzed != null && sladWSesji != null) sladWSesji(sesjaPrzed) else sesjaPrzed
        // StanSesji porownujemy WARTOSCIA, bo Sesja oddaje kopie takze wtedy, gdy nic sie nie
        // zmienilo (data class copy zawsze tworzy nowy obiekt) - tozsamosc dawalaby tu zapis
        // po kazdej odpowiedzi.
        //
        // Dorobek liczy sie dopiero ZA tym warunkiem. Proba, ktora nie ruszyla harmonogramu,
        // nie ma jak niczego zarobic (zaliczenie to przejscie w harmonogramie), wiec nie moze
        // tez byc powodem, zeby przepisywac caly dokument.
        if (bezZmianyPozaKsiegowa(przed.progress, po, attempt) && sesjaPo == sesjaPrzed) return@podZamkiem true
        val zPostepem = przed.copy(progress = po, sesja = sesjaPo)
        val doliczenie = doliczProbe(przed, zPostepem, attempt, dzien)
        val zapisane =
            save(if (doliczenie == null) zPostepem else zKsiega(zPostepem, doliczenie, attempt))
        if (zapisane && doliczenie != null) naWplyw?.invoke(doliczenie.wplyw)
        zapisane
    }

    /** Zapis z ksiega po zaliczeniu; platne zaliczenie przesuwa [WordProgress.platneOd] slowa. */
    private fun zKsiega(po: SaveData, doliczenie: Doliczenie, attempt: Attempt): SaveData {
        val zDorobkiem = po.copy(dorobek = doliczenie.dorobek)
        if (doliczenie.wplyw.xp <= 0) return zDorobkiem
        val klucz = Srs.key(attempt.entryId, attempt.direction)
        val stan = po.progress[klucz] ?: return zDorobkiem
        return zDorobkiem.copy(progress = po.progress + (klucz to stan.copy(platneOd = stan.dueDay)))
    }

    /**
     * Dorobek po jednej probie: zaliczenie, a po nim odznaki; null, gdy proba nie dala
     * zaliczenia (pomylka, podpowiedz, sam slad sesji).
     *
     * Reguly mieszkaja w [Nagrody] i [Odznaki]; tutaj sa tylko dwie rzeczy, ktorych tamte nie
     * widza, oraz kolejnosc. Po pierwsze, czy slowo jest WLASNE: spoza slownika dolaczonego
     * do aplikacji albo przerobione przez ucznia w edytorze ([Odznaki.przerobione]). Po drugie, czy zaliczenie jest NAPRAWA: pierwszym utrwaleniem slowa ze
     * slownika, przy ktorym uczen wczesniej sie pomylil (licznik pomylek sprzed tej proby).
     * Odznaki licza sie z zapisu JUZ PO doliczeniu, bo czesc z nich patrzy na liczniki samego
     * dorobku (dni nauki, seria, powtorki). Dzien proby jest dniem i zaliczenia, i odznaki.
     *
     * Bez zaliczenia odznak nie przeliczamy. To nie jest skrot kosztem poprawnosci: liczniki
     * odznak zaleza od szczytow pudelek i od dorobku, a jedno i drugie rosnie tylko razem
     * z zaliczeniem, wiec nie ma czego szukac. Oszczedza za to przejscie po calym katalogu
     * (ponad dwa tysiace hasel w obu kierunkach) po kazdej blednej odpowiedzi w rundzie.
     * Z tego samego powodu liczenie odpada, gdy uczen ma juz wszystkie odznaki.
     */
    private fun doliczProbe(
        przed: SaveData,
        po: SaveData,
        attempt: Attempt,
        dzien: Int,
    ): Doliczenie? {
        val klucz = Srs.key(attempt.entryId, attempt.direction)
        val stanPrzed = przed.progress[klucz] ?: WordProgress()
        val zaliczenie =
            Nagrody.zaliczenie(stanPrzed, po.progress[klucz] ?: WordProgress(), attempt)
                ?: return null
        val wlasne = attempt.entryId !in idKatalogu ||
            attempt.entryId in Odznaki.przerobione(przed.sets, katalog)
        // Kazde slowo naprawia sie RAZ, takze gdy uczen utrwala je w obu kierunkach.
        val drugi = przed.progress[
            Srs.key(
                attempt.entryId,
                if (attempt.direction == Direction.TERM_TO_DEF) Direction.DEF_TO_TERM else Direction.TERM_TO_DEF,
            ),
        ]
        val juzNaprawione = drugi != null && drugi.mistakes > 0 && maxOf(drugi.szczyt, drugi.box) >= Srs.MAX_BOX
        val naprawa = zaliczenie == Zaliczenie.UTRWALENIE && stanPrzed.mistakes > 0 &&
            !wlasne && !juzNaprawione
        val doliczenie = Nagrody.dolicz(
            po.dorobek, zaliczenie, dzien, Nagrody.celDnia(po.options.celDnia), wlasne, naprawa,
            przedTerminem = dzien < stanPrzed.platneOd,
        )
        val ksiega = doliczenie.dorobek
        if (Odznaki.komplet(ksiega)) return doliczenie
        val liczniki = Odznaki.liczniki(po.copy(dorobek = ksiega), katalog)
        return doliczenie.copy(dorobek = Odznaki.odblokuj(ksiega, liczniki, dzien))
    }

    /**
     * Czy proba zmienila w harmonogramie cokolwiek poza polami KSIEGOWYMI, czyli
     * [WordProgress.lastTask] i [WordProgress.lastAttemptId].
     *
     * Po co to jest: obietnica "kolejne trafienie tego samego dnia nie rusza dysku" nie
     * dzialala ani razu. Ekrany gry skladaja znacznik proby z zegara ("$entryId#$nowMs"), wiec
     * nawet gdy harmonogram oddawal stan co do bitu ten sam, sam znacznik czynil mape nowa i
     * caly dokument (kilkaset kilobajtow z fsync) szedl na dysk w srodku rundy. A wlasnie tak
     * wyglada typowa runda: to samo slowo wraca kilka razy, a po awansie nic juz nie zmienia.
     *
     * Pominiecie zapisu jest bezpieczne, bo oba pola sa ksiegowe: [WordProgress.lastAttemptId]
     * strzeze przed dwukrotnym przetworzeniem TEJ SAMEJ proby, a proba, ktora niczego nie
     * zmienila, przetworzona drugi raz znowu niczego nie zmieni.
     *
     * [Srs.applyTo] rusza wylacznie klucz tej jednej proby, wiec wystarczy porownac ten klucz.
     *
     * Trzecie pole pomijane w porownaniu to [WordProgress.szczyt]. Gdy pudelko stoi w miejscu,
     * szczyt moze sie zmienic tylko w jeden sposob: stan zlozony poza [Srs] mial go nizej niz
     * pudelko i [Srs.apply] wlasnie go wyrownal. To nie jest zmiana w harmonogramie, a
     * wyrownanie liczy sie od nowa przy kazdej probie, wiec nieutrwalone niczego nie gubi.
     * Awans podnosi szczyt zawsze razem z pudelkiem i tego ten warunek nie przepusci.
     */
    private fun bezZmianyPozaKsiegowa(
        przed: Map<String, WordProgress>,
        po: Map<String, WordProgress>,
        attempt: Attempt,
    ): Boolean {
        if (po === przed) return true
        if (attempt.entryId.isBlank() || attempt.direction == Direction.RANDOM) return false
        val klucz = Srs.key(attempt.entryId, attempt.direction)
        val stary = przed[klucz] ?: WordProgress()
        val nowy = po[klucz] ?: WordProgress()
        return nowy.copy(
            lastTask = stary.lastTask,
            lastAttemptId = stary.lastAttemptId,
            szczyt = stary.szczyt,
        ) == stary
    }

    fun deleteSet(id: String) = update { d -> d.copy(sets = d.sets.filterNot { it.id == id && !it.builtIn }) }

    fun setOptions(options: Options) = update { it.copy(options = options) }

    fun setProfile(profile: Profile) = update { it.copy(profile = profile) }

    /**
     * Records the outcome of a finished run and rolls the profile counters forward.
     *
     * @param doRankingu false dla rundy, ktora nie idzie o wynik (spokojna runda sesji dziennej,
     *   trudne slowa, poprawka). Liczba gier, liczba pokonanych i licznik rozgrywek zestawu
     *   rosna wtedy dalej, ale wynik NIE trafia na liste wynikow i nie podnosi rekordow profilu
     *   (najlepszy wynik, najdluzsza seria): runda z zapasem zyc i bez presji czasu nie moze
     *   ustawiac poprzeczki rundom granym na serio. Skutek uboczny, zamierzony: taka runda nie
     *   liczy sie tez do odznaki za cztery tryby, bo ta czyta liste wynikow.
     *
     * @param nowMs chwila konca gry; daje dzien odznakom zdobytym w tej grze. Wartosc domyslna
     *   jest tylko po to, zeby wywolanie bez czasu (rekord, zestaw, ewentualnie ranking)
     *   dzialalo bez poprawek; testy podaja czas jawnie, jak wszedzie w tej klasie.
     *
     * @param potwierdzOdznaki ekran wyniku za chwile pokaze odznaki czekajace na pokazanie
     *   ([com.matura.app.model.Dorobek.odznakiNowe]), wiec ten sam zapis je odhacza. Zdobyte
     *   w tej grze ekran i tak znajdzie: sa w ksiedze, a nie bylo ich w stanie sprzed rundy
     *   ([Nagrody.roznica]).
     *
     * Po grze stempluja sie odznaki, ktore licza sie z profilu i z listy wynikow (rozegrane
     * gry, najlepszy wynik, liczba trybow). PUNKTOW NAUKI gra nie dopisuje: wynik rundy placi
     * takze za szybkosc i za trafienie potworka, a ksiega dorobku rosnie wylacznie z prob
     * ([recordAttempt]).
     */
    fun recordGame(
        record: ScoreRecord,
        setId: String,
        doRankingu: Boolean = true,
        nowMs: Long = currentTimeMillis(),
        potwierdzOdznaki: Boolean = false,
    ) = update { d ->
        val p = d.profile
        val poGrze = d.copy(
            profile = p.copy(
                gamesPlayed = p.gamesPlayed + 1,
                totalKills = p.totalKills + record.kills,
                bestScore = if (doRankingu) maxOf(p.bestScore, record.score) else p.bestScore,
                bestStreak = if (doRankingu) maxOf(p.bestStreak, record.bestStreak) else p.bestStreak,
            ),
            // Leaderboard lokalny: top 50 osobno dla kazdego trybu, zeby wyniki
            // z jednego trybu nie wypychaly pozostalych.
            scores = if (!doRankingu) d.scores else (d.scores + record)
                .groupBy { it.mode }
                .flatMap { (_, list) -> list.sortedByDescending { it.score }.take(50) }
                .sortedByDescending { it.score },
            sets = d.sets.map { if (it.id == setId) it.copy(timesPlayed = it.timesPlayed + 1) else it },
        )
        val ksiega = poGrze.dorobek
        val zOdznakami =
            if (Odznaki.komplet(ksiega)) ksiega
            else Odznaki.odblokuj(ksiega, Odznaki.liczniki(poGrze, katalog), Srs.dayOf(nowMs))
        poGrze.copy(dorobek = if (potwierdzOdznaki) Odznaki.potwierdz(zOdznakami) else zOdznakami)
    }

    /**
     * Odhacza odznaki jako pokazane: czysci zbior czekajacych, samych odznak nie rusza. Wola
     * to ekran, ktory wlasnie je pokazal (osiagniecia); ekran wyniku robi to samo przez
     * [recordGame]. Gdy nic nie czeka, dysku nie dotyka.
     *
     * @return to, co [save]; true takze wtedy, gdy nie bylo czego odhaczac.
     */
    @Synchronizowane
    fun potwierdzOdznaki(): Boolean = zamek.podZamkiem {
        val d = load()
        val potwierdzony = Odznaki.potwierdz(d.dorobek)
        if (potwierdzony === d.dorobek) true else save(d.copy(dorobek = potwierdzony))
    }

    /**
     * Podnosi odczytane dane do [SCHEMA_VERSION].
     *
     * Musi byc IDEMPOTENTNA, bo migracja biegnie przy kazdym starcie az do pierwszego
     * udanego zapisu (load() celowo nie pisze po dysku) — gwarantuje to warunek nizej,
     * a kolejne kroki maja byc pisane tak, zeby dopisywac sie w tym samym schemacie:
     *
     *     if (out.schemaVersion < 2) out = ...krok 1 -> 2...
     *
     * Wersja 0 = zapis sprzed wersjonowania (pole nie istnialo w pliku, wiec deserializacja
     * daje wartosc domyslna). Krok 0 -> 1 to samo nadanie numeru: uklad danych sie nie zmienil,
     * zmienilo sie tylko to, ze od teraz umiemy go rozpoznac.
     */
    fun migrate(data: SaveData): SaveData {
        if (data.schemaVersion >= SCHEMA_VERSION) return data
        var out = data
        if (out.schemaVersion < 2) out = nadajIdentyfikatoryWpisom(out)
        if (out.schemaVersion < 3) out = odswiezZestawyWbudowane(out)
        // Slownik byl poprawiany takze miedzy schematem 3 a 4, wiec katalog odswiezamy drugi raz.
        // Dla zapisu starszego niz 3 zrobil to juz poprzedni krok.
        if (out.schemaVersion == 3) out = odswiezZestawyWbudowane(zachowajPoprawkiUcznia(out))
        if (out.schemaVersion < 4) out = zalozKsiegeDorobku(out)
        return out.copy(schemaVersion = SCHEMA_VERSION)
    }

    /**
     * Krok 3 -> 4: zapis dostaje szczyty pudelek ([WordProgress.szczyt]) i ksiege dorobku
     * ([SaveData.dorobek]).
     *
     * Wszystko jest WYLICZALNE z samego zapisu, bez zegara i bez losowosci, bo krok biegnie
     * od nowa przy kazdym starcie az do pierwszego udanego zapisu. Stoi ZA odswiezeniem
     * katalogu (krok 2 -> 3) celowo: liczy po identyfikatorach wpisow, a te musza byc juz
     * biezace i miec przeprowadzony postep.
     *
     *  (a) Kazdy wpis postepu dostaje szczyt nie nizszy niz biezace pudelko. Czy slowo stalo
     *      kiedys wyzej, tego stary zapis nie pamieta, wiec przyjmujemy to, co w nim widac.
     *
     *  (b) Ksiega zaczyna z punktami za pudelka, do ktorych uczen NAPRAWDE doszedl
     *      ([Nagrody.punktyNaStart]). Liczymy po roznych identyfikatorach wpisow biezacych
     *      zestawow, takze wlasnych, w obu kierunkach, a nie po mapie postepu: po korekcie
     *      katalogu to samo slowo lezy w niej pod starym i pod nowym kluczem (patrz
     *      [przeniesPostep]) i liczyloby sie dwa razy. Z punktow za gry nie bierzemy nic,
     *      z tego samego powodu, dla ktorego krok 1 -> 2 nie wymysla z nich postepu. Dni
     *      nauki, seria, powtorki i naprawione slowa zaczynaja od zera, a zapas dni wolnych
     *      od jednego, jak u nowego ucznia: stary zapis tego nie notowal, wiec liczymy od
     *      tej wersji i niczego nie zgadujemy (takze z dni ostatnich awansow).
     *
     *  (c) Odznaki, ktorych prog jest juz spelniony, wchodza do ksiegi PO CICHU, z dniem
     *      [Odznaki.DZIEN_SPRZED_KSIEGI] i bez odkladania do pokazania. Inaczej pierwsza runda
     *      po aktualizacji oglaszalaby jako nowosc odznaki, ktore uczen ma od miesiecy (osiem
     *      z nich to dawne osiagniecia).
     *
     * Ksiegi, ktora MA JUZ PUNKTY, krok nie zaklada drugi raz i robi samo (a). Wyliczenie
     * z pudelek nadpisaloby wtedy punkty zarobione nauka (powtorek w terminie z pudelek nie
     * widac), a odznaki czekajace na prawdziwy dzien dostalyby stempel "sprzed ksiegi".
     */
    private fun zalozKsiegeDorobku(data: SaveData): SaveData {
        val zeSzczytami = data.copy(
            progress = data.progress.mapValues { (_, stan) ->
                if (stan.szczyt < stan.box) stan.copy(szczyt = stan.box) else stan
            },
        )
        if (data.dorobek.xp > 0) return zeSzczytami

        val wpisy = LinkedHashSet<String>()
        for (set in zeSzczytami.sets) {
            // Wiersz "mojej wersji" z nadanym identyfikatorem ma stan SKOPIOWANY spod
            // identyfikatora katalogu, a on jest na tej liscie sam. Oba dalyby punkty dwa razy.
            val skopiowane = if (set.id.startsWith(PREFIKS_MOJEJ_WERSJI)) {
                idWierszyMojejWersji(set.id, set.entries).toHashSet()
            } else {
                emptySet()
            }
            for (e in set.entries) if (e.id.isNotBlank() && e.id !in skopiowane) wpisy += e.id
        }
        var punkty = 0
        for (id in wpisy) {
            // RANDOM to ustawienie, nie kierunek: Srs.key by go odrzucil.
            for (kierunek in listOf(Direction.TERM_TO_DEF, Direction.DEF_TO_TERM)) {
                val stan = zeSzczytami.progress[Srs.key(id, kierunek)] ?: continue
                punkty += Nagrody.punktyNaStart(stan)
            }
        }
        val zPunktami = zeSzczytami.copy(dorobek = zeSzczytami.dorobek.copy(xp = punkty))
        return zPunktami.copy(
            dorobek = Odznaki.odblokuj(
                zPunktami.dorobek,
                Odznaki.liczniki(zPunktami, katalog),
                Odznaki.DZIEN_SPRZED_KSIEGI,
                poCichu = true,
            ),
        )
    }

    /**
     * Zestaw wbudowany, w ktorym uczen sam cos wpisal, zostaje jako jego WLASNY zestaw.
     *
     * Odswiezenie katalogu oddaje wierszom brzmienie z aplikacji, wiec bez tego kroku slowa
     * dopisane, zmienione albo skasowane w edytorze wrocilyby po cichu do stanu z katalogu.
     * Czy uczen zestaw ruszal, rozstrzyga [zmienionyPrzezUcznia]. Wszystko jest wyliczalne
     * z zapisu: krok biegnie od nowa przy kazdym starcie az do pierwszego udanego zapisu.
     *
     * IDENTYFIKATORY. Wiersz, ktorego uczen nie ruszal, jest dalej slowem z katalogu: ma jego
     * identyfikator, dzisiejsze brzmienie i JEDEN wspolny postep, wiec cwiczony w "mojej wersji"
     * liczy sie w sesji dnia, a na trase nie wchodzi drugi raz. Wiersz przepisany na inne slowo
     * dostaje wlasny identyfikator i KOPIE postepu: edytor do 0.9.19 zostawial mu identyfikator
     * katalogu po numerze wiersza, a pod nim stoi juz inne slowo. Wiersz dopisany przez ucznia ma
     * identyfikator tylko swoj i zostaje przy nim. Co dzieje sie z wierszem katalogu
     * poprawionym w kopii pozniej, pilnuje [zZapisanymZestawem].
     */
    private fun zachowajPoprawkiUcznia(data: SaveData): SaveData {
        val biezace = SampleData.builtInSets().associateBy { it.id }
        val wpisyKatalogu = biezace.values.flatMap { it.entries }.associateBy { it.id }
        val zmienione = data.sets.filter { set ->
            set.builtIn && biezace[set.id]?.let { zmienionyPrzezUcznia(set, it) } == true
        }
        if (zmienione.isEmpty()) return data

        val zajete = HashSet<String>()
        val pochodzenie = LinkedHashMap<String, String>()
        val kopie = zmienione.map { set ->
            val idKopii = PREFIKS_MOJEJ_WERSJI + set.id
            val nadane = idWierszyMojejWersji(idKopii, set.entries)
            set.copy(
                id = idKopii,
                // Bez kropki srodkowej: dzial zestawu wynika z tytulu, a to ma byc wlasny zestaw.
                title = set.title.replace('·', '-') + " - moja wersja",
                builtIn = false,
                entries = set.entries.mapIndexed { i, e ->
                    val slownikowy = wpisyKatalogu[EntryId.builtIn(e.term, e.definition)]
                    if (slownikowy != null) {
                        slownikowy
                    } else if (e.id.isNotBlank() && e.id !in idKatalogu && zajete.add(e.id)) {
                        e
                    } else {
                        if (e.id.isNotBlank()) pochodzenie[nadane[i]] = e.id
                        e.copy(id = nadane[i])
                    }
                    // Dwa dawne wiersze bywaja dzis jednym slowem ("wedding": slub i wesele).
                }.distinctBy { it.id },
            )
        }
        return data.copy(
            sets = data.sets + kopie,
            progress = zeSkopiowanymPostepem(data.progress, pochodzenie),
        )
    }

    /**
     * Czy zestaw z katalogu wyglada inaczej, niz zostawil go slownik 0.9.18 i 0.9.19 (oba maja
     * te same wpisy, a schemat 3 nie istnial wczesniej).
     *
     * Trzy slady reki ucznia: wiersz o tresci nieznanej katalogowi i tablicy dawnych brzmien
     * w EntryId, wiersz z innego zestawu oraz brak wiersza. To, co miedzy tamtym slownikiem
     * a dzisiejszym zmienil sam katalog ([ZMIANY_SKLADU]), sladem ucznia nie jest. Test
     * sprawdza na calym slowniku 0.9.18, ze zestaw nietkniety kopii nie dostaje.
     */
    private fun zmienionyPrzezUcznia(zapisany: WordSet, biezacy: WordSet): Boolean {
        val dawne = zapisany.entries.map { EntryId.builtIn(it.term, it.definition) }.toSet()
        if (dawne.any { it !in idKatalogu }) return true
        val dzisiejsze = biezacy.entries.map { it.id }.toSet()
        val roznica = (dawne - dzisiejsze) + (dzisiejsze - dawne)
        return (roznica - ZMIANY_SKLADU[zapisany.id].orEmpty()).isNotEmpty()
    }

    /** Identyfikatory, ktore wiersze dostaja w kopii "moja wersja". Liczone z tresci, nie losowane. */
    private fun idWierszyMojejWersji(idKopii: String, wpisy: List<Entry>): List<String> {
        val powtorzenia = HashMap<String, Int>()
        return wpisy.map { e ->
            val klucz = EntryId.contentKey(e.term, e.definition)
            val nr = powtorzenia[klucz] ?: 0
            powtorzenia[klucz] = nr + 1
            EntryId.userIdFor(idKopii, e.term, e.definition, nr)
        }
    }

    /**
     * Krok 2 -> 3: zestawy wbudowane wracaja do tresci z KATALOGU.
     *
     * Awaria, ktora to wymusila: zapis trzyma wlasna kopie zestawow wbudowanych, a [load]
     * dokleja katalog tylko wtedy, gdy w zapisie nie ma ani jednego zestawu wbudowanego. Po
     * pierwszym zapisie (wystarczy podanie imienia na ekranie startowym) warunek nigdy wiecej
     * nie jest spelniony, wiec ZADNA poprawka slownictwa nie docierala do kogos, kto juz ma
     * aplikacje. Uczen aktualizujacy ze sklepowego 0.9.4 (vc21) zostawal z literowka w hasle
     * angielskim ("accomodation") i z trzema wezszymi tlumaczeniami, a poprawna pisownia byla
     * u niego oceniana jako blad — aplikacja do matury uczyla bledu.
     *
     * Regula: dopasowanie po [WordSet.id], podmiana tytulu, jezykow i wpisow; z zapisu zostaje
     * to, co nalezy do UCZNIA, a nie do katalogu (licznik rozgrywek, data utworzenia).
     * Zestawow wlasnych (builtIn = false) krok nie dotyka w ogole, tak samo jak zestawu
     * wbudowanego o identyfikatorze, ktorego w dzisiejszym katalogu nie ma — usuniecie jest
     * nieodwracalne, a nadmiarowy zestaw nikomu nie szkodzi.
     *
     * Kazda przyszla korekta katalogu wymaga NASTEPNEGO kroku (5, 6, ...): numer schematu jest
     * jedynym stemplem, po ktorym widac, ze zapis nie widzial jeszcze nowego slownictwa.
     *
     * Do 0.9.19 ekran ZESTAWY pozwalal poprawiac wiersze zestawu wbudowanego. Dla zapisu ze
     * schematu 3 takie poprawki ratuje [zachowajPoprawkiUcznia], zanim ten krok je nadpisze.
     * W zapisie starszym niz 3 nie da sie ich odroznic od dawnego brzmienia katalogu, wiec
     * pierwszenstwo ma tam poprawne slownictwo.
     */
    private fun odswiezZestawyWbudowane(data: SaveData): SaveData {
        val katalog = SampleData.builtInSets().associateBy { it.id }
        if (katalog.isEmpty()) return data

        val poTresci = katalogPoTresci()
        val idKatalogu = poTresci.values.toHashSet()
        val przeprowadzki = HashMap<String, String>()

        val sets = data.sets.map { set ->
            if (!set.builtIn) return@map set
            val biezacy = katalog[set.id] ?: return@map set
            for (e in set.entries) {
                if (e.id.isBlank()) continue
                // Tresc wpisu mowi, ktorym slowem on JEST (aliasy przepuszczaja znane korekty);
                // jesli lezy pod innym identyfikatorem, postep trzeba przeprowadzic razem z nim.
                val nalezyDo = poTresci[EntryId.contentKey(e.term, e.definition)]
                    ?: EntryId.builtIn(e.term, e.definition)
                // Wiersz pod identyfikatorem INNEGO dzisiejszego slowa to slowo przepisane przez
                // ucznia na inne haslo slownika. Stan zostaje przy tamtym slowie: skopiowany
                // dalby punkty na start dwa razy i "utrwalone" slowo, ktorego nikt nie cwiczyl.
                if (nalezyDo != e.id && nalezyDo in idKatalogu && e.id !in idKatalogu) {
                    przeprowadzki.getOrPut(e.id) { nalezyDo }
                }
            }
            set.copy(
                title = biezacy.title,
                termLanguage = biezacy.termLanguage,
                definitionLanguage = biezacy.definitionLanguage,
                entries = biezacy.entries,
            )
        }
        return data.copy(sets = sets, progress = przeniesPostep(data.progress, przeprowadzki))
    }

    /**
     * Postep spod identyfikatora sprzed korekty laduje TAKZE pod identyfikatorem katalogowym.
     *
     * Bez tego kroku odswiezenie katalogu bylo by dla ucznia gorsze niz sama literowka:
     * podmiana tresci zmienia identyfikator wpisu (liczy sie go z tresci), wiec cala nauka
     * tego slowa zostalaby pod kluczem, ktorego zaden ekran juz nie odczyta.
     *
     * Dwie zasady, obie na "nie gubimy":
     *  - starego klucza NIE kasujemy (tak samo jak reszty mapy — patrz [SaveData.progress]);
     *  - gdy pod nowym kluczem cos juz jest, zostaje to, co tam bylo. Uczen mogl w miedzyczasie
     *    cwiczyc to slowo z losowania, ktore czyta swiezy katalog, a swiezsza historia nie moze
     *    przegrac ze starsza.
     */
    private fun przeniesPostep(
        progress: Map<String, WordProgress>,
        przeprowadzki: Map<String, String>,
    ): Map<String, WordProgress> {
        if (przeprowadzki.isEmpty() || progress.isEmpty()) return progress
        val out = HashMap(progress)
        for ((stary, nowy) in przeprowadzki) {
            // RANDOM to ustawienie, nie kierunek — Srs.key by go odrzucil.
            for (kierunek in listOf(Direction.TERM_TO_DEF, Direction.DEF_TO_TERM)) {
                val zKlucz = Srs.key(stary, kierunek)
                val doKlucz = Srs.key(nowy, kierunek)
                val stan = progress[zKlucz] ?: continue
                if (out.containsKey(doKlucz)) continue
                out[doKlucz] = stan
            }
        }
        return out
    }

    /**
     * Krok 1 -> 2: kazdy wpis dostaje trwaly identyfikator (patrz EntryId).
     *
     * Czego ten krok NIE robi, i to jest w nim najwazniejsze:
     *
     *  - nie tworzy ANI JEDNEGO wpisu postepu. Kusi, zeby ze starych punktow za gry wyliczyc
     *    "opanowane slowa", ale punkt zdobywa sie tez za szybkosc i za trafienie potworka, a
     *    zestaw gralo sie w calosci — z takich danych nie wynika, ktore slowo uczen umie.
     *    Aplikacja wolalaby wtedy "utrwalone" o slowie, ktorego uczen nigdy nie napisal.
     *    Wszystkie slowa startuja wiec ze stanem "brak danych" (pudelko 0);
     *
     *  - nie rusza profilu, ustawien, wynikow ani wlasnych zestawow — zmienia sie wylacznie
     *    puste pole id we wpisach;
     *
     *  - nie sprzata mapy postepu. Postep wisi na identyfikatorze wpisu, a nie na zestawie,
     *    wiec przebudowa katalogu nie ma jak go uniewaznic: slowo, ktore znika ze slownika,
     *    zachowuje swoja historie i odzyskuje ja, jesli wroci.
     *
     * Wynik musi byc WYLICZALNY, bo load() celowo nie pisze po dysku i migracja biegnie od nowa
     * przy kazdym starcie az do pierwszego zapisu. Stad brak losowosci: wpisy wlasne dostaja
     * identyfikator liczony z zestawu i tresci (EntryId.userIdFor), a nie losowany.
     */
    private fun nadajIdentyfikatoryWpisom(data: SaveData): SaveData {
        if (data.sets.none { s -> s.entries.any { it.id.isBlank() } }) return data

        val katalog = katalogPoTresci()
        return data.copy(
            sets = data.sets.map { set ->
                if (set.entries.none { it.id.isBlank() }) return@map set
                val powtorzenia = HashMap<String, Int>()
                set.copy(
                    entries = set.entries.map { e ->
                        val klucz = EntryId.contentKey(e.term, e.definition)
                        val nr = powtorzenia[klucz] ?: 0
                        powtorzenia[klucz] = nr + 1
                        when {
                            e.id.isNotBlank() -> e
                            // Zapis trzyma WLASNA kopie zestawow wbudowanych, wiec moze w niej
                            // lezec brzmienie sprzed korekty tlumaczenia. Katalog jest zrodlem
                            // prawdy; gdy pary w nim nie ma, EntryId.builtIn liczy ten sam skrot
                            // z tresci (i sam przepuszcza znane korekty przez tablice aliasow).
                            set.builtIn -> e.copy(
                                id = katalog[klucz] ?: EntryId.builtIn(e.term, e.definition),
                            )
                            else -> e.copy(id = EntryId.userIdFor(set.id, e.term, e.definition, nr))
                        }
                    },
                )
            },
        )
    }

    /** Tresc wpisu katalogowego -> jego identyfikator. Pierwszy wygrywa: te same pary powtarzaja
     *  sie miedzy dzialami i MAJA dzielic jeden identyfikator (a wiec i jeden postep). */
    private fun katalogPoTresci(): Map<String, String> {
        val out = HashMap<String, String>()
        for (set in SampleData.builtInSets()) {
            for (e in set.entries) {
                if (e.id.isBlank()) continue
                val klucz = EntryId.contentKey(e.term, e.definition)
                if (!out.containsKey(klucz)) out[klucz] = e.id
            }
        }
        return out
    }

    /**
     * Kolejnosc jest istotna: plik glowny, potem kopia, dopiero na koncu dane domyslne.
     * Przedtem kazdy blad parsowania szedl od razu do danych domyslnych, a pierwszy zapis
     * (juz samo podanie imienia na ekranie startowym) nadpisywal uszkodzony plik w miejscu
     * i kasowal resztki, z ktorych dalo sie jeszcze cokolwiek wylowic.
     *
     * Jeden wyjatek od "potem kopia": gdy pliku glownego NIE MA, pierwszenstwo ma kompletny
     * plik tymczasowy. [writeAtomically] robi dwie zmiany nazw (glowny na kopie, tymczasowy na
     * glowny) i miedzy nimi pliku glownego nie ma; aplikacja ubita w tej chwili zostawia kopie
     * z POPRZEDNIM stanem i caly, zsynchronizowany plik tymczasowy z NAJNOWSZYM. Odczyt z samej
     * kopii po cichu gubil wtedy ostatni zapis, choc lezal obok.
     *
     * Odczyt dalej niczego nie pisze: plik tymczasowy zostaje na miejscu, a plik glowny
     * odtwarza dopiero nastepny zapis. Do tego czasu najnowszy stan lezy na dysku tylko w pliku
     * tymczasowym, a [writeAtomically] zaczyna od nadpisania wlasnie jego: ubicie w trakcie
     * TEGO jednego zapisu cofa wiec do kopii. Zamkniecie tej luki wymaga zmiany w zapisie,
     * nie w odczycie.
     */
    private fun readBestAvailable(): SaveData {
        read(FILE_NAME)?.let { return it }

        if (pliki.istnieje(FILE_NAME)) {
            // Skoro plik glowny istnieje, a odczyt zwrocil null, to znaczy, ze sie nie sparsowal.
            quarantineMainFile()
        } else {
            // Urwany plik tymczasowy (ubicie w trakcie jego pisania) nie sparsuje sie i wtedy
            // read() zwraca null, wiec dalej idziemy do kopii jak dotad.
            read(TEMP_NAME)?.let {
                logW(TAG, "odczyt z $TEMP_NAME: zapis przerwany przed zmiana nazwy na $FILE_NAME")
                return it
            }
        }

        read(BACKUP_NAME)?.let {
            logW(TAG, "odczyt z kopii $BACKUP_NAME — $FILE_NAME byl nie do odczytania")
            return it
        }
        if (pliki.istnieje(BACKUP_NAME)) {
            // Uszkodzonej kopii tez nie kasujemy; ma juz wlasna nazwe, wiec zapis jej nie dotknie
            // (rotacja nadpisze ja dopiero przy DRUGIM udanym zapisie, gdy bedzie co rotowac).
            logW(TAG, "kopia $BACKUP_NAME tez nie do odczytania — start od danych domyslnych")
        }
        return SaveData(sets = SampleData.builtInSets())
    }

    /** Zwraca null, gdy pliku nie ma albo nie daje sie sparsowac. Blad nie ma prawa zginac bez logu. */
    private fun read(nazwa: String): SaveData? {
        if (!pliki.istnieje(nazwa)) return null
        return try {
            json.decodeFromString(SaveData.serializer(), pliki.czytaj(nazwa))
        } catch (e: Exception) {
            logW(TAG, "$nazwa: ${e::class.simpleName}: ${e.message}")
            null
        }
    }

    /**
     * Uszkodzonego pliku NIE kasujemy — to jedyna kopia postepu ucznia, a z obcietego JSON-a
     * da sie recznie wylowic wlasne zestawy. Odkladamy go obok, pod nazwa, ktorej zapis nie tyka.
     */
    private fun quarantineMainFile() {
        val moved = pliki.zmienNazwe(FILE_NAME, CORRUPT_NAME) || runCatching {
            pliki.kopiuj(FILE_NAME, CORRUPT_NAME)
            pliki.usun(FILE_NAME)
        }.getOrDefault(false)
        if (moved) logW(TAG, "uszkodzony $FILE_NAME odlozony jako $CORRUPT_NAME")
        else logW(TAG, "nie udalo sie odlozyc uszkodzonego $FILE_NAME — zostaje na miejscu")
    }

    /**
     * Zapis dwustopniowy: pelna tresc do pliku tymczasowego, potem zmiana nazwy. Zmiana nazwy
     * jest w systemie plikow niepodzielna, wiec plik docelowy w kazdej chwili jest albo caly
     * stary, albo caly nowy — nigdy obciety w polowie.
     */
    private fun writeAtomically(text: String) {
        try {
            // Bez fsync zmiana nazwy potrafi trafic na dysk przed trescia: po zaniku
            // zasilania zostaje plik o wlasciwej nazwie i zerowej dlugosci.
            pliki.zapiszZSynchronizacja(TEMP_NAME, text.encodeToByteArray())
            // Poprzednia — kompletna — wersja idzie do kopii ZANIM podmienimy plik glowny.
            if (pliki.istnieje(FILE_NAME) && !pliki.zmienNazwe(FILE_NAME, BACKUP_NAME)) {
                logW(TAG, "nie udalo sie odswiezyc $BACKUP_NAME — zostaje starsza kopia")
            }
            if (!pliki.zmienNazwe(TEMP_NAME, FILE_NAME)) {
                // Tresc jest wtedy w $BACKUP_NAME i load() sam po nia siegnie, ale zapis
                // uznajemy za nieudany — wolajacy ma sie o tym dowiedziec.
                throw ZapisException("zmiana nazwy $TEMP_NAME -> $FILE_NAME nie powiodla sie")
            }
        } finally {
            // Po udanej zamianie tmp juz nie istnieje. Po nieudanej nie zostawiamy smiecia:
            // niedopisany plik tymczasowy mylilby przy recznym odzyskiwaniu danych.
            if (pliki.istnieje(TEMP_NAME)) pliki.usun(TEMP_NAME)
        }
    }

    private fun fail(what: String, e: Exception) {
        lastSaveError = e
        logW(TAG, "$what: ${e::class.simpleName}: ${e.message}")
    }

    /**
     * Szkice edytora zestawow leza w tym samym katalogu co zapis, w osobnym pliku: patrz
     * [SzkiceZestawow]. Wlasciwosc jest tutaj, bo tylko repozytorium zna katalog, a ekrany
     * dostaja repozytorium, nie sciezke: test z katalogiem tymczasowym ma wtedy szkice u siebie.
     */
    val szkice = SzkiceZestawow(pliki)

    /**
     * PIERWSZY zapis kopii zestawu z katalogu ("Skopiuj do moich" na liscie zestawow).
     *
     * Zestawy wbudowane sa tylko do odczytu: poprawka w nich zrywala powiazanie z
     * identyfikatorami katalogu, z ktorych korzysta losowy miks i plan dnia, a nastepna korekta
     * slownictwa i tak ja nadpisywala ([odswiezZestawyWbudowane]). Uczen dostaje wiec WLASNY
     * zestaw zlozony z wierszy oryginalu.
     *
     * [kopia] przychodzi z edytora: wpis wziety z katalogu niesie jeszcze identyfikator
     * katalogowy, wpis dopisany nie ma zadnego. Tutaj kazdy dostaje swiezy identyfikator wlasny
     * (kopia ma zyc wlasnym zyciem, uczen bedzie ja przerabial), a stan nauki spod
     * identyfikatora katalogowego jest KOPIOWANY pod nowy, w obu kierunkach, zeby uczen nie
     * zaczynal znanych slow od zera. Postep slowa katalogowego zostaje nietkniety. Wszystko
     * idzie jednym zapisem: gdy uczen wyjdzie z edytora bez zapisu, ta funkcja w ogole nie
     * biegnie i nic nie jest kopiowane.
     *
     * Kolejne zapisy tej kopii to juz zwykly [upsertSet] zestawu wlasnego.
     */
    fun zapiszKopieZestawu(
        kopia: WordSet,
        random: kotlin.random.Random = kotlin.random.Random.Default,
    ): Boolean = update { d ->
        val pochodzenie = LinkedHashMap<String, String>()
        val wydane = HashSet<String>()
        val wpisy = kopia.entries.map { e ->
            var nowy = EntryId.newUserId(random)
            while (!wydane.add(nowy)) nowy = EntryId.newUserId(random)
            if (e.id.isNotBlank()) pochodzenie[nowy] = e.id
            e.copy(id = nowy)
        }
        val zKopia = zZapisanymZestawem(d, kopia.copy(builtIn = false, entries = wpisy))
        zKopia.copy(progress = zeSkopiowanymPostepem(zKopia.progress, pochodzenie))
    }

    /** @param pochodzenie nowy identyfikator wpisu -> identyfikator, spod ktorego bierzemy stan nauki. */
    private fun zeSkopiowanymPostepem(
        progress: Map<String, WordProgress>,
        pochodzenie: Map<String, String>,
    ): Map<String, WordProgress> {
        if (pochodzenie.isEmpty() || progress.isEmpty()) return progress
        val out = HashMap(progress)
        for ((nowy, zrodlo) in pochodzenie) {
            // RANDOM to ustawienie, nie kierunek: Srs.key by go odrzucil.
            for (kierunek in listOf(Direction.TERM_TO_DEF, Direction.DEF_TO_TERM)) {
                val stan = progress[Srs.key(zrodlo, kierunek)] ?: continue
                out[Srs.key(nowy, kierunek)] = stan
            }
        }
        return out
    }

    /**
     * Wspolny krok [upsertSet] i [zapiszKopieZestawu]: zestaw trafia na liste z uzgodnionymi
     * identyfikatorami wpisow (nowy na koniec, istniejacy w swoje miejsce).
     */
    private fun zZapisanymZestawem(d: SaveData, set: WordSet): SaveData {
        val idx = d.sets.indexOfFirst { it.id == set.id }
        val poprzednie = if (idx >= 0) d.sets[idx].entries else emptyList()
        // Zestaw ucznia moze trzymac slowa z identyfikatorem katalogu ([zachowajPoprawkiUcznia]).
        // Slowo przepisane albo odwrocone w edytorze przestaje byc tym z katalogu: dostaje wlasny
        // identyfikator i kopie postepu, a slowo katalogu zachowuje swoj nietkniety.
        val odczepione = LinkedHashMap<String, String>()
        val zTozsamoscia = set.copy(
            entries = EntryId.reconcile(poprzednie, set.entries, builtInSet = set.builtIn).map { e ->
                if (set.builtIn || e.id !in idKatalogu || EntryId.builtIn(e.term, e.definition) == e.id) {
                    e
                } else {
                    val nowy = EntryId.newUserId()
                    odczepione[nowy] = e.id
                    e.copy(id = nowy)
                }
            },
        )
        val sets = if (idx >= 0) {
            d.sets.toMutableList().also { it[idx] = zTozsamoscia }
        } else {
            d.sets + zTozsamoscia
        }
        // Zestawu wbudowanego to nie dotyczy: jego identyfikatory licza sie z tresci i sa
        // wspolne z katalogiem, wiec zamiana stron w starym, edytowanym zestawie wbudowanym
        // nie moze przestawiac postepu slow, ktore katalog dalej pokazuje po staremu.
        val progress = if (set.builtIn) {
            d.progress
        } else {
            val noweId = odczepione.entries.associate { (nowy, katalogowy) -> katalogowy to nowy }
            postepPoZamianieKolumn(
                zeSkopiowanymPostepem(d.progress, odczepione),
                poprzednie.map { w -> noweId[w.id]?.let { w.copy(id = it) } ?: w },
                zTozsamoscia.entries,
            )
        }
        return d.copy(sets = sets, progress = progress)
    }

    /**
     * Postep idzie za zamiana kolumn w edytorze (przycisk "Zamien strony").
     *
     * Klucz postepu to identyfikator wpisu i KIERUNEK, a TERM_TO_DEF znaczy "widze haslo,
     * podaje tlumaczenie". Zamiana kolumn zostawia wierszowi jego identyfikator, wiec bez tego
     * kroku oba zapisy opisywaly po zamianie odwrotne umiejetnosci: slowo cwiczone tylko z
     * angielskiego na polski bylo "utrwalone" w kierunku, ktorego uczen nigdy nie probowal, a
     * naprawde cwiczony kierunek startowal od zera.
     *
     * Regula: wpis, ktory ZACHOWAL identyfikator i ktorego (haslo, tlumaczenie) to poprzednie
     * (tlumaczenie, haslo), zamienia miejscami swoje dwa zapisy. Wiersz poprawiony przy okazji
     * zamiany nie spelnia jej i zostaje, jak byl: po tresci nie da sie go odroznic od zwyklej
     * poprawki.
     */
    private fun postepPoZamianieKolumn(
        progress: Map<String, WordProgress>,
        poprzednie: List<Entry>,
        zapisane: List<Entry>,
    ): Map<String, WordProgress> {
        if (progress.isEmpty() || poprzednie.isEmpty()) return progress
        val dawne = poprzednie.filter { it.id.isNotBlank() }.associateBy { it.id }
        var out: HashMap<String, WordProgress>? = null
        val przestawione = HashSet<String>()
        for (e in zapisane) {
            val byl = dawne[e.id] ?: continue
            val teraz = EntryId.contentKey(e.term, e.definition)
            if (teraz != EntryId.contentKey(byl.definition, byl.term)) continue
            // Wiersz o dwoch jednakowych stronach jest swoim wlasnym odbiciem: nic sie nie zmienilo.
            if (teraz == EntryId.contentKey(byl.term, byl.definition)) continue
            if (!przestawione.add(e.id)) continue
            val kluczHaslo = Srs.key(e.id, Direction.TERM_TO_DEF)
            val kluczTlumaczenie = Srs.key(e.id, Direction.DEF_TO_TERM)
            val stanHaslo = progress[kluczHaslo]
            val stanTlumaczenie = progress[kluczTlumaczenie]
            if (stanHaslo == null && stanTlumaczenie == null) continue
            val mapa = out ?: HashMap(progress).also { out = it }
            // Brak zapisu znaczy "pudelko 0", wiec po zamianie brak tez musi przejsc na druga strone.
            if (stanTlumaczenie != null) mapa[kluczHaslo] = stanTlumaczenie else mapa.remove(kluczHaslo)
            if (stanHaslo != null) mapa[kluczTlumaczenie] = stanHaslo else mapa.remove(kluczTlumaczenie)
        }
        return out ?: progress
    }

    companion object {
        private const val TAG = "MaturaRepo"

        /** Poczatek identyfikatora zestawu, ktory migracja zostawila uczniowi z jego poprawkami. */
        private const val PREFIKS_MOJEJ_WERSJI = "user-wersja-"

        /**
         * Wpisy, ktore 0.10.0 samo dolozylo do zestawu albo z niego wyjelo (id zestawu -> wpisy).
         * W v036 "assembly hall" stanelo w miejscu drugiego "staffroom".
         */
        private val ZMIANY_SKLADU: Map<String, Set<String>> = mapOf(
            "v036" to setOf(
                EntryId.builtIn("staffroom", "pokój nauczycielski"),
                EntryId.builtIn("assembly hall", "aula"),
            ),
        )

        // Nazwy sa czescia kontraktu: opieraja sie na nich testy i instrukcja recznego
        // odzyskiwania danych z katalogu prywatnego aplikacji.
        const val FILE_NAME = "matura.json"
        const val BACKUP_NAME = FILE_NAME + ".bak"
        const val TEMP_NAME = FILE_NAME + ".tmp"
        const val CORRUPT_NAME = FILE_NAME + ".uszkodzony"

        /**
         * Biezaca wersja schematu zapisu; 0 oznacza plik sprzed wersjonowania. Patrz [migrate].
         *
         * 1 -> 2: kazdy wpis ma trwaly identyfikator (Entry.id), a zapis ma mape postepu
         * per slowo (SaveData.progress).
         *
         * 2 -> 3: zestawy wbudowane w zapisie wracaja do tresci z katalogu, a postep zapisany
         * pod identyfikatorem sprzed korekty przeprowadza sie pod katalogowy. Numer podnosi
         * KAZDA korekta slownictwa, bo inaczej poprawka nie ma jak dotrzec do telefonu, ktory
         * ma juz wlasna kopie katalogu na dysku.
         *
         * 3 -> 4: kazdy wpis postepu ma szczyt (WordProgress.szczyt), a zapis ma ksiege dorobku
         * (SaveData.dorobek), zalozona z pudelek, do ktorych uczen doszedl, i z odznak, ktore
         * juz spelnia. Ten krok nie dotyka slownictwa: nastepna korekta katalogu bierze numer 5
         * i ponawia odswiezenie zestawow, a ksiega zostaje, jak jest.
         */
        const val SCHEMA_VERSION = 4
    }
}

object SampleData {

    /**
     * Starter content: the thematic sets covering the Polish matura podstawowa
     * vocabulary. Generated into [BuiltInSets] from the curated word list, with a
     * hard rule that every term and every translation is at most two words.
     */
    fun builtInSets(): List<WordSet> = BuiltInSets.all()

    /** Kept so a set's shape stays obvious when reading this file. */
    @Suppress("unused")
    private val example = Entry("agile", "zręczny")
}
