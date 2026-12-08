package vn.langfocus.model

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/** A rule refused the change; the message is shown to the user as-is. */
class LangError(message: String) : Exception(message)

/** What must be blocked right now. */
data class Rules(val packages: Set<String>, val domains: Set<String>, val reasons: List<String>)

/** Blocking rules. Mirrors desktop/src-tauri/src/engine.rs. */
object Engine {
    private val zone: ZoneId get() = ZoneId.systemDefault()

    fun nowSec(): Long = Instant.now().epochSecond

    private val DOMAIN_RE = Regex("^([a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?\\.)+[a-z]{2,63}$")

    /** "https://www.YouTube.com/watch?v=1" -> "youtube.com". Mirrors the desktop version. */
    fun normalizeDomain(raw: String): String {
        var s = raw.trim().lowercase()
        val scheme = s.indexOf("://")
        if (scheme >= 0) s = s.substring(scheme + 3)
        s = s.split('/', '?', '#', ':').first()
        for (p in listOf("*.", "www.", "m.", "mobile.", "web.")) {
            if (s.startsWith(p) && s.count { it == '.' } > 1) s = s.removePrefix(p)
        }
        s = s.trim('.')
        if (s.length > 253 || !DOMAIN_RE.matches(s)) throw LangError("Tên miền không hợp lệ: \"$raw\"")
        return s
    }

    /** True if [host] is one of [domains] or a subdomain of one. */
    fun hostBlocked(host: String, domains: Collection<String>): Boolean {
        val h = host.lowercase().trimEnd('.')
        return domains.any { h == it || h.endsWith(".$it") }
    }

    fun parseHhmm(v: String): Int {
        val m = Regex("""^(\d{1,2}):(\d{2})$""").matchEntire(v.trim()) ?: throw LangError("Giờ không hợp lệ (cần HH:MM): \"$v\"")
        val (h, min) = m.destructured.toList().map { it.toInt() }
        if (h > 23 || min > 59) throw LangError("Giờ không hợp lệ (cần HH:MM): \"$v\"")
        return h * 60 + min
    }

    fun scheduleActive(s: Schedule, now: LocalDateTime = LocalDateTime.now()): Boolean {
        if (!s.enabled) return false
        val start = runCatching { parseHhmm(s.start) }.getOrNull() ?: return false
        val end = runCatching { parseHhmm(s.end) }.getOrNull() ?: return false
        val t = now.hour * 60 + now.minute
        val wd = now.dayOfWeek.value - 1 // Monday = 0
        val has = { d: Int -> d in s.days }
        return when {
            start == end -> has(wd)
            start < end -> has(wd) && t >= start && t < end
            // Overnight (e.g. 23:00–06:30) belongs to the day it starts on.
            else -> (has(wd) && t >= start) || (has((wd + 6) % 7) && t < end)
        }
    }

    fun sessionActive(c: Config, now: Long = nowSec()) = c.session != null && now < c.session.end

    /** Strict and running: cannot be edited, disabled or deleted right now. */
    fun scheduleFrozen(s: Schedule, now: LocalDateTime = LocalDateTime.now()) = s.strict && scheduleActive(s, now)

    /** While a strict session or strict schedule runs, the block list cannot be loosened. */
    fun isLocked(c: Config): Boolean =
        (sessionActive(c) && c.session!!.hard) || c.schedules.any { scheduleFrozen(it) }

    /** Apps and websites to block right now, and why. */
    fun activeRules(c: Config): Rules {
        val pkgs = mutableSetOf<String>()
        val domains = mutableSetOf<String>()
        val reasons = mutableListOf<String>()
        fun take(names: List<String>) = c.groups.filter { it.name in names }.forEach {
            pkgs += it.packages; domains += it.domains
        }
        if (sessionActive(c)) {
            take(c.session!!.groups)
            reasons += if (c.session.hard) "Phiên nghiêm ngặt" else "Phiên tập trung"
        }
        val now = LocalDateTime.now()
        for (s in c.schedules.filter { scheduleActive(it, now) }) {
            take(s.groups)
            reasons += s.name.ifBlank { "Lịch ${s.start}–${s.end}" }
        }
        return Rules(pkgs, domains, reasons)
    }

    /** Next moment the rules may change (session end, any schedule start/end). */
    fun nextTransition(c: Config): Long? {
        val now = LocalDateTime.now()
        val candidates = mutableListOf<LocalDateTime>()
        if (sessionActive(c)) candidates += LocalDateTime.ofInstant(Instant.ofEpochSecond(c.session!!.end), zone)
        for (s in c.schedules.filter { it.enabled }) {
            val start = runCatching { parseHhmm(s.start) }.getOrNull() ?: continue
            val end = runCatching { parseHhmm(s.end) }.getOrNull() ?: continue
            for (offset in -1L..7L) {
                val day = LocalDate.now().plusDays(offset)
                if ((day.dayOfWeek.value - 1) !in s.days) continue
                val startAt = day.atStartOfDay().plusMinutes(start.toLong())
                val endAt = day.atStartOfDay().plusMinutes(end.toLong()).let { if (end <= start) it.plusDays(1) else it }
                candidates += startAt
                candidates += endAt
            }
        }
        return candidates.filter { it.isAfter(now) }.minOrNull()?.atZone(zone)?.toEpochSecond()
    }

    // ------------------------------------------------------------ mutations

    private fun requireUnlocked(c: Config) {
        if (isLocked(c)) throw LangError("Đang có phiên hoặc lịch nghiêm ngặt chạy — không thể nới lỏng lúc này.")
    }

    private fun creditFocus(c: Config, start: Long, end: Long): Map<String, Long> {
        if (end <= start) return c.history
        val day = LocalDateTime.ofInstant(Instant.ofEpochSecond(start), zone).toLocalDate().toString()
        return c.history + (day to (c.history[day] ?: 0L) + (end - start))
    }

    /** Clear a finished session, crediting its time. Returns null if nothing changed. */
    fun expireSession(c: Config, now: Long = nowSec()): Config? {
        val s = c.session ?: return null
        if (now < s.end) return null
        return c.copy(session = null, history = creditFocus(c, s.start, s.end), sessionsDone = c.sessionsDone + 1)
    }

    fun startSession(c: Config, groups: List<String>, minutes: Int, hard: Boolean): Config {
        if (groups.isEmpty()) throw LangError("Hãy chọn ít nhất một nhóm để chặn.")
        if (minutes !in 1..24 * 60) throw LangError("Thời lượng phải từ 1 phút đến 24 giờ.")
        if (sessionActive(c)) throw LangError("Đang có một phiên tập trung.")
        val now = nowSec()
        return c.copy(session = Session(groups, now, now + minutes * 60L, hard))
    }

    fun extendSession(c: Config, minutes: Int): Config {
        if (!sessionActive(c)) throw LangError("Không có phiên nào đang chạy.")
        return c.copy(session = c.session!!.copy(end = c.session.end + minutes * 60L))
    }

    fun stopSession(c: Config): Config {
        val s = c.session ?: return c
        val now = nowSec()
        if (now < s.end && s.hard) throw LangError("Phiên nghiêm ngặt không thể dừng sớm.")
        return c.copy(session = null, history = creditFocus(c, s.start, minOf(now, s.end)))
    }

    fun addGroup(c: Config, name: String, icon: String): Config {
        val n = name.trim()
        if (n.isEmpty()) throw LangError("Tên nhóm trống.")
        if (c.groups.any { it.name == n }) throw LangError("Nhóm \"$n\" đã tồn tại.")
        return c.copy(groups = c.groups + Group(n, icon.ifBlank { "shield" }, emptyList(), emptyList()))
    }

    fun removeGroup(c: Config, name: String): Config {
        requireUnlocked(c)
        val schedules = c.schedules.map { it.copy(groups = it.groups - name) }.filter { it.groups.isNotEmpty() }
        return c.copy(groups = c.groups.filter { it.name != name }, schedules = schedules)
    }

    /** Adding apps only ever tightens blocking, so it is always allowed. */
    fun addPackages(c: Config, group: String, pkgs: Collection<String>): Config =
        c.copy(groups = c.groups.map { if (it.name == group) it.copy(packages = (it.packages + pkgs).distinct()) else it })

    fun removePackage(c: Config, group: String, pkg: String): Config {
        requireUnlocked(c)
        return c.copy(groups = c.groups.map { if (it.name == group) it.copy(packages = it.packages - pkg) else it })
    }

    fun addDomain(c: Config, group: String, raw: String): Config {
        val d = normalizeDomain(raw)
        val g = c.groups.firstOrNull { it.name == group } ?: throw LangError("Không có nhóm \"$group\"")
        if (d in g.domains) throw LangError("$d đã có trong nhóm.")
        return c.copy(groups = c.groups.map { if (it.name == group) it.copy(domains = it.domains + d) else it })
    }

    fun removeDomain(c: Config, group: String, domain: String): Config {
        requireUnlocked(c)
        return c.copy(groups = c.groups.map { if (it.name == group) it.copy(domains = it.domains - domain) else it })
    }

    private fun buildSchedule(c: Config, s: Schedule): Schedule {
        val groups = s.groups.filter { g -> c.groups.any { it.name == g } }
        if (groups.isEmpty()) throw LangError("Hãy chọn ít nhất một nhóm.")
        val days = s.days.filter { it in 0..6 }.distinct().sorted()
        if (days.isEmpty()) throw LangError("Hãy chọn ít nhất một ngày.")
        parseHhmm(s.start); parseHhmm(s.end)
        return s.copy(name = s.name.trim().ifEmpty { "Lịch ${s.start}–${s.end}" }, groups = groups, days = days)
    }

    private fun requireEditable(c: Config, index: Int) {
        val s = c.schedules.getOrNull(index) ?: throw LangError("Không tìm thấy lịch.")
        if (scheduleFrozen(s)) throw LangError("Lịch nghiêm ngặt “${s.name}” đang chạy — không thể sửa, tắt hay xoá cho tới ${s.end}.")
    }

    fun addSchedule(c: Config, s: Schedule) = c.copy(schedules = c.schedules + buildSchedule(c, s.copy(enabled = true)))

    fun updateSchedule(c: Config, index: Int, s: Schedule): Config {
        requireEditable(c, index)
        val updated = buildSchedule(c, s.copy(enabled = c.schedules[index].enabled))
        return c.copy(schedules = c.schedules.toMutableList().also { it[index] = updated })
    }

    fun setScheduleEnabled(c: Config, index: Int, enabled: Boolean): Config {
        if (!enabled) requireEditable(c, index)
        val s = c.schedules.getOrNull(index) ?: throw LangError("Không tìm thấy lịch.")
        return c.copy(schedules = c.schedules.toMutableList().also { it[index] = s.copy(enabled = enabled) })
    }

    fun removeSchedule(c: Config, index: Int): Config {
        requireEditable(c, index)
        return c.copy(schedules = c.schedules.filterIndexed { i, _ -> i != index })
    }
}
