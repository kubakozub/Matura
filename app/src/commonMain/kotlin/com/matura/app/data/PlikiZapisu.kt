package com.matura.app.data

/**
 * Operacje na plikach, ktorych potrzebuje [Repository] — dokladnie te i tylko te. Wszystkie
 * nazwy sa wzgledne wobec katalogu danych aplikacji.
 *
 * Kontrakt jest semantyka java.io.File z wersji 0.9.18 (tam powstaly testy odpornosci zapisu):
 * [zmienNazwe] nadpisuje cel jak rename(2), [kopiuj] nadpisuje cel, [zapiszZSynchronizacja]
 * wraca dopiero po fsync.
 */
interface PlikiZapisu {
    fun istnieje(nazwa: String): Boolean

    /** Cala zawartosc jako UTF-8. Rzuca wyjatek, gdy pliku nie da sie odczytac. */
    fun czytaj(nazwa: String): String

    /** Tworzy/nadpisuje plik, zapisuje bajty i czeka na fsync. Rzuca wyjatek przy bledzie. */
    fun zapiszZSynchronizacja(nazwa: String, bajty: ByteArray)

    /** @return false, gdy system odmowil (cel nadpisywany, jak rename(2)). */
    fun zmienNazwe(z: String, na: String): Boolean

    /** Kopia z nadpisaniem celu. Rzuca wyjatek przy bledzie. */
    fun kopiuj(z: String, na: String)

    fun usun(nazwa: String): Boolean
}

/** Zapis nie doszedl do skutku (odpowiednik IOException z wersji tylko na Androida). */
class ZapisException(message: String) : Exception(message)
