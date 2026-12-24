package com.matura.app.data

import com.matura.app.platform.Zamek
import com.matura.app.platform.logW
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Jeden wiersz szkicu, tak jak stoi w edytorze: takze pusty albo wypelniony w polowie.
 *
 * [id] to identyfikator wpisu, z ktorego wiersz powstal, a pusty dla wiersza dopisanego w
 * edytorze. Bez niego przywrocony szkic bylby dla zapisu lista nowych slow i gubil nauke
 * zestawu, ktory uczen tylko poprawial.
 */
@Serializable
data class WierszSzkicu(
    val haslo: String = "",
    val tlumaczenie: String = "",
    val id: String = "",
)

/**
 * Niezapisana tresc edytora zestawow.
 *
 * [idZestawu] to zestaw, z ktorym edytor zostal OTWARTY: null dla nowego zestawu, identyfikator
 * zestawu wlasnego przy poprawkach, a przy kopii zestawu z katalogu identyfikator oryginalu
 * (kopia nie ma jeszcze wlasnego, dopoki nie zostanie zapisana).
 */
@Serializable
data class SzkicZestawu(
    val idZestawu: String? = null,
    val tytul: String = "",
    val jezykHasel: String = "",
    val jezykTlumaczen: String = "",
    val wiersze: List<WierszSzkicu> = emptyList(),
) {
    /**
     * Tresc w postaci, w jakiej trafilaby do zapisu: bez spacji na brzegach i bez wierszy
     * calkiem pustych, a identyfikatory wierszy nie graja roli. Dwa szkice o tej samej tresci
     * znacza dla ucznia to samo, wiec to te postac porownuje edytor, kiedy pyta "czy cos sie
     * zmienilo". Wiersz wypelniony w polowie ZOSTAJE: to tez jest wpisana praca.
     */
    fun tresc(): SzkicZestawu = copy(
        tytul = tytul.trim(),
        jezykHasel = jezykHasel.trim(),
        jezykTlumaczen = jezykTlumaczen.trim(),
        wiersze = wiersze
            .map { WierszSzkicu(it.haslo.trim(), it.tlumaczenie.trim()) }
            .filter { it.haslo.isNotEmpty() || it.tlumaczenie.isNotEmpty() },
    )
}

/** Uklad pliku szkicow. Osobna klasa, zeby w pliku lezal obiekt, a nie gola lista. */
@Serializable
private data class PlikSzkicow(val szkice: List<SzkicZestawu> = emptyList())

/**
 * Szkice edytora zestawow na dysku, w pliku [FILE_NAME] obok zapisu gry.
 *
 * Po co: stos ekranow zyje tylko w pamieci, wiec gdy uczen w polowie wpisywania zestawu
 * przejdzie do slownika, a system ubije gre, aplikacja wstaje na ekranie startowym i wpisane
 * wiersze znikaja. Szkic lezy na dysku i edytor proponuje go przy nastepnym otwarciu.
 *
 * Osobny plik, a nie pole w zapisie gry, z dwoch powodow. Edytor pisze szkic mniej wiecej co
 * sekunde pisania, a zapis gry to caly dokument z katalogiem slow (ponad 150 kB z fsync). I
 * uszkodzony szkic nie moze pociagnac za soba postepu nauki: tutaj nieczytelny plik po prostu
 * sie kasuje.
 *
 * Plik trzyma najwyzej JEDEN szkic na zestaw (kluczem jest [SzkicZestawu.idZestawu]), a nie
 * jeden w ogole. Przy jednym szkicu poprawka literowki w innym zestawie nadpisywalaby po
 * cichu niedokonczony nowy zestaw, ktory czeka na przywrocenie.
 */
class SzkiceZestawow(private val pliki: PlikiZapisu) {

    private val zamek = Zamek()

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    /** Zapisuje szkic w miejsce poprzedniego dla tego samego zestawu. @return czy trafil na dysk. */
    fun zapisz(szkic: SzkicZestawu): Boolean = zamek.podZamkiem {
        zapiszWszystkie(wczytajWszystkie().filterNot { it.idZestawu == szkic.idZestawu } + szkic)
    }

    /** Szkic dla zestawu o tym identyfikatorze (null to nowy zestaw) albo null, gdy go nie ma. */
    fun wczytaj(idZestawu: String?): SzkicZestawu? = zamek.podZamkiem {
        wczytajWszystkie().firstOrNull { it.idZestawu == idZestawu }
    }

    /** Kasuje szkic tego zestawu; szkice innych zestawow zostaja. @return czy plik jest juz bez niego. */
    fun usun(idZestawu: String?): Boolean = zamek.podZamkiem {
        val wszystkie = wczytajWszystkie()
        if (wszystkie.none { it.idZestawu == idZestawu }) true
        else zapiszWszystkie(wszystkie.filterNot { it.idZestawu == idZestawu })
    }

    /** Dla listy zestawow: przy ktorych zestawach czeka szkic. null w zbiorze to szkic NOWEGO zestawu. */
    fun zestawyZeSzkicem(): Set<String?> = zamek.podZamkiem { wczytajWszystkie().map { it.idZestawu }.toSet() }

    private fun wczytajWszystkie(): List<SzkicZestawu> {
        if (!pliki.istnieje(FILE_NAME)) return emptyList()
        return try {
            json.decodeFromString(PlikSzkicow.serializer(), pliki.czytaj(FILE_NAME)).szkice
        } catch (e: Exception) {
            // Inaczej niz przy zapisie gry: tu nie ma czego odkladac na bok. Nieczytelny szkic
            // wracalby przy kazdym otwarciu edytora jako ten sam blad, wiec znika.
            logW(TAG, "$FILE_NAME nie do odczytania, kasuje: ${e::class.simpleName}: ${e.message}")
            pliki.usun(FILE_NAME)
            emptyList()
        }
    }

    /** Ten sam zapis dwustopniowy co w [Repository]: caly plik tymczasowy, potem zmiana nazwy. */
    private fun zapiszWszystkie(szkice: List<SzkicZestawu>): Boolean {
        if (szkice.isEmpty()) return !pliki.istnieje(FILE_NAME) || pliki.usun(FILE_NAME)
        return try {
            val tekst = json.encodeToString(PlikSzkicow.serializer(), PlikSzkicow(szkice))
            pliki.zapiszZSynchronizacja(TEMP_NAME, tekst.encodeToByteArray())
            if (!pliki.zmienNazwe(TEMP_NAME, FILE_NAME)) {
                throw ZapisException("zmiana nazwy $TEMP_NAME -> $FILE_NAME nie powiodla sie")
            }
            true
        } catch (e: Exception) {
            logW(TAG, "nie udalo sie zapisac $FILE_NAME: ${e::class.simpleName}: ${e.message}")
            false
        } finally {
            if (pliki.istnieje(TEMP_NAME)) pliki.usun(TEMP_NAME)
        }
    }

    companion object {
        private const val TAG = "MaturaSzkic"

        const val FILE_NAME = "szkic-zestawu.json"
        const val TEMP_NAME = FILE_NAME + ".tmp"
    }
}
