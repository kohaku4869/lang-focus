package vn.langfocus.ui

import android.annotation.SuppressLint
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.net.VpnService
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BatterySaver
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.RocketLaunch
import androidx.compose.material.icons.outlined.ViewAgenda
import androidx.compose.material.icons.outlined.VpnKey
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material.icons.outlined.Autorenew
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.app.NotificationManagerCompat
import vn.langfocus.model.Store
import vn.langfocus.update.UpdateState
import vn.langfocus.update.Updater
import java.time.LocalDate

private fun fmtDuration(secs: Long): String {
    val h = secs / 3600
    val m = Math.round((secs % 3600) / 60.0)
    return when {
        h > 0 && m > 0 -> "${h} giờ ${m} phút"
        h > 0 -> "$h giờ"
        else -> "$m phút"
    }
}

private val WEEKDAY = listOf("T2", "T3", "T4", "T5", "T6", "T7", "CN")

@Composable
fun StatsScreen() {
    val ctx = LocalContext.current
    val config by Store.config.collectAsState()
    val status by Store.status.collectAsState()
    val now = rememberNow()

    val today = LocalDate.now()
    val week = (6 downTo 0).map { off ->
        val d = today.minusDays(off.toLong())
        var secs = config.history[d.toString()] ?: 0L
        if (off == 0) config.session?.takeIf { it.end > now }?.let { secs += now - it.start }
        d to secs
    }
    val total = week.sumOf { it.second }
    val max = maxOf(3600L, week.maxOf { it.second })
    val streak = week.reversed().takeWhile { it.second > 0 }.size

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
        ScreenHeader("Thống kê", "Thời gian tập trung từ các phiên bạn đã chạy")

        val kpis = listOf(
            "Hôm nay" to fmtDuration(week.last().second),
            "7 ngày qua" to fmtDuration(total),
            "Chuỗi ngày" to "$streak ngày",
            "Phiên hoàn thành" to "${config.sessionsDone}",
        )
        kpis.chunked(2).forEach { pair ->
            Row(Modifier.padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                pair.forEach { (label, value) ->
                    Panel(Modifier.weight(1f), padding = androidx.compose.foundation.layout.PaddingValues(14.dp)) {
                        Text(label, color = C.text2, fontSize = 12.5.sp)
                        Text(value, color = C.text, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 4.dp))
                    }
                }
            }
        }

        Panel {
            Text("Thời gian tập trung theo ngày", color = C.text, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(14.dp))
            Row(Modifier.fillMaxWidth().height(150.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                week.forEachIndexed { i, (date, secs) ->
                    val isToday = i == week.lastIndex
                    Column(Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
                            Box(
                                Modifier.fillMaxWidth().fillMaxHeight((secs.toFloat() / max).coerceAtLeast(0.015f))
                                    .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                                    .background(if (isToday) C.accent else C.borderStrong),
                            )
                        }
                        Text(
                            if (isToday) "Nay" else WEEKDAY[date.dayOfWeek.value - 1],
                            color = if (isToday) C.text else C.text3, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp),
                        )
                    }
                }
            }
        }

        Text("THIẾT LẬP CHO HYPEROS", color = C.text3, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 24.dp, bottom = 10.dp))
        Text(
            "HyperOS bản Trung Quốc hay tắt ứng dụng chạy nền. Làm đủ các bước dưới đây để lịch chặn tự bật đúng giờ.",
            color = C.text2, fontSize = 13.sp, modifier = Modifier.padding(bottom = 10.dp),
        )
        RowList {
            SetupRow(
                Icons.Outlined.VpnKey, "Quyền VPN",
                if (VpnService.prepare(ctx) == null) "Đã cấp" else "Chưa cấp — cần để chặn",
                done = VpnService.prepare(ctx) == null, first = true,
                action = "Cấp", onAction = LocalActions.current.requestVpn,
            )
            SetupRow(
                Icons.Outlined.Notifications, "Thông báo",
                "Để báo khi chặn bị tạm ngưng",
                done = NotificationManagerCompat.from(ctx).areNotificationsEnabled(),
                action = "Mở", onAction = { open(ctx, appNotificationSettings(ctx)) },
            )
            SetupRow(
                Icons.Outlined.RocketLaunch, "Tự khởi động (自启动)",
                "Bật để Lặng tự chạy khi đến giờ lịch và sau khi khởi động lại máy",
                done = null, action = "Mở", onAction = { openAutostart(ctx) },
            )
            SetupRow(
                Icons.Outlined.BatterySaver, "Tiết kiệm pin: Không hạn chế",
                "Tránh bị hệ thống dừng khi đang chặn",
                done = ignoringBattery(ctx), action = "Mở", onAction = { openBattery(ctx) },
            )
            SetupRow(
                Icons.Outlined.ViewAgenda, "Khoá Lặng trong đa nhiệm",
                "Mở đa nhiệm, nhấn giữ thẻ Lặng, chọn biểu tượng ổ khoá",
                done = null,
            )
        }

        UpdateSection()

        Text(
            if (status.running) "Đang chặn ${status.blockedApps} ứng dụng và ${status.blockedSites} trang web qua VPN nội bộ."
            else "Hiện không chặn gì.",
            color = C.text3, fontSize = 12.5.sp, modifier = Modifier.padding(top = 12.dp),
        )
        Text(
            "Lưu ý: Android chỉ chạy được một VPN mỗi lúc. Khi bạn bật VPN khác, Lặng tạm ngưng chặn và sẽ nhắc bạn bật lại.",
            color = C.text3, fontSize = 12.5.sp, modifier = Modifier.padding(top = 6.dp, bottom = 24.dp),
        )
    }
}

@Composable
private fun UpdateSection() {
    val ctx = LocalContext.current
    val state by Updater.state.collectAsState()
    var auto by remember { mutableStateOf(Updater.autoUpdate(ctx)) }
    val current = remember { Updater.currentVersion(ctx) }

    Text("CẬP NHẬT", color = C.text3, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 24.dp, bottom = 10.dp))
    RowList {
        ListRow(first = true) {
            IconTile(Icons.Outlined.SystemUpdate)
            Column(Modifier.weight(1f)) {
                Text("Phiên bản $current", color = C.text, fontWeight = FontWeight.Medium, fontSize = 14.sp)
                Text(
                    when (val s = state) {
                        UpdateState.Idle -> "Bấm để kiểm tra bản mới"
                        UpdateState.Checking -> "Đang kiểm tra…"
                        UpdateState.UpToDate -> "Bạn đang dùng bản mới nhất"
                        is UpdateState.Available -> "Đã có bản ${s.release.version}"
                        is UpdateState.Downloading -> "Đang tải ${s.release.version}… ${(s.progress * 100).toInt()}%"
                        UpdateState.Installing -> "Đang cài đặt…"
                        is UpdateState.Failed -> s.message
                    },
                    color = if (state is UpdateState.Failed) C.dangerText else C.text3, fontSize = 12.sp,
                )
            }
            when (val s = state) {
                is UpdateState.Available -> TextButton(onClick = { Updater.install(ctx, s.release) }) { Text("Cập nhật", color = C.accent) }
                UpdateState.Checking, is UpdateState.Downloading, UpdateState.Installing -> {}
                else -> TextButton(onClick = { Updater.check(ctx) }) { Text("Kiểm tra", color = C.accent) }
            }
        }
        ListRow {
            IconTile(Icons.Outlined.Autorenew)
            Column(Modifier.weight(1f)) {
                Text("Tự động cập nhật", color = C.text, fontWeight = FontWeight.Medium, fontSize = 14.sp)
                Text("Mỗi ngày kiểm tra GitHub và tự cài bản mới", color = C.text3, fontSize = 12.sp)
            }
            LangSwitch(auto) { auto = it; Updater.setAutoUpdate(ctx, it) }
        }
    }
}

@Composable
private fun SetupRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    done: Boolean?,
    first: Boolean = false,
    action: String? = null,
    onAction: () -> Unit = {},
) {
    ListRow(first = first) {
        IconTile(icon)
        Column(Modifier.weight(1f)) {
            Text(title, color = C.text, fontWeight = FontWeight.Medium, fontSize = 14.sp)
            Text(subtitle, color = C.text3, fontSize = 12.sp)
        }
        if (done == true) Icon(Icons.Outlined.CheckCircle, "Đã xong", tint = C.success)
        else if (action != null) TextButton(onClick = onAction) { Text(action, color = C.accent) }
    }
}

private fun open(ctx: Context, intent: Intent): Boolean = try {
    ctx.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true
} catch (_: Exception) {
    false
}

private fun appDetails(ctx: Context) =
    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}"))

private fun appNotificationSettings(ctx: Context) =
    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName)

/** Xiaomi's autostart manager; falls back to the app's info page. */
private fun openAutostart(ctx: Context) {
    val miui = Intent().setComponent(
        ComponentName("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity")
    )
    if (!open(ctx, miui)) open(ctx, appDetails(ctx))
}

private fun ignoringBattery(ctx: Context) =
    ctx.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(ctx.packageName)

@SuppressLint("BatteryLife")
private fun openBattery(ctx: Context) {
    val req = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${ctx.packageName}"))
    if (!open(ctx, req)) open(ctx, appDetails(ctx))
}
