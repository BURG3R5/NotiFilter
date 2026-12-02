package co.adityarajput.notifilter.utils

import android.content.Context
import android.os.Bundle
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import co.adityarajput.notifilter.R
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

fun epochToReadableDelta(context: Context, epoch: Long): String {
    val now = System.currentTimeMillis()
    val delta = now - epoch

    val seconds = delta / 1000
    val minutes = seconds / 60
    val hours = minutes / 60
    val days = hours / 24

    return when {
        days > 1000 -> context.getString(R.string.thousand_plus_days_ago)

        days > 0 -> context.getString(
            R.string._ago,
            context.resources.getQuantityString(R.plurals.day, days.toInt(), days),
        )

        hours > 0 -> context.getString(
            R.string._ago,
            context.resources.getQuantityString(R.plurals.hour_short, hours.toInt(), hours),
        )

        minutes > 0 -> context.getString(
            R.string._ago,
            context.resources.getQuantityString(R.plurals.minute_short, minutes.toInt(), minutes),
        )

        seconds > 0 -> context.getString(
            R.string._ago,
            context.resources.getQuantityString(R.plurals.second_short, seconds.toInt(), seconds),
        )

        else -> context.getString(R.string.just_now)
    }
}

fun Long.toReadableDateTime(): String {
    return Instant.ofEpochMilli(this).atZone(ZoneId.systemDefault()).format(
        DateTimeFormatter.ofLocalizedDateTime(FormatStyle.SHORT),
    )
}

fun Long.toReadableTime(): String {
    return Instant.ofEpochMilli(this).atZone(ZoneId.systemDefault()).toLocalDateTime().format(
        if (System.currentTimeMillis() - this > 24 * 60 * 60 * 1000)
            DateTimeFormatter.ofLocalizedDate(FormatStyle.SHORT)
        else
            DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT),
    )
}

fun String.getFirst(length: Int): String =
    if (this.length <= length) this else this.take(length - 3) + "..."

fun Int.toHourMinuteString() =
    "${(this / 60).toString().padStart(2, '0')}:${(this % 60).toString().padStart(2, '0')}"

@Composable
fun Boolean.getToggleString(): String =
    stringResource(if (this) R.string.disable else R.string.enable)

val Bundle.printable: String
    get() = try {
        formatBundleMap(
            keySet().associateWith { key ->
                try {
                    when {
                        getBoolean(key) -> getBoolean(key) // INFO: `false` values will fall back to `Object`
                        getInt(key, Int.MIN_VALUE) != Int.MIN_VALUE -> getInt(key)
                        getFloat(key, Float.MIN_VALUE) != Float.MIN_VALUE -> getFloat(key)
                        getLong(key, Long.MIN_VALUE) != Long.MIN_VALUE -> getLong(key)
                        getString(key) != null -> getString(key)
                        getCharSequence(key) != null -> getCharSequence(key)
                        else -> "Object"
                    }
                } catch (_: Throwable) {
                    "Object"
                }
            },
        )
    } catch (_: Throwable) {
        "Bundle[Object]"
    }

fun formatBundleMap(map: Map<String, Any?>): String {
    return "Bundle(${
        map.entries.joinToString(", ") { (k, v) ->
            val valueString = try {
                when (v) {
                    null -> "null"
                    is String, is CharSequence, is Number, is Boolean -> v.toString()
                    else -> "Object"
                }
            } catch (_: Throwable) {
                "Object"
            }
            "$k=$valueString"
        }
    })"
}
