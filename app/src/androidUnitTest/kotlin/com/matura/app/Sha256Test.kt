package com.matura.app

import com.matura.app.data.BuiltInSets
import com.matura.app.learn.EntryId
import com.matura.app.learn.Sha256
import org.junit.Assert.assertEquals
import org.junit.Test
import java.security.MessageDigest
import kotlin.random.Random

/**
 * SHA-256 w czystym Kotlinie zastapil java.security.MessageDigest, zeby [EntryId] liczyl sie
 * takze na iOS. Identyfikatory wpisow sa kluczami postepu ucznia: JEDEN rozny bajt skrotu to
 * postep, ktory po aktualizacji przestaje sie odnajdywac. Stad porownanie z MessageDigest
 * na wektorach NIST, granicach blokow, losowych danych i na calym katalogu hasel.
 */
class Sha256Test {

    private fun jdk(bytes: ByteArray): ByteArray = MessageDigest.getInstance("SHA-256").digest(bytes)

    private fun hex(b: ByteArray) = b.joinToString("") { "%02x".format(it) }

    @Test
    fun wektoryNist() {
        assertEquals(
            "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855",
            Sha256.hex(""),
        )
        assertEquals(
            "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
            Sha256.hex("abc"),
        )
        assertEquals(
            "248d6a61d20638b8e5c026930c3e6039a33ce45964ff2167f6ecedd419db06c1",
            Sha256.hex("abcdbcdecdefdefgefghfghighijhijkijkljklmklmnlmnomnopnopq"),
        )
    }

    @Test
    fun zgodnyZMessageDigestNaGranicachBlokowILosowychDanych() {
        val rnd = Random(20261126)
        for (len in (0..200) + listOf(447, 448, 511, 512, 513, 1000, 4096, 65_537)) {
            val dane = rnd.nextBytes(len)
            assertEquals("dlugosc $len", hex(jdk(dane)), hex(Sha256.digest(dane)))
        }
    }

    @Test
    fun polskieZnakiJakUtf8() {
        for (s in listOf("zażółć gęślą jaźń", "ŹDŹBŁO", "stan cywilny\u001fmarital status", "\uD83D\uDE00")) {
            assertEquals(s, hex(jdk(s.toByteArray(Charsets.UTF_8))), Sha256.hex(s))
        }
    }

    /** Kazdy wpis katalogu dostaje identyfikator identyczny z liczonym przez MessageDigest. */
    @Test
    fun calyKatalogMaTeSameIdentyfikatory() {
        var n = 0
        for (set in BuiltInSets.all()) for (e in set.entries) {
            val klucz = EntryId.contentKey(e.term, e.definition)
            val oczekiwany = hex(jdk(klucz.toByteArray(Charsets.UTF_8)))
            assertEquals(klucz, oczekiwany, Sha256.hex(klucz))
            n++
        }
        assert(n > 2000) { "katalog podejrzanie maly: $n" }
    }
}
