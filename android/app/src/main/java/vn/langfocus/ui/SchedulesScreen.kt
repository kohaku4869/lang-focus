package vn.langfocus.ui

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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import vn.langfocus.model.Engine
import vn.langfocus.model.Schedule
import vn.langfocus.model.Store

val DAY_LABELS = listOf("T2", "T3", "T4", "T5", "T6", "T7", "CN")

fun describeDays(days: List<Int>): String = when (days.sorted()) {
    (0..6).toList() -> "Mỗi ngày"
    listOf(0, 1, 2, 3, 4) -> "Thứ 2 – Thứ 6"
    listOf(5, 6) -> "Cuối tuần"
    else -> days.sorted().joinToString(" · ") { DAY_LABELS[it] }
}

private fun durationLabel(start: String, end: String): String {
    val a = runCatching { Engine.parseHhmm(start) }.getOrDefault(0)
    val b = runCatching { Engine.parseHhmm(end) }.getOrDefault(0)
    var d = b - a
    if (d <= 0) d += 24 * 60
    return if (d % 60 == 0) "${d / 60} giờ" else "${d / 60} giờ ${d % 60} phút"
}

private val EMPTY = Schedule("", true, false, emptyList(), listOf(0, 1, 2, 3, 4), "08:00", "17:30")

@Composable
fun SchedulesScreen() {
    val actions = LocalActions.current
    val config by Store.config.collectAsState()
    rememberNow() // re-evaluate "running" every second
    /** null = closed, -1 = creating, >= 0 = editing that index */
    var editing by remember { mutableStateOf<Int?>(null) }

    val frozen = config.schedules.filter { Engine.scheduleFrozen(it) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
        ScreenHeader(
            "Lịch chặn",
            "${config.schedules.count { it.enabled }} / ${config.schedules.size} lịch đang bật",
        ) {
            IconButton(onClick = { editing = -1 }) {
                Box(Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)).background(C.accent), contentAlignment = Alignment.Center) {
                    Icon(Icons.Outlined.Add, "Lịch mới", tint = Color.White)
                }
            }
        }

        if (frozen.isNotEmpty()) {
            Row(
                Modifier.fillMaxWidth().padding(bottom = 12.dp).clip(RoundedCornerShape(10.dp)).background(C.warningSoft).padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Outlined.Lock, null, Modifier.size(16.dp), tint = C.warningText)
                Text(
                    "  Lịch nghiêm ngặt ${frozen.joinToString { "“${it.name}”" }} đang chạy nên tạm bị khoá.",
                    color = C.warningText, fontSize = 13.sp,
                )
            }
        }

        config.schedules.forEachIndexed { i, s ->
            val active = Engine.scheduleActive(s)
            val isFrozen = Engine.scheduleFrozen(s)
            Panel(Modifier.padding(bottom = 10.dp)) {
                Row(verticalAlignment = Alignment.Top) {
                    Column(Modifier.weight(1f)) {
                        Text(s.name, color = if (s.enabled) C.text else C.text2, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                        Text(
                            "${s.start} – ${s.end} · ${durationLabel(s.start, s.end)}",
                            color = if (s.enabled) C.text2 else C.text3, fontSize = 13.sp, modifier = Modifier.padding(top = 2.dp),
                        )
                        Text(describeDays(s.days), color = C.text3, fontSize = 13.sp)
                    }
                    LangSwitch(s.enabled, enabled = !isFrozen) { v ->
                        actions.run(if (v) "Đã bật “${s.name}”" else "Đã tắt “${s.name}”") { Engine.setScheduleEnabled(it, i, v) }
                    }
                }
                if (active || s.strict) {
                    Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (active) Badge("Đang chạy", C.success, C.successSoft)
                        if (s.strict) Badge("Nghiêm ngặt", C.warningText, C.warningSoft, Icons.Outlined.Lock)
                    }
                }
                Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        s.groups.joinToString(" · "),
                        color = C.text3, fontSize = 12.5.sp, modifier = Modifier.weight(1f), maxLines = 2,
                    )
                    IconButton(onClick = { editing = i }, enabled = !isFrozen) {
                        Icon(Icons.Outlined.Edit, "Sửa lịch", Modifier.size(19.dp), tint = if (isFrozen) C.text3.copy(alpha = 0.4f) else C.text2)
                    }
                    IconButton(onClick = { actions.run("Đã xoá lịch") { Engine.removeSchedule(it, i) } }, enabled = !isFrozen) {
                        Icon(Icons.Outlined.DeleteOutline, "Xoá lịch", Modifier.size(20.dp), tint = if (isFrozen) C.text3.copy(alpha = 0.4f) else C.text2)
                    }
                }
            }
        }

        Text(
            "Mọi lịch đều sửa, tắt, xoá được, trừ lịch nghiêm ngặt trong lúc nó đang chạy. Lịch qua đêm (ví dụ 23:00 – 06:30) được tính theo ngày bắt đầu.",
            color = C.text3, fontSize = 12.5.sp, modifier = Modifier.padding(top = 4.dp, bottom = 24.dp),
        )
    }

    editing?.let { idx ->
        val initial = if (idx >= 0) config.schedules[idx] else EMPTY.copy(groups = config.groups.map { it.name })
        ScheduleEditor(
            title = if (idx >= 0) "Sửa lịch" else "Lịch mới",
            initial = initial,
            groupNames = config.groups.map { it.name to it.icon },
            onDismiss = { editing = null },
            onSave = { s ->
                val ok = if (idx >= 0) actions.run("Đã lưu thay đổi") { Engine.updateSchedule(it, idx, s) }
                else actions.run("Đã tạo lịch") { Engine.addSchedule(it, s) }
                if (ok) editing = null
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ScheduleEditor(
    title: String,
    initial: Schedule,
    groupNames: List<Pair<String, String>>,
    onDismiss: () -> Unit,
    onSave: (Schedule) -> Unit,
) {
    var s by remember { mutableStateOf(initial) }
    var pickTime by remember { mutableStateOf<String?>(null) } // "start" | "end"
    ModalBottomSheet(onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = C.panel) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).navigationBarsPadding()) {
            Text(title, color = C.text, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(16.dp))

            Label("Tên lịch")
            OutlinedTextField(
                s.name, { s = s.copy(name = it) }, Modifier.fillMaxWidth(), singleLine = true,
                placeholder = { Text("Ví dụ: Giờ làm việc", color = C.text3) },
                shape = RoundedCornerShape(10.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = C.accent, unfocusedBorderColor = C.borderStrong,
                    focusedContainerColor = C.bg, unfocusedContainerColor = C.bg,
                ),
            )

            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                TimeBox("Bắt đầu", s.start, Modifier.weight(1f)) { pickTime = "start" }
                TimeBox("Kết thúc", s.end, Modifier.weight(1f)) { pickTime = "end" }
            }

            Spacer(Modifier.height(16.dp))
            Label("Lặp lại")
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                DAY_LABELS.forEachIndexed { i, d ->
                    val on = i in s.days
                    Box(
                        Modifier.weight(1f).height(38.dp).clip(RoundedCornerShape(8.dp))
                            .background(if (on) C.accent else C.bg)
                            .border(1.dp, if (on) C.accent else C.border, RoundedCornerShape(8.dp))
                            .clickable { s = s.copy(days = if (on) s.days - i else s.days + i) },
                        contentAlignment = Alignment.Center,
                    ) { Text(d, color = if (on) Color.White else C.text2, fontSize = 13.sp, fontWeight = FontWeight.Medium) }
                }
            }

            Spacer(Modifier.height(16.dp))
            Label("Nhóm cần chặn")
            RowList {
                groupNames.forEachIndexed { i, (name, icon) ->
                    ListRow(first = i == 0, onClick = {
                        s = s.copy(groups = if (name in s.groups) s.groups - name else s.groups + name)
                    }) {
                        CheckMark(name in s.groups)
                        IconTile(groupIcon(icon))
                        Text(name, color = C.text, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(C.bg)
                    .border(1.dp, C.border, RoundedCornerShape(10.dp)).padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f).padding(end = 12.dp)) {
                    Text("Chế độ nghiêm ngặt", color = C.text, fontWeight = FontWeight.SemiBold)
                    Text(
                        "Trong khung giờ của lịch này, không thể tắt, sửa hay xoá nó, cũng không thể bớt ứng dụng khỏi danh sách chặn.",
                        color = C.text2, fontSize = 12.5.sp,
                    )
                }
                LangSwitch(s.strict) { s = s.copy(strict = it) }
            }

            Spacer(Modifier.height(20.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SecondaryButton("Huỷ", Modifier.weight(1f), onClick = onDismiss)
                PrimaryButton(if (title == "Lịch mới") "Tạo lịch" else "Lưu", Modifier.weight(1f), enabled = s.groups.isNotEmpty() && s.days.isNotEmpty()) {
                    onSave(s)
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }

    pickTime?.let { which ->
        val current = if (which == "start") s.start else s.end
        TimeDialog(current, onDismiss = { pickTime = null }) { v ->
            s = if (which == "start") s.copy(start = v) else s.copy(end = v)
            pickTime = null
        }
    }
}

@Composable
private fun TimeBox(label: String, value: String, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier.clip(RoundedCornerShape(10.dp)).background(C.bg).border(1.dp, C.borderStrong, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        Text(label, color = C.text3, fontSize = 12.sp)
        Text(value, color = C.text, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimeDialog(value: String, onDismiss: () -> Unit, onPick: (String) -> Unit) {
    val minutes = runCatching { Engine.parseHhmm(value) }.getOrDefault(8 * 60)
    val state = rememberTimePickerState(minutes / 60, minutes % 60, is24Hour = true)
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = C.panel,
        confirmButton = {
            TextButton(onClick = { onPick("%02d:%02d".format(state.hour, state.minute)) }) { Text("Chọn", color = C.text) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Huỷ", color = C.text2) } },
        text = {
            TimePicker(
                state,
                colors = TimePickerDefaults.colors(clockDialColor = C.bg, selectorColor = C.accent),
            )
        },
    )
}
