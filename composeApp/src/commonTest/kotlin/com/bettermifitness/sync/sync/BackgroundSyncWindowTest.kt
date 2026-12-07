package com.bettermifitness.sync.sync

import kotlin.test.Test
import kotlin.test.assertEquals

class BackgroundSyncWindowTest {
    private val now = 1_800_000_000L
    private val hour = 3_600L
    private val day = 86_400L

    @Test
    fun neverSynced_usesFirstRunWindow() {
        assertEquals(BackgroundSyncWindow.FIRST_RUN_DAYS, BackgroundSyncWindow.daysFor(null, now))
    }

    @Test
    fun recentFullSync_usesOneDay() {
        assertEquals(1, BackgroundSyncWindow.daysFor(now - hour, now))
        assertEquals(1, BackgroundSyncWindow.daysFor(now - 30 * hour, now))
    }

    @Test
    fun missedDay_widensWindow() {
        assertEquals(3, BackgroundSyncWindow.daysFor(now - 31 * hour, now))
        assertEquals(3, BackgroundSyncWindow.daysFor(now - 2 * day, now))
        assertEquals(4, BackgroundSyncWindow.daysFor(now - 3 * day + hour, now))
    }

    @Test
    fun longOutage_isCapped() {
        assertEquals(BackgroundSyncWindow.MAX_DAYS, BackgroundSyncWindow.daysFor(now - 60 * day, now))
    }

    @Test
    fun futureStamp_isTreatedAsUnknown() {
        assertEquals(BackgroundSyncWindow.FIRST_RUN_DAYS, BackgroundSyncWindow.daysFor(now + day, now))
    }
}
