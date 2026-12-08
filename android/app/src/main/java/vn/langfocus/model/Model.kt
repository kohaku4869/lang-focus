package vn.langfocus.model

import org.json.JSONArray
import org.json.JSONObject

/** A named set of apps (package names) and websites (domains) that are blocked together. */
data class Group(
    val name: String,
    val icon: String,
    val packages: List<String>,
    val domains: List<String> = emptyList(),
)

data class Schedule(
    val name: String,
    val enabled: Boolean,
    /** While a strict schedule runs, it (and the block list) cannot be loosened. */
    val strict: Boolean,
    val groups: List<String>,
    /** 0 = Monday .. 6 = Sunday */
    val days: List<Int>,
    val start: String,
    val end: String,
)

data class Session(val groups: List<String>, val start: Long, val end: Long, val hard: Boolean)

data class Config(
    val groups: List<Group>,
    val schedules: List<Schedule>,
    val session: Session?,
    /** "YYYY-MM-DD" -> focused seconds */
    val history: Map<String, Long>,
    val sessionsDone: Int,
) {
    companion object {
        private const val SOCIAL = "Mạng xã hội"
        private const val VIDEO = "Video"
        private const val NEWS = "Tin tức"

        /** Package names of popular feeds, both international and Chinese-market builds. */
        val DEFAULT = Config(
            groups = listOf(
                Group(
                    SOCIAL, "users", listOf(
                        "com.facebook.katana", "com.facebook.lite", "com.instagram.android",
                        "com.instagram.barcelona", "com.zhiliaoapp.musically", "com.ss.android.ugc.trill",
                        "com.twitter.android", "com.reddit.frontpage", "com.sina.weibo", "com.xingin.xhs",
                    ),
                    listOf("facebook.com", "instagram.com", "tiktok.com", "x.com", "twitter.com", "threads.net", "reddit.com"),
                ),
                Group(
                    VIDEO, "video", listOf(
                        "com.google.android.youtube", "com.ss.android.ugc.aweme", "tv.danmaku.bili",
                        "com.smile.gifmaker", "com.kuaishou.nebula", "com.netflix.mediaclient", "tv.twitch.android.app",
                    ),
                    listOf("youtube.com", "netflix.com", "twitch.tv"),
                ),
                Group(
                    NEWS, "newspaper", listOf("fr.playsoft.vnexpress", "com.epi", "com.ss.android.article.news"),
                    listOf("vnexpress.net", "kenh14.vn", "24h.com.vn", "dantri.com.vn"),
                ),
            ),
            schedules = listOf(
                Schedule("Giờ làm việc", false, false, listOf(SOCIAL, VIDEO, NEWS), listOf(0, 1, 2, 3, 4), "08:00", "17:30"),
                Schedule("Giờ ngủ", false, false, listOf(SOCIAL, VIDEO, NEWS), (0..6).toList(), "23:00", "06:30"),
                Schedule("Buổi sáng không mạng xã hội", false, false, listOf(SOCIAL, VIDEO), (0..6).toList(), "06:30", "08:00"),
                Schedule("Buổi tối học tập", false, false, listOf(SOCIAL, VIDEO), listOf(0, 1, 2, 3, 4), "20:00", "22:00"),
            ),
            session = null,
            history = emptyMap(),
            sessionsDone = 0,
        )
    }
}

// ------------------------------------------------------------------ JSON

private fun JSONArray.strings() = List(length()) { getString(it) }
private fun JSONArray.ints() = List(length()) { getInt(it) }

fun Config.toJson(): String = JSONObject().apply {
    put("groups", JSONArray(groups.map { g ->
        JSONObject().put("name", g.name).put("icon", g.icon).put("packages", JSONArray(g.packages))
            .put("domains", JSONArray(g.domains))
    }))
    put("schedules", JSONArray(schedules.map { s ->
        JSONObject().put("name", s.name).put("enabled", s.enabled).put("strict", s.strict)
            .put("groups", JSONArray(s.groups)).put("days", JSONArray(s.days))
            .put("start", s.start).put("end", s.end)
    }))
    session?.let { s ->
        put("session", JSONObject().put("groups", JSONArray(s.groups)).put("start", s.start)
            .put("end", s.end).put("hard", s.hard))
    }
    put("history", JSONObject(history))
    put("sessionsDone", sessionsDone)
}.toString(2)

fun configFromJson(text: String): Config {
    val o = JSONObject(text)
    val groups = o.getJSONArray("groups").let { a ->
        List(a.length()) {
            val g = a.getJSONObject(it)
            val name = g.getString("name")
            // Configs from 0.1.0 had no websites: give the built-in groups their default list.
            val domains = g.optJSONArray("domains")?.strings()
                ?: Config.DEFAULT.groups.firstOrNull { d -> d.name == name }?.domains ?: emptyList()
            Group(name, g.optString("icon", "shield"), g.getJSONArray("packages").strings(), domains)
        }
    }
    val schedules = o.optJSONArray("schedules")?.let { a ->
        List(a.length()) {
            val s = a.getJSONObject(it)
            Schedule(
                s.optString("name"), s.optBoolean("enabled", true), s.optBoolean("strict", false),
                s.getJSONArray("groups").strings(), s.getJSONArray("days").ints(),
                s.getString("start"), s.getString("end"),
            )
        }
    } ?: emptyList()
    val session = o.optJSONObject("session")?.let {
        Session(it.getJSONArray("groups").strings(), it.getLong("start"), it.getLong("end"), it.getBoolean("hard"))
    }
    val history = o.optJSONObject("history")?.let { h -> h.keys().asSequence().associateWith { h.getLong(it) } } ?: emptyMap()
    return Config(groups, schedules, session, history, o.optInt("sessionsDone", 0))
}
