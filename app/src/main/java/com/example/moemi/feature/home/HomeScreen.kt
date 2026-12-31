package com.example.moemi.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.moemi.data.DailyLifeIndex
import com.example.moemi.data.LifeIndexRepository
import com.example.moemi.data.Region
import com.example.moemi.data.remote.ChecklistResponse
import com.example.moemi.data.remote.HourlyWeather
import com.example.moemi.data.remote.MoemiApi
import com.example.moemi.data.remote.TimelineSchedule
import com.example.moemi.data.remote.WeatherResponse
import com.example.moemi.data.remote.WeatherStatus
import com.example.moemi.reminder.ReminderSync
import com.example.moemi.reminder.UpcomingReminder
import com.example.moemi.ui.components.AppCard
import com.example.moemi.ui.components.AppIcons
import com.example.moemi.ui.components.ClickableIcon
import com.example.moemi.ui.components.HorizontalLine
import com.example.moemi.ui.components.LevelBadge
import com.example.moemi.ui.components.rememberToday
import com.example.moemi.ui.theme.Background
import com.example.moemi.ui.theme.Primary
import com.example.moemi.ui.theme.PrimarySoft
import com.example.moemi.ui.theme.TextPrimary
import com.example.moemi.ui.theme.TextSecondary
import com.example.moemi.ui.theme.TextTertiary
import com.example.moemi.ui.theme.Track
import kotlinx.coroutines.CancellationException
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

private val HourMinute = DateTimeFormatter.ofPattern("HH:mm")
private val TodayTitle = DateTimeFormatter.ofPattern("M월 d일 EEEE", Locale.KOREAN)
private const val MAX_SCHEDULES = 4
private const val MAX_REMINDERS = 3
private const val MAX_ITEM_CHIPS = 6

/** 홈: 오늘 날씨, 오늘 일정, 준비물, 생활지수, 다가오는 알림을 한눈에 */
@Composable
fun HomeScreen(
    region: Region,
    onOpenSettings: () -> Unit,
    onOpenReminders: () -> Unit,
    onOpenCalendar: () -> Unit,
    onOpenSchedules: () -> Unit,
    onOpenSchedule: (scheduleId: Long, date: LocalDate) -> Unit,
    onAddSchedule: () -> Unit,
    onOpenChecklist: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
) {
    val today = rememberToday()
    var reload by remember { mutableIntStateOf(0) }

    var weather by remember { mutableStateOf<WeatherResponse?>(null) }
    var weatherFailed by remember { mutableStateOf(false) }
    var schedules by remember { mutableStateOf<List<TimelineSchedule>?>(null) }
    var checklists by remember { mutableStateOf<List<ChecklistResponse>?>(null) }
    var lifeIndex by remember { mutableStateOf<DailyLifeIndex?>(null) }
    val reminders by ReminderSync.state.collectAsState()

    LaunchedEffect(region.code, today, reload) {
        weatherFailed = false
        weather = runRequest { MoemiApi.service.weather(region.code) }
        weatherFailed = weather == null || weather?.status == WeatherStatus.FAILED
    }
    LaunchedEffect(today, reload) {
        schedules = runRequest { MoemiApi.service.timeline(today.toString()).schedules.sortedBy { it.startAt } }
    }
    LaunchedEffect(today, reload) {
        checklists = runRequest { MoemiApi.service.checklists(today.toString()) }
    }
    LaunchedEffect(region.code, today, reload) {
        lifeIndex = runRequest { LifeIndexRepository.load(region).days[today] }
    }

    val now = LocalDateTime.now()
    Column(
        modifier
            .fillMaxSize()
            .background(Background)
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 20.dp)
    ) {
        // 인사 + 설정
        Row(
            Modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp, top = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(today.format(TodayTitle), fontSize = 13.sp, color = TextSecondary)
                Spacer(Modifier.height(2.dp))
                Text(greeting(now), fontSize = 22.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
            }
            ClickableIcon(AppIcons.Settings, TextSecondary, onClick = onOpenSettings, contentDescription = "설정")
        }

        WeatherCard(
            region = region,
            weather = weather,
            failed = weatherFailed,
            now = now,
            onRetry = { reload++ },
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp)
        )

        // 오늘 일정
        SectionHeader("오늘 일정", schedules?.let { "${it.size}개" }, action = "전체 보기", onAction = onOpenSchedules)
        AppCard(Modifier.padding(horizontal = 16.dp)) {
            val list = schedules
            when {
                list == null -> CardMessage("불러오는 중…")
                list.isEmpty() -> {
                    CardMessage("오늘은 일정이 없어요")
                    CardAction("+ 일정 추가", onAddSchedule)
                }
                else -> list.take(MAX_SCHEDULES).forEachIndexed { i, s ->
                    if (i > 0) HorizontalLine(Modifier.padding(horizontal = 16.dp))
                    ScheduleRow(s) { onOpenSchedule(s.scheduleId, today) }
                }
            }
            if ((list?.size ?: 0) > MAX_SCHEDULES) CardAction("외 ${list!!.size - MAX_SCHEDULES}개 더 보기", onOpenSchedules)
        }

        // 오늘 준비물
        SectionHeader("오늘 준비물", null, action = "챙기기", onAction = { onOpenChecklist(today) })
        ChecklistSummary(checklists) { onOpenChecklist(today) }

        // 오늘 생활지수
        lifeIndex?.let { day ->
            SectionHeader("오늘 생활지수", null, action = "캘린더", onAction = onOpenCalendar)
            AppCard(Modifier.padding(horizontal = 16.dp).clickable(onClick = onOpenCalendar)) {
                Row(
                    Modifier.fillMaxWidth().padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("종합", fontSize = 14.sp, color = TextSecondary)
                    Spacer(Modifier.width(8.dp))
                    LevelBadge(day.overall)
                }
                Row(
                    Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    day.items.forEach { item ->
                        Row(
                            Modifier.clip(RoundedCornerShape(12.dp)).background(Background).padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(item.name, fontSize = 13.sp, color = TextPrimary)
                            Spacer(Modifier.width(6.dp))
                            LevelBadge(item.level)
                        }
                    }
                }
            }
        }

        // 다가오는 알림
        val upcoming = reminders.reminders.filter { it.fireAt.isAfter(now) }.sortedBy { it.fireAt }
        SectionHeader("다가오는 알림", null, action = "전체 보기", onAction = onOpenReminders)
        AppCard(Modifier.padding(horizontal = 16.dp)) {
            if (upcoming.isEmpty()) {
                CardMessage("앞으로 7일 동안 예정된 알림이 없어요")
            } else {
                upcoming.take(MAX_REMINDERS).forEachIndexed { i, r ->
                    if (i > 0) HorizontalLine(Modifier.padding(horizontal = 16.dp))
                    ReminderRow(r, today) { onOpenSchedule(r.scheduleId, r.startAt.toLocalDate()) }
                }
            }
        }
    }
}

/** 실패하면 null. 홈은 카드마다 따로 불러와서 하나가 실패해도 나머지는 보인다. */
private suspend fun <T> runRequest(block: suspend () -> T): T? = try {
    block()
} catch (e: CancellationException) {
    throw e
} catch (_: Exception) {
    null
}

private fun greeting(now: LocalDateTime) = when (now.hour) {
    in 5..10 -> "좋은 아침이에요"
    in 11..16 -> "좋은 오후예요"
    in 17..21 -> "좋은 저녁이에요"
    else -> "편안한 밤 보내세요"
}

private fun Double.degrees() = "${roundToInt()}°"

@Composable
private fun WeatherCard(
    region: Region,
    weather: WeatherResponse?,
    failed: Boolean,
    now: LocalDateTime,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val current = weather?.current
    val night = isNight(now)
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(skyBrush(current?.condition, night))
            .padding(20.dp)
    ) {
        Row(verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(AppIcons.MapPin, null, tint = Color.White, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(weather?.regionName ?: region.name, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = Color.White)
                }
                Spacer(Modifier.height(6.dp))
                when {
                    current?.temperature != null -> {
                        Text(current.temperature.degrees(), fontSize = 58.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        Text(current.conditionLabel ?: "", fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                    }
                    failed -> {
                        Spacer(Modifier.height(16.dp))
                        Text("날씨를 불러오지 못했어요", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                        Text(
                            "다시 시도",
                            modifier = Modifier
                                .padding(top = 8.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color.White.copy(alpha = 0.22f))
                                .clickable(onClick = onRetry)
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                    else -> {
                        Spacer(Modifier.height(16.dp))
                        Text("날씨를 불러오는 중…", fontSize = 16.sp, color = Color.White)
                    }
                }
                val range = listOfNotNull(
                    weather?.todayMax?.let { "최고 ${it.degrees()}" },
                    weather?.todayMin?.let { "최저 ${it.degrees()}" },
                )
                if (range.isNotEmpty()) {
                    Spacer(Modifier.height(4.dp))
                    Text(range.joinToString(" · "), fontSize = 13.sp, color = Color.White.copy(alpha = 0.9f))
                }
            }
            WeatherIllustration(current?.condition, night, Modifier.size(132.dp))
        }

        val details = listOfNotNull(
            current?.precipitationProbability?.let { "강수확률 $it%" },
            current?.humidity?.let { "습도 $it%" },
            current?.windSpeed?.let { "바람 ${"%.1f".format(it)}m/s" },
        )
        if (details.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Text(details.joinToString("   "), fontSize = 12.sp, color = Color.White.copy(alpha = 0.9f))
        }
        if (weather?.status == WeatherStatus.STALE) {
            Text("최신 날씨가 아닐 수 있어요", fontSize = 11.sp, color = Color.White.copy(alpha = 0.8f))
        }

        val hourly = weather?.hourly.orEmpty()
        if (hourly.isNotEmpty()) {
            Spacer(Modifier.height(14.dp))
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color.White.copy(alpha = 0.2f))
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 8.dp, vertical = 12.dp)
            ) {
                hourly.forEachIndexed { i, hour -> HourColumn(hour, first = i == 0) }
            }
        }
    }
}

@Composable
private fun HourColumn(hour: HourlyWeather, first: Boolean) {
    val time = runCatching { LocalDateTime.parse(hour.time) }.getOrNull()
    Column(
        Modifier.widthIn(min = 52.dp).padding(horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            if (first) "지금" else time?.let { "${it.hour}시" } ?: "",
            fontSize = 12.sp,
            fontWeight = if (first) FontWeight.Bold else FontWeight.Medium,
            color = Color.White
        )
        Spacer(Modifier.height(6.dp))
        WeatherIllustration(hour.condition, time?.let(::isNight) ?: false, Modifier.size(30.dp), detailed = false)
        val pop = hour.precipitationProbability
        Text(
            if (pop != null && pop >= 30) "$pop%" else " ",
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            color = Color(0xFFCDE6FF)
        )
        Text(hour.temperature?.degrees() ?: "-", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Color.White)
    }
}

@Composable
private fun SectionHeader(title: String, count: String?, action: String, onAction: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp, top = 22.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
        count?.let {
            Spacer(Modifier.width(6.dp))
            Text(it, fontSize = 13.sp, color = TextTertiary)
        }
        Spacer(Modifier.weight(1f))
        Row(
            Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onAction).padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(action, fontSize = 13.sp, color = TextSecondary)
            Icon(AppIcons.ChevronRight, null, tint = TextTertiary, modifier = Modifier.size(14.dp))
        }
    }
}

@Composable
private fun ColumnScope.CardMessage(text: String) {
    Text(
        text,
        modifier = Modifier.align(Alignment.CenterHorizontally).padding(vertical = 22.dp),
        fontSize = 13.sp,
        color = TextTertiary
    )
}

@Composable
private fun CardAction(text: String, onClick: () -> Unit) {
    HorizontalLine()
    Text(
        text,
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 12.dp),
        fontSize = 14.sp,
        fontWeight = FontWeight.Bold,
        color = Primary,
        textAlign = TextAlign.Center
    )
}

@Composable
private fun ScheduleRow(schedule: TimelineSchedule, onClick: () -> Unit) {
    val start = runCatching { LocalDateTime.parse(schedule.startAt) }.getOrNull()
    val end = schedule.endAt?.let { runCatching { LocalDateTime.parse(it) }.getOrNull() }
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(width = 4.dp, height = 36.dp).clip(RoundedCornerShape(2.dp)).background(Primary))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.width(52.dp)) {
            Text(start?.format(HourMinute) ?: "", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
            end?.let { Text(it.format(HourMinute), fontSize = 12.sp, color = TextTertiary) }
        }
        Column(Modifier.weight(1f)) {
            Text(schedule.title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            schedule.place?.takeIf { it.isNotBlank() }?.let {
                Text(it, fontSize = 12.sp, color = TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Icon(AppIcons.ChevronRight, null, tint = TextTertiary, modifier = Modifier.size(14.dp))
    }
}

@Composable
private fun ChecklistSummary(checklists: List<ChecklistResponse>?, onOpen: () -> Unit) {
    AppCard(Modifier.padding(horizontal = 16.dp).clickable(onClick = onOpen)) {
        when {
            checklists == null -> CardMessage("불러오는 중…")
            checklists.all { it.totalCount == 0 } -> CardMessage("오늘 챙길 준비물이 아직 없어요")
            else -> {
                val total = checklists.sumOf { it.totalCount }
                val checked = checklists.sumOf { it.checkedCount }
                val left = checklists.flatMap { it.items }.filter { !it.checked }.map { it.name }.distinct()
                Column(Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            if (left.isEmpty()) "준비물을 모두 챙겼어요" else "${left.size}개 남았어요",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary
                        )
                        Spacer(Modifier.weight(1f))
                        Text("$checked / $total", fontSize = 13.sp, color = TextSecondary)
                    }
                    Spacer(Modifier.height(10.dp))
                    Box(Modifier.fillMaxWidth().height(8.dp).clip(CircleShape).background(Track)) {
                        Box(
                            Modifier
                                .fillMaxWidth(if (total == 0) 0f else checked.toFloat() / total)
                                .height(8.dp)
                                .clip(CircleShape)
                                .background(Primary)
                        )
                    }
                    if (left.isNotEmpty()) {
                        Spacer(Modifier.height(12.dp))
                        Row(
                            Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            left.take(MAX_ITEM_CHIPS).forEach { name ->
                                Text(
                                    name,
                                    modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(PrimarySoft)
                                        .padding(horizontal = 10.dp, vertical = 5.dp),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = Primary
                                )
                            }
                            if (left.size > MAX_ITEM_CHIPS) {
                                Text("+${left.size - MAX_ITEM_CHIPS}", fontSize = 12.sp, color = TextTertiary,
                                    modifier = Modifier.padding(vertical = 5.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReminderRow(reminder: UpcomingReminder, today: LocalDate, onClick: () -> Unit) {
    val day = reminder.fireAt.toLocalDate()
    val dayText = when (day) {
        today -> "오늘"
        today.plusDays(1) -> "내일"
        else -> "${day.monthValue}/${day.dayOfMonth}"
    }
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            "$dayText ${reminder.fireAt.format(HourMinute)}",
            modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(PrimarySoft).padding(horizontal = 8.dp, vertical = 4.dp),
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = Primary
        )
        Spacer(Modifier.width(12.dp))
        Text(
            reminder.notificationTitle,
            modifier = Modifier.weight(1f),
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            color = TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
