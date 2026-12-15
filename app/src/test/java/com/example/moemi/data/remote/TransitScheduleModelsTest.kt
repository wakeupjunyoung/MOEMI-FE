package com.example.moemi.data.remote

import com.example.moemi.feature.schedule.ScheduleDraft
import com.example.moemi.feature.schedule.ScheduleState
import com.example.moemi.feature.schedule.ScheduleTone
import com.example.moemi.feature.schedule.ScheduleUi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

/** 기능 4~6 응답을 앱 DTO가 읽는지 확인한다. 본문은 GSM SV 서버의 실제 응답을 줄인 것이다. */
class TransitScheduleModelsTest {

    private val json = MoemiApi.json

    @Test
    fun stopSearch() {
        val body = """
            {"cityCode":"24","keyword":"광주역","status":"OK","source":"국토교통부 국가대중교통정보센터(TAGO)",
             "stops":[{"cityCode":"24","nodeId":"KJB88","name":"광주역","number":"4333","lat":35.164677,"lng":126.90702,"sameNameExists":true}],
             "suggestions":[]}
        """.trimIndent()

        val res = json.decodeFromString<StopSearchResponse>(body)

        assertEquals(SearchStatus.OK, res.status)
        assertTrue(res.stops[0].sameNameExists)
    }

    @Test
    fun emptyRouteSearchHasSuggestions() {
        val body = """
            {"cityCode":"24","keyword":"1000","status":"EMPTY","source":"TAGO","routes":[],"suggestions":[{"keyword":"100","resultCount":4}]}
        """.trimIndent()

        val res = json.decodeFromString<RouteSearchResponse>(body)

        assertEquals(SearchStatus.EMPTY, res.status)
        assertEquals("100", res.suggestions[0].keyword)
    }

    @Test
    fun arrivals() {
        val body = """
            {"cityCode":"24","nodeId":"KJB88","routeId":null,"status":"AVAILABLE","source":"TAGO","fetchedAt":"2026-11-10T12:32:56",
             "arrivals":[{"routeId":"KJB173","routeNo":"57","routeType":"지선버스","vehicleType":"일반차량","remainingStops":1,
                          "arrivalSeconds":54,"arrivalMinutes":0,"expectedAt":"2026-11-10T12:33:50"}]}
        """.trimIndent()

        val res = json.decodeFromString<ArrivalLookupResponse>(body)

        assertEquals(RealtimeStatus.AVAILABLE, res.status)
        assertEquals(0, res.arrivals[0].arrivalMinutes)
    }

    @Test
    fun routeDetailSplitByDirection() {
        val body = """
            {"status":"OK","source":"TAGO","fetchedAt":"2026-11-10T12:33:14",
             "route":{"cityCode":"24","routeId":"KJB70","routeNo":"07","routeType":"간선버스","startStopName":"송원대",
                      "endStopName":"살레시오고/교통문화연수원","firstBusTime":"05:40","lastBusTime":"22:40","intervalMin":7},
             "directions":[
               {"upDownCode":null,"name":"살레시오고/교통문화연수원 방면","stops":[
                 {"nodeId":"KJB3431","name":"송원대","number":"3161","order":1,"upDownCode":null,"lat":35.11,"lng":126.87}]},
               {"upDownCode":null,"name":"송원대 방면","stops":[
                 {"nodeId":"KJB679","name":"살레시오고/교통문화연수원","number":"4466","order":53,"upDownCode":null,"lat":35.21,"lng":126.89}]}]}
        """.trimIndent()

        val res = json.decodeFromString<RouteDetailResponse>(body)

        assertEquals(2, res.directions.size)
        assertEquals("송원대 방면", res.directions[1].name)
        assertEquals(53, res.directions[1].stops[0].order)
    }

    @Test
    fun busLocations() {
        val body = """
            {"cityCode":"24","routeId":"KJB70","status":"AVAILABLE","source":"TAGO","fetchedAt":"2026-11-10T12:33:16",
             "buses":[{"vehicleNo":"광주77바2570","nodeId":"KJB4439","nodeName":"중흥에코파크","nodeOrder":4,"lat":35.21,"lng":126.89}]}
        """.trimIndent()

        assertEquals(4, json.decodeFromString<BusLocationsResponse>(body).buses[0].nodeOrder)
    }

    @Test
    fun favoritesRealtime() {
        val body = """
            [{"favorite":{"id":1,"type":"STOP","cityCode":"24","nodeId":"KJB88","nodeName":"광주역","nodeNo":null,"routeId":null,
                          "routeNo":null,"routeType":null,"direction":null,"alias":null,"sortOrder":0,"createdAt":"2026-11-10T12:32:58"},
              "realtime":{"status":"AVAILABLE","fetchedAt":"2026-11-10T12:32:56","runningBusCount":null,
                          "arrivals":[{"routeId":"KJB70","routeNo":"07","routeType":"간선버스","remainingStops":1,"arrivalSeconds":54,
                                       "arrivalMinutes":0,"expectedAt":"2026-11-10T12:33:50"}]}},
             {"favorite":{"id":2,"type":"ROUTE","cityCode":"24","routeId":"KJB70","routeNo":"07","direction":"송원대 방면","sortOrder":1},
              "realtime":{"status":"FAILED","fetchedAt":null,"arrivals":[],"runningBusCount":null}}]
        """.trimIndent()

        val res = json.decodeFromString<List<FavoriteRealtimeResponse>>(body)

        assertEquals(FavoriteType.STOP, res[0].favorite.type)
        assertEquals(RealtimeStatus.FAILED, res[1].realtime.status)
        // 실시간 조회가 실패해도 즐겨찾기 정보는 그대로 온다.
        assertEquals("송원대 방면", res[1].favorite.direction)
    }

    @Test
    fun ambiguousSentence() {
        val body = """
            {"text":"3시 회의","title":"회의","date":null,"startTime":null,"endTime":null,"place":null,
             "startTimeOptions":["03:00:00","15:00:00"],"missingFields":["date","startTime"],
             "notes":["오전인지 오후인지 확인해 주세요."],"suggestedPrepMinutes":30,
             "travel":{"status":"NO_DESTINATION","mode":null,"requestedMode":"BUS","forcedWalk":false,"minutes":null,
                       "suggestedMinutes":null,"walkMinutes":null,"distanceM":null,"summary":null},
             "conflicts":[]}
        """.trimIndent()

        val draft = ScheduleDraft.from(json.decodeFromString<ScheduleCandidateResponse>(body))

        assertEquals(listOf(LocalTime.of(3, 0), LocalTime.of(15, 0)), draft.startOptions)
        assertEquals(setOf("date", "startTime"), draft.missing)
        assertFalse(draft.canSave)
        assertEquals(0, draft.travelMinutes)
    }

    @Test
    fun timelineWithConflict() {
        val body = """
            {"date":"2026-11-11",
             "schedules":[{"scheduleId":1,"title":"검증","startAt":"2026-11-11T15:00:00","endAt":"2026-11-11T16:00:00",
               "place":"광주송정역","memo":null,"repeatType":"NONE","prepMinutes":20,"travelMinutes":30,"travelMode":"BUS",
               "prepStartAt":"2026-11-11T14:10:00","departAt":"2026-11-11T14:30:00","checklist":null}],
             "blocks":[{"type":"TRAVEL","scheduleId":1,"start":"2026-11-11T14:30:00","end":"2026-11-11T15:00:00","label":"버스 · 광주송정역(으)로 이동"}],
             "conflicts":[{"type":"OVERLAP","date":"2026-11-11","earlierScheduleId":1,"earlierTitle":"검증","laterScheduleId":2,
               "laterTitle":"겹침","message":"'검증'과(와) '겹침' 일정 시간이 겹칩니다."}]}
        """.trimIndent()

        val res = json.decodeFromString<TimelineResponse>(body)

        assertEquals(TravelMode.BUS, res.schedules[0].travelMode)
        assertEquals(ConflictType.OVERLAP, res.conflicts[0].type)
        assertEquals(BlockType.TRAVEL, res.blocks[0].type)
    }

    @Test
    fun scheduleRequestLeavesOutReminderWhenFollowingDefault() {
        val draft = ScheduleDraft(
            title = " 동아리 모임 ", date = LocalDate.of(2026, 11, 11), start = LocalTime.of(14, 0),
            place = "광주송정역", prepMinutes = 30, travelMinutes = 40, travelMode = TravelMode.BUS,
        )

        val body = json.encodeToString(draft.toRequest(conflictConfirmed = false))

        assertEquals(
            """{"title":"동아리 모임","date":"2026-11-11","startTime":"14:00","place":"광주송정역","repeatType":"NONE",""" +
                """"prepMinutes":30,"travelMinutes":40,"travelMode":"BUS"}""",
            body
        )
    }

    @Test
    fun confirmedConflictIsSent() {
        val draft = ScheduleDraft(title = "회의", date = LocalDate.of(2026, 11, 11), start = LocalTime.of(15, 0))

        val body = json.encodeToString(draft.toRequest(conflictConfirmed = true))

        assertTrue(body.contains(""""conflictConfirmed":true"""))
        assertNull(draft.toRequest(conflictConfirmed = true).reminderOffsetsMinutes)
    }

    @Test
    fun scheduleEndingAfterMidnightIsReadAndFlagged() {
        val body = """
            {"id":3,"title":"야간 근무","date":"2026-11-11","startTime":"22:00:00","endTime":"01:00:00","endsNextDay":true,
             "repeatType":"WEEKLY","repeatUntil":"2026-12-31","reminderOffsetsMinutes":[]}
        """.trimIndent()

        val draft = ScheduleDraft.from(json.decodeFromString<ScheduleResponse>(body))

        assertTrue(draft.endsNextDay)
        assertTrue(draft.canSave)
        assertEquals("01:00 (다음 날)", ScheduleState.endLabel(LocalTime.of(1, 0), nextDay = true))
        // 반복 종료일은 화면에서 고치지 않아도 수정할 때 다시 보내야 지워지지 않는다.
        assertEquals("2026-12-31", draft.toRequest(conflictConfirmed = false).repeatUntil)
    }

    @Test
    fun endEqualToStartCannotBeSaved() {
        val draft = ScheduleDraft(title = "회의", date = LocalDate.of(2026, 11, 11), start = LocalTime.of(15, 0), end = LocalTime.of(15, 0))

        assertFalse(draft.canSave)
    }

    @Test
    fun clearingOffsetsOnEditIsSentAsEmptyList() {
        // 켜짐·기준은 남기고 시점만 모두 지운 수정. null 로 보내면 서버가 예전 시점(30분 전)을 그대로 둔다.
        val draft = ScheduleDraft(
            id = 7, title = "회의", date = LocalDate.of(2026, 11, 11), start = LocalTime.of(15, 0),
            reminderEnabled = true, reminderAnchor = ReminderAnchor.START, reminderOffsets = emptyList(), hadCustomReminder = true,
        )

        assertTrue(json.encodeToString(draft.toRequest(conflictConfirmed = false)).contains(""""reminderOffsetsMinutes":[]"""))
    }

    @Test
    fun conflictTextHidesDeveloperHint() {
        assertEquals(
            "'회의'과(와) '학원' 일정 시간이 겹칩니다. 외 1건",
            ScheduleState.conflictText("'회의'과(와) '학원' 일정 시간이 겹칩니다. 외 1건 확인 후 conflictConfirmed=true로 다시 저장해 주세요.")
        )
        assertEquals("일정 시간이 겹칩니다.", ScheduleState.conflictText("일정 시간이 겹칩니다."))
    }

    @Test
    fun editKeepsReminderUnlessItIsResetToDefault() {
        val saved = ScheduleDraft(
            id = 7, title = "회의", date = LocalDate.of(2026, 11, 11), start = LocalTime.of(15, 0),
            reminderEnabled = true, reminderOffsets = listOf(30), hadCustomReminder = true,
        )

        // 알림을 건드리지 않은 수정은 그 값을 그대로 다시 보낸다.
        assertEquals(listOf(30), saved.toRequest(conflictConfirmed = false).reminderOffsetsMinutes)

        // 기본값으로 되돌리면 빈 목록을 보내야 서버가 기본 시점으로 바꾼다 (null 은 "그대로 두기").
        val reset = saved.copy(reminderEnabled = null, reminderAnchor = null, reminderOffsets = emptyList())
        assertTrue(reset.resetsReminder)
        assertEquals(emptyList<Int>(), reset.toRequest(conflictConfirmed = false).reminderOffsetsMinutes)
    }

    @Test
    fun overnightScheduleIsCarriedToTheNextDay() {
        val overnight = TimelineSchedule(
            scheduleId = 3, title = "야간 근무", startAt = "2026-12-15T22:00:00", endAt = "2026-12-16T01:00:00",
            prepStartAt = "2026-12-15T22:00:00", departAt = "2026-12-15T22:00:00", endsNextDay = true,
        )

        with(ScheduleState) {
            assertTrue(overnight.endsOn(LocalDate.of(2026, 12, 16)))
            assertFalse(overnight.endsOn(LocalDate.of(2026, 12, 17)))
            assertFalse(overnight.copy(endsNextDay = false).endsOn(LocalDate.of(2026, 12, 16)))
        }
        val carried = ScheduleUi(
            id = 3, title = "야간 근무", start = LocalTime.MIN, end = LocalTime.of(1, 0),
            endLabel = ScheduleState.endLabel(LocalTime.of(1, 0), nextDay = false), place = null,
            tone = ScheduleTone.PRIMARY, prepStartAt = LocalTime.MIN, departAt = LocalTime.MIN,
            prepMinutes = 0, travelMinutes = 0, travelLabel = null, source = overnight, carriedOver = true,
        )
        assertEquals("전날 22:00 – 01:00", carried.timeText)
    }
}
