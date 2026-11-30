package sap.desktop.playback

import kotlin.math.pow
import kotlin.math.roundToInt

/** The loudest boost offered: VLC amplifies up to 200%, which is +6 dB. */
public const val MAX_BOOST_DB: Float = 6f

/** The slowest and fastest playback speeds. */
public const val MIN_SPEED: Float = 0.5f
public const val MAX_SPEED: Float = 3.0f

private const val NORMAL_VOLUME = 100
private const val MAX_VOLUME = 200
private const val DB_PER_DECADE = 20f
private const val TEN = 10f

/** The engine volume (100 being normal) for a boost of [db] decibels, 0 up to [MAX_BOOST_DB]. */
public fun volumeForBoost(db: Float): Int =
    (
        NORMAL_VOLUME *
            TEN.pow(
                db.coerceIn(0f, MAX_BOOST_DB) / DB_PER_DECADE,
            )
    ).roundToInt().coerceAtMost(MAX_VOLUME)
