package com.waterok.app

import java.util.Calendar

object SleepWindow {

    /** True if [now] sits inside the window [startMin, endMin) (minutes-of-day, wrap-around supported). */
    fun isInside(now: Long, startMin: Int, endMin: Int): Boolean {
        if (startMin == endMin) return false
        val cal = Calendar.getInstance().apply { timeInMillis = now }
        val nowMin = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        return if (startMin < endMin) {
            nowMin in startMin until endMin
        } else {
            nowMin >= startMin || nowMin < endMin
        }
    }

    /** Absolute timestamp of the next occurrence of [endMin] strictly after [after]. */
    fun nextWakeAfter(after: Long, endMin: Int): Long {
        val cal = Calendar.getInstance().apply {
            timeInMillis = after
            set(Calendar.HOUR_OF_DAY, endMin / 60)
            set(Calendar.MINUTE, endMin % 60)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        if (cal.timeInMillis <= after) cal.add(Calendar.DAY_OF_MONTH, 1)
        return cal.timeInMillis
    }
}
