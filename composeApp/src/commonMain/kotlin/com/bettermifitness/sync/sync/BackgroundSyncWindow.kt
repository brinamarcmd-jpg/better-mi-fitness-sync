package com.bettermifitness.sync.sync

/**
 * Chooses how many days a background sync should look back.
 *
 * The normal hourly tick only needs the last day. But any gap since the last run in which
 * every metric succeeded (device asleep for days, no network, session had to be renewed,
 * Health Connect write failed for one metric) must be re-fetched, otherwise that data is
 * lost for good: the Mi cloud keeps it, the periodic job just never asked for it again.
 * Writes are idempotent (stable record ids), so a wider window is safe.
 */
object BackgroundSyncWindow {
    private const val DAY_SECONDS = 86_400L

    /** Gaps up to this age are covered by the regular 1-day window plus buffer. */
    private const val REGULAR_GAP_SECONDS = 30 * 3_600L

    const val REGULAR_DAYS = 1
    const val MAX_DAYS = 7

    /** Never fully synced from the background before: look back a few days once. */
    const val FIRST_RUN_DAYS = 3

    fun daysFor(lastFullSyncEpochSeconds: Long?, nowEpochSeconds: Long): Int {
        val last = lastFullSyncEpochSeconds ?: return FIRST_RUN_DAYS
        val age = nowEpochSeconds - last
        // Clock moved backwards: the stamp is meaningless, be generous rather than blind.
        if (age < 0) return FIRST_RUN_DAYS
        if (age <= REGULAR_GAP_SECONDS) return REGULAR_DAYS
        // One extra day of buffer so the day containing the last success is covered whole.
        val days = ((age + DAY_SECONDS - 1) / DAY_SECONDS).toInt() + 1
        return days.coerceIn(REGULAR_DAYS + 1, MAX_DAYS)
    }
}
