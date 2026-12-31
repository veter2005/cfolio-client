package cc.vmukha.cfolio.ui.portfolio

import cc.vmukha.cfolio.data.AssetWithPrice
import cc.vmukha.cfolio.data.HistoryPoint
import java.time.Duration
import java.time.OffsetDateTime

/** Чистые функции расчёта изменений; покрыты юнит-тестами. */
object PortfolioMath {
    /** Изменение от первой (самой ранней) точки истории к текущей стоимости. */
    fun changeOf(points: List<HistoryPoint>, now: Double): Change? {
        val start = points.minByOrNull { it.timestamp }?.value ?: return null
        if (start <= 0) return null
        return Change(now - start, (now - start) / start * 100)
    }

    /** Изменение за 24ч по проценту от бэкенда: стоимость сутки назад = now / (1 + pct/100). */
    fun change24h(now: Double, pct: Double): Change {
        val divisor = (1 + pct / 100).takeIf { it != 0.0 } ?: 1.0
        return Change(now - now / divisor, pct)
    }

    /** Число дней для MAX: от самого раннего added_at (включительно), 365 если дат нет. */
    fun maxDays(assets: List<AssetWithPrice>, now: OffsetDateTime = OffsetDateTime.now()): Int {
        val earliest = assets.mapNotNull { a ->
            a.addedAt?.let { runCatching { OffsetDateTime.parse(it) }.getOrNull() }
        }.minOrNull() ?: return 365
        return Duration.between(earliest, now).toDays().toInt().coerceAtLeast(1) + 1
    }

    /** Серия в процентах от первой положительной точки. */
    fun toPercent(pts: List<HistoryPoint>): List<HistoryPoint> {
        val base = pts.firstOrNull { it.value > 0 }?.value ?: return emptyList()
        return pts.map { it.copy(value = (it.value - base) / base * 100) }
    }
}
