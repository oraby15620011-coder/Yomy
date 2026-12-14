package com.nazemyomak.app.wellbeing

import com.nazemyomak.app.wellbeing.UsageFold.ACTIVITY_PAUSED
import com.nazemyomak.app.wellbeing.UsageFold.ACTIVITY_RESUMED
import com.nazemyomak.app.wellbeing.UsageFold.ACTIVITY_STOPPED
import com.nazemyomak.app.wellbeing.UsageFold.Ev
import com.nazemyomak.app.wellbeing.UsageFold.SCREEN_NON_INTERACTIVE
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class UsageFoldTest {
    private fun run(stop: Long, vararg ev: Ev) = UsageFold.fold(ev.iterator(), stop) { it == "launcher" }

    @Test fun oneScreenTenMinutes() {
        val r = run(10_000_000, Ev(ACTIVITY_RESUMED, "a", "A", 0), Ev(ACTIVITY_PAUSED, "a", "A", 600_000), Ev(ACTIVITY_STOPPED, "a", "A", 600_500))
        assertEquals(600_000L, r["a"]!!.ms); assertEquals(1, r["a"]!!.opens)
    }

    /** A paused → B resumed → A stopped: the time in screen B must count, and it is still one open. */
    @Test fun movingBetweenScreensOfOneApp() {
        val r = run(10_000_000,
            Ev(ACTIVITY_RESUMED, "a", "A", 0), Ev(ACTIVITY_PAUSED, "a", "A", 1_000),
            Ev(ACTIVITY_RESUMED, "a", "B", 1_050), Ev(ACTIVITY_STOPPED, "a", "A", 1_500),
            Ev(ACTIVITY_PAUSED, "a", "B", 601_050), Ev(ACTIVITY_STOPPED, "a", "B", 601_400))
        assertEquals(601_000L, r["a"]!!.ms); assertEquals(1, r["a"]!!.opens)
    }

    @Test fun switchingApps() {
        val r = run(10_000_000,
            Ev(ACTIVITY_RESUMED, "a", "A", 0), Ev(ACTIVITY_PAUSED, "a", "A", 100),
            Ev(ACTIVITY_RESUMED, "b", "X", 110), Ev(ACTIVITY_PAUSED, "b", "X", 1_110),
            Ev(ACTIVITY_RESUMED, "a", "A", 5_000), Ev(ACTIVITY_PAUSED, "a", "A", 6_000))
        assertEquals(1_100L, r["a"]!!.ms); assertEquals(2, r["a"]!!.opens)
        assertEquals(1_000L, r["b"]!!.ms); assertEquals(1, r["b"]!!.opens)
    }

    @Test fun screenOffEndsTheVisit() {
        val r = run(10_000_000, Ev(ACTIVITY_RESUMED, "a", "A", 0), Ev(SCREEN_NON_INTERACTIVE, "android", null, 500),
            Ev(ACTIVITY_RESUMED, "a", "A", 1_000), Ev(ACTIVITY_PAUSED, "a", "A", 2_000))
        assertEquals(1_500L, r["a"]!!.ms); assertEquals(2, r["a"]!!.opens)
    }

    @Test fun stillInFrontAtTheEnd() {
        val r = run(5_000, Ev(ACTIVITY_RESUMED, "a", "A", 0))
        assertEquals(5_000L, r["a"]!!.ms)
    }

    @Test fun homeScreenIsNotCounted() {
        val r = run(5_000, Ev(ACTIVITY_RESUMED, "launcher", "L", 0), Ev(ACTIVITY_PAUSED, "launcher", "L", 4_000))
        assertFalse(r.containsKey("launcher"))
    }
}
