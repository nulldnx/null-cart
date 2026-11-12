package com.nulldnx.carrito

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FuzzySearchTest {

    @Test
    fun testWordMatchesExamplesFromUser() {
        // "pan" should match "Harina Pan" and "Pan de leche"
        assertTrue(FuzzySearch.matches("Harina Pan", "pan"))
        assertTrue(FuzzySearch.matches("Pan de leche", "pan"))
        assertTrue(FuzzySearch.matches("Pan campesino", "pan"))

        // "pan" should NOT match words that merely contain "pan" in the middle, or differ by 1 letter like "man" in mantequilla
        assertFalse(FuzzySearch.matches("1kg de mantequilla", "pan"))
        assertFalse(FuzzySearch.matches("Mantequilla", "pan"))
        assertFalse(FuzzySearch.matches("Manzana", "pan"))
        assertFalse(FuzzySearch.matches("Canela", "pan"))
        assertFalse(FuzzySearch.matches("Empanadas de queso", "pan"))
        assertFalse(FuzzySearch.matches("Campana", "pan"))
        assertFalse(FuzzySearch.matches("Japonesa", "pan"))
    }

    @Test
    fun testMultiWordSearch() {
        // Multi-word independent of order
        assertTrue(FuzzySearch.matches("Pan de leche", "pan lech"))
        assertTrue(FuzzySearch.matches("Pan de leche", "lech pan"))
        assertTrue(FuzzySearch.matches("Harina de Maíz Pan", "har pan"))
        assertFalse(FuzzySearch.matches("Harina de Trigo", "har pan"))
    }

    @Test
    fun testAccentNormalization() {
        assertTrue(FuzzySearch.matches("Café molido", "cafe"))
        assertTrue(FuzzySearch.matches("Plátano maduro", "platano"))
        assertTrue(FuzzySearch.matches("Jamón cocido", "jamon"))
        assertTrue(FuzzySearch.matches("Jabón líquido", "jabon"))
    }

    @Test
    fun testTypoTolerance() {
        // 1 typo tolerance
        assertTrue(FuzzySearch.matches("Harina Pan", "harna"))
        assertTrue(FuzzySearch.matches("Leche en polvo", "lehe"))
        assertTrue(FuzzySearch.matches("Arroz blanco", "aroz"))
    }

    @Test
    fun testEmptyQuery() {
        assertTrue(FuzzySearch.matches("Cualquier producto", ""))
        assertTrue(FuzzySearch.matches("Cualquier producto", "   "))
    }
}
