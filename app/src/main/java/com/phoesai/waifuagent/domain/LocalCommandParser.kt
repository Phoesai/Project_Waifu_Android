package com.phoesai.waifuagent.domain

import java.text.Normalizer
import kotlin.math.roundToLong

sealed interface ParsedLocalCommand {
    data class SetAlarm(val hour24: Int, val minute: Int, val label: String?) : ParsedLocalCommand
    data class SetTimer(val seconds: Int, val label: String?) : ParsedLocalCommand
    data class CreateReminder(val title: String, val delaySeconds: Long) : ParsedLocalCommand
}

/** Burmese digits ၀-၉ to 0-9; everything else is unchanged. */
fun burmeseDigitsToAscii(text: String): String =
    buildString(text.length) { text.forEach { append(if (it in '၀'..'၉') '0' + (it - '၀') else it) } }

/** "1 h 30 min", "45 s". */
fun formatDuration(totalSeconds: Long): String {
    val parts = listOf(totalSeconds / 3600 to "h", totalSeconds % 3600 / 60 to "min", totalSeconds % 60 to "s")
    return parts.filter { it.first > 0 }.joinToString(" ") { (n, unit) -> "$n $unit" }.ifEmpty { "0 s" }
}

/**
 * Deterministic parser for quick timer, alarm and reminder commands in English and Burmese
 * (standard Unicode). No LLM call.
 *
 * Every pattern must match the whole message. Anything unclear (questions, dates, repeats, "cancel",
 * a missing unit) returns null and goes to normal AI chat.
 */
object LocalCommandParser {
    private const val MAX_INPUT = 200
    private const val MAX_TIMER_SECONDS = 24 * 3600L
    private const val MAX_REMINDER_SECONDS = 366 * 24 * 3600L
    private const val MAX_LABEL_WORDS = 5

    // --- Building blocks (groups are non-capturing unless a pattern adds them) ---
    private const val NUM = "[0-9]{1,4}(?:\\.[0-9]{1,2})?"
    private const val HOUR_UNIT = "(?:hours?|hrs?|h)(?![a-z])|နာရီ"
    private const val MINUTE_UNIT = "(?:minutes?|mins?|m)(?![a-z])|မိနစ်"
    private const val SECOND_UNIT = "(?:seconds?|secs?|s)(?![a-z])|စက္ကန့်"
    private const val PART = "$NUM\\s*-?\\s*(?:$HOUR_UNIT|$MINUTE_UNIT|$SECOND_UNIT)(?:ခွဲ)?"
    private const val DURATION =
        "half an hour|an? (?:hour|minute)(?![a-z])|$PART(?:\\s*(?:,|and(?![a-z]))?\\s*$PART)*"

    private const val CLOCK = "([0-9]{1,2})(?:[:.]([0-9]{2}))?\\s*(am|pm|a\\.m\\.?|p\\.m\\.?)?(?![a-z0-9:.])"
    private const val DAY_PART = "မနက်ပိုင်း|မနက်|နံနက်|နေ့လယ်|နေ့လည်|ညနေ|ည"
    private const val BURMESE_CLOCK = "(?:($DAY_PART)\\s*)?([0-9]{1,2})\\s*နာရီ\\s*(?:(ခွဲ)|([0-9]{1,2})\\s*မိနစ်)?"
    private const val AT_PARTICLE = "\\s*(?:မှာ|တွင်|ကို)?\\s*"

    private const val START = "(?:(?:set|start|create|make|add)\\s+)?(?:(?:an?|the|my)\\s+)?"
    private const val TIMER = "(?:timer|တိုင်မာ)"
    private const val ALARM = "(?:alarm|အလမ်း|နှိုးစက်)"
    private const val TAIL = "(?:\\s+(.+))?"

    private val durationPart = rx("($NUM)\\s*-?\\s*(?:($HOUR_UNIT)|($MINUTE_UNIT)|($SECOND_UNIT))(ခွဲ)?")

    private val timerThenDuration = rx("$START$TIMER\\s*(?:for|of|:)?\\s*($DURATION)$TAIL")
    private val durationThenTimer = rx("$START($DURATION)$AT_PARTICLE$TIMER$TAIL")
    private val alarmThenClock = rx("$START$ALARM\\s*(?:for|at|:)?\\s*$CLOCK$TAIL")
    private val clockThenAlarm = rx("$START$CLOCK$AT_PARTICLE$ALARM$TAIL")
    private val alarmThenBurmeseClock = rx("$ALARM\\s*$BURMESE_CLOCK$AT_PARTICLE")
    private val burmeseClockThenAlarm = rx("$BURMESE_CLOCK$AT_PARTICLE$ALARM\\s*(?:ကို)?")

    private const val REMIND = "(?:remind me|(?:set|create|add) (?:a )?reminder)"
    private val remindInDuration = rx("$REMIND\\s+(?:in|after)\\s+($DURATION)\\s*[,:]?\\s+(?:(?:to|that|about)\\s+)?(.+)")
    private val remindTitleFirst = rx("remind me\\s+(?:to|about)\\s+(.+?)\\s+(?:in|after)\\s+($DURATION)")
    private val burmeseReminder = rx(
        "(?:နောက်\\s*)?($DURATION)\\s*" +
            "(နေရင်|နေတော့|ကြာရင်|ကြာတော့|ကြာပြီးရင်|အကြာမှာ|အကြာ|ပြီးရင်)\\s*(?:ငါ့ကို\\s*|ကျွန်တော့်ကို\\s*|ကျွန်မကို\\s*)?" +
            "(.+?)\\s*(?:သတိပေး|remind(?:\\s*လုပ်)?)(?:ပေး)?(?:ပါဦး|ပါ|ဦး)?",
    )

    private val politePrefix = rx("^please[,\\s]+")
    private val politeSuffix = rx("[,\\s]+please$")
    private val burmeseSetVerb = rx("\\s*(?:လုပ်|သတ်မှတ်|စ)?(?:ထားပေး|ထား|ပေး)(?:ပါဦး|ပါ|ဦး)?$")
    private val invisibleChars = Regex("[\\u200B-\\u200D\\u2060\\uFEFF]")
    private val spaces = Regex("[\\s\\u00A0]+")
    private val labelIntro = rx("^(?:for|to|called|named|labell?ed|label)\\s+|^[:\\-–]\\s*")

    /** Words that mean the tail is not a label but changes, cancels or questions the command. */
    private val unclearTail = rx(
        "(?:^|[^a-z])(?:today|tonight|tomorrow|morning|afternoon|evening|night|noon|midnight|" +
            "mon|tue|wed|thu|fri|sat|sun|(?:mon|tues|wednes|thurs|fri|satur|sun)days?|weekdays?|weekends?|" +
            "daily|every|everyday|each|repeat|next|or|vs|if|then|cancel|delete|remove|stop|off|disable|snooze|" +
            "not|never|didn't|don't|doesn't|isn't|wasn't|won't|can't|error|bug|code|why|how|what|when|" +
            "is|was|ago|before|until|till|am|pm)(?![a-z])",
    )
    private val clockLike = Regex("[0-9]{1,2}:[0-9]{2}")
    private val repeatingTitle = rx("(?:^|[^a-z])(?:everyday|(?:every|each)\\s+(?:[0-9]|day|hour|minute|morning|night|week|month))")

    fun parse(input: String): ParsedLocalCommand? {
        if (input.length > MAX_INPUT || input.trim().contains('\n') || input.contains('?')) return null
        val text = normalize(input)
        if (text.isEmpty()) return null
        return parseReminder(text) ?: run {
            val command = text.replace(burmeseSetVerb, "").trim()
            parseTimer(command) ?: parseAlarm(command)
        }
    }

    private fun normalize(input: String): String =
        nfc(burmeseDigitsToAscii(input))
            .replace(invisibleChars, "")
            .replace(spaces, " ")
            .trim()
            .trimEnd('.', '!', '။', '၊', ',', ' ')
            .replace(politePrefix, "")
            .replace(politeSuffix, "")
            .trim()

    private fun parseReminder(text: String): ParsedLocalCommand? {
        remindInDuration.matchEntire(text)?.let { return reminder(it.groupValues[2], it.groupValues[1]) }
        remindTitleFirst.matchEntire(text)?.let { return reminder(it.groupValues[1], it.groupValues[2]) }
        burmeseReminder.matchEntire(text)?.let {
            val (duration, connective, title) = it.destructured
            // "၃ နာရီ ပြီးရင်" can mean "in 3 hours" or "after 3 o'clock".
            if (connective == nfc("ပြီးရင်") && duration.contains(nfc("နာရီ"))) return null
            return reminder(title, duration)
        }
        return null
    }

    private fun reminder(rawTitle: String, duration: String): ParsedLocalCommand? {
        val title = rawTitle.trim().trim('"', '\'', '“', '”').trim()
        val seconds = durationSeconds(duration) ?: return null
        if (title.none { it.isLetterOrDigit() } || repeatingTitle.containsMatchIn(title)) return null
        if (seconds !in 1..MAX_REMINDER_SECONDS) return null
        return ParsedLocalCommand.CreateReminder(title, seconds)
    }

    private fun parseTimer(text: String): ParsedLocalCommand? {
        val match = timerThenDuration.matchEntire(text) ?: durationThenTimer.matchEntire(text) ?: return null
        val seconds = durationSeconds(match.groupValues[1])?.takeIf { it in 1..MAX_TIMER_SECONDS } ?: return null
        val label = readLabel(match.groupValues[2]) ?: return null
        return ParsedLocalCommand.SetTimer(seconds.toInt(), label.ifEmpty { null })
    }

    private fun parseAlarm(text: String): ParsedLocalCommand? {
        val latin = alarmThenClock.matchEntire(text) ?: clockThenAlarm.matchEntire(text)
        // "alarm 7" alone has no clear time; "alarm ၇ နာရီ" is handled by the Burmese patterns below.
        if (latin != null && (latin.groupValues[2].isNotEmpty() || latin.groupValues[3].isNotEmpty())) {
            val (hour, minute, meridiem, tail) = latin.destructured
            val label = readLabel(tail) ?: return null
            return alarm(to24Hour(hour.toInt(), meridiem), minute.ifEmpty { "0" }.toInt(), label)
        }
        val burmese = alarmThenBurmeseClock.matchEntire(text) ?: burmeseClockThenAlarm.matchEntire(text) ?: return null
        val (dayPart, hour, half, minute) = burmese.destructured
        val minuteValue = if (half.isNotEmpty()) 30 else minute.ifEmpty { "0" }.toInt()
        return alarm(burmeseTo24Hour(hour.toInt(), dayPart), minuteValue, label = "")
    }

    private fun alarm(hour24: Int?, minute: Int, label: String): ParsedLocalCommand? {
        if (hour24 == null || hour24 !in 0..23 || minute !in 0..59) return null
        return ParsedLocalCommand.SetAlarm(hour24, minute, label.ifEmpty { null })
    }

    private fun to24Hour(hour: Int, meridiem: String): Int? = when {
        meridiem.isEmpty() -> hour
        hour !in 1..12 -> null
        meridiem.startsWith("p", ignoreCase = true) -> hour % 12 + 12
        else -> hour % 12
    }

    private fun burmeseTo24Hour(hour: Int, dayPart: String): Int? = when {
        dayPart.isEmpty() -> hour
        hour !in 1..12 -> null
        dayPart.startsWith(nfc("မနက်")) || dayPart == nfc("နံနက်") -> hour % 12
        dayPart == nfc("ညနေ") -> if (hour in 1..11) hour + 12 else null
        dayPart == nfc("ည") -> when (hour) { // 7 pm to 4 am
            in 6..11 -> hour + 12
            12 -> 0
            in 1..4 -> hour
            else -> null
        }
        else -> when (hour) { // around noon
            11, 12 -> hour
            in 1..3 -> hour + 12
            else -> null
        }
    }

    /** "" when there is no label, null when the tail makes the whole command unclear. */
    private fun readLabel(tail: String): String? {
        val label = tail.trim().replace(labelIntro, "").trim().trim('"', '\'', '“', '”').trim()
        if (label.isEmpty()) return ""
        // A Burmese tail can negate or cancel ("ဖျက်ပေး", "မထားနဲ့"), so only plain labels pass.
        if (label.any { it in '\u1000'..'\u109F' } || label.none { it.isLetterOrDigit() }) return null
        if (label.split(' ').size > MAX_LABEL_WORDS) return null
        if (unclearTail.containsMatchIn(label) || durationPart.containsMatchIn(label)) return null
        if (clockLike.containsMatchIn(label)) return null
        return label
    }

    /** Null when a unit repeats or units are out of order, as in "5 min 10 min". */
    private fun durationSeconds(raw: String): Long? {
        if (raw.equals("half an hour", ignoreCase = true)) return 1_800
        if (raw.startsWith("a", ignoreCase = true)) return if (raw.endsWith("hour", ignoreCase = true)) 3_600 else 60
        var total = 0.0
        var lastUnit = Int.MAX_VALUE
        for (match in durationPart.findAll(raw)) {
            val (number, hours, minutes, _, half) = match.destructured
            val unit = if (hours.isNotEmpty()) 3_600 else if (minutes.isNotEmpty()) 60 else 1
            if (unit >= lastUnit) return null
            lastUnit = unit
            total += (number.toDouble() + if (half.isNotEmpty()) 0.5 else 0.0) * unit
        }
        return total.roundToLong()
    }

    private fun nfc(text: String): String = Normalizer.normalize(text, Normalizer.Form.NFC)

    /** Myanmar marks can be typed in more than one order; patterns and input are both NFC. */
    private fun rx(pattern: String) = Regex(nfc(pattern), RegexOption.IGNORE_CASE)
}
