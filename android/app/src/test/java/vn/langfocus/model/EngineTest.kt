package vn.langfocus.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

class EngineTest {
    // 2026-11-30 is a Monday.
    private fun at(dayOffset: Long, h: Int, m: Int) = LocalDateTime.of(2026, 11, 30, h, m).plusDays(dayOffset)

    private fun sched(days: List<Int>, start: String, end: String, strict: Boolean = true) =
        Schedule("", true, strict, listOf("Video"), days, start, end)

    @Test fun daytimeSchedule() {
        val s = sched(listOf(0, 1, 2, 3, 4), "08:00", "17:00")
        assertTrue(Engine.scheduleActive(s, at(0, 9, 0)))
        assertFalse(Engine.scheduleActive(s, at(0, 17, 0)))
        assertFalse(Engine.scheduleActive(s, at(5, 9, 0))) // Saturday
    }

    @Test fun overnightSchedule() {
        val s = sched(listOf(6), "22:00", "06:00") // Sunday night
        assertTrue(Engine.scheduleActive(s, at(6, 23, 0)))
        assertTrue(Engine.scheduleActive(s, at(7, 5, 59))) // Monday early morning
        assertFalse(Engine.scheduleActive(s, at(7, 6, 0)))
        assertFalse(Engine.scheduleActive(s, at(0, 23, 0)))
    }

    @Test fun disabledScheduleNeverActive() {
        assertFalse(Engine.scheduleActive(sched((0..6).toList(), "00:00", "00:00").copy(enabled = false), at(0, 12, 0)))
    }

    @Test fun onlyRunningStrictScheduleIsFrozen() {
        val running = sched((0..6).toList(), "00:00", "00:00") // strict, always on
        val idle = running.copy(enabled = false)
        val normalRunning = running.copy(strict = false)
        val c = Config.DEFAULT.copy(schedules = listOf(running, idle, normalRunning))
        val edit = sched(listOf(0), "09:00", "10:00")
        assertThrows(LangError::class.java) { Engine.updateSchedule(c, 0, edit) }
        assertThrows(LangError::class.java) { Engine.setScheduleEnabled(c, 0, false) }
        assertThrows(LangError::class.java) { Engine.removeSchedule(c, 0) }
        Engine.updateSchedule(c, 1, edit)
        Engine.setScheduleEnabled(c, 2, false)
        assertEquals(2, Engine.removeSchedule(c, 1).schedules.size)
        // The running strict schedule locks the block list.
        assertThrows(LangError::class.java) { Engine.removePackage(c, "Video", "com.google.android.youtube") }
    }

    @Test fun strictSessionCannotStop() {
        val hard = Engine.startSession(Config.DEFAULT, listOf("Video"), 10, true)
        assertThrows(LangError::class.java) { Engine.stopSession(hard) }
        assertTrue(Engine.isLocked(hard))
        val soft = Engine.startSession(Config.DEFAULT, listOf("Video"), 10, false)
        assertEquals(null, Engine.stopSession(soft).session)
    }

    @Test fun activeRulesCollectPackages() {
        val c = Engine.startSession(Config.DEFAULT, listOf("Video"), 10, false)
        val r = Engine.activeRules(c)
        assertTrue("com.google.android.youtube" in r.packages)
        assertFalse("com.facebook.katana" in r.packages)
        assertEquals(listOf("Phiên tập trung"), r.reasons)
    }

    @Test fun jsonRoundTrip() {
        val c = Engine.startSession(Config.DEFAULT, listOf("Video"), 10, true)
        assertEquals(c, configFromJson(c.toJson()))
    }

    @Test fun normalizesDomains() {
        assertEquals("youtube.com", Engine.normalizeDomain("https://www.YouTube.com/watch?v=1"))
        assertEquals("facebook.com", Engine.normalizeDomain("m.facebook.com"))
        assertEquals("x.com", Engine.normalizeDomain("x.com"))
        assertThrows(LangError::class.java) { Engine.normalizeDomain("not a domain") }
        assertThrows(LangError::class.java) { Engine.normalizeDomain("localhost") }
    }

    @Test fun matchesSubdomainsOnly() {
        val d = setOf("facebook.com", "x.com")
        assertTrue(Engine.hostBlocked("facebook.com", d))
        assertTrue(Engine.hostBlocked("m.facebook.com", d))
        assertTrue(Engine.hostBlocked("WEB.Facebook.com.", d))
        assertFalse(Engine.hostBlocked("notfacebook.com", d))
        assertFalse(Engine.hostBlocked("x.company.com", d))
    }

    @Test fun activeRulesIncludeWebsites() {
        val c = Engine.startSession(Config.DEFAULT, listOf("Video"), 10, false)
        val r = Engine.activeRules(c)
        assertTrue("youtube.com" in r.domains)
        assertFalse("facebook.com" in r.domains)
    }

    @Test fun addAndRemoveDomain() {
        val c = Engine.addDomain(Config.DEFAULT, "Video", "https://www.bilibili.com/video/1")
        assertTrue("bilibili.com" in c.groups.first { it.name == "Video" }.domains)
        assertThrows(LangError::class.java) { Engine.addDomain(c, "Video", "bilibili.com") }
        val locked = Engine.startSession(c, listOf("Video"), 10, true)
        assertThrows(LangError::class.java) { Engine.removeDomain(locked, "Video", "bilibili.com") }
    }

    @Test fun oldConfigGetsDefaultWebsites() {
        val old = """{"groups":[{"name":"Video","icon":"video","packages":["com.google.android.youtube"]},
                      {"name":"Riêng","icon":"shield","packages":[]}],"schedules":[]}"""
        val c = configFromJson(old)
        assertTrue("youtube.com" in c.groups[0].domains)
        assertEquals(emptyList<String>(), c.groups[1].domains)
    }
}
