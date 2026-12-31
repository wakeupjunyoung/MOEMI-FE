package com.example.moemi.feature.schedule

import android.Manifest
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.moemi.data.remote.RepeatType
import com.example.moemi.data.remote.TravelMode
import com.example.moemi.ui.components.AppCard
import com.example.moemi.ui.components.AppChip
import com.example.moemi.ui.components.AppIcons
import com.example.moemi.ui.components.ClickableIcon
import com.example.moemi.ui.components.HorizontalLine
import com.example.moemi.ui.theme.Background
import com.example.moemi.ui.theme.Border
import com.example.moemi.ui.theme.BorderStrong
import com.example.moemi.ui.theme.CautionBg
import com.example.moemi.ui.theme.CautionFg
import com.example.moemi.ui.theme.MoemiTheme
import com.example.moemi.ui.theme.NormalBg
import com.example.moemi.ui.theme.NormalDot
import com.example.moemi.ui.theme.NormalFg
import com.example.moemi.ui.theme.Primary
import com.example.moemi.ui.theme.PrimarySoft
import com.example.moemi.ui.theme.TextPrimary
import com.example.moemi.ui.theme.TextSecondary
import com.example.moemi.ui.theme.TextTertiary
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

private val TimeFormat = DateTimeFormatter.ofPattern("a h:mm", Locale.KOREAN)
private val ShortTime = DateTimeFormatter.ofPattern("HH:mm")
private val DateFormat = DateTimeFormatter.ofPattern("M월 d일 (E)", Locale.KOREAN)

/** 지금 열려 있는 입력 창 */
private enum class EditDialog { TITLE, PLACE, TRAVEL, PREP }

/**
 * 기능 5B — 새 일정 (자연어 입력 → 서버가 정리) / 일정 수정.
 * 정리된 값은 제안일 뿐이라 사용자가 확인하고 고친 뒤에만 저장한다.
 */
@Composable
fun NewScheduleScreen(
    state: ScheduleState,
    onBack: () -> Unit,
    onOpenReminder: () -> Unit,
    onSaved: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val draft = state.draft
    val editing = draft?.id != null
    var sentence by rememberSaveable { mutableStateOf("") }
    var dialog by remember { mutableStateOf<EditDialog?>(null) }
    val context = LocalContext.current

    LaunchedEffect(Unit) { if (state.reminderSettings == null) state.loadReminderSettings() }

    Column(modifier.fillMaxSize().background(Background).statusBarsPadding()) {
        // 헤더
        Row(
            Modifier.fillMaxWidth().padding(start = 6.dp, end = 20.dp, top = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ClickableIcon(AppIcons.Back, TextPrimary, onClick = onBack, contentDescription = "뒤로")
            Text(if (editing) "일정 수정" else "새 일정", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
            Spacer(Modifier.weight(1f))
            Text(
                "취소",
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onBack).padding(6.dp),
                fontSize = 14.sp,
                color = TextSecondary
            )
        }

        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
        ) {
            if (!editing) {
                Text(
                    "말로 입력하기",
                    modifier = Modifier.padding(start = 4.dp, top = 14.dp, bottom = 8.dp),
                    fontSize = 12.sp,
                    color = TextSecondary
                )
                SentenceInput(
                    sentence,
                    parsing = state.parsing,
                    onChange = { sentence = it.take(200) },
                    onSend = { if (sentence.isNotBlank()) state.parse(sentence) }
                )
            }

            state.error?.let {
                Text(it, fontSize = 13.sp, color = CautionFg, modifier = Modifier.padding(start = 4.dp, top = 10.dp))
            }

            if (draft == null) {
                Text(
                    "예: \"내일 오후 2시에 광주송정역에서 동아리 모임\"\n문장 없이 바로 쓰려면 아래 '직접 입력'을 누르세요",
                    modifier = Modifier.padding(start = 4.dp, top = 12.dp),
                    fontSize = 12.sp,
                    color = TextTertiary
                )
            } else {
                Spacer(Modifier.height(16.dp))
                DraftEditor(
                    state = state,
                    draft = draft,
                    fromSentence = !editing && (draft.notes.isNotEmpty() || draft.missing.isNotEmpty() || sentence.isNotBlank()),
                    onEdit = { dialog = it },
                )

                Spacer(Modifier.height(12.dp))
                AppCard {
                    Row(
                        Modifier.fillMaxWidth().clickable(onClick = onOpenReminder).padding(horizontal = 14.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(AppIcons.Bell, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(22.dp))
                        Spacer(Modifier.width(10.dp))
                        Text("알림", fontSize = 14.sp, color = TextPrimary)
                        Spacer(Modifier.weight(1f))
                        Text(reminderSummary(draft, state), fontSize = 13.sp, color = TextSecondary)
                        Icon(AppIcons.ChevronRight, contentDescription = null, tint = TextTertiary, modifier = Modifier.size(18.dp))
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }

        // 하단 버튼
        Row(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 16.dp, end = 16.dp, bottom = 16.dp, top = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val shape = RoundedCornerShape(14.dp)
            if (!editing) {
                Box(
                    Modifier
                        .weight(1f)
                        .height(52.dp)
                        .clip(shape)
                        .background(Color.White)
                        .border(1.dp, BorderStrong, shape)
                        .clickable { state.newDraft() },
                    contentAlignment = Alignment.Center
                ) {
                    Text("직접 입력", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                }
            }
            val canSave = draft?.canSave == true && !state.saving
            Box(
                Modifier
                    .weight(1.65f)
                    .height(52.dp)
                    .clip(shape)
                    .background(if (canSave) Primary else Primary.copy(alpha = 0.4f))
                    .clickable(enabled = canSave) { state.save(onSaved = onSaved) },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    when {
                        state.saving -> "저장하는 중…"
                        editing -> "저장"
                        else -> "확인 후 저장"
                    },
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            }
        }
    }

    draft?.let { d -> DraftDialogs(state, d, dialog, onDismiss = { dialog = null }) }
    ConflictDialog(state, onSaved)
}

/** 타임라인을 두 번 탭해 고른 시간대로 바로 쓰는 직접 입력 창. 문장 입력 없이 항목만 고친다. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DirectInputSheet(state: ScheduleState, onDismiss: () -> Unit, onSaved: () -> Unit) {
    val draft = state.draft ?: return
    var dialog by remember { mutableStateOf<EditDialog?>(null) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, containerColor = Background) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, bottom = 16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("새 일정", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                Spacer(Modifier.weight(1f))
                Text(
                    "취소",
                    modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onDismiss).padding(6.dp),
                    fontSize = 14.sp,
                    color = TextSecondary
                )
            }
            state.error?.let { Text(it, fontSize = 13.sp, color = CautionFg, modifier = Modifier.padding(top = 6.dp)) }
            Spacer(Modifier.height(12.dp))
            DraftEditor(state, draft, fromSentence = false, onEdit = { dialog = it })
            Spacer(Modifier.height(16.dp))
            val canSave = draft.canSave && !state.saving
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (canSave) Primary else Primary.copy(alpha = 0.4f))
                    .clickable(enabled = canSave) { state.save(onSaved = onSaved) },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    when {
                        state.saving -> "저장하는 중…"
                        draft.title.isBlank() -> "제목을 입력해 주세요"
                        else -> "저장"
                    },
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            }
        }
    }
    DraftDialogs(state, draft, dialog, onDismiss = { dialog = null })
    ConflictDialog(state, onSaved)
}

/** 항목 카드와 날짜·시각 고르기 */
@Composable
private fun DraftEditor(state: ScheduleState, draft: ScheduleDraft, fromSentence: Boolean, onEdit: (EditDialog) -> Unit) {
    val context = LocalContext.current
    DraftCard(
        draft = draft,
        fromSentence = fromSentence,
        onEdit = onEdit,
        onPickDate = {
            val d = draft.date ?: state.selectedDate
            DatePickerDialog(context, { _, y, m, day -> state.update { it.copy(date = LocalDate.of(y, m + 1, day), missing = it.missing - "date") } },
                d.year, d.monthValue - 1, d.dayOfMonth).show()
        },
        onPickStart = {
            val t = draft.start ?: LocalTime.of(9, 0)
            TimePickerDialog(context, { _, h, m -> state.update { it.copy(start = LocalTime.of(h, m), missing = it.missing - "startTime") } },
                t.hour, t.minute, true).show()
        },
        onChooseStart = { time -> state.update { it.copy(start = time, startOptions = emptyList()) } },
        onPickEnd = {
            val t = draft.end ?: (draft.start ?: LocalTime.of(9, 0)).plusHours(1)
            TimePickerDialog(context, { _, h, m -> state.update { it.copy(end = LocalTime.of(h, m)) } }, t.hour, t.minute, true).show()
        },
        onClearEnd = { state.update { it.copy(end = null) } },
        onCycleRepeat = {
            state.update { it.copy(repeat = RepeatType.entries[(it.repeat.ordinal + 1) % RepeatType.entries.size]) }
        },
    )
}

@Composable
private fun DraftDialogs(state: ScheduleState, d: ScheduleDraft, dialog: EditDialog?, onDismiss: () -> Unit) {
    when (dialog) {
        EditDialog.TITLE -> TextDialog("제목", d.title, onDismiss = onDismiss) { text ->
            state.update { it.copy(title = text.take(100), missing = it.missing - "title") }
            onDismiss()
        }
        EditDialog.PLACE -> TextDialog("장소", d.place, onDismiss = onDismiss) { text ->
            // 장소가 바뀌면 예전 좌표로 이동 시간을 계산하지 않도록 지운다.
            state.update { it.copy(place = text.take(100), placeLat = null, placeLng = null) }
            onDismiss()
        }
        EditDialog.PREP -> MinutesDialog("준비 시간 (분)", d.prepMinutes, onDismiss = onDismiss) { minutes ->
            state.update { it.copy(prepMinutes = minutes) }
            onDismiss()
        }
        EditDialog.TRAVEL -> TravelDialog(state, d, onDismiss = onDismiss)
        null -> {}
    }
}

@Composable
private fun ConflictDialog(state: ScheduleState, onSaved: () -> Unit) {
    state.pendingConflict?.let { message ->
        AlertDialog(
            onDismissRequest = state::dismissConflict,
            icon = { Icon(AppIcons.Warning, contentDescription = null, tint = NormalDot) },
            title = { Text("다른 일정과 겹쳐요") },
            text = { Text(message) },
            confirmButton = { TextButton(onClick = { state.save(conflictConfirmed = true, onSaved = onSaved) }) { Text("그래도 저장") } },
            dismissButton = { TextButton(onClick = state::dismissConflict) { Text("다시 고치기") } }
        )
    }
}

private fun reminderSummary(draft: ScheduleDraft, state: ScheduleState): String {
    val settings = state.reminderSettings
    if (draft.followsDefaultReminder) {
        return when {
            settings == null -> "기본 설정"
            !settings.enabled -> "기본 설정 · 끔"
            else -> "기본 · ${settings.anchor.label} " + settings.defaultOffsetsMinutes.joinToString(", ") { offsetLabel(it) }
        }
    }
    val enabled = draft.reminderEnabled ?: settings?.enabled ?: true
    if (!enabled) return "끔"
    val anchor = draft.reminderAnchor ?: settings?.anchor
    val offsets = draft.reminderOffsets.ifEmpty { settings?.defaultOffsetsMinutes.orEmpty() }
    return listOfNotNull(anchor?.label, offsets.joinToString(", ") { offsetLabel(it) }).joinToString(" ")
}

@Composable
private fun SentenceInput(value: String, parsing: Boolean, onChange: (String) -> Unit, onSend: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Box(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 84.dp)
            .clip(shape)
            .background(Color.White)
            .border(1.5.dp, Primary, shape)
            .padding(start = 16.dp, end = 10.dp, top = 12.dp, bottom = 10.dp)
    ) {
        if (value.isEmpty()) {
            Text("내일 오후 2시에 광주송정역에서 동아리 모임", fontSize = 15.sp, lineHeight = 22.sp, color = TextTertiary)
        }
        BasicTextField(
            value = value,
            onValueChange = onChange,
            textStyle = TextStyle(fontSize = 15.sp, lineHeight = 22.sp, color = TextPrimary),
            modifier = Modifier.fillMaxWidth().padding(end = 40.dp, bottom = 22.dp)
        )
        Row(Modifier.align(Alignment.BottomEnd), verticalAlignment = Alignment.CenterVertically) {
            if (parsing) {
                Text("정리하는 중…", fontSize = 12.sp, color = TextSecondary)
                Spacer(Modifier.width(8.dp))
            }
            Box(
                Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(if (value.isBlank() || parsing) Primary.copy(alpha = 0.4f) else Primary)
                    .clickable(enabled = value.isNotBlank() && !parsing, onClick = onSend),
                contentAlignment = Alignment.Center
            ) {
                Icon(AppIcons.ArrowUp, contentDescription = "정리하기", tint = Color.White, modifier = Modifier.size(20.dp))
            }
        }
    }
}

@Composable
private fun DraftCard(
    draft: ScheduleDraft,
    fromSentence: Boolean,
    onEdit: (EditDialog) -> Unit,
    onPickDate: () -> Unit,
    onPickStart: () -> Unit,
    onChooseStart: (LocalTime) -> Unit,
    onPickEnd: () -> Unit,
    onClearEnd: () -> Unit,
    onCycleRepeat: () -> Unit,
) {
    AppCard {
        Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 14.dp)) {
            if (fromSentence) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(AppIcons.Sparkle, contentDescription = null, tint = Primary, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("AI가 이렇게 정리했어요", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                }
                Spacer(Modifier.height(4.dp))
                Text("저장하기 전에 확인하고 고칠 수 있어요", fontSize = 11.sp, color = TextSecondary)
                draft.notes.forEach {
                    Text("· $it", fontSize = 12.sp, color = NormalFg, modifier = Modifier.padding(top = 4.dp))
                }
                Spacer(Modifier.height(6.dp))
            }

            DraftRow("제목", onClick = { onEdit(EditDialog.TITLE) }) {
                if (draft.title.isBlank()) MissingValue() else Value(draft.title)
            }
            DraftRow("날짜", onClick = onPickDate) {
                draft.date?.let { Value(it.format(DateFormat)) } ?: MissingValue()
            }
            DraftRow("시작", onClick = onPickStart) {
                draft.start?.let { Value(it.format(TimeFormat)) } ?: MissingValue()
            }
            // 시각이 모호하면("3시") 후보를 고른다.
            if (draft.startOptions.size > 1) {
                Row(
                    Modifier.padding(start = 76.dp, bottom = 8.dp).horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    draft.startOptions.forEach { option ->
                        AppChip(option.format(TimeFormat), option == draft.start, { onChooseStart(option) })
                    }
                }
            }
            DraftRow("종료", onClick = onPickEnd, action = if (draft.end != null) "지우기" to onClearEnd else null) {
                when {
                    draft.end == null -> Value("없음", TextTertiary)
                    draft.end == draft.start -> Value("시작과 같을 수 없어요", CautionFg)
                    draft.endsNextDay -> Value(draft.end.format(TimeFormat) + " (다음 날)")
                    else -> Value(draft.end.format(TimeFormat))
                }
            }
            DraftRow("장소", onClick = { onEdit(EditDialog.PLACE) }) {
                if (draft.place.isBlank()) Value("없음", TextTertiary) else Value(draft.place)
            }
            DraftRow("반복", onClick = onCycleRepeat) { Value(draft.repeat.label) }
            DraftRow("이동 시간", onClick = { onEdit(EditDialog.TRAVEL) }) {
                Column {
                    Value(
                        if (draft.travelMinutes == 0) "없음"
                        else "약 ${draft.travelMinutes}분" + (draft.travelMode?.let { " · ${it.label}" } ?: ""),
                        if (draft.travelMinutes == 0) TextTertiary else TextPrimary
                    )
                    draft.travelNote?.let { Text(it, fontSize = 11.sp, color = TextSecondary) }
                }
            }
            DraftRow("준비 시간", onClick = { onEdit(EditDialog.PREP) }, divider = false) {
                Value(if (draft.prepMinutes == 0) "없음" else "${draft.prepMinutes}분", if (draft.prepMinutes == 0) TextTertiary else TextPrimary)
            }

            draft.conflicts.forEach { conflict ->
                Row(
                    Modifier
                        .padding(top = 6.dp)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(CautionBg)
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(AppIcons.Warning, contentDescription = null, tint = CautionFg, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(conflict.message, fontSize = 12.sp, color = CautionFg)
                }
            }

            val depart = draft.departAt
            val prep = draft.prepStartAt
            if (depart != null && prep != null && (draft.travelMinutes > 0 || draft.prepMinutes > 0)) {
                Text(
                    buildString {
                        if (draft.prepMinutes > 0) append("${prep.format(ShortTime)} 준비 시작 · ")
                        append("${depart.format(ShortTime)} 출발하면 늦지 않아요")
                    },
                    modifier = Modifier
                        .padding(top = 6.dp)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(PrimarySoft)
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    fontSize = 12.sp,
                    color = Primary
                )
            }
        }
    }
}

@Composable
private fun DraftRow(
    label: String,
    onClick: () -> Unit,
    divider: Boolean = true,
    action: Pair<String, () -> Unit>? = null,
    value: @Composable () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 46.dp).clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, modifier = Modifier.width(76.dp), fontSize = 12.sp, color = TextSecondary)
        Box(Modifier.weight(1f).padding(vertical = 6.dp)) { value() }
        val (text, onAction) = action ?: ("수정" to onClick)
        Text(
            text,
            modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable(onClick = onAction).padding(4.dp),
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = Primary
        )
    }
    if (divider) HorizontalLine(color = Border)
}

@Composable
private fun Value(text: String, color: Color = TextPrimary) = Text(text, fontSize = 15.sp, color = color)

/** 문장에서 읽지 못한 필수 항목 */
@Composable
private fun MissingValue() {
    Box(
        Modifier
            .fillMaxWidth()
            .height(30.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(NormalBg)
            .drawBehind {
                val stroke = 1.dp.toPx()
                drawRoundRect(
                    color = NormalDot,
                    topLeft = Offset(stroke / 2, stroke / 2),
                    size = Size(size.width - stroke, size.height - stroke),
                    cornerRadius = CornerRadius(8.dp.toPx()),
                    style = Stroke(stroke, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx())))
                )
            }
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        Text("입력이 필요해요", fontSize = 14.sp, color = NormalFg)
    }
}

@Composable
private fun TextDialog(title: String, initial: String, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var text by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { OutlinedTextField(value = text, onValueChange = { text = it }, singleLine = true) },
        confirmButton = { TextButton(onClick = { onConfirm(text.trim()) }) { Text("확인") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("취소") } }
    )
}

@Composable
private fun MinutesDialog(title: String, initial: Int, onDismiss: () -> Unit, onConfirm: (Int) -> Unit) {
    var text by remember { mutableStateOf(if (initial == 0) "" else initial.toString()) }
    val minutes = if (text.isEmpty()) 0 else text.toIntOrNull()?.takeIf { it in 0..600 }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it.filter(Char::isDigit).take(3) },
                label = { Text("0~600분 (비우면 없음)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
            )
        },
        confirmButton = { TextButton(onClick = { minutes?.let(onConfirm) }, enabled = minutes != null) { Text("확인") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("취소") } }
    )
}

/** 이동 수단·시간을 직접 고치거나, 장소와 현재 위치로 이동 시간을 제안받는다. */
@Composable
private fun TravelDialog(state: ScheduleState, draft: ScheduleDraft, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var mode by remember(draft.travelMode) { mutableStateOf(draft.travelMode ?: TravelMode.BUS) }
    var text by remember(draft.travelMinutes) { mutableStateOf(if (draft.travelMinutes == 0) "" else draft.travelMinutes.toString()) }
    val minutes = if (text.isEmpty()) 0 else text.toIntOrNull()?.takeIf { it in 0..600 }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        // 거절해도 계산을 시도하면 "현재 위치를 알 수 없어요" 로 안내된다.
        state.estimateTravel(mode)
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("이동 시간") },
        text = {
            Column {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TravelMode.entries.forEach { m -> AppChip(m.label, mode == m, { mode = m }) }
                }
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it.filter(Char::isDigit).take(3) },
                    label = { Text("걸리는 시간 (분)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    if (state.estimating) "계산하는 중…" else "장소와 현재 위치로 계산하기",
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable(enabled = !state.estimating && draft.place.isNotBlank()) {
                            if (Places.hasLocationPermission(context)) state.estimateTravel(mode)
                            else permission.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
                        }
                        .padding(vertical = 6.dp),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (draft.place.isBlank()) TextTertiary else Primary
                )
                if (draft.place.isBlank()) Text("장소를 먼저 입력해 주세요", fontSize = 12.sp, color = TextTertiary)
                draft.travelNote?.let { Text(it, fontSize = 12.sp, color = TextSecondary) }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    state.update { it.copy(travelMinutes = minutes ?: 0, travelMode = if (minutes == 0) null else mode) }
                    onDismiss()
                },
                enabled = minutes != null
            ) { Text("확인") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("취소") } }
    )
}

@Preview(showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun NewSchedulePreview() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state = remember { ScheduleState(LocalDate.now(), context, scope).apply { newDraft() } }
    MoemiTheme { NewScheduleScreen(state, onBack = {}, onOpenReminder = {}, onSaved = {}) }
}
