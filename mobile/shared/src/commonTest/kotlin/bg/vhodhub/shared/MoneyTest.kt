package bg.vhodhub.shared

import bg.vhodhub.shared.util.Money
import kotlin.test.*

class MoneyTest {
    private val nb = "\u00A0"
    @Test fun formats() {
        assertEquals("1${nb}234,56${nb}€", Money.format(123_456))
        assertEquals("0,05${nb}€", Money.format(5))
        assertEquals("-12,00${nb}€", Money.format(-1_200))
        assertEquals("1${nb}000${nb}000,00${nb}лв.", Money.format(100_000_000, "BGN"))
    }
    @Test fun parses() {
        assertEquals(1250L, Money.parseToMinor("12,5"))
        assertEquals(1250L, Money.parseToMinor("12.50"))
        assertEquals(1200L, Money.parseToMinor(" 12 "))
        assertNull(Money.parseToMinor("12.505"))
        assertNull(Money.parseToMinor("-3"))
        assertNull(Money.parseToMinor("abc"))
    }
}
