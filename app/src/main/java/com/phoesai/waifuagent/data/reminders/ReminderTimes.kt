package com.phoesai.waifuagent.data.reminders

import com.phoesai.waifuagent.domain.burmeseDigitsToAscii
import java.time.DateTimeException
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

/** Reminders are stored as ISO-8601 UTC and shown or typed in the user's time zone. */
object ReminderTimes {
    private const val DEFAULT_ZONE = "Asia/Yangon"
    private val DisplayFormat = DateTimeFormatter.ofPattern("EEE d MMM yyyy, HH:mm", Locale.ENGLISH)
    private val DefaultTime = LocalTime.of(9, 0)
    private val ClockInput = Regex("([0-9]{1,2}):([0-9]{2})")

    sealed interface Input {
        data class Valid(val instant: Instant) : Input
        data class Invalid(val message: String) : Input
    }

    fun zoneOf(timezone: String): ZoneId =
        try {
            ZoneId.of(timezone)
        } catch (e: DateTimeException) {
            ZoneId.of(DEFAULT_ZONE)
        }

    /** Whole seconds only, so the stored strings also sort correctly in SQL. */
    fun toUtcIso(instant: Instant): String = instant.truncatedTo(ChronoUnit.SECONDS).toString()

    fun parseIso(iso: String): Instant? =
        try {
            OffsetDateTime.parse(iso.trim()).toInstant()
        } catch (e: DateTimeException) {
            null
        }

    fun format(instant: Instant, zone: ZoneId): String = DisplayFormat.format(instant.atZone(zone))

    fun tomorrowMorning(now: Instant, zone: ZoneId): Instant =
        now.atZone(zone).toLocalDate().plusDays(1).atTime(DefaultTime).atZone(zone).toInstant()

    /** "HH:mm", with ASCII or Burmese digits. */
    fun parseClock(raw: String): LocalTime? {
        val match = ClockInput.matchEntire(burmeseDigitsToAscii(raw.trim())) ?: return null
        val (hour, minute) = match.destructured
        return if (hour.toInt() in 0..23 && minute.toInt() in 0..59) LocalTime.of(hour.toInt(), minute.toInt()) else null
    }

    /** A time alone means its next occurrence; a date alone means 09:00 on that day. */
    fun resolveInput(dateText: String, timeText: String, now: Instant, zone: ZoneId): Input {
        val dateRaw = burmeseDigitsToAscii(dateText.trim())
        val timeRaw = timeText.trim()
        if (dateRaw.isEmpty() && timeRaw.isEmpty()) return Input.Invalid("Pick a quick time or type a time.")
        val time = if (timeRaw.isEmpty()) DefaultTime else parseClock(timeRaw) ?: return Input.Invalid("Use 24-hour time like 18:30.")
        val instant = if (dateRaw.isEmpty()) {
            val today = now.atZone(zone).toLocalDate().atTime(time).atZone(zone).toInstant()
            if (today.isAfter(now)) today else now.atZone(zone).toLocalDate().plusDays(1).atTime(time).atZone(zone).toInstant()
        } else {
            val date = try {
                LocalDate.parse(dateRaw)
            } catch (e: DateTimeException) {
                return Input.Invalid("Use a date like 2026-12-31.")
            }
            date.atTime(time).atZone(zone).toInstant()
        }
        return if (instant.isAfter(now)) Input.Valid(instant) else Input.Invalid("That time has already passed.")
    }
}
