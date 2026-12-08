package vn.langfocus.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import vn.langfocus.model.Engine
import vn.langfocus.model.Group
import vn.langfocus.model.Store

@Composable
fun AppsScreen() {
    val config by Store.config.collectAsState()
    var open by remember { mutableStateOf<String?>(null) }
    val group = config.groups.firstOrNull { it.name == open }
    if (group != null) {
        BackHandler { open = null }
        GroupDetail(group, locked = Engine.isLocked(config)) { open = null }
    } else {
        GroupList(config.groups, locked = Engine.isLocked(config)) { open = it }
    }
}

@Composable
private fun textFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = C.accent, unfocusedBorderColor = C.borderStrong,
    focusedContainerColor = C.bg, unfocusedContainerColor = C.bg,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GroupList(groups: List<Group>, locked: Boolean, onOpen: (String) -> Unit) {
    val ctx = LocalContext.current
    val actions = LocalActions.current
    val installed = remember(groups) { Apps.launchable(ctx, refresh = true).map { it.pkg }.toSet() }
    var creating by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
        ScreenHeader(
            "Danh sách chặn",
            "${groups.sumOf { g -> g.packages.count { it in installed } }} ứng dụng · ${groups.sumOf { it.domains.size }} trang web",
        ) {
            IconButton(onClick = { creating = true }) {
                Box(Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)).background(C.panel2).border(1.dp, C.borderStrong, RoundedCornerShape(10.dp)), contentAlignment = Alignment.Center) {
                    Icon(Icons.Outlined.Add, "Nhóm mới", tint = C.text)
                }
            }
        }
        if (locked) LockedNote()
        RowList {
            groups.forEachIndexed { i, g ->
                val apps = g.packages.filter { it in installed }
                ListRow(first = i == 0, onClick = { onOpen(g.name) }) {
                    IconTile(groupIcon(g.icon), 36.dp)
                    Column(Modifier.weight(1f)) {
                        Text(g.name, color = C.text, fontWeight = FontWeight.Medium)
                        Text("${apps.size} ứng dụng · ${g.domains.size} trang web", color = C.text3, fontSize = 12.5.sp)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy((-6).dp)) { apps.take(4).forEach { AppIcon(it, 22.dp) } }
                    Icon(Icons.Outlined.ChevronRight, null, tint = C.text3)
                }
            }
        }
        Text(
            "Ứng dụng bị chặn sẽ mất mạng. Trang web bị chặn trong các trình duyệt (Chrome, Mi Browser, Edge…). Danh sách có sẵn gồm cả bản quốc tế và bản Trung Quốc của các app phổ biến.",
            color = C.text3, fontSize = 12.5.sp, modifier = Modifier.padding(vertical = 12.dp),
        )
    }

    if (creating) {
        var name by remember { mutableStateOf("") }
        var icon by remember { mutableStateOf("shield") }
        ModalBottomSheet({ creating = false }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = C.panel) {
            Column(Modifier.padding(horizontal = 20.dp).navigationBarsPadding()) {
                Text("Nhóm mới", color = C.text, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(16.dp))
                Label("Tên nhóm")
                OutlinedTextField(
                    name, { name = it }, Modifier.fillMaxWidth(), singleLine = true,
                    placeholder = { Text("Ví dụ: Mua sắm", color = C.text3) }, shape = RoundedCornerShape(10.dp),
                    colors = textFieldColors(),
                )
                Spacer(Modifier.height(16.dp))
                Label("Biểu tượng")
                LazyVerticalGrid(GridCells.Fixed(8), Modifier.height(96.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(GROUP_ICONS) { (key, vector) ->
                        val sel = key == icon
                        Box(
                            Modifier.height(42.dp).clip(RoundedCornerShape(8.dp))
                                .background(if (sel) C.accentSoft else C.bg)
                                .border(1.dp, if (sel) C.accent else C.border, RoundedCornerShape(8.dp))
                                .clickable { icon = key },
                            contentAlignment = Alignment.Center,
                        ) { Icon(vector, key, Modifier.size(19.dp), tint = if (sel) C.text else C.text2) }
                    }
                }
                Spacer(Modifier.height(20.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SecondaryButton("Huỷ", Modifier.weight(1f)) { creating = false }
                    PrimaryButton("Tạo nhóm", Modifier.weight(1f), enabled = name.isNotBlank()) {
                        if (actions.run("Đã tạo nhóm") { Engine.addGroup(it, name, icon) }) {
                            creating = false; onOpen(name.trim())
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun LockedNote() {
    Row(
        Modifier.fillMaxWidth().padding(bottom = 12.dp).clip(RoundedCornerShape(10.dp)).background(C.warningSoft).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Outlined.Lock, null, Modifier.size(16.dp), tint = C.warningText)
        Spacer(Modifier.width(8.dp))
        Text("Đang có phiên hoặc lịch nghiêm ngặt chạy: chỉ thêm được, không bớt được.", color = C.warningText, fontSize = 13.sp)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GroupDetail(group: Group, locked: Boolean, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val actions = LocalActions.current
    val all = remember { Apps.launchable(ctx, refresh = true) }
    val members = all.filter { it.pkg in group.packages }
    var picking by remember { mutableStateOf(false) }
    var draft by remember { mutableStateOf("") }

    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        item {
            Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Quay lại", tint = C.text) }
                IconTile(groupIcon(group.icon), 36.dp)
                Column(Modifier.weight(1f).padding(start = 12.dp)) {
                    Text(group.name, color = C.text, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                    Text("${members.size} ứng dụng · ${group.domains.size} trang web", color = C.text3, fontSize = 12.5.sp)
                }
                if (!locked) {
                    IconButton(onClick = { if (actions.run("Đã xoá nhóm “${group.name}”") { Engine.removeGroup(it, group.name) }) onBack() }) {
                        Icon(Icons.Outlined.DeleteOutline, "Xoá nhóm", tint = C.text3)
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            if (locked) LockedNote()
            Label("Ứng dụng", trailing = "${members.size}")
            SecondaryButton("Thêm ứng dụng", Modifier.fillMaxWidth(), Icons.Outlined.Add) { picking = true }
            Spacer(Modifier.height(8.dp))
        }
        if (members.isEmpty()) {
            item { Text("Nhóm này chưa có ứng dụng nào trên máy.", color = C.text3, fontSize = 13.sp, modifier = Modifier.padding(vertical = 12.dp)) }
        }
        items(members, key = { it.pkg }) { app ->
            Row(
                Modifier.fillMaxWidth().padding(vertical = 2.dp).clip(RoundedCornerShape(10.dp)).background(C.panel)
                    .border(1.dp, C.border, RoundedCornerShape(10.dp)).padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AppIcon(app.pkg, 34.dp)
                Column(Modifier.weight(1f).padding(start = 12.dp)) {
                    Text(app.label, color = C.text, fontWeight = FontWeight.Medium)
                    Text(app.pkg, color = C.text3, fontSize = 11.5.sp, maxLines = 1)
                }
                if (!locked) {
                    IconButton(onClick = { actions.run { Engine.removePackage(it, group.name, app.pkg) } }) {
                        Icon(Icons.Outlined.Close, "Bỏ chặn ${app.label}", Modifier.size(18.dp), tint = C.text3)
                    }
                }
            }
        }
        item {
            Spacer(Modifier.height(20.dp))
            Label("Trang web", trailing = "${group.domains.size}")
            if (!vn.langfocus.block.Blocker.webSupported) {
                Text("Chặn trang web cần Android 10 trở lên.", color = C.warningText, fontSize = 13.sp, modifier = Modifier.padding(bottom = 8.dp))
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    draft, { draft = it }, Modifier.weight(1f), singleLine = true,
                    placeholder = { Text("vd: youtube.com hoặc dán link", color = C.text3) },
                    shape = RoundedCornerShape(10.dp), colors = textFieldColors(),
                )
                PrimaryButton("Thêm", enabled = draft.isNotBlank()) {
                    if (actions.run { Engine.addDomain(it, group.name, draft) }) draft = ""
                }
            }
            Spacer(Modifier.height(8.dp))
        }
        items(group.domains, key = { "d:$it" }) { domain ->
            Row(
                Modifier.fillMaxWidth().padding(vertical = 2.dp).clip(RoundedCornerShape(10.dp)).background(C.panel)
                    .border(1.dp, C.border, RoundedCornerShape(10.dp)).padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SiteIcon(domain)
                Text(domain, color = C.text, modifier = Modifier.weight(1f).padding(start = 12.dp))
                if (!locked) {
                    IconButton(onClick = { actions.run { Engine.removeDomain(it, group.name, domain) } }) {
                        Icon(Icons.Outlined.Close, "Bỏ chặn $domain", Modifier.size(18.dp), tint = C.text3)
                    }
                }
            }
        }
        item {
            Text(
                "Chặn cả tên miền con: chặn facebook.com là chặn luôn m.facebook.com, web.facebook.com…",
                color = C.text3, fontSize = 12.5.sp, modifier = Modifier.padding(top = 8.dp, bottom = 24.dp),
            )
        }
    }

    if (picking) {
        var query by remember { mutableStateOf("") }
        var chosen by remember { mutableStateOf(setOf<String>()) }
        val candidates = all.filter { it.pkg !in group.packages && (query.isBlank() || it.label.contains(query, true) || it.pkg.contains(query, true)) }
        ModalBottomSheet({ picking = false }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = C.panel) {
            Column(Modifier.fillMaxHeight(0.9f).padding(horizontal = 20.dp).navigationBarsPadding()) {
                Text("Thêm vào “${group.name}”", color = C.text, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    query, { query = it }, Modifier.fillMaxWidth(), singleLine = true,
                    leadingIcon = { Icon(Icons.Outlined.Search, null, tint = C.text3) },
                    placeholder = { Text("Tìm ứng dụng", color = C.text3) }, shape = RoundedCornerShape(10.dp),
                    colors = textFieldColors(),
                )
                Spacer(Modifier.height(8.dp))
                LazyColumn(Modifier.weight(1f)) {
                    items(candidates, key = { it.pkg }) { app ->
                        val on = app.pkg in chosen
                        Row(
                            Modifier.fillMaxWidth().clickable { chosen = if (on) chosen - app.pkg else chosen + app.pkg }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            CheckMark(on)
                            Spacer(Modifier.width(12.dp))
                            AppIcon(app.pkg, 32.dp)
                            Text(app.label, color = C.text, modifier = Modifier.padding(start = 12.dp).weight(1f))
                        }
                    }
                }
                Row(Modifier.padding(vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SecondaryButton("Huỷ", Modifier.weight(1f)) { picking = false }
                    PrimaryButton(if (chosen.isEmpty()) "Thêm" else "Thêm ${chosen.size}", Modifier.weight(1f), enabled = chosen.isNotEmpty()) {
                        if (actions.run("Đã thêm ${chosen.size} ứng dụng") { Engine.addPackages(it, group.name, chosen) }) picking = false
                    }
                }
            }
        }
    }
}
