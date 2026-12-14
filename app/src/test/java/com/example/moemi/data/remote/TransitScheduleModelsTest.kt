package com.example.moemi.data.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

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
}
