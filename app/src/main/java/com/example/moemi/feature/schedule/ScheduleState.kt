package com.example.moemi.feature.schedule

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.example.moemi.data.remote.ConflictResponse
import com.example.moemi.data.remote.MoemiApi
import com.example.moemi.data.remote.ParseRequest
import com.example.moemi.data.remote.ReminderAnchor
import com.example.moemi.data.remote.ReminderSettingsRequest
import com.example.moemi.data.remote.ReminderSettingsResponse
import com.example.moemi.data.remote.RepeatType
import com.example.moemi.data.remote.ScheduleCandidateResponse
import com.example.moemi.data.remote.ScheduleReminderRequest
import com.example.moemi.data.remote.ScheduleRequest
import com.example.moemi.data.remote.ScheduleResponse
import com.example.moemi.data.remote.TimelineResponse
import com.example.moemi.data.remote.TimelineSchedule
import com.example.moemi.data.remote.TravelMode
import com.example.moemi.data.remote.TravelStatus
import com.example.moemi.data.remote.TravelTimeRequest
import com.example.moemi.reminder.ReminderSync
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/** Color tone of a schedule block on the timeline. */
enum class ScheduleTone { PRIMARY, CAUTION, GOOD }

/** 타임라인에 그릴 일정 하나. 시각은 선택한 날짜 안으로 잘라 둔다(전날 준비 시작, 다음 날 종료 등). */
private val HourMinute = java.time.format.DateTimeFormatter.ofPattern("HH:mm")

data class ScheduleUi(
    val id: Long,
    val title: String,
    val start: LocalTime,
    /** 종료 시각이 없으면 null. 다음 날 끝나면 [LocalTime.MAX] 로 잘려 있으니 글자로 보여 줄 때는 [endLabel] 을 쓴다. */
    val end: LocalTime?,
    /** 화면에 보여 줄 종료 시각 ("01:00 (다음 날)"). 종료 시각이 없으면 null */
    val endLabel: String?,
    val place: String?,
    val tone: ScheduleTone,
    val prepStartAt: LocalTime,
    val departAt: LocalTime,
    val prepMinutes: Int,
    val travelMinutes: Int,
    val travelLabel: String?,
    val source: TimelineSchedule,
    /** 전날 시작해 이 날 새벽에 끝나는 일정. 이 날 00:00부터 그린다. */
    val carriedOver: Boolean = false,
) {
    /** 블록에 보여 줄 시간 ("22:00 – 01:00 (다음 날)", 전날 시작이면 "전날 22:00 – 01:00") */
    val timeText: String
        get() {
            val startText = if (carriedOver) "전날 " + LocalDateTime.parse(source.startAt).toLocalTime().format(HourMinute)
            else start.format(HourMinute)
            return endLabel?.let { "$startText – $it" } ?: "$startText 시작"
        }

    /** 종료 시각이 없는 일정은 1시간짜리로 그린다. */
    val drawEnd: LocalTime get() = end ?: start.plusHours(1).let { if (it < start) LocalTime.MAX else it }
}

/**
 * 새 일정·일정 수정 화면에서 고치고 있는 값. 저장하기 전에는 서버에 아무것도 남지 않는다.
 * reminder* 가 null(빈 목록)이면 기본 알림 설정을 따른다.
 */
data class ScheduleDraft(
    val id: Long? = null,
    val title: String = "",
    val date: LocalDate? = null,
    val start: LocalTime? = null,
    val end: LocalTime? = null,
    val place: String = "",
    val placeLat: Double? = null,
    val placeLng: Double? = null,
    val memo: String? = null,
    val repeat: RepeatType = RepeatType.NONE,
    /** 반복 종료일. 이 화면에서 고치지 않아도 수정할 때 그대로 다시 보내야 지워지지 않는다. */
    val repeatUntil: LocalDate? = null,
    val prepMinutes: Int = 0,
    val travelMinutes: Int = 0,
    val travelMode: TravelMode? = null,
    /** 이동 시간 제안 결과 설명 ("송정19 → 1187 (환승 1회)", "장소 위치를 찾지 못했어요" …) */
    val travelNote: String? = null,
    val reminderEnabled: Boolean? = null,
    val reminderAnchor: ReminderAnchor? = null,
    val reminderOffsets: List<Int> = emptyList(),
    /** 서버에 저장된 이 일정이 자기 알림 설정을 갖고 있었는지. 수정에서 기본값으로 되돌릴 때 쓴다. */
    val hadCustomReminder: Boolean = false,
    /** 문장에서 시각이 모호할 때 고를 수 있는 후보 */
    val startOptions: List<LocalTime> = emptyList(),
    /** 문장 해석에서 비어 있는 필수 항목 (title / date / startTime) */
    val missing: Set<String> = emptySet(),
    val notes: List<String> = emptyList(),
    /** 저장하면 겹칠 일정 경고 */
    val conflicts: List<ConflictResponse> = emptyList(),
) {
    /** 종료 시각이 시작과 같으면 서버가 거절한다 (400 INVALID_TIME). */
    val canSave: Boolean get() = title.isNotBlank() && date != null && start != null && end != start

    /** 종료 시각이 시작보다 이르면 다음 날 끝나는 일정이다. */
    val endsNextDay: Boolean get() = start != null && end != null && end < start

    val followsDefaultReminder: Boolean get() = reminderEnabled == null && reminderAnchor == null && reminderOffsets.isEmpty()

    val departAt: LocalTime? get() = start?.minusMinutes(travelMinutes.toLong())
    val prepStartAt: LocalTime? get() = departAt?.minusMinutes(prepMinutes.toLong())

    /**
     * 수정(PUT)에서 알림 필드를 null 로 보내면 서버는 지금 값을 그대로 둔다.
     * 그래서 수정에서는 시점을 늘 보내고(빈 목록 = 기본 시점), 켜짐·기준은 [ScheduleState.save] 가 따로 되돌린다.
     */
    fun toRequest(conflictConfirmed: Boolean) = ScheduleRequest(
        title = title.trim(),
        date = date.toString(),
        startTime = start.toString(),
        endTime = end?.toString(),
        place = place.trim().ifEmpty { null },
        placeLat = placeLat,
        placeLng = placeLng,
        memo = memo,
        repeatType = repeat,
        repeatUntil = repeatUntil?.takeIf { repeat != RepeatType.NONE }?.toString(),
        prepMinutes = prepMinutes,
        travelMinutes = travelMinutes,
        travelMode = travelMode,
        reminderEnabled = reminderEnabled,
        reminderAnchor = reminderAnchor,
        reminderOffsetsMinutes = if (id != null) reminderOffsets else reminderOffsets.ifEmpty { null },
        conflictConfirmed = if (conflictConfirmed) true else null,
    )

    /** 자기 알림 설정이 있던 일정을 기본 알림으로 되돌리는 수정인지 */
    val resetsReminder: Boolean get() = id != null && hadCustomReminder && followsDefaultReminder

    companion object {
        fun from(s: ScheduleResponse) = ScheduleDraft(
            id = s.id,
            title = s.title,
            date = LocalDate.parse(s.date),
            start = LocalTime.parse(s.startTime),
            end = s.endTime?.let(LocalTime::parse),
            place = s.place.orEmpty(),
            placeLat = s.placeLat,
            placeLng = s.placeLng,
            memo = s.memo,
            repeat = s.repeatType,
            repeatUntil = s.repeatUntil?.let(LocalDate::parse),
            prepMinutes = s.prepMinutes ?: 0,
            travelMinutes = s.travelMinutes ?: 0,
            travelMode = s.travelMode,
            reminderEnabled = s.reminderEnabled,
            reminderAnchor = s.reminderAnchor,
            reminderOffsets = s.reminderOffsetsMinutes,
            hadCustomReminder = s.reminderEnabled != null || s.reminderAnchor != null || s.reminderOffsetsMinutes.isNotEmpty(),
        )

        fun from(c: ScheduleCandidateResponse) = ScheduleDraft(
            title = c.title.orEmpty(),
            date = c.date?.let(LocalDate::parse),
            start = c.startTime?.let(LocalTime::parse),
            end = c.endTime?.let(LocalTime::parse),
            place = c.place.orEmpty(),
            prepMinutes = c.suggestedPrepMinutes,
            travelMinutes = c.travel?.suggestedMinutes ?: 0,
            travelMode = c.travel?.mode,
            travelNote = c.travel?.summary,
            startOptions = c.startTimeOptions.map(LocalTime::parse),
            missing = c.missingFields.toSet(),
            notes = c.notes,
            conflicts = c.conflicts,
        )
    }
}

/** Reminder offset presets in minutes. */
val ReminderPresets = listOf(1440, 60, 30, 10)

fun offsetLabel(minutes: Int): String = when {
    minutes == 0 -> "정각"
    minutes % 1440 == 0 -> "${minutes / 1440}일 전"
    minutes % 60 == 0 -> "${minutes / 60}시간 전"
    minutes > 60 -> "${minutes / 60}시간 ${minutes % 60}분 전"
    else -> "${minutes}분 전"
}

/**
 * 일정 탭(타임라인 → 새 일정/수정 → 알림 설정, 일정 상세)의 상태.
 * 일정·알림 설정은 서버(/api/schedules, /api/reminders)에 저장하고, 바꿀 때마다 예정 알림을 다시 받는다.
 */
class ScheduleState(today: LocalDate, private val context: Context, private val scope: CoroutineScope) {
    private val api get() = MoemiApi.service

    var selectedDate by mutableStateOf(today)
        private set

    var timeline by mutableStateOf<TimelineResponse?>(null)
        private set

    /** 전날 시작해 [selectedDate] 새벽에 끝나는 일정. 서버 타임라인은 시작한 날에만 일정을 보내 준다. */
    var carriedOver by mutableStateOf<List<TimelineSchedule>>(emptyList())
        private set

    /** 상세로 연 반복 일정의 회차 날짜. 전날 시작한 일정을 열면 전날이다. null 이면 [selectedDate] */
    var detailOccurrence by mutableStateOf<LocalDate?>(null)

    /** 보고 있는 주에서 일정이 있는 날 */
    var markedDates by mutableStateOf<Set<LocalDate>>(emptySet())
        private set

    var loading by mutableStateOf(false)
        private set

    var error by mutableStateOf<String?>(null)
        private set

    /** 새 일정 또는 고치고 있는 일정 */
    var draft by mutableStateOf<ScheduleDraft?>(null)

    var parsing by mutableStateOf(false)
        private set

    var saving by mutableStateOf(false)
        private set

    var estimating by mutableStateOf(false)
        private set

    /** 저장하려는 일정이 다른 일정과 겹쳐 서버가 거절했을 때 보여 줄 경고. 확인하면 다시 저장한다. */
    var pendingConflict by mutableStateOf<String?>(null)
        private set

    /** 기본 알림 설정 (자기 설정이 없는 일정에 쓰인다) */
    var reminderSettings by mutableStateOf<ReminderSettingsResponse?>(null)
        private set

    /** 열어 본 일정 상세 */
    var detail by mutableStateOf<ScheduleResponse?>(null)
        private set

    private var loadJob: Job? = null

    /**
     * 상세에서 보고 있는 날짜. 서버의 date 는 반복 일정의 첫 날짜라서, 반복 일정은 타임라인에서 고른 날짜를 쓴다.
     */
    val detailDate: LocalDate
        get() = detail?.takeIf { it.repeatType == RepeatType.NONE }?.let { LocalDate.parse(it.date) }
            ?: detailOccurrence ?: selectedDate

    val schedules: List<ScheduleUi> get() = timeline?.let { toUi(it, carriedOver) }.orEmpty()

    fun select(date: LocalDate) {
        val weekChanged = weekStart(date) != weekStart(selectedDate)
        showDate(date)
        load(weekChanged = weekChanged)
    }

    /** 날짜가 바뀌면 새 응답이 올 때까지(또는 실패했을 때) 앞 날짜의 일정이 보이지 않게 비운다. */
    private fun showDate(date: LocalDate) {
        if (date != selectedDate) {
            timeline = null
            carriedOver = emptyList()
        }
        selectedDate = date
        detailOccurrence = null
    }

    fun load(weekChanged: Boolean = true) {
        val date = selectedDate
        loadJob?.cancel()
        loadJob = scope.launch {
            loading = true
            try {
                coroutineScope {
                    val previous = async { api.timeline(date.minusDays(1).toString()) }
                    timeline = api.timeline(date.toString())
                    carriedOver = previous.await().schedules.filter { it.endsOn(date) }
                }
                if (weekChanged || markedDates.isEmpty()) {
                    val from = weekStart(date)
                    // 전날(토요일)에 시작해 일요일 새벽에 끝나는 일정도 표시하려고 하루 앞부터 받는다.
                    markedDates = api.calendar(from.minusDays(1).toString(), from.plusDays(6).toString())
                        .flatMap { day ->
                            val d = LocalDate.parse(day.date)
                            listOfNotNull(
                                d.takeIf { day.schedules.isNotEmpty() },
                                d.plusDays(1).takeIf { day.schedules.any { it.endsNextDay } },
                            )
                        }
                        .filter { !it.isBefore(from) }
                        .toSet()
                }
                error = null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = MoemiApi.messageOf(e)
            } finally {
                loading = false
            }
        }
    }

    /** 직접 입력: 고른 날짜의 다음 정시로 빈 일정을 연다. */
    fun newDraft() {
        val now = LocalDateTime.now()
        val next = now.plusHours(1).withMinute(0).withSecond(0).withNano(0)
        // 밤 11시 이후의 "다음 정시"는 내일 0시다.
        val date = if (selectedDate == now.toLocalDate()) next.toLocalDate() else selectedDate
        draft = ScheduleDraft(date = date, start = next.toLocalTime())
    }

    /** 타임라인에서 드래그로 고른 시간대로 빈 일정을 연다. */
    fun newDraftAt(date: LocalDate, start: LocalTime, end: LocalTime) {
        draft = ScheduleDraft(date = date, start = start, end = end)
    }

    /** 문장을 일정 후보로 정리한다. 저장은 사용자가 확인한 뒤에 한다. */
    fun parse(text: String) = launch(onStart = { parsing = true }, onEnd = { parsing = false }) {
        draft = ScheduleDraft.from(api.parseSchedule(ParseRequest(text.trim())))
    }

    fun edit(scheduleId: Long, onReady: () -> Unit) = launch {
        draft = ScheduleDraft.from(api.schedule(scheduleId))
        onReady()
    }

    fun update(change: (ScheduleDraft) -> ScheduleDraft) {
        draft = draft?.let(change)
    }

    /**
     * 장소 이름으로 좌표를 찾고(안드로이드 Geocoder), 휴대폰의 마지막 위치를 출발지로 이동 시간을 제안받는다.
     * 어느 쪽이든 못 찾으면 이유만 알려 주고, 사용자가 직접 입력할 수 있다.
     */
    fun estimateTravel(mode: TravelMode?) {
        val current = draft ?: return
        launch(onStart = { estimating = true }, onEnd = { estimating = false }) {
            val dest = current.placeLat?.let { lat -> current.placeLng?.let { lng -> lat to lng } }
                ?: Places.geocode(context, current.place)
            if (dest == null) {
                update { it.copy(travelNote = "장소 위치를 찾지 못했어요 · 직접 입력해 주세요") }
                return@launch
            }
            val origin = Places.lastLocation(context)
            if (origin == null) {
                update { it.copy(placeLat = dest.first, placeLng = dest.second, travelNote = "현재 위치를 알 수 없어요 · 직접 입력해 주세요") }
                return@launch
            }
            val estimate = api.travelTime(TravelTimeRequest(dest.first, dest.second, origin.first, origin.second, mode))
            update {
                if (estimate.status == TravelStatus.OK && estimate.suggestedMinutes != null) {
                    it.copy(
                        placeLat = dest.first, placeLng = dest.second,
                        travelMinutes = estimate.suggestedMinutes, travelMode = estimate.mode,
                        travelNote = listOfNotNull(
                            estimate.summary,
                            if (estimate.forcedWalk) "가까워서 걸어가요" else null,
                        ).joinToString(" · ").ifEmpty { null },
                    )
                } else {
                    it.copy(placeLat = dest.first, placeLng = dest.second, travelNote = "이동 시간을 계산하지 못했어요 · 직접 입력해 주세요")
                }
            }
        }
    }

    /** 저장 후 그 날짜 타임라인으로 돌아가고 예정 알림을 다시 받는다. */
    fun save(conflictConfirmed: Boolean = false, onSaved: () -> Unit) {
        val current = draft?.takeIf { it.canSave } ?: return
        // 빠르게 두 번 눌러도 일정이 두 개 생기지 않게 한다.
        if (saving) return
        saving = true
        pendingConflict = null
        val before = detail?.takeIf { it.id == current.id }
        scope.launch {
            try {
                val request = current.toRequest(conflictConfirmed)
                var saved = if (current.id == null) api.createSchedule(request) else api.updateSchedule(current.id, request)
                if (current.resetsReminder && (saved.reminderEnabled != null || saved.reminderAnchor != null)) {
                    // 일정 수정은 null 을 "그대로 두기"로 읽으니, 켜짐·기준은 알림 API 로 비워 기본 설정을 따르게 한다.
                    api.updateScheduleReminder(saved.id, ScheduleReminderRequest())
                    saved = saved.copy(reminderEnabled = null, reminderAnchor = null, reminderOffsetsMinutes = emptyList())
                }
                // 반복 일정의 날짜를 그대로 둔 수정이면 첫 날짜로 튀지 않고 보던 날짜에 머문다.
                val sameDates = saved.repeatType != RepeatType.NONE && before != null &&
                    before.date == saved.date && before.repeatType == saved.repeatType && before.repeatUntil == saved.repeatUntil
                draft = null
                detail = saved
                onSaved()
                afterChange(if (sameDates) selectedDate else LocalDate.parse(saved.date))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val body = MoemiApi.errorOf(e)
                if (body?.code == "SCHEDULE_CONFLICT") pendingConflict = conflictText(body.message)
                else error = body?.message ?: MoemiApi.messageOf(e)
            } finally {
                saving = false
            }
        }
    }

    fun dismissConflict() {
        pendingConflict = null
    }

    fun openDetail(scheduleId: Long) {
        if (detail?.id != scheduleId) detail = null
        launch { detail = api.schedule(scheduleId) }
    }

    fun delete(scheduleId: Long, onDeleted: () -> Unit) = launch {
        api.deleteSchedule(scheduleId)
        onDeleted()
        detail = null
        afterChange(selectedDate)
    }

    /** 준비물을 챙기고 돌아왔을 때: 남은 개수 표시와 알림 문구("준비물 2개 남음")를 맞춘다. */
    fun refreshAfterChecklist() = afterChange(selectedDate)

    fun loadReminderSettings() = launch { reminderSettings = api.reminderSettings() }

    /** 기본 알림 설정. 시점은 서버 규칙상 하나 이상 있어야 한다. */
    fun saveReminderSettings(enabled: Boolean, anchor: ReminderAnchor, offsets: List<Int>) {
        if (offsets.isEmpty()) return
        val before = reminderSettings
        reminderSettings = ReminderSettingsResponse(enabled, anchor, offsets.sortedDescending())
        launch(onError = { reminderSettings = before }) {
            reminderSettings = api.updateReminderSettings(ReminderSettingsRequest(enabled, anchor, offsets))
            ReminderSync.sync(context)
        }
    }

    private fun afterChange(date: LocalDate) {
        showDate(date)
        // 일정이 생기거나 사라지면 주간 표시도 바뀐다.
        load(weekChanged = true)
        // 화면 이동이 알림 동기화(최대 45초)를 기다리지 않게 따로 보낸다.
        scope.launch { ReminderSync.sync(context) }
    }

    private fun launch(
        onStart: () -> Unit = {},
        onEnd: () -> Unit = {},
        onError: () -> Unit = {},
        block: suspend () -> Unit,
    ) {
        scope.launch {
            onStart()
            try {
                block()
                error = null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = MoemiApi.messageOf(e)
                onError()
            } finally {
                onEnd()
            }
        }
    }

    private fun toUi(t: TimelineResponse, carried: List<TimelineSchedule>): List<ScheduleUi> {
        val day = LocalDate.parse(t.date)
        val conflicted = t.conflicts.flatMap { listOfNotNull(it.earlierScheduleId, it.laterScheduleId) }.toSet()
        fun clip(text: String?): LocalTime? = text?.let {
            val at = LocalDateTime.parse(it)
            when {
                at.toLocalDate().isBefore(day) -> LocalTime.MIN
                at.toLocalDate().isAfter(day) -> LocalTime.MAX
                else -> at.toLocalTime()
            }
        }
        val all = carried.map { it to true } + t.schedules.map { it to false }
        return all.mapIndexed { i, (s, isCarried) ->
            ScheduleUi(
                id = s.scheduleId,
                title = s.title,
                start = clip(s.startAt)!!,
                end = clip(s.endAt),
                endLabel = s.endAt?.let { endLabel(LocalDateTime.parse(it).toLocalTime(), s.endsNextDay && !isCarried) },
                place = s.place,
                tone = when {
                    s.scheduleId in conflicted -> ScheduleTone.CAUTION
                    i % 2 == 0 -> ScheduleTone.PRIMARY
                    else -> ScheduleTone.GOOD
                },
                prepStartAt = clip(s.prepStartAt)!!,
                departAt = clip(s.departAt)!!,
                prepMinutes = s.prepMinutes ?: 0,
                travelMinutes = s.travelMinutes ?: 0,
                travelLabel = s.travelMode?.label,
                source = s,
                carriedOver = isCarried,
            )
        }
    }

    companion object {
        /** 다음 날 끝나는 일정의 종료 시각에는 "(다음 날)"을 붙인다. */
        fun endLabel(end: LocalTime, nextDay: Boolean): String =
            end.format(HourMinute) + if (nextDay) " (다음 날)" else ""

        /** [date] 새벽에 끝나는, 전날 시작한 일정인지 */
        fun TimelineSchedule.endsOn(date: LocalDate): Boolean =
            endsNextDay && endAt?.let { LocalDateTime.parse(it).toLocalDate() == date } == true

        /** 서버 문구 끝에 붙는 개발자용 안내("확인 후 conflictConfirmed=true로 …")는 사용자에게 보이지 않는다. */
        fun conflictText(message: String): String = message.substringBefore(" 확인 후 conflictConfirmed")

        /** 주는 일요일부터 */
        fun weekStart(date: LocalDate): LocalDate = date.minusDays((date.dayOfWeek.value % 7).toLong())
    }
}
