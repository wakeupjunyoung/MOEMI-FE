package com.example.moemi.feature.checklist

import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.example.moemi.data.remote.AddItemRequest
import com.example.moemi.data.remote.ChecklistResponse
import com.example.moemi.data.remote.ItemSource
import com.example.moemi.data.remote.MoemiApi
import com.example.moemi.data.remote.OpenChecklistRequest
import com.example.moemi.data.remote.RecommendationStatus
import com.example.moemi.data.remote.UpdateItemRequest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate

/** id는 서버 체크리스트의 scheduleId로 그대로 보낸다. */
data class Schedule(val id: Long, val title: String, val time: String)

/** recommended면 앱이 생활수치로 추천한 항목, 아니면 사용자가 직접 추가·수정한 항목 */
data class CheckItem(
    val id: Long,
    val checklistId: Long,
    val scheduleId: Long,
    val name: String,
    val checked: Boolean,
    val recommended: Boolean,
    val reason: String?,
)

/**
 * 기능 2 체크리스트의 상태. 일정마다 서버 체크리스트(/api/checklists) 하나를 열어 두고,
 * 바꿀 때마다 서버가 돌려준 체크리스트 전체로 다시 그린다. 추천·삭제한 추천 항목 기억은 서버가 맡는다.
 */
class ChecklistState(initialSchedules: List<Schedule>, private val scope: CoroutineScope) {
    private val api get() = MoemiApi.service

    /** 체크리스트를 보여 줄 날짜의 일정들 (기능 5 일정) */
    var schedules by mutableStateOf(initialSchedules)
        private set

    /** 처음 펼쳐 둘 일정. null 이면 첫 일정 */
    var focusScheduleId by mutableStateOf<Long?>(null)
        private set

    /** 일정 id → 그 일정의 체크리스트 */
    private var checklists by mutableStateOf<Map<Long, ChecklistResponse>>(emptyMap())

    val items: List<CheckItem> by derivedStateOf {
        schedules.flatMap { s ->
            val checklist = checklists[s.id] ?: return@flatMap emptyList()
            checklist.items.map {
                CheckItem(it.id, checklist.id, s.id, it.name, it.checked, it.source == ItemSource.RECOMMENDED, it.reason)
            }
        }
    }

    val loaded: Boolean get() = checklists.isNotEmpty()

    /** 그 날짜의 생활수치 예보가 아직 없어 추천을 못 받았는지 (며칠 뒤 날짜) */
    val noForecast: Boolean
        get() = checklists.values.any { it.recommendationStatus == RecommendationStatus.NO_DATA }

    val recommendationFailed: Boolean
        get() = checklists.values.any { it.recommendationStatus == RecommendationStatus.FAILED }

    var loading by mutableStateOf(false)
        private set

    var error by mutableStateOf<String?>(null)
        private set

    // 요청을 순서대로 보내서, 늦게 도착한 응답이 최신 상태를 덮어쓰지 않게 한다.
    private val mutex = Mutex()
    /** 보여 주고 있는 체크리스트의 날짜 */
    var date by mutableStateOf<LocalDate?>(null)
        private set
    private var regionCode: String? = null

    fun scheduleTitle(id: Long) = schedules.firstOrNull { it.id == id }?.title ?: "연결된 일정 없음"

    /**
     * 날짜의 일정별 체크리스트를 연다. 처음 여는 일정이면 서버가 그 지역 생활수치로 추천 항목을 넣어 만든다.
     * 이미 있던 체크리스트는 서버가 추천을 다시 계산하지 않으므로, 필요하면 여기서 추천 갱신을 요청한다.
     */
    fun load(date: LocalDate, regionCode: String) {
        this.date = date
        this.regionCode = regionCode
        request {
            loading = true
            try {
                // 일정 목록도 여기서 받아야 "다시 시도"로 복구되고, 그사이 바뀐 일정도 반영된다.
                val found = api.timeline(date.toString()).schedules
                    .map { Schedule(it.scheduleId, it.title, it.startAt.substring(11, 16)) }
                schedules = found
                if (found.none { it.id == focusScheduleId }) focusScheduleId = null
                // 서버는 그 날짜의 내 일정만 받는다. 그사이 지워지거나 옮겨진 일정 하나 때문에
                // 나머지 일정의 체크리스트까지 못 여는 일이 없도록 일정마다 따로 연다.
                var failure: Exception? = null
                checklists = schedules.mapNotNull { s ->
                    try {
                        val opened = api.openChecklist(OpenChecklistRequest(date.toString(), s.id, regionCode))
                        // 다른 지역 기준이거나, 예전에 추천을 못 받았으면(조회 실패·예보 없음) 지금 다시 받는다.
                        val stale = opened.regionCode != regionCode || opened.recommendationStatus != RecommendationStatus.OK
                        s.id to if (stale) api.refreshRecommendations(opened.id, regionCode) else opened
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        failure = failure ?: e
                        null
                    }
                }.toMap()
                failure?.let { throw it }
            } finally {
                loading = false
            }
        }
    }

    fun reload() {
        load(date ?: return, regionCode ?: return)
    }

    /** 일정 화면에서 들어올 때: 그 날짜의 일정들을 불러오고 [focusId] 일정을 먼저 보여 준다. */
    fun open(date: LocalDate, focusId: Long?, regionCode: String) {
        if (date != this.date) {
            checklists = emptyMap()
            schedules = emptyList()
        }
        focusScheduleId = focusId
        load(date, regionCode)
    }

    fun add(scheduleId: Long, name: String) {
        val checklist = checklists[scheduleId]
        if (checklist == null) {
            error = "체크리스트를 아직 불러오지 못했어요."
            return
        }
        request { apply(api.addItem(checklist.id, AddItemRequest(name.trim()))) }
    }

    fun setChecked(ids: List<Long>, checked: Boolean) {
        // 체크는 바로 보이도록 먼저 그려 두고, 서버가 거절하면 되돌린다.
        val before = checklists
        checklists = before.mapValues { (_, c) ->
            c.copy(items = c.items.map { if (it.id in ids) it.copy(checked = checked) else it })
        }
        request(onError = { checklists = before }) {
            forEachItem(ids) { apply(api.updateItem(it.checklistId, it.id, UpdateItemRequest(checked = checked))) }
        }
    }

    /** 추천 항목 이름을 바꾸면 서버에서 사용자 항목으로 바뀌어, 추천 갱신 때 지워지지 않는다. */
    fun rename(ids: List<Long>, name: String) = request {
        forEachItem(ids) { apply(api.updateItem(it.checklistId, it.id, UpdateItemRequest(name = name.trim()))) }
    }

    /** 지운 추천 항목은 서버가 기억해서 같은 체크리스트에 다시 추천하지 않는다. */
    fun delete(ids: List<Long>) = request {
        forEachItem(ids) { apply(api.removeItem(it.checklistId, it.id)) }
    }

    private suspend fun forEachItem(ids: List<Long>, action: suspend (CheckItem) -> Unit) {
        items.filter { it.id in ids }.forEach { action(it) }
    }

    private fun apply(updated: ChecklistResponse) {
        checklists = checklists.mapValues { (_, c) -> if (c.id == updated.id) updated else c }
    }

    private fun request(onError: () -> Unit = {}, block: suspend () -> Unit) {
        scope.launch {
            mutex.withLock {
                try {
                    block()
                    error = null
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    error = MoemiApi.messageOf(e)
                    onError()
                }
            }
        }
    }

    companion object {
        /** 미리보기용 예시 일정 */
        val sampleSchedules = listOf(
            Schedule(1, "동아리 모임", "14:00"),
            Schedule(2, "학원", "18:30"),
        )
    }
}
