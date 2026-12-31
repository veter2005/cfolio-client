package cc.vmukha.cfolio.ui.portfolio

import cc.vmukha.cfolio.data.AssetWithPrice
import cc.vmukha.cfolio.data.HistoryPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.OffsetDateTime

class PortfolioMathTest {
    private fun asset(addedAt: String?) =
        AssetWithPrice(id = 1, coinId = "bitcoin", symbol = "BTC", amount = 1.0, addedAt = addedAt)

    @Test fun `changeOf uses earliest point regardless of order`() {
        val pts = listOf(HistoryPoint(3000, 150.0), HistoryPoint(1000, 100.0), HistoryPoint(2000, 120.0))
        val c = PortfolioMath.changeOf(pts, now = 110.0)!!
        assertEquals(10.0, c.abs, 1e-9)
        assertEquals(10.0, c.pct, 1e-9)
    }

    @Test fun `changeOf handles loss`() {
        val c = PortfolioMath.changeOf(listOf(HistoryPoint(1, 200.0)), now = 150.0)!!
        assertEquals(-50.0, c.abs, 1e-9)
        assertEquals(-25.0, c.pct, 1e-9)
    }

    @Test fun `changeOf returns null for empty or zero start`() {
        assertNull(PortfolioMath.changeOf(emptyList(), 100.0))
        assertNull(PortfolioMath.changeOf(listOf(HistoryPoint(1, 0.0)), 100.0))
    }

    @Test fun `change24h reconstructs value a day ago`() {
        // +25% за сутки: было 80, стало 100
        val c = PortfolioMath.change24h(100.0, 25.0)
        assertEquals(20.0, c.abs, 1e-9)
        assertEquals(25.0, c.pct, 1e-9)
    }

    @Test fun `change24h guards minus 100 percent`() {
        val c = PortfolioMath.change24h(100.0, -100.0)
        assertTrue(c.abs.isFinite())
    }

    @Test fun `maxDays counts from earliest added_at inclusive`() {
        val now = OffsetDateTime.parse("2026-12-31T12:00:00Z")
        val assets = listOf(asset("2026-12-21T12:00:00Z"), asset("2026-12-01T12:00:00.123456789+03:00"), asset(null))
        // 1 дек 09:00Z → 31 дек 12:00Z = 30 полных дней, +1
        assertEquals(31, PortfolioMath.maxDays(assets, now))
    }

    @Test fun `maxDays is at least 2 for today and 365 without dates`() {
        val now = OffsetDateTime.parse("2026-12-31T12:00:00Z")
        assertEquals(2, PortfolioMath.maxDays(listOf(asset("2026-12-31T11:00:00Z")), now))
        assertEquals(365, PortfolioMath.maxDays(listOf(asset(null), asset("garbage")), now))
    }

    @Test fun `toPercent is relative to first positive point`() {
        val r = PortfolioMath.toPercent(listOf(HistoryPoint(1, 0.0), HistoryPoint(2, 50.0), HistoryPoint(3, 75.0)))
        assertEquals(listOf(-100.0, 0.0, 50.0), r.map { it.value })
        assertTrue(PortfolioMath.toPercent(listOf(HistoryPoint(1, 0.0))).isEmpty())
    }

    @Test fun `periods map to expected days`() {
        assertEquals(listOf(1, 7, 30, 90, 180, 365, null), Period.entries.map { it.days })
    }
}
