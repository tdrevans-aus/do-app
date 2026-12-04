package com.evansappstudio.doapp.cloud

import com.evansappstudio.doapp.alarm.AlertLevel
import com.evansappstudio.doapp.alarm.schedulerFixture
import com.evansappstudio.doapp.capture.AgentFunctions
import com.evansappstudio.doapp.capture.PERTH
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * An assistant can't grant Android permissions. When a Loud or Alarm request needs something
 * the phone hasn't allowed, the reply carries needsOnPhone, and if nobody is there to approve
 * it (the "ask before ring-through" rule is off) the phone posts one "tap to allow" notice.
 */
class NeedsOnPhoneTest {
    private class Rig(askFirst: Boolean, private val missing: List<String>) {
        val fx = schedulerFixture().also { it.zone = PERTH }
        val notices = ArrayList<Pair<String, List<String>>>()
        val inbox = CloudInbox(
            agent = {
                AgentFunctions(
                    enabled = true,
                    commands = fx.commands,
                    active = { fx.dao.active() },
                    byId = { id -> fx.dao.getById(id) },
                    defaultNagMinutes = { 5 },
                    clock = { fx.clockMillis },
                    zone = { fx.zone },
                )
            },
            commands = fx.commands,
            byId = { id -> fx.dao.getById(id) },
            byUuid = { uuid -> fx.dao.getByUuid(uuid) },
            askBeforeRingThrough = { askFirst },
            missingOnPhone = { level -> if (level == AlertLevel.STANDARD) emptyList() else missing },
            onNeedsPermission = { row, needs -> notices += row.title to needs },
        )

        fun create(level: String): WireReminder {
            val request = InboxRequest(
                "rq_000000000000000000000001", AGENT_A, "Agent", InboxRequest.KIND_CREATE,
                InboxArgs.Create("bins tomorrow 7pm", null, null, level), fx.clockMillis, fx.clockMillis + 86_400_000L,
            )
            val result = runBlocking { inbox.apply(request) }
            return (result as RequestResult.Done).reminder
        }
    }

    @Test
    fun autoAllowedAlarmWithMissingPermissionsSaysSoAndNotifies() {
        val rig = Rig(askFirst = false, missing = listOf("full_screen", "dnd"))
        val wire = rig.create("alarm")
        assertEquals(listOf("full_screen", "dnd"), wire.needsOnPhone)
        assertEquals(1, rig.notices.size)
        assertEquals(listOf("full_screen", "dnd"), rig.notices.single().second)
    }

    @Test
    fun heldRequestReportsNeedsButWaitsForThePersonInstead() {
        val rig = Rig(askFirst = true, missing = listOf("dnd"))
        val wire = rig.create("loud")
        assertEquals("PENDING", wire.approval)
        assertEquals(listOf("dnd"), wire.needsOnPhone)
        assertTrue(rig.notices.isEmpty())
    }

    @Test
    fun nothingMissingOrNormalLevelSendsNothing() {
        val allowed = Rig(askFirst = false, missing = emptyList())
        assertTrue(allowed.create("alarm").needsOnPhone.isEmpty())
        assertTrue(allowed.notices.isEmpty())
        val normal = Rig(askFirst = false, missing = listOf("full_screen", "dnd"))
        assertTrue(normal.create("normal").needsOnPhone.isEmpty())
        assertTrue(normal.notices.isEmpty())
    }

    @Test
    fun jsonCarriesNeedsOnlyWhenSomethingIsMissing() {
        val base = WireReminder("u-1", "Bins", 1L, WireReminder.ACTIVE, "PROMINENT", "PROMINENT", "APPROVED", null, 1, 1L)
        val plain = CloudJson.reminder(base) as com.evansappstudio.doapp.backup.JsonValue.Obj
        assertFalse(plain.fields.containsKey("needsOnPhone"))
        val withNeeds = CloudJson.reminder(base.copy(needsOnPhone = listOf("dnd")))
        assertEquals(listOf("dnd"), CloudJson.wireReminder(withNeeds)!!.needsOnPhone)
    }
}
