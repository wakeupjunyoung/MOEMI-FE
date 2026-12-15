package com.example.moemi.feature.schedule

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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import com.example.moemi.data.remote.ChecklistSummary
import com.example.moemi.data.remote.RepeatType
import com.example.moemi.ui.components.AppCard
import com.example.moemi.ui.components.AppIcons
import com.example.moemi.ui.components.ClickableIcon
import com.example.moemi.ui.components.HorizontalLine
import com.example.moemi.ui.theme.Background
import com.example.moemi.ui.theme.Border
import com.example.moemi.ui.theme.CautionDot
import com.example.moemi.ui.theme.CautionFg
import com.example.moemi.ui.theme.Primary
import com.example.moemi.ui.theme.PrimarySoft
import com.example.moemi.ui.theme.TextPrimary
import com.example.moemi.ui.theme.TextSecondary
import com.example.moemi.ui.theme.TextTertiary
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

private val ShortTime = DateTimeFormatter.ofPattern("HH:mm")
private val DateFormat = DateTimeFormatter.ofPattern("M월 d일 (E)", Locale.KOREAN)

/** 기능 5 — 일정 상세. 수정·삭제하고, 연결된 준비물 체크리스트(기능 2)로 간다. */
@Composable
fun ScheduleDetailScreen(
    state: ScheduleState,
    scheduleId: Long,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onOpenChecklist: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var confirmDelete by remember { mutableStateOf(false) }
    LaunchedEffect(scheduleId) {
        state.openDetail(scheduleId)
        if (state.reminderSettings == null) state.loadReminderSettings()
    }
    val schedule = state.detail?.takeIf { it.id == scheduleId }
    // 준비 시작·출발 시각과 체크리스트 요약은 타임라인 응답에 있다.
    val onTimeline = state.timeline?.schedules?.firstOrNull { it.scheduleId == scheduleId }

    Column(modifier.fillMaxSize().background(Background).statusBarsPadding()) {
        Row(
            Modifier.fillMaxWidth().padding(start = 6.dp, end = 20.dp, top = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ClickableIcon(AppIcons.Back, TextPrimary, onClick = onBack, contentDescription = "뒤로")
            Text("일정", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
        }

        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
        ) {
            state.error?.let { Text(it, fontSize = 13.sp, color = CautionFg, modifier = Modifier.padding(start = 4.dp, top = 10.dp)) }
            if (schedule == null) {
                if (state.error == null) Text("불러오는 중…", fontSize = 14.sp, color = TextSecondary, modifier = Modifier.padding(start = 4.dp, top = 16.dp))
                return@Column
            }
            val date = state.detailDate
            val start = LocalTime.parse(schedule.startTime)
            val end = schedule.endTime?.let(LocalTime::parse)

            Spacer(Modifier.height(14.dp))
            Text(schedule.title, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = TextPrimary, modifier = Modifier.padding(start = 4.dp))
            Spacer(Modifier.height(4.dp))
            Text(
                "${date.format(DateFormat)} · ${start.format(ShortTime)}" +
                    (end?.let { " – " + ScheduleState.endLabel(it, schedule.endsNextDay) } ?: ""),
                fontSize = 14.sp,
                color = TextSecondary,
                modifier = Modifier.padding(start = 4.dp)
            )

            schedule.conflicts.forEach {
                Text(
                    it.message,
                    fontSize = 12.sp,
                    color = CautionFg,
                    modifier = Modifier.padding(top = 10.dp).fillMaxWidth().clip(RoundedCornerShape(10.dp)).padding(horizontal = 4.dp)
                )
            }

            Spacer(Modifier.height(14.dp))
            AppCard {
                InfoRow("장소", schedule.place ?: "없음")
                InfoRow("반복", schedule.repeatType.label + if (schedule.repeatType != RepeatType.NONE && schedule.repeatUntil != null) " (${schedule.repeatUntil}까지)" else "")
                InfoRow("이동", schedule.travelMinutes?.takeIf { it > 0 }?.let { "약 ${it}분" + (schedule.travelMode?.let { m -> " · ${m.label}" } ?: "") } ?: "없음")
                InfoRow("준비", schedule.prepMinutes?.takeIf { it > 0 }?.let { "${it}분" } ?: "없음")
                InfoRow("알림", detailReminder(state), divider = schedule.memo != null)
                schedule.memo?.let { InfoRow("메모", it, divider = false) }
            }

            onTimeline?.let { t ->
                val prep = java.time.LocalDateTime.parse(t.prepStartAt).toLocalTime()
                val depart = java.time.LocalDateTime.parse(t.departAt).toLocalTime()
                if (prep != start || depart != start) {
                    Text(
                        buildString {
                            if (prep != depart) append("${prep.format(ShortTime)} 준비 시작 · ")
                            append("${depart.format(ShortTime)} 출발")
                        },
                        modifier = Modifier
                            .padding(top = 12.dp)
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(PrimarySoft)
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        fontSize = 13.sp,
                        color = Primary
                    )
                }
            }

            Spacer(Modifier.height(12.dp))
            AppCard {
                Row(
                    Modifier.fillMaxWidth().clickable(onClick = onOpenChecklist).padding(horizontal = 16.dp, vertical = 15.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("준비물 체크리스트", fontSize = 15.sp, color = TextPrimary, modifier = Modifier.weight(1f))
                    Text(checklistText(onTimeline?.checklist), fontSize = 13.sp, color = TextSecondary)
                    Icon(AppIcons.ChevronRight, contentDescription = null, tint = TextTertiary, modifier = Modifier.size(18.dp))
                }
            }
            Spacer(Modifier.height(16.dp))
        }

        if (schedule != null) {
            Row(
                Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 16.dp, end = 16.dp, bottom = 16.dp, top = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val shape = RoundedCornerShape(14.dp)
                Box(
                    Modifier.weight(1f).height(52.dp).clip(shape).background(Color.White).border(1.dp, Border, shape)
                        .clickable { confirmDelete = true },
                    contentAlignment = Alignment.Center
                ) {
                    Text("삭제", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = CautionDot)
                }
                Box(
                    Modifier.weight(1.65f).height(52.dp).clip(shape).background(Primary)
                        .clickable { state.edit(schedule.id, onReady = onEdit) },
                    contentAlignment = Alignment.Center
                ) {
                    Text("수정", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Color.White)
                }
            }
        }
    }

    if (confirmDelete) {
        val repeating = state.detail?.repeatType?.let { it != RepeatType.NONE } == true
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("일정을 삭제할까요?") },
            text = { Text(if (repeating) "반복 일정은 모든 날짜에서 삭제되고, 예약된 알림도 취소돼요." else "예약된 알림도 함께 취소돼요.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    state.delete(scheduleId, onDeleted = onBack)
                }) { Text("삭제", color = CautionDot) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("취소") } }
        )
    }
}

private fun detailReminder(state: ScheduleState): String {
    val s = state.detail ?: return ""
    val settings = state.reminderSettings
    val followsDefault = s.reminderEnabled == null && s.reminderAnchor == null && s.reminderOffsetsMinutes.isEmpty()
    val enabled = s.reminderEnabled ?: settings?.enabled ?: true
    if (!enabled) return "끔"
    val anchor = s.reminderAnchor ?: settings?.anchor
    val offsets = s.reminderOffsetsMinutes.ifEmpty { settings?.defaultOffsetsMinutes.orEmpty() }
    val text = listOfNotNull(anchor?.label, offsets.joinToString(", ") { offsetLabel(it) }.ifEmpty { null }).joinToString(" ")
    return if (followsDefault) "기본 · $text" else text
}

private fun checklistText(checklist: ChecklistSummary?): String = when {
    checklist == null -> "열어서 준비물 확인"
    checklist.totalCount == 0 -> "준비물 없음"
    checklist.remainingCount == 0 -> "모두 챙겼어요"
    else -> "${checklist.remainingCount}개 남음"
}

@Composable
private fun InfoRow(label: String, value: String, divider: Boolean = true) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 46.dp).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, modifier = Modifier.width(56.dp), fontSize = 12.sp, color = TextSecondary)
        Text(value, fontSize = 15.sp, color = TextPrimary)
    }
    if (divider) HorizontalLine(Modifier.padding(horizontal = 16.dp))
}
