package ie.setu.expenses.domain

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class MoneyTest {
    @Test
    fun `parses two decimal places`() {
        assertEquals(1250L, Money.parse("12.50"))
    }

    @Test
    fun `pads a single decimal place`() {
        assertEquals(1250L, Money.parse("12.5"))
    }

    @Test
    fun `treats a whole number as units`() {
        assertEquals(1200L, Money.parse("12"))
    }

    @Test
    fun `parses an amount below one unit`() {
        assertEquals(5L, Money.parse("0.05"))
    }

    @Test
    fun `parses a negative amount`() {
        assertEquals(-320L, Money.parse("-3.20"))
    }

    @Test
    fun `ignores surrounding whitespace`() {
        assertEquals(700L, Money.parse("  7.00 "))
    }

    @Test
    fun `rejects three decimal places`() {
        assertNull(Money.parse("12.345"))
    }

    @Test
    fun `rejects text`() {
        assertNull(Money.parse("twelve"))
    }

    @Test
    fun `rejects an empty amount`() {
        assertNull(Money.parse(""))
    }

    @Test
    fun `rejects a bare decimal point`() {
        assertNull(Money.parse("12."))
    }

    @Test
    fun `formats minor units with two decimal places`() {
        assertEquals("12.50", Money.format(1250L))
    }

    @Test
    fun `formats a fractional amount below one unit`() {
        assertEquals("0.05", Money.format(5L))
    }

    @Test
    fun `formats zero`() {
        assertEquals("0.00", Money.format(0L))
    }

    @Test
    fun `formats a negative amount`() {
        assertEquals("-3.20", Money.format(-320L))
    }

    @Test
    fun `parse and format round trip`() {
        listOf("0.01", "9.99", "1000.00", "42.10").forEach { text ->
            assertEquals(text, Money.format(Money.parse(text)!!))
        }
    }
}
