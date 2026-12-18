package com.naplanner.app

import com.naplanner.app.data.export.CsvEscaper
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * CSV escaping rules (RFC 4180): quotes are doubled, commas and newlines
 * stay inside quotes. This is what keeps Arabic text and notes intact in
 * Excel and Google Sheets.
 */
class CsvExporterTest {

    @Test
    fun `plain values pass through`() {
        assertEquals("\"hello\"", CsvEscaper.escape("hello"))
        assertEquals("\"42\"", CsvEscaper.escape(42))
        assertEquals("\"true\"", CsvEscaper.escape(true))
    }

    @Test
    fun `quotes are doubled`() {
        assertEquals("\"say \"\"hi\"\"\"", CsvEscaper.escape("say \"hi\""))
    }

    @Test
    fun `commas and newlines are contained`() {
        assertEquals("\"a,b\"", CsvEscaper.escape("a,b"))
        assertEquals("\"line1\nline2\"", CsvEscaper.escape("line1\nline2"))
    }

    @Test
    fun `arabic text is preserved verbatim`() {
        assertEquals("\"مرحبا بالعالم\"", CsvEscaper.escape("مرحبا بالعالم"))
    }

    @Test
    fun `null becomes empty cell`() {
        assertEquals("\"\"", CsvEscaper.escape(null))
    }

    @Test
    fun `row joins cells with commas`() {
        assertEquals("\"a\",\"b\",\"c\"", CsvEscaper.row("a", "b", "c"))
    }
}
