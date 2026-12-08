package vn.langfocus.ui

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.net.VpnService
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import vn.langfocus.block.Blocker
import vn.langfocus.model.Store
import vn.langfocus.update.UpdateState
import vn.langfocus.update.Updater

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent { LangTheme { LangRoot() } }
    }

    override fun onResume() {
        super.onResume()
        Updater.foreground = true
        Blocker.sync(this)
        Updater.checkIfStale(this)
    }

    override fun onPause() {
        Updater.foreground = false
        super.onPause()
    }
}

private data class Dest(val label: String, val icon: ImageVector)

private val DESTS = listOf(
    Dest("Tập trung", Icons.Outlined.Timer),
    Dest("Lịch", Icons.Outlined.CalendarMonth),
    Dest("Chặn", Icons.Outlined.Apps),
    Dest("Thống kê", Icons.Outlined.BarChart),
)

@Composable
private fun LangRoot() {
    val ctx = LocalContext.current
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val status by Store.status.collectAsState()
    val update by Updater.state.collectAsState()

    val vpnConsent = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        if (r.resultCode == Activity.RESULT_OK) {
            Store.setStatus { it.copy(revoked = false, needsConsent = false) }
            Blocker.sync(ctx)
        }
    }
    val notifPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }

    val actions = remember {
        Actions(ctx, snackbar, scope) {
            val intent = VpnService.prepare(ctx)
            if (intent == null) Blocker.sync(ctx) else vpnConsent.launch(intent)
        }
    }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    CompositionLocalProvider(LocalActions provides actions) {
        Scaffold(
            containerColor = C.bg,
            snackbarHost = { SnackbarHost(snackbar) },
            bottomBar = {
                NavigationBar(containerColor = C.panel, tonalElevation = 0.dp) {
                    DESTS.forEachIndexed { i, d ->
                        NavigationBarItem(
                            selected = tab == i,
                            onClick = { tab = i },
                            icon = { Icon(d.icon, null) },
                            label = { Text(d.label, fontSize = 12.sp) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = C.text, selectedTextColor = C.text,
                                unselectedIconColor = C.text3, unselectedTextColor = C.text3,
                                indicatorColor = C.panel2,
                            ),
                        )
                    }
                }
            },
        ) { inner ->
            Column(Modifier.fillMaxSize().padding(inner)) {
                if (status.needsConsent || status.revoked) ConsentBanner(status.revoked) { actions.requestVpn() }
                (update as? UpdateState.Available)?.let { u ->
                    UpdateBanner(u.release.version) { Updater.install(ctx, u.release) }
                }
                Box(Modifier.weight(1f)) {
                    when (tab) {
                        0 -> FocusScreen()
                        1 -> SchedulesScreen()
                        2 -> AppsScreen()
                        else -> StatsScreen()
                    }
                }
            }
        }
    }
}

@Composable
private fun UpdateBanner(version: String, onUpdate: () -> Unit) {
    Row(
        Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp).fillMaxWidth()
            .clip(RoundedCornerShape(10.dp)).background(C.accentSoft)
            .border(1.dp, C.accent.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
            .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("Đã có Lặng $version", color = C.text, fontSize = 13.sp, modifier = Modifier.weight(1f))
        TextButton(onClick = onUpdate) { Text("Cập nhật", color = C.text) }
    }
}

@Composable
private fun ConsentBanner(revoked: Boolean, onEnable: () -> Unit) {
    Row(
        Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp).fillMaxWidth()
            .clip(RoundedCornerShape(10.dp)).background(C.warningSoft)
            .border(1.dp, C.warning.copy(alpha = 0.3f), RoundedCornerShape(10.dp))
            .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(Icons.Outlined.WarningAmber, null, Modifier.size(18.dp), tint = C.warningText)
        Text(
            if (revoked) "Một VPN khác đang chạy nên Lặng tạm ngưng chặn." else "Lặng cần quyền VPN để chặn ứng dụng.",
            color = C.warningText, fontSize = 13.sp, modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(4.dp))
        TextButton(onClick = onEnable) { Text("Bật chặn", color = C.text) }
    }
}
