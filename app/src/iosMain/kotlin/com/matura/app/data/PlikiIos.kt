package com.matura.app.data

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.convert
import kotlinx.cinterop.usePinned
import platform.Foundation.NSApplicationSupportDirectory
import platform.Foundation.NSData
import platform.Foundation.NSFileManager
import platform.Foundation.NSURL
import platform.Foundation.NSURLIsExcludedFromBackupKey
import platform.Foundation.NSUserDomainMask
import platform.Foundation.dataWithContentsOfFile
import platform.posix.EINTR
import platform.posix.O_CREAT
import platform.posix.O_TRUNC
import platform.posix.O_WRONLY
import platform.posix.close
import platform.posix.errno
import platform.posix.fsync
import platform.posix.memcpy
import platform.posix.open
import platform.posix.remove
import platform.posix.rename
import platform.posix.write

/**
 * [PlikiZapisu] na POSIX — ta sama semantyka co java.io na Androidzie: rename(2) nadpisuje cel,
 * zapis wraca dopiero po fsync. Dzieki temu cala logika odpornosci zapisu z [Repository]
 * (plik tymczasowy, kopia .bak, kwarantanna uszkodzonego pliku) dziala na iOS bez zmian.
 */
@OptIn(ExperimentalForeignApi::class)
class PlikiIos(private val katalog: String) : PlikiZapisu {

    private fun sciezka(nazwa: String) = "$katalog/$nazwa"

    override fun istnieje(nazwa: String): Boolean =
        NSFileManager.defaultManager.fileExistsAtPath(sciezka(nazwa))

    override fun czytaj(nazwa: String): String {
        val dane = NSData.dataWithContentsOfFile(sciezka(nazwa))
            ?: throw ZapisException("nie mozna odczytac $nazwa")
        return dane.doBajtow().decodeToString()
    }

    override fun zapiszZSynchronizacja(nazwa: String, bajty: ByteArray) {
        val fd = open(sciezka(nazwa), O_WRONLY or O_CREAT or O_TRUNC, 0x180 /* 0600 */)
        if (fd < 0) throw ZapisException("open $nazwa: errno $errno")
        try {
            if (bajty.isNotEmpty()) bajty.usePinned { pin ->
                var off = 0
                while (off < bajty.size) {
                    val n = write(fd, pin.addressOf(off), (bajty.size - off).convert())
                    if (n < 0) {
                        if (errno == EINTR) continue
                        throw ZapisException("write $nazwa: errno $errno")
                    }
                    off += n.toInt()
                }
            }
            if (fsync(fd) != 0) throw ZapisException("fsync $nazwa: errno $errno")
        } finally {
            close(fd)
        }
    }

    override fun zmienNazwe(z: String, na: String): Boolean = rename(sciezka(z), sciezka(na)) == 0

    override fun kopiuj(z: String, na: String) {
        val dane = NSData.dataWithContentsOfFile(sciezka(z)) ?: throw ZapisException("brak $z")
        zapiszZSynchronizacja(na, dane.doBajtow())
    }

    override fun usun(nazwa: String): Boolean = remove(sciezka(nazwa)) == 0
}

/**
 * Katalog danych aplikacji: Library/Application Support/Matura. Niewidoczny dla uzytkownika
 * w aplikacji Pliki — odpowiednik Context.filesDir. Wylaczony z kopii iCloud/iTunes, tak jak na
 * Androidzie (allowBackup=false): polityka prywatnosci i zasady w grze obiecuja, ze nauka zostaje
 * tylko na tym urzadzeniu.
 */
@OptIn(ExperimentalForeignApi::class)
fun katalogDanych(): String {
    val fm = NSFileManager.defaultManager
    val baza = (fm.URLsForDirectory(NSApplicationSupportDirectory, NSUserDomainMask).first() as NSURL).path
        ?: error("brak katalogu Application Support")
    val katalog = "$baza/Matura"
    fm.createDirectoryAtPath(katalog, withIntermediateDirectories = true, attributes = null, error = null)
    NSURL.fileURLWithPath(katalog).setResourceValue(true, forKey = NSURLIsExcludedFromBackupKey, error = null)
    return katalog
}

@OptIn(ExperimentalForeignApi::class)
internal fun NSData.doBajtow(): ByteArray {
    val rozmiar = length.toInt()
    val wynik = ByteArray(rozmiar)
    if (rozmiar > 0) wynik.usePinned { memcpy(it.addressOf(0), bytes, length) }
    return wynik
}
