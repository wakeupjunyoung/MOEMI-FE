package com.example.moemi.feature.schedule

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.moemi.data.remote.ReminderAnchor
import com.example.moemi.reminder.ReminderSync
import com.example.moemi.ui.components.AppCard
import com.example.moemi.ui.components.AppChip
import com.example.moemi.ui.components.AppIcons
import com.example.moemi.ui.components.ClickableIcon
import com.example.moemi.ui.components.DashedAddButton
import com.example.moemi.ui.components.HorizontalLine
import com.example.moemi.ui.theme.Background
import com.example.moemi.ui.theme.CautionFg
import com.example.moemi.ui.theme.MoemiTheme
import com.example.moemi.ui.theme.Primary
import com.example.moemi.ui.theme.TextPrimary
import com.example.moemi.ui.theme.TextSecondary
import com.example.moemi.ui.theme.TextTertiary
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val PreviewBg = Color(0xFFEEF0F4)
private val ShortTime = DateTimeFormatter.ofPattern("HH:mm")
private val FireTime = DateTimeFormatter.ofPattern("M/d (E) HH:mm", Locale.KOREAN)
private val DateFormat = DateTimeFormatter.ofPattern("M월 d일", Locale.KOREAN)

/** 서버 규칙: 알림 시점은 최대 5개, 0분 ~ 7일 전 */
private const val MAX_OFFSETS = 5
private const val MAX_OFFSET_MINUTES = 7 * 24 * 60

/**
 * 기능 6 — 일정 준비 알림 설정.
 * - 이 일정의 알림: 고치고 있는 일정에만 적용 (일정을 저장할 때 같이 저장된다)
 * - 기본 알림: 자기 설정이 없는 모든 일정에 적용 (바로 서버에 저장)
 * - 예정된 알림: 서버가 계산해 휴대폰에 예약해 둔 알림
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReminderSettingsScreen(state: ScheduleState, onBack: () -> Unit, modifier: Modifier = Modifier) {
    val draft = state.draft
    val settings = state.reminderSettings
    val upcoming by ReminderSync.state.collectAsState()
    var customFor by remember { mutableStateOf<((Int) -> Unit)?>(null) }

    LaunchedEffect(Unit) { state.loadReminderSettings() }

    // 이 일정에 실제로 적용될 값 (자기 설정이 없으면 기본 설정)
    val enabled = draft?.reminderEnabled ?: settings?.enabled ?: true
    val anchor = draft?.reminderAnchor ?: settings?.anchor ?: ReminderAnchor.DEPARTURE
    val offsets = draft?.reminderOffsets.orEmpty().ifEmpty { settings?.defaultOffsetsMinutes.orEmpty() }

    /** 무엇이든 바꾸면 그때부터 이 일정만의 설정이 된다. */
    fun updateOwn(enabled: Boolean = draft?.reminderEnabled ?: settings?.enabled ?: true, anchor: ReminderAnchor = draft?.reminderAnchor ?: settings?.anchor ?: ReminderAnchor.DEPARTURE, offsets: List<Int>) {
        state.update { it.copy(reminderEnabled = enabled, reminderAnchor = anchor, reminderOffsets = offsets.sortedDescending()) }
    }

    Column(
        modifier
            .fillMaxSize()
            .background(Background)
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 24.dp)
    ) {
        // 헤더
        Row(Modifier.fillMaxWidth().padding(start = 6.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            ClickableIcon(AppIcons.Back, TextPrimary, onClick = onBack, contentDescription = "뒤로")
            Text("알림 설정", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
        }

        Column(Modifier.padding(horizontal = 16.dp)) {
            state.error?.let { Text(it, fontSize = 13.sp, color = CautionFg, modifier = Modifier.padding(start = 4.dp, top = 10.dp)) }

            // 알림 미리보기: 고치고 있는 일정이 있으면 그 일정, 없으면 다음에 울릴 알림
            val previewTitle: String?
            val previewBody: String?
            if (draft?.start != null && draft.title.isNotBlank()) {
                val first = offsets.firstOrNull()
                previewTitle = "${draft.start.format(ShortTime)} ${draft.title} · " +
                    if (!enabled || first == null) "알림 없음" else "${anchor.label} ${offsetLabel(first)}"
                previewBody = listOfNotNull(
                    draft.place.ifBlank { null }?.let { "장소: $it" },
                    draft.departAt?.takeIf { draft.travelMinutes > 0 }?.let { "${it.format(ShortTime)} 출발" },
                ).joinToString(" · ").ifEmpty { "준비물을 확인해 보세요" }
            } else {
                val next = upcoming.reminders.firstOrNull()
                previewTitle = next?.notificationTitle
                previewBody = next?.notificationBody
            }
            if (previewTitle != null) {
                Text(
                    "알림 미리보기",
                    modifier = Modifier.padding(start = 4.dp, top = 14.dp, bottom = 8.dp),
                    fontSize = 12.sp,
                    color = TextSecondary
                )
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(PreviewBg)
                        .padding(14.dp)
                ) {
                    Box(
                        Modifier.size(38.dp).clip(RoundedCornerShape(10.dp)).background(Primary),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("생", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Row {
                            Text("생활도우미", fontSize = 12.sp, color = TextSecondary, modifier = Modifier.weight(1f))
                            Text("지금", fontSize = 12.sp, color = TextTertiary)
                        }
                        Spacer(Modifier.height(2.dp))
                        Text(previewTitle, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                        previewBody?.let {
                            Spacer(Modifier.height(2.dp))
                            Text(it, fontSize = 12.sp, color = TextSecondary)
                        }
                    }
                }
            }

            // 이 일정의 알림
            if (draft != null) {
                SectionHeader(
                    "이 일정의 알림",
                    listOfNotNull(draft.title.ifBlank { null }, draft.date?.format(DateFormat), draft.start?.format(ShortTime)).joinToString(" · ")
                )
                AppCard {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("알림 받기", fontSize = 15.sp, color = TextPrimary, modifier = Modifier.weight(1f))
                        Switch(
                            checked = enabled,
                            onCheckedChange = { updateOwn(enabled = it, offsets = offsets) },
                            colors = SwitchDefaults.colors(checkedTrackColor = Primary, checkedThumbColor = Color.White)
                        )
                    }
                    HorizontalLine(Modifier.padding(horizontal = 16.dp))
                    OffsetEditor(
                        enabled = enabled,
                        anchor = anchor,
                        offsets = offsets,
                        onAnchor = { updateOwn(anchor = it, offsets = offsets) },
                        onOffsets = { updateOwn(offsets = it) },
                        onCustom = { customFor = { m -> updateOwn(offsets = (offsets + m).distinct()) } },
                    )
                    HorizontalLine(Modifier.padding(horizontal = 16.dp))
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            if (draft.followsDefaultReminder) "기본 알림 설정을 따르고 있어요" else "이 일정만 따로 설정했어요",
                            fontSize = 12.sp,
                            color = TextSecondary,
                            modifier = Modifier.weight(1f)
                        )
                        if (!draft.followsDefaultReminder) {
                            Text(
                                "기본값으로",
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable { state.update { it.copy(reminderEnabled = null, reminderAnchor = null, reminderOffsets = emptyList()) } }
                                    .padding(4.dp),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = Primary
                            )
                        }
                    }
                }
                Text(
                    "일정을 저장할 때 같이 저장돼요",
                    modifier = Modifier.padding(start = 4.dp, top = 8.dp),
                    fontSize = 11.sp,
                    color = TextTertiary
                )
            }

            // 기본 알림
            SectionHeader("기본 알림", "따로 설정하지 않은 일정에 적용")
            AppCard {
                if (settings == null) {
                    Text("불러오는 중…", modifier = Modifier.padding(16.dp), fontSize = 14.sp, color = TextSecondary)
                } else {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("일정 준비 알림 받기", fontSize = 15.sp, color = TextPrimary, modifier = Modifier.weight(1f))
                        Switch(
                            checked = settings.enabled,
                            onCheckedChange = { state.saveReminderSettings(it, settings.anchor, settings.defaultOffsetsMinutes) },
                            colors = SwitchDefaults.colors(checkedTrackColor = Primary, checkedThumbColor = Color.White)
                        )
                    }
                    HorizontalLine(Modifier.padding(horizontal = 16.dp))
                    OffsetEditor(
                        enabled = settings.enabled,
                        anchor = settings.anchor,
                        offsets = settings.defaultOffsetsMinutes,
                        onAnchor = { state.saveReminderSettings(settings.enabled, it, settings.defaultOffsetsMinutes) },
                        // 기본 알림은 시점이 하나 이상 있어야 한다.
                        onOffsets = { if (it.isNotEmpty()) state.saveReminderSettings(settings.enabled, settings.anchor, it) },
                        onCustom = {
                            customFor = { m ->
                                state.saveReminderSettings(settings.enabled, settings.anchor, (settings.defaultOffsetsMinutes + m).distinct())
                            }
                        },
                    )
                }
            }
            Text(
                "각 일정에서 따로 바꿀 수 있어요 · 기본 알림은 시점이 하나 이상 있어야 해요",
                modifier = Modifier.padding(start = 4.dp, top = 8.dp),
                fontSize = 11.sp,
                color = TextTertiary
            )

            // 예정된 알림
            SectionHeader("예정된 알림", "앞으로 7일")
            AppCard {
                if (upcoming.reminders.isEmpty()) {
                    Text("예정된 알림이 없어요", modifier = Modifier.padding(16.dp), fontSize = 14.sp, color = TextSecondary)
                }
                upcoming.reminders.take(10).forEachIndexed { i, reminder ->
                    if (i > 0) HorizontalLine(Modifier.padding(horizontal = 16.dp))
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 13.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(AppIcons.Bell, contentDescription = null, tint = Primary, modifier = Modifier.size(22.dp))
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(reminder.fireAt.format(FireTime), fontSize = 13.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                            Text(reminder.notificationTitle, fontSize = 13.sp, color = TextSecondary)
                        }
                    }
                }
            }
            Text(
                "알림 권한이 꺼져 있어도 여기서 확인할 수 있어요",
                modifier = Modifier.fillMaxWidth().padding(top = 18.dp),
                textAlign = TextAlign.Center,
                fontSize = 11.sp,
                color = TextTertiary
            )
        }
    }

    customFor?.let { onAdd ->
        CustomOffsetDialog(
            onDismiss = { customFor = null },
            onConfirm = { minutes ->
                onAdd(minutes)
                customFor = null
            }
        )
    }
}

/** 기준(출발/시작)과 알림 시점 여러 개 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OffsetEditor(
    enabled: Boolean,
    anchor: ReminderAnchor,
    offsets: List<Int>,
    onAnchor: (ReminderAnchor) -> Unit,
    onOffsets: (List<Int>) -> Unit,
    onCustom: () -> Unit,
) {
    Column(Modifier.padding(16.dp)) {
        Text("기준", fontSize = 12.sp, color = TextSecondary)
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ReminderAnchor.entries.forEach { a ->
                AppChip("${a.label} 전", enabled && a == anchor, { if (enabled) onAnchor(a) })
            }
        }
        Spacer(Modifier.height(14.dp))
        Text("알림 시점 · 여러 개 선택할 수 있어요 (최대 $MAX_OFFSETS 개)", fontSize = 12.sp, color = TextSecondary)
        Spacer(Modifier.height(10.dp))
        val options = (ReminderPresets + offsets).distinct().sortedDescending()
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            options.forEach { minutes ->
                val selected = minutes in offsets
                AppChip(
                    offsetLabel(minutes),
                    selected = enabled && selected,
                    onClick = {
                        if (!enabled) return@AppChip
                        if (selected) onOffsets(offsets - minutes)
                        else if (offsets.size < MAX_OFFSETS) onOffsets(offsets + minutes)
                    }
                )
            }
            DashedAddButton(
                "+ 직접 입력",
                onClick = onCustom,
                enabled = enabled && offsets.size < MAX_OFFSETS,
                modifier = Modifier.width(96.dp).height(32.dp)
            )
        }
    }
}

@Composable
private fun SectionHeader(title: String, trailing: String?) {
    Row(
        Modifier.fillMaxWidth().padding(start = 4.dp, top = 22.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = TextPrimary, modifier = Modifier.weight(1f))
        trailing?.let { Text(it, fontSize = 11.sp, color = TextTertiary) }
    }
}

@Composable
private fun CustomOffsetDialog(onDismiss: () -> Unit, onConfirm: (Int) -> Unit) {
    var text by remember { mutableStateOf("") }
    val minutes = text.toIntOrNull()?.takeIf { it in 0..MAX_OFFSET_MINUTES }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("알림 시점 직접 입력") },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it.filter(Char::isDigit).take(5) },
                label = { Text("몇 분 전에 알릴까요? (최대 7일 = 10080분)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
            )
        },
        confirmButton = {
            TextButton(onClick = { minutes?.let(onConfirm) }, enabled = minutes != null) { Text("추가") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("취소") } }
    )
}

@Preview(showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun ReminderSettingsPreview() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    MoemiTheme { ReminderSettingsScreen(remember { ScheduleState(LocalDate.now(), context, scope) }, onBack = {}) }
}
