package com.example.moemi.feature.schedule

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.moemi.ui.components.AppIcons
import com.example.moemi.ui.components.ClickableIcon
import com.example.moemi.ui.components.HorizontalLine
import com.example.moemi.ui.theme.Background
import com.example.moemi.ui.theme.BorderStrong
import com.example.moemi.ui.theme.CautionBg
import com.example.moemi.ui.theme.CautionDot
import com.example.moemi.ui.theme.CautionFg
import com.example.moemi.ui.theme.GoodBg
import com.example.moemi.ui.theme.GoodDot
import com.example.moemi.ui.theme.GoodFg
import com.example.moemi.ui.theme.MoemiTheme
import com.example.moemi.ui.theme.Primary
import com.example.moemi.ui.theme.PrimarySoft
import com.example.moemi.ui.theme.Sunday
import com.example.moemi.ui.theme.TextPrimary
import com.example.moemi.ui.theme.TextSecondary
import com.example.moemi.ui.theme.TextTertiary
import com.example.moemi.ui.theme.Track
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

private val HourHeight = 70.dp
private val LabelWidth = 52.dp

/** 10분짜리 일정도 제목이 보이고 누를 수 있는 높이 */
private val MinBlockHeight = 30.dp
private val PrepBg = Color(0xFFF1F3F6)
private val DayLabels = listOf("일", "월", "화", "수", "목", "금", "토")

private const val DAY_MINUTES = 24 * 60
/** 드래그로 고르는 시간은 15분 단위로 맞춘다. */
private const val SNAP_MINUTES = 15
/** 두 번 탭만 하고 끌지 않으면 1시간짜리 일정 */
private const val DEFAULT_MINUTES = 60
private val HourMinuteText = DateTimeFormatter.ofPattern("HH:mm")

private fun snapDown(minute: Int) = minute / SNAP_MINUTES * SNAP_MINUTES
private fun snapRound(minute: Int) = ((minute + SNAP_MINUTES / 2) / SNAP_MINUTES * SNAP_MINUTES).coerceAtMost(DAY_MINUTES)

/** 하루의 분을 시각으로. 24:00 은 그날 끝인 23:59 로 둔다. */
private fun timeOf(minute: Int): LocalTime =
    if (minute >= DAY_MINUTES) LocalTime.of(23, 59) else LocalTime.of(minute / 60, minute % 60)

/** 기능 5A — 하루 타임라인 */
@Composable
fun TimelineScreen(
    state: ScheduleState,
    onAdd: () -> Unit,
    onOpenSchedule: (ScheduleUi) -> Unit,
    /** 빈 시간대를 두 번 탭하고 끌어서 고른 시간으로 새 일정을 연다. */
    onAddAt: (LocalDate, LocalTime, LocalTime) -> Unit = { _, _, _ -> },
    modifier: Modifier = Modifier,
) {
    val date = state.selectedDate
    val schedules = state.schedules
    val conflicts = state.timeline?.conflicts.orEmpty()

    Column(modifier.fillMaxSize().background(Background).statusBarsPadding()) {
        // 헤더
        Row(
            Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("일정", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
            Spacer(Modifier.width(10.dp))
            Text("${date.year}년 ${date.monthValue}월", fontSize = 14.sp, color = TextSecondary)
            ClickableIcon(AppIcons.Back, TextSecondary, size = 18.dp, contentDescription = "이전 주", onClick = { state.select(date.minusWeeks(1)) })
            ClickableIcon(AppIcons.Forward, TextSecondary, size = 18.dp, contentDescription = "다음 주", onClick = { state.select(date.plusWeeks(1)) })
            Spacer(Modifier.weight(1f))
            Box(
                Modifier.size(36.dp).clip(CircleShape).background(Primary).clickable(onClick = onAdd),
                contentAlignment = Alignment.Center
            ) {
                Icon(AppIcons.Plus, contentDescription = "일정 추가", tint = Color.White, modifier = Modifier.size(22.dp))
            }
        }

        WeekStrip(state)

        // 겹치는 일정, 준비·이동 시간이 모자란 일정 경고 (문구는 서버가 만든다)
        conflicts.firstOrNull()?.let { conflict ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(CautionBg)
                    .padding(horizontal = 12.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(AppIcons.Warning, contentDescription = null, tint = CautionDot, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    conflict.message + if (conflicts.size > 1) " 외 ${conflicts.size - 1}건" else "",
                    fontSize = 13.sp,
                    color = CautionFg
                )
            }
        }

        state.error?.let { message ->
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(message, fontSize = 13.sp, color = CautionFg, modifier = Modifier.weight(1f))
                Text(
                    "다시 시도",
                    modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable { state.load() }.padding(4.dp),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = Primary
                )
            }
        }
        if (state.timeline != null && schedules.isEmpty()) {
            Text(
                "이 날은 일정이 없어요 · 시간대를 두 번 탭하고 끌어서 추가해 보세요",
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                fontSize = 13.sp,
                color = TextSecondary
            )
        } else if (state.loading && state.timeline == null) {
            Text("불러오는 중…", modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp), fontSize = 13.sp, color = TextSecondary)
        }

        DayTimeline(
            date = date,
            schedules = schedules,
            onOpenSchedule = onOpenSchedule,
            onAddAt = { start, end -> onAddAt(date, start, end) },
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun WeekStrip(state: ScheduleState) {
    val selected = state.selectedDate
    val sunday = ScheduleState.weekStart(selected)
    val today = LocalDate.now()
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
        (0..6).forEach { i ->
            val day = sunday.plusDays(i.toLong())
            val isSelected = day == selected
            val labelColor = when (day.dayOfWeek) {
                DayOfWeek.SUNDAY -> Sunday
                DayOfWeek.SATURDAY -> Primary
                else -> TextSecondary
            }
            Column(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { state.select(day) }
                    .padding(vertical = 2.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(DayLabels[i], fontSize = 12.sp, color = labelColor)
                Spacer(Modifier.height(4.dp))
                Box(
                    Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(if (isSelected) Primary else Color.Transparent),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "${day.dayOfMonth}",
                        fontSize = 16.sp,
                        fontWeight = if (isSelected || day == today) FontWeight.Bold else FontWeight.Medium,
                        color = if (isSelected) Color.White else TextPrimary
                    )
                }
                Spacer(Modifier.height(6.dp))
                val dot = when {
                    day !in state.markedDates -> Color.Transparent
                    day == selected && state.timeline?.conflicts?.isNotEmpty() == true -> CautionDot
                    else -> Primary
                }
                Box(Modifier.size(5.dp).clip(CircleShape).background(dot))
            }
        }
    }
}

/** One block placed on the timeline, with its column when blocks overlap. */
private data class Placed(val schedule: ScheduleUi, val column: Int, val columns: Int)

private fun place(schedules: List<ScheduleUi>): List<Placed> {
    val result = mutableListOf<Placed>()
    var group = mutableListOf<Pair<ScheduleUi, Int>>()
    var groupEnd = LocalTime.MIN
    fun flush() {
        val columns = (group.maxOfOrNull { it.second } ?: 0) + 1
        group.forEach { (s, c) -> result += Placed(s, c, columns) }
        group = mutableListOf()
    }
    schedules.sortedBy { it.start }.forEach { s ->
        if (group.isNotEmpty() && s.start >= groupEnd) flush()
        val taken = group.filter { it.first.drawEnd > s.start }.map { it.second }.toSet()
        val column = generateSequence(0) { it + 1 }.first { it !in taken }
        group += s to column
        groupEnd = maxOf(groupEnd, s.drawEnd)
    }
    if (group.isNotEmpty()) flush()
    return result
}

@Composable
private fun DayTimeline(
    date: LocalDate,
    schedules: List<ScheduleUi>,
    onOpenSchedule: (ScheduleUi) -> Unit,
    onAddAt: (LocalTime, LocalTime) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scroll = rememberScrollState()
    // 두 번 탭한 뒤 끌고 있는 시간대 (분 단위, 0 ~ 1440). 손을 떼면 새 일정으로 연다.
    var selection by remember(date) { mutableStateOf<IntRange?>(null) }
    val density = LocalDensity.current
    val firstHour = schedules.minOfOrNull { it.prepStartAt.hour } ?: 9
    // 일정은 날짜를 고른 뒤에 도착하므로, 도착하면 첫 일정 쪽으로 다시 맞춘다.
    LaunchedEffect(date, schedules.isEmpty()) {
        with(density) { scroll.scrollTo((HourHeight * (firstHour - 1).coerceAtLeast(0)).roundToPx()) }
    }

    fun y(time: LocalTime): Dp = HourHeight * (time.hour + time.minute / 60f)

    Box(modifier.fillMaxWidth().verticalScroll(scroll)) {
        BoxWithConstraints(
            Modifier
                .fillMaxWidth()
                .height(HourHeight * 24 + 20.dp)
                .padding(top = 10.dp, end = 16.dp)
        ) {
            val laneWidth = maxWidth - LabelWidth - 4.dp

            // 빈 곳을 두 번 탭하고 끌면 시간대를 고른다. 일정 블록 아래에 깔려서 블록 누르기는 그대로 된다.
            Box(
                Modifier
                    .matchParentSize()
                    .pointerInput(date) {
                        val hourPx = HourHeight.toPx()
                        fun minuteAt(y: Float) = (y / hourPx * 60).roundToInt().coerceIn(0, DAY_MINUTES)
                        awaitEachGesture {
                            val first = awaitFirstDown()
                            waitForUpOrCancellation() ?: return@awaitEachGesture
                            val second = withTimeoutOrNull(viewConfiguration.doubleTapTimeoutMillis) {
                                awaitFirstDown()
                            } ?: return@awaitEachGesture
                            if ((second.position - first.position).getDistance() > viewConfiguration.touchSlop * 4) {
                                return@awaitEachGesture
                            }
                            // 이제부터는 스크롤 대신 시간대를 고른다.
                            second.consume()
                            val anchor = snapDown(minuteAt(second.position.y)).coerceAtMost(DAY_MINUTES - SNAP_MINUTES)
                            var moved = false
                            selection = anchor..(anchor + DEFAULT_MINUTES).coerceAtMost(DAY_MINUTES)
                            while (true) {
                                val change = awaitPointerEvent().changes.firstOrNull { it.id == second.id } ?: break
                                if (!change.pressed) break
                                change.consume()
                                if (!moved && (change.position - second.position).getDistance() < viewConfiguration.touchSlop) continue
                                moved = true
                                val current = snapRound(minuteAt(change.position.y))
                                selection = if (current >= anchor) {
                                    anchor..maxOf(current, anchor + SNAP_MINUTES)
                                } else {
                                    current..(anchor + SNAP_MINUTES)
                                }
                            }
                            selection?.let { range -> onAddAt(timeOf(range.first), timeOf(range.last)) }
                            selection = null
                        }
                    }
            )

            // 시간 눈금
            (0..23).forEach { hour ->
                Row(Modifier.offset(y = HourHeight * hour - 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "%02d:00".format(hour),
                        modifier = Modifier.width(LabelWidth).padding(start = 20.dp),
                        fontSize = 11.sp,
                        color = TextTertiary
                    )
                    HorizontalLine(Modifier.padding(start = 4.dp), color = Track)
                }
            }

            // 준비·이동 블록
            schedules.forEach { s ->
                if (s.prepStartAt < s.departAt) {
                    BufferBlock(
                        "준비 ${s.prepMinutes}분",
                        background = PrepBg,
                        border = BorderStrong,
                        textColor = TextSecondary,
                        modifier = Modifier
                            .offset(x = LabelWidth + 4.dp, y = y(s.prepStartAt))
                            .width(laneWidth)
                            .height(y(s.departAt) - y(s.prepStartAt))
                    )
                }
                if (s.departAt < s.start) {
                    BufferBlock(
                        "이동 ${s.travelMinutes}분" + (s.travelLabel?.let { " · $it" } ?: ""),
                        background = PrimarySoft,
                        border = Primary.copy(alpha = 0.45f),
                        textColor = Primary,
                        modifier = Modifier
                            .offset(x = LabelWidth + 4.dp, y = y(s.departAt))
                            .width(laneWidth)
                            .height(y(s.start) - y(s.departAt))
                    )
                }
            }

            // 일정 블록
            place(schedules).forEach { (s, column, columns) ->
                val gap = 6.dp
                val width = (laneWidth - gap * (columns - 1)) / columns
                ScheduleBlock(
                    s,
                    onClick = { onOpenSchedule(s) },
                    modifier = Modifier
                        .offset(x = LabelWidth + 4.dp + (width + gap) * column, y = y(s.start) + 1.dp)
                        .width(width)
                        .height((y(s.drawEnd) - y(s.start) - 2.dp).coerceAtLeast(MinBlockHeight))
                )
            }

            // 고르는 중인 시간대
            selection?.let { range ->
                val top = HourHeight * (range.first / 60f)
                val height = HourHeight * ((range.last - range.first) / 60f)
                Box(
                    Modifier
                        .offset(x = LabelWidth + 4.dp, y = top)
                        .width(laneWidth)
                        .height(height)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Primary.copy(alpha = 0.18f))
                        .border(1.5.dp, Primary, RoundedCornerShape(8.dp))
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text(
                        "새 일정 · ${timeOf(range.first).format(HourMinuteText)} ~ ${timeOf(range.last).format(HourMinuteText)}",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = Primary,
                        maxLines = 1
                    )
                }
            }

            // 현재 시각
            if (date == LocalDate.now()) {
                val now = y(LocalTime.now())
                Box(
                    Modifier
                        .offset(x = LabelWidth + 4.dp, y = now)
                        .fillMaxWidth()
                        .height(1.5.dp)
                        .background(CautionDot)
                )
                Box(
                    Modifier
                        .offset(x = LabelWidth, y = now - 3.5.dp)
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(CautionDot)
                )
            }
        }
    }
}

@Composable
private fun BufferBlock(text: String, background: Color, border: Color, textColor: Color, modifier: Modifier) {
    Box(
        modifier
            .padding(vertical = 1.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(background)
            .drawBehind {
                val stroke = 1.dp.toPx()
                drawRoundRect(
                    color = border,
                    topLeft = Offset(stroke / 2, stroke / 2),
                    size = Size(size.width - stroke, size.height - stroke),
                    cornerRadius = CornerRadius(8.dp.toPx()),
                    style = Stroke(stroke, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx())))
                )
            }
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        Text(text, fontSize = 12.sp, color = textColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun ScheduleBlock(schedule: ScheduleUi, onClick: () -> Unit, modifier: Modifier) {
    val (bg, border, title, sub) = when (schedule.tone) {
        ScheduleTone.PRIMARY -> listOf(Primary, Primary, Color.White, Color.White.copy(alpha = 0.85f))
        ScheduleTone.CAUTION -> listOf(CautionBg, CautionDot, CautionFg, CautionFg)
        ScheduleTone.GOOD -> listOf(GoodBg, GoodDot.copy(alpha = 0.5f), GoodFg, GoodFg)
    }
    val shape = RoundedCornerShape(8.dp)
    Column(
        modifier
            .clip(shape)
            .background(bg)
            .border(1.dp, border, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp)
    ) {
        Text(schedule.title, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = title, maxLines = 1)
        Text(
            schedule.timeText,
            fontSize = 12.sp,
            color = sub,
            maxLines = 1
        )
        schedule.place?.let { Text(it, fontSize = 12.sp, color = sub, maxLines = 1) }
    }
}

@Preview(showBackground = true, widthDp = 390, heightDp = 780)
@Composable
private fun TimelinePreview() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    MoemiTheme { TimelineScreen(ScheduleState(LocalDate.now(), context, scope), onAdd = {}, onOpenSchedule = {}) }
}
