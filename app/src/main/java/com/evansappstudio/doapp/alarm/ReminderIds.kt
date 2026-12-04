package com.evansappstudio.doapp.alarm

/** Notification and PendingIntent request codes are ints. Room ids start at 1. */
object ReminderIds {
    /** Summary notification. Room ids start at 1, and [asInt] never returns 0. */
    const val SUMMARY_NOTIFICATION_ID = 0

    /** Snooze-all action. Does not collide with per-reminder snooze codes. */
    const val SNOOZE_ALL_REQUEST_CODE = 0x6000_0001

    /** "Allow on your phone" notice for an assistant's Loud or Alarm reminder. One at a time. */
    const val PERMISSION_NOTIFICATION_ID = 0x6000_0002

    fun asInt(id: Long): Int {
        val narrowed = (id and 0x7FFF_FFFFL).toInt()
        return if (narrowed == 0) 1 else narrowed
    }

    /**
     * Distinct from [asInt] and from the other two options of the same reminder.
     * The low 28 bits hold the reminder id; the option lives in the bits above that.
     */
    fun stopRequestCode(id: Long): Int = tagged(id, STOP_TAG)

    fun fullScreenRequestCode(id: Long): Int = tagged(id, FULL_SCREEN_TAG)

    fun snoozeRequestCode(id: Long, option: Int): Int {
        require(option in 0..2) { "option must be 0, 1 or 2" }
        val base = asInt(id) and 0x0FFF_FFFF
        return base or ((option + 1) shl 28)
    }

    private fun tagged(id: Long, tag: Int): Int {
        val base = asInt(id) and 0x0FFF_FFFF
        return base or (tag shl 28)
    }

    private const val STOP_TAG = 4
    private const val FULL_SCREEN_TAG = 5
}
