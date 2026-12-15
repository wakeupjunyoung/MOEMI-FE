package com.example.moemi.data.remote

import kotlinx.serialization.Serializable

// ── 기능 5: 일정 관리 (/api/schedules), 기능 6: 일정 준비 알림 (/api/reminders) ──
// 시각은 HH:mm:ss, 날짜는 yyyy-MM-dd 문자열로 오간다. 모두 X-Device-Id 필요.

@Serializable
enum class TravelMode(val label: String) { WALK("도보"), BUS("버스") }

@Serializable
enum class RepeatType(val label: String) { NONE("반복 안 함"), DAILY("매일"), WEEKLY("매주"), MONTHLY("매월") }

/** 알림 시점을 무엇 기준으로 셀지: 출발 N분 전 / 시작 N분 전 */
@Serializable
enum class ReminderAnchor(val label: String) { DEPARTURE("출발"), START("시작") }

@Serializable
enum class ConflictType { OVERLAP, NOT_ENOUGH_TIME }

@Serializable
enum class TravelStatus { OK, NO_DESTINATION, NO_ORIGIN, UNAVAILABLE }

@Serializable
enum class BlockType { PREP, TRAVEL, SCHEDULE }

/** message 는 그대로 보여 줄 한국어 경고 문구 */
@Serializable
data class ConflictResponse(
    val type: ConflictType,
    val date: String,
    val earlierScheduleId: Long? = null,
    val earlierTitle: String,
    val laterScheduleId: Long? = null,
    val laterTitle: String,
    val message: String,
)

/** 기능 2 체크리스트 요약 ("준비물 2개 남음") */
@Serializable
data class ChecklistSummary(val checklistId: Long, val totalCount: Int, val remainingCount: Int)

/**
 * 사용자가 확인한 일정. 제안 값(/parse, /travel-time)도 여기 직접 넣어 보내야 저장된다.
 * endTime 이 startTime 보다 이르면 다음 날 끝나는 일정이다 (22:00~01:00). 둘이 같으면 400 INVALID_TIME.
 * 새 일정에서 reminder* 가 null 이면 기본 알림 설정을 따른다. 수정(PUT)에서는 null 이 "지금 값 유지"이고,
 * reminderOffsetsMinutes 를 빈 목록으로 보내야 기본 시점으로 돌아간다.
 * 겹치는 일정이면 409 SCHEDULE_CONFLICT 로 거절되고, 사용자가 확인한 뒤 conflictConfirmed=true 로 다시 보낸다.
 */
@Serializable
data class ScheduleRequest(
    val title: String,
    val date: String,
    val startTime: String,
    val endTime: String? = null,
    val place: String? = null,
    val placeLat: Double? = null,
    val placeLng: Double? = null,
    val memo: String? = null,
    val repeatType: RepeatType? = null,
    val repeatUntil: String? = null,
    val prepMinutes: Int? = null,
    val travelMinutes: Int? = null,
    val travelMode: TravelMode? = null,
    val reminderEnabled: Boolean? = null,
    val reminderAnchor: ReminderAnchor? = null,
    val reminderOffsetsMinutes: List<Int>? = null,
    val conflictConfirmed: Boolean? = null,
)

@Serializable
data class ScheduleResponse(
    val id: Long,
    val title: String,
    val date: String,
    val startTime: String,
    val endTime: String? = null,
    /** endTime 이 다음 날 시각이면 true */
    val endsNextDay: Boolean = false,
    val place: String? = null,
    val placeLat: Double? = null,
    val placeLng: Double? = null,
    val memo: String? = null,
    val repeatType: RepeatType = RepeatType.NONE,
    val repeatUntil: String? = null,
    val prepMinutes: Int? = null,
    val travelMinutes: Int? = null,
    val travelMode: TravelMode? = null,
    val reminderEnabled: Boolean? = null,
    val reminderAnchor: ReminderAnchor? = null,
    val reminderOffsetsMinutes: List<Int> = emptyList(),
    val conflicts: List<ConflictResponse> = emptyList(),
)

/** 월·주 보기에서 날짜에 점을 찍는 용도 */
@Serializable
data class CalendarDayResponse(val date: String, val schedules: List<CalendarItem>)

@Serializable
data class CalendarItem(
    val scheduleId: Long,
    val title: String,
    val startTime: String,
    val endTime: String? = null,
    val endsNextDay: Boolean = false,
    val place: String? = null,
)

@Serializable
data class TimelineSchedule(
    val scheduleId: Long,
    val title: String,
    val startAt: String,
    val endAt: String? = null,
    val place: String? = null,
    val memo: String? = null,
    val repeatType: RepeatType = RepeatType.NONE,
    val prepMinutes: Int? = null,
    val travelMinutes: Int? = null,
    val travelMode: TravelMode? = null,
    val prepStartAt: String,
    val departAt: String,
    /** endAt 이 다음 날이면 true. 서버는 시작한 날의 타임라인에만 보내 주니, 다음 날 화면은 전날 타임라인에서 찾는다. */
    val endsNextDay: Boolean = false,
    val checklist: ChecklistSummary? = null,
)

/** end 가 null 이면 종료 시각이 없는 일정 */
@Serializable
data class TimelineBlock(val type: BlockType, val scheduleId: Long, val start: String, val end: String? = null, val label: String)

@Serializable
data class TimelineResponse(
    val date: String,
    val schedules: List<TimelineSchedule>,
    val blocks: List<TimelineBlock> = emptyList(),
    val conflicts: List<ConflictResponse> = emptyList(),
)

/** originLat/Lng 를 주면 이동 시간도 제안한다. 문장에는 좌표가 없어 보통 NO_DESTINATION 으로 온다. */
@Serializable
data class ParseRequest(val text: String, val originLat: Double? = null, val originLng: Double? = null)

/**
 * minutes 는 status 가 OK 일 때만 온다. suggestedMinutes 는 여유 시간·반올림을 적용한 값(25 → 30)으로 기본값에 쓴다.
 * summary 는 "송정19 → 1187 (환승 1회)" 또는 "도보"
 */
@Serializable
data class TravelEstimate(
    val status: TravelStatus,
    val mode: TravelMode? = null,
    val requestedMode: TravelMode? = null,
    val forcedWalk: Boolean = false,
    val minutes: Int? = null,
    val suggestedMinutes: Int? = null,
    val walkMinutes: Int? = null,
    val distanceM: Int? = null,
    val summary: String? = null,
)

/** 문장에서 읽은 일정 후보. 저장되지 않는다. missingFields 는 title / date / startTime 중 비어 있는 것 */
@Serializable
data class ScheduleCandidateResponse(
    val text: String,
    val title: String? = null,
    val date: String? = null,
    val startTime: String? = null,
    val endTime: String? = null,
    val place: String? = null,
    val startTimeOptions: List<String> = emptyList(),
    val missingFields: List<String> = emptyList(),
    val notes: List<String> = emptyList(),
    val suggestedPrepMinutes: Int = 0,
    val travel: TravelEstimate? = null,
    val conflicts: List<ConflictResponse> = emptyList(),
)

/** mode 가 null 이면 사용자의 기본 이동 수단 */
@Serializable
data class TravelTimeRequest(
    val destLat: Double,
    val destLng: Double,
    val originLat: Double,
    val originLng: Double,
    val mode: TravelMode? = null,
)

@Serializable
data class ReminderSettingsRequest(val enabled: Boolean, val anchor: ReminderAnchor, val defaultOffsetsMinutes: List<Int>)

/** 자기 설정이 없는 일정에 쓰는 기본 알림. defaultOffsetsMinutes 는 큰 값부터 */
@Serializable
data class ReminderSettingsResponse(val enabled: Boolean, val anchor: ReminderAnchor, val defaultOffsetsMinutes: List<Int>)

/** 모든 필드가 null(빈 목록)이면 기본 알림 설정을 따른다. */
@Serializable
data class ScheduleReminderRequest(
    val enabled: Boolean? = null,
    val anchor: ReminderAnchor? = null,
    val offsetsMinutes: List<Int>? = null,
)

/** effective* 는 기본 설정까지 반영해 실제로 적용되는 값 */
@Serializable
data class ScheduleReminderResponse(
    val scheduleId: Long,
    val enabled: Boolean? = null,
    val anchor: ReminderAnchor? = null,
    val offsetsMinutes: List<Int> = emptyList(),
    val effectiveEnabled: Boolean,
    val effectiveAnchor: ReminderAnchor,
    val effectiveOffsetsMinutes: List<Int>,
)
