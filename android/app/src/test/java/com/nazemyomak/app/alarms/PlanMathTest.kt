package com.nazemyomak.app.alarms

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class PlanMathTest {
    private val cairo = ZoneId.of("Africa/Cairo")
    private val dubai = ZoneId.of("Asia/Dubai")
    private fun ms(s: String, z: ZoneId = cairo) = LocalDateTime.parse(s).atZone(z).toInstant().toEpochMilli()
    private fun wall(id: Int, day: String, min: Int) = PlanItem(id, 0L, day, min, "t$id", "b")

    @Test fun wallClockFollowsTimeZone() {
        val i = wall(1, "2026-12-20", 9 * 60)
        assertEquals(ms("2026-12-20T09:00"), PlanMath.triggerAt(i, cairo))
        assertEquals(ms("2026-12-20T09:00", dubai), PlanMath.triggerAt(i, dubai))
    }

    @Test fun midnightIsNextDay() {
        assertEquals(ms("2026-12-21T00:00"), PlanMath.triggerAt(wall(1, "2026-12-20", 1440), cairo))
    }

    @Test fun absoluteItemsKeepTheirInstant() {
        val at = ms("2026-12-20T10:25")
        assertEquals(at, PlanMath.triggerAt(PlanItem(9, at, null, 0, "f", ""), dubai))
    }

    @Test fun firesDueAndArmsNext() {
        val items = listOf(wall(1, "2026-12-20", 600), wall(2, "2026-12-20", 660), wall(3, "2026-12-20", 720))
        val s = PlanMath.step(items, ms("2026-12-20T10:00") + 200, cairo)
        assertEquals(listOf(1), s.post.map { it.id })
        assertEquals(listOf(2, 3), s.keep.map { it.id })
        assertEquals(ms("2026-12-20T11:00"), s.next)
    }

    @Test fun rebootAfterHoursOffShowsAtMostOneOldAlarm() {
        // phone off 06:00 → 12:03: six alarms missed, only the 12:00 one (3 minutes late) is shown
        val items = (6..13).map { h -> wall(h, "2026-12-20", h * 60) }
        val s = PlanMath.step(items, ms("2026-12-20T12:03"), cairo)
        assertEquals(listOf(12), s.post.map { it.id })
        assertEquals(listOf(13), s.keep.map { it.id })
    }

    @Test fun clockJumpForwardDropsSilently() {
        val items = listOf(wall(1, "2026-12-20", 600), wall(2, "2026-12-20", 900))
        val s = PlanMath.step(items, ms("2026-12-20T14:00"), cairo)
        assertTrue(s.post.isEmpty())
        assertEquals(listOf(2), s.keep.map { it.id })
    }

    @Test fun sameMinuteAlarmsAllShown() {
        val items = listOf(wall(1, "2026-12-20", 600), wall(2, "2026-12-20", 600))
        assertEquals(2, PlanMath.step(items, ms("2026-12-20T10:00"), cairo).post.size)
    }

    @Test fun duplicateIdsKeptOnce() {
        val items = listOf(wall(1, "2026-12-20", 700), wall(1, "2026-12-20", 700))
        assertEquals(1, PlanMath.step(items, ms("2026-12-20T10:00"), cairo).keep.size)
    }

    @Test fun lateAlarmSentAgainIsShownOnceOnly() {
        // inexact alarm fires 3 min late; the web app already re-sent the plan with the item still in it
        val i = wall(7, "2026-12-20", 600)
        val now = ms("2026-12-20T10:03")
        val first = PlanMath.step(listOf(i), now, cairo)
        assertEquals(listOf(7), first.post.map { it.id })
        val again = PlanMath.step(listOf(i), now + 20_000, cairo, first.postKeys.toSet())
        assertTrue(again.post.isEmpty())
    }

    @Test fun sameIdNextDayIsANewFiring() {
        val today = PlanMath.key(wall(1, "2026-12-20", 600), ms("2026-12-20T10:00"))
        val s = PlanMath.step(listOf(wall(1, "2026-12-21", 600)), ms("2026-12-21T10:00"), cairo, setOf(today))
        assertEquals(1, s.post.size)
    }

    @Test fun dueAlarmDroppedByTheAppIsStillShown() {
        // focus session ended 17 s ago; Android has not fired the inexact alarm; the app sends a plan without it
        val focus = PlanItem(2130001, ms("2026-12-20T10:00"), null, 0, "focus", "")
        val later = wall(5, "2026-12-20", 660)
        val now = ms("2026-12-20T10:00") + 17_000
        val carry = PlanMath.carryDue(listOf(focus, later), listOf(later), now, cairo)
        assertEquals(listOf(2130001), carry.map { it.id })
        assertEquals(listOf(2130001), PlanMath.step(listOf(later) + carry, now, cairo).post.map { it.id })
        // a future alarm the app removed (session stopped early) is not carried
        assertTrue(PlanMath.carryDue(listOf(later), emptyList(), now, cairo).isEmpty())
    }

    @Test fun emptyPlanArmsNothing() {
        assertNull(PlanMath.step(emptyList(), 0L, cairo).next)
    }

    @Test fun badDayFallsBackToAt() {
        assertEquals(42L, PlanMath.triggerAt(PlanItem(1, 42L, "2026-13-40", 0, "", ""), cairo))
    }
}
