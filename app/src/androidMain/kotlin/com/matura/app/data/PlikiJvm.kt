package com.matura.app.data

import android.content.Context
import java.io.File
import java.io.FileOutputStream

/** [PlikiZapisu] na java.io — ten sam kod, ktory do 0.9.18 siedzial wprost w Repository. */
class PlikiJvm(val dir: File) : PlikiZapisu {
    private fun f(nazwa: String) = File(dir, nazwa)

    override fun istnieje(nazwa: String): Boolean = f(nazwa).exists()

    override fun czytaj(nazwa: String): String = f(nazwa).readText()

    override fun zapiszZSynchronizacja(nazwa: String, bajty: ByteArray) {
        FileOutputStream(f(nazwa)).use { out ->
            out.write(bajty)
            out.flush()
            out.fd.sync()
        }
    }

    override fun zmienNazwe(z: String, na: String): Boolean = f(z).renameTo(f(na))

    override fun kopiuj(z: String, na: String) {
        f(z).copyTo(f(na), overwrite = true)
    }

    override fun usun(nazwa: String): Boolean = f(nazwa).delete()
}

/** Repozytorium w podanym katalogu (testy jednostkowe podaja wlasny katalog tymczasowy). */
fun Repository(dir: File): Repository = Repository(PlikiJvm(dir))

/** Repozytorium w prywatnym katalogu aplikacji (Context.filesDir) — jak do 0.9.18. */
fun Repository(context: Context): Repository = Repository(context.filesDir)
