package sap.desktop.ui.settings

private const val MS_PER_SECOND = 1_000L
private const val SECONDS_PER_MINUTE = 60L

/** A span as the settings page shows it: `15 s`, `2 min`, `1 min 30 s`. */
internal fun formatSpan(ms: Long): String {
    val total = ms.coerceAtLeast(0) / MS_PER_SECOND
    val minutes = total / SECONDS_PER_MINUTE
    val seconds = total % SECONDS_PER_MINUTE
    return when {
        minutes == 0L -> "$seconds s"
        seconds == 0L -> "$minutes min"
        else -> "$minutes min $seconds s"
    }
}

/** How far playback steps back on resume; 0 means the feature is off. */
internal fun rewindLabel(ms: Long): String = if (ms <= 0) "Off" else formatSpan(ms)

/** How long a pause has to last before it rewinds; 0 means every pause does. */
internal fun thresholdLabel(ms: Long): String = if (ms <= 0) "Any pause" else formatSpan(ms)

/** The volume boost: `Off`, `+3 dB`, `+3.5 dB`. */
internal fun boostLabel(db: Float): String =
    when {
        db <= 0f -> "Off"
        db % 1f == 0f -> "+${db.toInt()} dB"
        else -> "+$db dB"
    }
