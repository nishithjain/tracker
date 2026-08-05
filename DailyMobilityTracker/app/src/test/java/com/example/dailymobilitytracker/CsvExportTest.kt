package com.example.dailymobilitytracker

import com.example.dailymobilitytracker.core.DateTimeProvider
import com.example.dailymobilitytracker.data.export.CsvExportService
import com.example.dailymobilitytracker.data.export.CsvSanitizer
import com.example.dailymobilitytracker.data.export.CsvWriter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class CsvExportTest {
    @Test
    fun sanitizesFormulaInjection() {
        assertEquals("'=SUM(A1)", CsvSanitizer.sanitize("=SUM(A1)"))
        assertEquals("'+1", CsvSanitizer.sanitize("+1"))
        assertEquals("'-1", CsvSanitizer.sanitize("-1"))
        assertEquals("'@cmd", CsvSanitizer.sanitize("@cmd"))
        assertEquals("hello", CsvSanitizer.sanitize("hello"))
    }

    @Test
    fun escapesCsvFields() {
        assertEquals("\"a,b\"", CsvWriter.escape("a,b"))
        assertEquals("\"a\"\"b\"", CsvWriter.escape("a\"b"))
        assertEquals("\"line1\nline2\"", CsvWriter.escape("line1\nline2"))
    }

    @Test
    fun encodesYesNoAndBom() {
        val csv = CsvWriter.encode(
            listOf("name", "done"),
            listOf(mapOf("name" to "Deepak", "done" to true))
        )
        assertTrue(csv.startsWith("\uFEFF"))
        assertTrue(csv.contains("Yes"))
    }

    @Test
    fun validatesDateRange() {
        val service = CsvExportService(DateTimeProvider())
        assertEquals(
            "From date must not be later than To date.",
            service.validateDateRange(LocalDate.of(2026, 8, 5), LocalDate.of(2026, 8, 1))
        )
        assertEquals(null, service.validateDateRange(LocalDate.of(2026, 8, 1), LocalDate.of(2026, 8, 5)))
    }
}
