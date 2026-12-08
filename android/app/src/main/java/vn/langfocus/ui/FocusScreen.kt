package vn.langfocus.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import vn.langfocus.model.Engine
import vn.langfocus.model.Store
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val PRESETS = listOf(15, 25, 45, 60, 90, 120)

private fun presetLabel(p: Int) = when {
    p < 60 -> "${p}p"
    p % 60 == 0 -> "${p / 60} giờ"
    else -> "${p / 60}g${p % 60}"
}

fun clockOf(secs: Long): String {
    val s = maxOf(0, secs)
    val h = s / 3600
    val m = (s % 3600) / 60
    val sec = s % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%02d:%02d".format(m, sec)
}

private val HHMM = DateTimeFormatter.ofPattern("HH:mm")
fun hhmm(epochSec: Long): String = Instant.ofEpochSecond(epochSec).atZone(ZoneId.systemDefault()).format(HHMM)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FocusScreen() {
    val ctx = LocalContext.current
    val actions = LocalActions.current
    val config by Store.config.collectAsState()
    val now = rememberNow()
    var minutes by rememberSaveable { mutableIntStateOf(25) }
    var strict by rememberSaveable { mutableStateOf(false) }
    var picked by remember { mutableStateOf<List<String>?>(null) }

    val groups = config.groups
    val selected = (picked ?: groups.map { it.name }).filter { n -> groups.any { it.name == n } }
    val session = config.session?.takeIf { it.end > now }
    val installed = remember(config.groups) { Apps.launchable(ctx).map { it.pkg }.toSet() }
    fun installedIn(name: String) = groups.firstOrNull { it.name == name }?.packages?.count { it in installed } ?: 0
    fun sitesIn(name: String) = groups.firstOrNull { it.name == name }?.domains?.size ?: 0
    fun countLabel(apps: Int, sites: Int) = "$apps ứng dụng · $sites trang web"

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
        ScreenHeader(
            "Tập trung",
            if (session != null) "Ứng dụng và trang web đã chọn đang bị chặn." else "Chặn ứng dụng và trang web gây xao nhãng.",
        )

        Panel(padding = androidx.compose.foundation.layout.PaddingValues(vertical = 24.dp)) {
            val progress = session?.let { ((now - it.start).toFloat() / (it.end - it.start)).coerceIn(0f, 1f) } ?: 0f
            val ringColor = if (session?.hard == true) C.warning else C.accent
            Ring(progress, ringColor, Modifier.size(230.dp).align(Alignment.CenterHorizontally)) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        when {
                            session == null -> "Thời lượng"
                            session.hard -> "Phiên nghiêm ngặt"
                            else -> "Đang tập trung"
                        },
                        color = if (session?.hard == true) C.warning else C.text2, fontSize = 12.5.sp,
                    )
                    Text(
                        clockOf(session?.let { it.end - now } ?: minutes * 60L),
                        color = C.text, fontSize = 48.sp, fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        if (session != null) "${hhmm(session.start)} – ${hhmm(session.end)}"
                        else "${countLabel(selected.sumOf { installedIn(it) }, selected.sumOf { sitesIn(it) })} sẽ bị chặn",
                        color = C.text3, fontSize = 12.5.sp,
                    )
                }
            }
            if (session != null) {
                Row(
                    Modifier.fillMaxWidth().padding(top = 20.dp, start = 16.dp, end = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SecondaryButton("Thêm 15 phút", Modifier.weight(1f), Icons.Outlined.Add) {
                        actions.run("Đã thêm 15 phút") { Engine.extendSession(it, 15) }
                    }
                    if (session.hard) {
                        SecondaryButton("Không thể dừng", Modifier.weight(1f), Icons.Outlined.Lock, enabled = false) {}
                    } else {
                        SecondaryButton("Dừng phiên", Modifier.weight(1f), Icons.Outlined.Stop, contentColor = C.dangerText) {
                            actions.run("Đã dừng phiên") { Engine.stopSession(it) }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(16.dp))

        if (session != null) {
            Label("Đang chặn")
            RowList {
                session.groups.forEachIndexed { i, name ->
                    val g = groups.firstOrNull { it.name == name }
                    ListRow(first = i == 0) {
                        IconTile(groupIcon(g?.icon ?: "shield"))
                        Text(name, color = C.text, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                        Text(countLabel(installedIn(name), sitesIn(name)), color = C.text3, fontSize = 13.sp)
                    }
                }
            }
            Text(
                "Ứng dụng bị chặn vẫn mở được nhưng không tải được nội dung; trang web bị chặn không mở được trong trình duyệt. App ngân hàng không bị ảnh hưởng.",
                color = C.text3, fontSize = 12.5.sp, modifier = Modifier.padding(top = 12.dp),
            )
        } else {
            Label("Thời lượng")
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(C.panel)
                    .border(1.dp, C.border, RoundedCornerShape(10.dp)).padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                PRESETS.forEach { p ->
                    val sel = minutes == p
                    Box(
                        Modifier.weight(1f).height(34.dp).clip(RoundedCornerShape(7.dp))
                            .background(if (sel) C.panel2 else C.panel)
                            .let { if (sel) it.border(1.dp, C.borderStrong, RoundedCornerShape(7.dp)) else it }
                            .clickable { minutes = p },
                        contentAlignment = Alignment.Center,
                    ) { Text(presetLabel(p), color = if (sel) C.text else C.text2, fontSize = 13.sp, fontWeight = FontWeight.Medium) }
                }
            }
            Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { minutes = maxOf(5, minutes - 5) }) { Icon(Icons.Outlined.Remove, "Bớt 5 phút", tint = C.text2) }
                Text("$minutes phút", color = C.text, fontSize = 15.sp, modifier = Modifier.padding(horizontal = 8.dp))
                IconButton(onClick = { minutes = minOf(720, minutes + 5) }) { Icon(Icons.Outlined.Add, "Thêm 5 phút", tint = C.text2) }
            }

            Spacer(Modifier.height(8.dp))
            Label("Nhóm cần chặn", trailing = "${selected.size}/${groups.size}")
            RowList {
                groups.forEachIndexed { i, g ->
                    ListRow(first = i == 0, onClick = {
                        picked = if (g.name in selected) selected - g.name else selected + g.name
                    }) {
                        CheckMark(g.name in selected)
                        IconTile(groupIcon(g.icon))
                        Text(g.name, color = C.text, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                        Text(countLabel(installedIn(g.name), sitesIn(g.name)), color = C.text3, fontSize = 13.sp)
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
            Panel(padding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp, vertical = 12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).padding(end = 12.dp)) {
                        Text("Chế độ nghiêm ngặt", color = C.text, fontWeight = FontWeight.SemiBold)
                        Text(
                            "Không thể dừng sớm hay bớt ứng dụng khỏi danh sách chặn cho tới khi hết giờ.",
                            color = C.text2, fontSize = 12.5.sp,
                        )
                    }
                    LangSwitch(strict) { strict = it }
                }
            }

            Spacer(Modifier.height(16.dp))
            PrimaryButton("Bắt đầu $minutes phút", Modifier.fillMaxWidth(), enabled = selected.isNotEmpty()) {
                actions.run(if (strict) "Đã bắt đầu phiên nghiêm ngặt" else "Đã bắt đầu phiên tập trung") {
                    Engine.startSession(it, selected, minutes, strict)
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}
