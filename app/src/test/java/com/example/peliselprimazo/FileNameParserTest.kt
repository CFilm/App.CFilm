package com.example.peliselprimazo

import com.cfilm.app.data.repository.helpers.FileNameParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FileNameParserTest {

    @Test
    fun testLanguageParsingWithAndWithoutAccents() {
        val file1 = FileNameParser.parseFileName("El cuerpo s1e1 ingles.mp4")
        assertEquals("Inglés", file1.language)

        val file2 = FileNameParser.parseFileName("El cuerpo s1e1 inglés.mp4")
        assertEquals("Inglés", file2.language)

        val file3 = FileNameParser.parseFileName("El cuerpo s1e1 frances.mp4")
        assertEquals("Francés", file3.language)

        val file4 = FileNameParser.parseFileName("El cuerpo s1e1 francés.mp4")
        assertEquals("Francés", file4.language)

        val file5 = FileNameParser.parseFileName("El cuerpo s1e1 aleman.mp4")
        assertEquals("Alemán", file5.language)

        val file6 = FileNameParser.parseFileName("El cuerpo s1e1 alemán.mp4")
        assertEquals("Alemán", file6.language)

        val file7 = FileNameParser.parseFileName("El cuerpo s1e1 latino.mp4")
        assertEquals("Latino", file7.language)
    }

    @Test
    fun testCleanTitleExtraction() {
        val parsed = FileNameParser.parseFileName("El cuerpo s1e1 1080p latino.mp4")
        assertEquals("El cuerpo", parsed.cleanTitle)
        assertEquals(1, parsed.season)
        assertEquals(1, parsed.episode)
    }

    @Test
    fun testTitlesWithNumbersNotStrippedAsYear() {
        val parsed1 = FileNameParser.parseFileName("Blade Runner 2099 s1e1.mp4")
        assertEquals("Blade Runner 2099", parsed1.cleanTitle)
        assertNull(parsed1.year)

        val parsed2 = FileNameParser.parseFileName("Blade Runner 2099 (2024) s1e1.mp4")
        assertEquals("Blade Runner 2099", parsed2.cleanTitle)
        assertEquals("2024", parsed2.year)

        val parsed3 = FileNameParser.parseFileName("Cyberpunk 2077.mp4")
        assertEquals("Cyberpunk 2077", parsed3.cleanTitle)
        assertNull(parsed3.year)
    }

    @Test
    fun testMovieYearParsingWithoutParentheses() {
        val parsed1 = FileNameParser.parseFileName("el.grinch.2000.mp4")
        assertEquals("el grinch", parsed1.cleanTitle)
        assertEquals("2000", parsed1.year)

        val parsed2 = FileNameParser.parseFileName("Troya 2004 1080p.mp4")
        assertEquals("Troya", parsed2.cleanTitle)
        assertEquals("2004", parsed2.year)
    }

    @Test
    fun testMovieClassificationWithoutS1E1() {
        val parsed1 = FileNameParser.parseFileName("El cuerpo (2012) 1080p latino.mp4")
        assertFalse(parsed1.isTv)
        assertFalse(parsed1.isAnime)
        assertNull(parsed1.season)
        assertNull(parsed1.episode)

        val parsed2 = FileNameParser.parseFileName("Gladiador 2 2024 1080p latino.mp4")
        assertFalse(parsed2.isTv)
        assertFalse(parsed2.isAnime)
    }

    @Test
    fun testSeriesClassificationWithS1E1() {
        val parsed = FileNameParser.parseFileName("Reacher s1e1 1080p latino.mp4")
        assertTrue(parsed.isTv)
        assertFalse(parsed.isAnime)
        assertEquals(1, parsed.season)
        assertEquals(1, parsed.episode)
    }

    @Test
    fun testAnimeClassificationWithRomajiAndS1E1() {
        val parsed1 = FileNameParser.parseFileName("Shingeki no Kyojin s1e1 1080p sub.mp4")
        assertTrue(parsed1.isTv)
        assertTrue(parsed1.isAnime)
        assertEquals(1, parsed1.season)

        val parsed2 = FileNameParser.parseFileName("Jujutsu Kaisen 1x01 1080p.mp4")
        assertTrue(parsed2.isTv)
        assertTrue(parsed2.isAnime)
        assertEquals(1, parsed2.season)
    }
}
