package com.evansappstudio.doapp.ui

import com.evansappstudio.doapp.alarm.AlertLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Alarm (PROMINENT) asks for full-screen, then Do Not Disturb, each once. */
class PermissionChainTest {
    @Test
    fun alarmAsksFullScreenThenDnd() {
        val none: (AlertGrant) -> Boolean = { false }
        assertEquals(AlertGrant.FULL_SCREEN, nextGrant(AlertLevel.PROMINENT, emptySet(), none))
        assertEquals(AlertGrant.DND, nextGrant(AlertLevel.PROMINENT, setOf(AlertGrant.FULL_SCREEN), none))
        assertNull(nextGrant(AlertLevel.PROMINENT, setOf(AlertGrant.FULL_SCREEN, AlertGrant.DND), none))
    }

    @Test
    fun grantedPermissionsAreSkipped() {
        val fullScreenOnly: (AlertGrant) -> Boolean = { it == AlertGrant.FULL_SCREEN }
        assertEquals(AlertGrant.DND, nextGrant(AlertLevel.PROMINENT, emptySet(), fullScreenOnly))
        assertNull(nextGrant(AlertLevel.PROMINENT, emptySet()) { true })
    }

    @Test
    fun loudOnlyNeedsDndAndNormalNeedsNothing() {
        assertEquals(AlertGrant.DND, nextGrant(AlertLevel.CRITICAL, emptySet()) { false })
        assertNull(nextGrant(AlertLevel.STANDARD, emptySet()) { false })
    }
}
