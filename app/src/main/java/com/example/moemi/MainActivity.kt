package com.example.moemi

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.example.moemi.data.Region
import com.example.moemi.data.UserSettings
import com.example.moemi.data.remote.MoemiApi
import com.example.moemi.feature.bus.BusScreen
import com.example.moemi.feature.bus.BusState
import com.example.moemi.feature.calendar.CalendarScreen
import com.example.moemi.feature.checklist.ChecklistScreen
import com.example.moemi.feature.checklist.ChecklistState
import com.example.moemi.feature.hazard.HazardMapScreen
import com.example.moemi.feature.home.HomeScreen
import com.example.moemi.feature.reminder.UpcomingRemindersScreen
import com.example.moemi.feature.schedule.DirectInputSheet
import com.example.moemi.feature.schedule.NewScheduleScreen
import com.example.moemi.feature.schedule.ReminderSettingsScreen
import com.example.moemi.feature.schedule.ScheduleDetailScreen
import com.example.moemi.feature.schedule.ScheduleState
import com.example.moemi.feature.schedule.TimelineScreen
import com.example.moemi.feature.settings.SettingsScreen
import com.example.moemi.reminder.ReminderNotifications
import com.example.moemi.reminder.ReminderSync
import com.example.moemi.reminder.ReminderTarget
import com.example.moemi.ui.components.AppTab
import com.example.moemi.ui.components.AppTabBar
import com.example.moemi.ui.components.rememberToday
import com.example.moemi.ui.theme.Background
import com.example.moemi.ui.theme.MoemiTheme
import kotlinx.coroutines.launch
import java.time.LocalDate

class MainActivity : ComponentActivity() {

    /** 알림을 눌러 들어왔을 때 열 탭. 같은 탭을 다시 요청해도 반응하도록 매번 새 값으로 바꾼다. */
    private var openRequest by mutableStateOf<OpenRequest?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        MoemiApi.init(applicationContext)
        // 밝은 배경이므로 상태바/내비게이션바 아이콘을 어둡게
        val transparent = android.graphics.Color.TRANSPARENT
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(transparent, transparent),
            navigationBarStyle = SystemBarStyle.light(transparent, transparent),
        )
        ReminderNotifications.ensureChannel(this)
        ReminderSync.load(this)
        // 화면 회전이나 '최근 앱'으로 다시 열릴 때는 예전 알림의 인텐트가 남아 있어도 따라가지 않는다.
        val fromHistory = (intent?.flags ?: 0) and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0
        if (savedInstanceState == null && !fromHistory) openRequest = openRequestOf(intent)
        setContent {
            MoemiTheme {
                MoemiApp(openRequest)
            }
        }
    }

    override fun onStart() {
        super.onStart()
        // 앱을 열 때마다 서버의 예정 알림과 맞춘다. 지운 일정의 알림이 남아 있으면 여기서 취소된다.
        lifecycleScope.launch { ReminderSync.sync(applicationContext) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        openRequestOf(intent)?.let { openRequest = it }
    }

    private fun openRequestOf(intent: Intent?): OpenRequest? {
        val target = intent?.getStringExtra(EXTRA_REMINDER_TARGET) ?: return null
        return OpenRequest(
            target = target,
            scheduleId = intent.getLongExtra(EXTRA_SCHEDULE_ID, -1L).takeIf { it > 0 },
            date = intent.getStringExtra(EXTRA_DATE)?.let { runCatching { LocalDate.parse(it) }.getOrNull() },
            checklistId = intent.getLongExtra(EXTRA_CHECKLIST_ID, -1L).takeIf { it > 0 },
        )
    }

    companion object {
        const val EXTRA_REMINDER_TARGET = "open_reminder_target"
        const val EXTRA_SCHEDULE_ID = "open_schedule_id"
        const val EXTRA_DATE = "open_schedule_date"
        const val EXTRA_CHECKLIST_ID = "open_checklist_id"
    }
}

/** 알림을 눌러 열 화면. date 는 반복 일정에서 알림이 울린 날짜다. */
class OpenRequest(val target: String, val scheduleId: Long?, val date: LocalDate?, val checklistId: Long?)

@Composable
fun MoemiApp(openRequest: OpenRequest? = null) {
    val context = LocalContext.current
    var tab by rememberSaveable { mutableStateOf(AppTab.HOME) }
    // 설정·캘린더에서 고른 지역. 홈 날씨와 체크리스트 추천도 이 지역으로 받고, 기기에 저장해 다음 실행에도 쓴다.
    var region by rememberSaveable { mutableStateOf(UserSettings.region(context)) }
    val changeRegion: (Region) -> Unit = {
        region = it
        UserSettings.saveRegion(context, it)
    }
    val scope = rememberCoroutineScope()
    // 홈 탭 안에서 열려 있는 화면 (홈 → 설정, 홈 → 예정 알림 전체)
    var homeRoute by rememberSaveable { mutableStateOf(HomeRoute.MAIN) }

    // 일정 탭 안에서 열려 있는 화면 (타임라인 → 새 일정 → 알림 설정, 타임라인 → 일정 상세 → 수정/준비물)
    var scheduleRoute by rememberSaveable { mutableStateOf(ScheduleRoute.TIMELINE) }
    // 타임라인을 두 번 탭해서 연 직접 입력 창
    var quickAdd by remember { mutableStateOf(false) }
    // 일정 상세에서 보고 있는 일정. 없으면 0
    var detailId by rememberSaveable { mutableLongStateOf(0L) }

    // 처음 실행할 때 알림 권한을 묻는다 (Android 13 이상). 거절해도 앱 안의 예정 알림은 볼 수 있다.
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    // 상태는 탭을 옮겨 다녀도 유지되도록 여기서 들고 있는다.
    val checklist = remember { ChecklistState(emptyList(), scope) }
    LaunchedEffect(region) { checklist.reload() }
    // 화면을 돌려도 보던 날짜에 머물도록 날짜만 따로 저장한다.
    var scheduleDate by rememberSaveable { mutableStateOf(LocalDate.now()) }
    val schedule = remember { ScheduleState(scheduleDate, context.applicationContext, scope) }
    LaunchedEffect(Unit) { schedule.load() }
    LaunchedEffect(schedule.selectedDate) { scheduleDate = schedule.selectedDate }
    // 앱을 켜 둔 채 날짜가 바뀌면, 오늘을 보던 일정 탭은 새 오늘로 옮기고 나머지는 다시 불러온다.
    val today = rememberToday()
    var scheduleToday by rememberSaveable { mutableStateOf(today) }
    LaunchedEffect(today) {
        if (today != scheduleToday) {
            if (schedule.selectedDate == scheduleToday) schedule.select(today) else schedule.load()
            scheduleToday = today
        }
    }
    val bus = remember { BusState(scope) }
    BackHandler(enabled = tab == AppTab.BUS && bus.pages.size > 1) { bus.back() }

    /** 그 날짜의 일정들로 준비물 체크리스트를 열고 [focusId] 일정을 먼저 보여 준다. */
    fun openChecklist(date: LocalDate, focusId: Long?) {
        scheduleRoute = ScheduleRoute.CHECKLIST
        checklist.open(date, focusId, region.code)
    }

    // 화면을 돌리면 체크리스트 상태가 비어 있으니 보던 날짜로 다시 연다.
    LaunchedEffect(Unit) {
        if (scheduleRoute == ScheduleRoute.CHECKLIST) openChecklist(schedule.selectedDate, detailId.takeIf { it > 0 })
    }

    fun closeChecklist() {
        scheduleRoute = if (detailId > 0) ScheduleRoute.DETAIL else ScheduleRoute.TIMELINE
        schedule.refreshAfterChecklist()
    }

    // 알림을 누르고 들어오면 그 일정 상세나 준비물 체크리스트를 연다.
    LaunchedEffect(openRequest) {
        val request = openRequest ?: return@LaunchedEffect
        val id = request.scheduleId ?: return@LaunchedEffect
        tab = AppTab.SCHEDULE
        detailId = id
        // 앱을 업데이트하기 전에 예약된 알림에는 날짜가 없다.
        val date = request.date
            ?: runCatching { LocalDate.parse(MoemiApi.service.schedule(id).date) }.getOrDefault(LocalDate.now())
        schedule.select(date)
        if (request.target == ReminderTarget.CHECKLIST.name) {
            openChecklist(date, id)
        } else {
            scheduleRoute = ScheduleRoute.DETAIL
        }
    }

    BackHandler(enabled = tab == AppTab.HOME && homeRoute != HomeRoute.MAIN) { homeRoute = HomeRoute.MAIN }

    BackHandler(enabled = tab == AppTab.SCHEDULE && scheduleRoute != ScheduleRoute.TIMELINE) {
        if (scheduleRoute == ScheduleRoute.CHECKLIST) {
            closeChecklist()
            return@BackHandler
        }
        scheduleRoute = when (scheduleRoute) {
            ScheduleRoute.REMINDER -> ScheduleRoute.NEW
            ScheduleRoute.NEW -> if (schedule.draft?.id != null) ScheduleRoute.DETAIL else ScheduleRoute.TIMELINE
            else -> ScheduleRoute.TIMELINE
        }
        if (scheduleRoute != ScheduleRoute.REMINDER && scheduleRoute != ScheduleRoute.NEW) schedule.draft = null
    }

    Scaffold(
        containerColor = Background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = { AppTabBar(tab) { tab = it } }
    ) { padding ->
        Box(Modifier.padding(padding).fillMaxSize()) {
            when (tab) {
                AppTab.CALENDAR -> CalendarScreen(region, onRegionChange = changeRegion)
                AppTab.SCHEDULE -> when (scheduleRoute) {
                    ScheduleRoute.TIMELINE -> TimelineScreen(
                        schedule,
                        onAdd = {
                            schedule.draft = null
                            detailId = 0L
                            scheduleRoute = ScheduleRoute.NEW
                        },
                        onOpenSchedule = {
                            detailId = it.id
                            // 전날 시작한 일정은 전날 회차로 연다 (반복 일정의 상세·준비물 날짜).
                            schedule.detailOccurrence = if (it.carriedOver) schedule.selectedDate.minusDays(1) else null
                            scheduleRoute = ScheduleRoute.DETAIL
                        },
                        onAddAt = { date, start, end ->
                            schedule.newDraftAt(date, start, end)
                            quickAdd = true
                        },
                    )
                    ScheduleRoute.NEW -> {
                        val editingId = schedule.draft?.id
                        NewScheduleScreen(
                            schedule,
                            onBack = {
                                schedule.draft = null
                                scheduleRoute = if (editingId != null) ScheduleRoute.DETAIL else ScheduleRoute.TIMELINE
                            },
                            onOpenReminder = { scheduleRoute = ScheduleRoute.REMINDER },
                            onSaved = { scheduleRoute = if (editingId != null) ScheduleRoute.DETAIL else ScheduleRoute.TIMELINE },
                        )
                    }
                    ScheduleRoute.REMINDER -> ReminderSettingsScreen(schedule, onBack = { scheduleRoute = ScheduleRoute.NEW })
                    ScheduleRoute.DETAIL -> ScheduleDetailScreen(
                        schedule,
                        scheduleId = detailId,
                        onBack = {
                            detailId = 0L
                            scheduleRoute = ScheduleRoute.TIMELINE
                        },
                        onEdit = { scheduleRoute = ScheduleRoute.NEW },
                        onOpenChecklist = { openChecklist(schedule.detailDate, detailId) },
                    )
                    ScheduleRoute.CHECKLIST -> ChecklistScreen(
                        checklist,
                        onBack = ::closeChecklist,
                    )
                }
                AppTab.MAP -> HazardMapScreen()
                AppTab.HOME -> when (homeRoute) {
                    HomeRoute.MAIN -> HomeScreen(
                        region = region,
                        onOpenSettings = { homeRoute = HomeRoute.SETTINGS },
                        onOpenReminders = { homeRoute = HomeRoute.REMINDERS },
                        onOpenCalendar = { tab = AppTab.CALENDAR },
                        onOpenSchedules = {
                            scheduleRoute = ScheduleRoute.TIMELINE
                            schedule.select(today)
                            tab = AppTab.SCHEDULE
                        },
                        onOpenSchedule = { id, date ->
                            detailId = id
                            schedule.select(date)
                            scheduleRoute = ScheduleRoute.DETAIL
                            tab = AppTab.SCHEDULE
                        },
                        onAddSchedule = {
                            schedule.draft = null
                            detailId = 0L
                            scheduleRoute = ScheduleRoute.NEW
                            tab = AppTab.SCHEDULE
                        },
                        onOpenChecklist = { date ->
                            detailId = 0L
                            schedule.select(date)
                            openChecklist(date, null)
                            tab = AppTab.SCHEDULE
                        },
                    )
                    HomeRoute.SETTINGS -> SettingsScreen(
                        region = region,
                        onRegionChange = changeRegion,
                        schedule = schedule,
                        onBack = { homeRoute = HomeRoute.MAIN },
                    )
                    HomeRoute.REMINDERS -> UpcomingRemindersScreen(onBack = { homeRoute = HomeRoute.MAIN })
                }
                AppTab.BUS -> BusScreen(bus)
            }
        }
    }

    if (quickAdd && tab == AppTab.SCHEDULE && scheduleRoute == ScheduleRoute.TIMELINE) {
        DirectInputSheet(
            schedule,
            onDismiss = {
                quickAdd = false
                schedule.draft = null
            },
            onSaved = { quickAdd = false },
        )
    }
}

private enum class ScheduleRoute { TIMELINE, NEW, REMINDER, DETAIL, CHECKLIST }

private enum class HomeRoute { MAIN, SETTINGS, REMINDERS }

@Preview(showBackground = true, widthDp = 390, heightDp = 844)
@Composable
fun MoemiAppPreview() {
    MoemiTheme { MoemiApp() }
}
