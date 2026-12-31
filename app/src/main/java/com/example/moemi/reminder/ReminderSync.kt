package com.example.moemi.reminder

import android.content.Context
import com.example.moemi.data.remote.DeviceId
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.IOException
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * 서버의 예정 알림을 받아 휴대폰에 예약한다.
 * 앱을 열 때와 일정을 추가·수정·삭제한 뒤에 부른다. 서버에 못 붙으면 마지막으로 받은 목록을 그대로 둔다.
 */
object ReminderSync {

    data class State(
        val reminders: List<UpcomingReminder> = emptyList(),
        val syncedAt: LocalDateTime? = null,
        val syncing: Boolean = false,
        /** 마지막 시도가 실패했다면 그 이유 */
        val error: String? = null,
    )

    // 앱을 열 때와 저장 직후의 동기화가 겹쳐도, 먼저 보낸 옛 응답이 나중에 예약을 덮어쓰지 않게 한다.
    private val mutex = Mutex()

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    /** 저장해 둔 목록으로 화면 상태를 채운다 (네트워크 없이). */
    fun load(context: Context) {
        _state.value = _state.value.copy(
            reminders = ReminderStore.reminders(context),
            syncedAt = ReminderStore.syncedAt(context),
        )
    }

    suspend fun sync(context: Context) = mutex.withLock {
        val appContext = context.applicationContext
        _state.value = _state.value.copy(syncing = true)
        try {
            val reminders = ReminderApi.fetchUpcoming(DeviceId.get(appContext))
            val now = LocalDateTime.now(ZoneId.of("Asia/Seoul"))
            ReminderStore.saveSynced(appContext, reminders, now)
            ReminderScheduler.apply(appContext, reminders)
            _state.value = State(reminders = reminders, syncedAt = now)
        } catch (e: IOException) {
            // 서버에 못 붙어도 예약해 둔 알림은 그대로 울린다.
            ReminderScheduler.apply(appContext, ReminderStore.reminders(appContext))
            _state.value = State(
                reminders = ReminderStore.reminders(appContext),
                syncedAt = ReminderStore.syncedAt(appContext),
                error = "서버에 연결하지 못했어요",
            )
        }
    }
}
