package com.dynastygym.app.util

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

object DateUtils {
    private val dateFormatter = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault())
    private val dateTimeFormatter = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault())
    private val dateKeyFormatter = SimpleDateFormat("yyyy-MM-dd", Locale.US)

    fun startOfDayMillis(timeMillis: Long = System.currentTimeMillis()): Long {
        val cal = Calendar.getInstance().apply {
            this.timeInMillis = timeMillis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis
    }

    fun endOfDayMillis(timeMillis: Long = System.currentTimeMillis()): Long {
        val cal = Calendar.getInstance().apply {
            this.timeInMillis = timeMillis
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 59)
            set(Calendar.SECOND, 59)
            set(Calendar.MILLISECOND, 999)
        }
        return cal.timeInMillis
    }

    fun addDaysMillis(baseMillis: Long, days: Int): Long {
        val cal = Calendar.getInstance().apply {
            this.timeInMillis = baseMillis
            add(Calendar.DAY_OF_YEAR, days)
        }
        return cal.timeInMillis
    }

    fun daysBetweenToday(targetMillis: Long): Int {
        val todayStart = startOfDayMillis(System.currentTimeMillis())
        val targetStart = startOfDayMillis(targetMillis)
        val diff = targetStart - todayStart
        return TimeUnit.MILLISECONDS.toDays(diff).toInt()
    }

    fun formatDate(millis: Long): String {
        if (millis <= 0L) return "Sin fecha"
        return dateFormatter.format(Date(millis))
    }

    fun formatDateTime(millis: Long): String {
        if (millis <= 0L) return "Sin fecha"
        return dateTimeFormatter.format(Date(millis))
    }

    fun todayDateKey(): String {
        return dateKeyFormatter.format(Date())
    }

    fun dateKeyFromMillis(millis: Long): String {
        return dateKeyFormatter.format(Date(millis))
    }
}
