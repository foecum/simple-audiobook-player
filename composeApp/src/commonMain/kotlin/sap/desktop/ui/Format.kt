package sap.desktop.ui

private const val MS_PER_SECOND = 1_000L
private const val SECONDS_PER_MINUTE = 60L
private const val SECONDS_PER_HOUR = 3_600L

/** Formats [ms] as `m:ss`, or `h:mm:ss` from one hour up. */
internal fun formatTime(ms: Long): String {
    val total = ms.coerceAtLeast(0) / MS_PER_SECOND
    val hours = total / SECONDS_PER_HOUR
    val minutes = total % SECONDS_PER_HOUR / SECONDS_PER_MINUTE
    val seconds = total % SECONDS_PER_MINUTE
    val mm = if (hours > 0) minutes.toString().padStart(2, '0') else minutes.toString()
    val ss = seconds.toString().padStart(2, '0')
    return if (hours > 0) "$hours:$mm:$ss" else "$mm:$ss"
}

/** A speed as shown to the user: `1×`, `1.25×`, `0.75×`. Speeds move in steps of 0.05. */
internal fun formatSpeed(speed: Float): String = speed.toString().removeSuffix(".0") + "×"
