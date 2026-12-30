package com.vinijnq.diari.diary

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/** Decides which day is open. A day runs until [TURN], so 1 am still belongs to the day before. */
object DiaryClock {
    val TURN: LocalTime = LocalTime.of(4, 0)

    /** A sentence that is being written at the turn is not cut: the day waits this long after the last key. */
    val GRACE: Duration = Duration.ofMinutes(15)

    /** Coming back after this long starts a new moment of the day, shown only as more space. */
    val PAUSE: Duration = Duration.ofHours(1)

    fun dayOf(now: Instant, zone: ZoneId): LocalDate =
        now.atZone(zone).toLocalDateTime().minusSeconds(TURN.toSecondOfDay().toLong()).toLocalDate()

    /** [last] is the day that was open before, and [lastEdit] when it was last written on. */
    fun openDay(now: Instant, zone: ZoneId, last: LocalDate?, lastEdit: Instant?): LocalDate {
        val natural = dayOf(now, zone)
        val stillWriting = last != null && last == natural.minusDays(1) && lastEdit != null &&
            !lastEdit.isAfter(now) && Duration.between(lastEdit, now) < GRACE
        return if (stillWriting) last else natural
    }

    fun isPause(lastEdit: Instant?, now: Instant): Boolean =
        lastEdit != null && Duration.between(lastEdit, now) >= PAUSE
}
