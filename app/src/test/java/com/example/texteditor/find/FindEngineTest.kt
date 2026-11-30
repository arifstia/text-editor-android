package com.example.texteditor.find

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FindEngineTest {

    @Test
    fun pengaturanHurufBesarDiikuti() {
        assertEquals(listOf(0..3, 5..8), FindEngine.findAll("Kata kata", "kata", false, false))
        assertEquals(listOf(5..8), FindEngine.findAll("Kata kata", "kata", true, false))
    }

    @Test
    fun kataUtuhMenolakKecocokanDiTengahKata() {
        assertEquals(listOf(9..12), FindEngine.findAll("katakata kata", "kata", false, true))
        assertTrue(FindEngine.findAll("katakata", "kata", false, true).isEmpty())
    }

    @Test
    fun queryDibacaLiteralBukanPolaRegex() {
        assertEquals(listOf(1..1), FindEngine.findAll("a.b", ".", false, false))
        assertEquals(listOf(0..2), FindEngine.findAll("a+b", "a+b", false, false))
    }

    @Test
    fun gantiSemuaMenghitungDanMenulisTandaDollarSecaraLiteral() {
        val (text, count) = FindEngine.replaceAll("a a", "a", "$&", false, false)
        assertEquals("\$& \$&", text)
        assertEquals(2, count)
    }

    @Test
    fun gantiSemuaMenghormatiKataUtuhDanHurufBesar() {
        val (text, count) = FindEngine.replaceAll(
            "Kata katakata KATA", "KATA", "X", caseSensitive = true, wholeWord = true
        )
        assertEquals("Kata katakata X", text)
        assertEquals(1, count)
    }

    @Test
    fun tanpaKecocokanDanQueryKosongTidakMengubahTeks() {
        assertEquals("abc" to 0, FindEngine.replaceAll("abc", "z", "X", false, false))
        assertEquals("abc" to 0, FindEngine.replaceAll("abc", "", "X", false, false))
        assertTrue(FindEngine.findAll("abc", "", false, false).isEmpty())
    }

    @Test
    fun jumlahHasilDibatasi() {
        val matches = FindEngine.findAll("x".repeat(10_005), "x", false, false)
        assertEquals(FindEngine.MAX_MATCHES, matches.size)
    }

    @Test
    fun gantiSatuRentangMenolakRentangDiLuarTeks() {
        assertEquals("aXc", FindEngine.replaceAt("abc", 1..1, "X"))
        assertEquals(null, FindEngine.replaceAt("abc", 3..3, "X"))
    }
}
