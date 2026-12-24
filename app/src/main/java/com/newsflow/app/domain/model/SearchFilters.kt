package com.newsflow.app.domain.model

import java.time.*

enum class DatePreset { ANY, TODAY, WEEK, MONTH, CUSTOM }
enum class SortOrder { NEWEST, OLDEST, PUBLISHER }

data class SearchFilters(
    val categories: Set<Category> = emptySet(),
    val language: String = "",
    val publishers: Set<String> = emptySet(),
    val date: DatePreset = DatePreset.ANY,
    val from: LocalDate? = null,
    val to: LocalDate? = null,
    val sort: SortOrder = SortOrder.NEWEST,
) {
    /** Start (inclusive) and end (exclusive) in epoch milliseconds, by the device's calendar. */
    fun bounds(today: LocalDate = LocalDate.now(), zone: ZoneId = ZoneId.systemDefault()): Pair<Long, Long> {
        fun start(d: LocalDate) = d.atStartOfDay(zone).toInstant().toEpochMilli()
        return when (date) {
            DatePreset.ANY -> 0L to Long.MAX_VALUE
            DatePreset.TODAY -> start(today) to start(today.plusDays(1))
            DatePreset.WEEK -> start(today.minusDays(6)) to start(today.plusDays(1))
            DatePreset.MONTH -> start(today.minusDays(29)) to start(today.plusDays(1))
            DatePreset.CUSTOM -> (from?.let(::start) ?: 0L) to (to?.let { start(it.plusDays(1)) } ?: Long.MAX_VALUE)
        }
    }
}
