package com.example.moemi.data.remote

import kotlinx.serialization.Serializable

// ── 기능 4: 버스 노선·정류장 즐겨찾기 (/api/transit) ──
// TAGO 조회 실패는 HTTP 에러가 아니라 200 + status 로 온다.

@Serializable
enum class SearchStatus { OK, EMPTY, FAILED }

/** 실시간 정보 상태. 어떤 상태든 즐겨찾기와 정적 노선 정보는 그대로 보여 준다. */
@Serializable
enum class RealtimeStatus { AVAILABLE, NO_BUS, NOT_SUPPORTED, ROUTE_NOT_FOUND, FAILED }

@Serializable
enum class RouteDetailStatus { OK, STALE, NOT_FOUND, FAILED }

/** STOP: 정류장의 모든 노선, ROUTE: 노선 운행 대수, STOP_ROUTE: 한 정류장의 한 노선("우리집 앞 - 302번") */
@Serializable
enum class FavoriteType { STOP, ROUTE, STOP_ROUTE }

/** 검색 결과가 없을 때 결과가 있는 비슷한 검색어 */
@Serializable
data class Suggestion(val keyword: String, val resultCount: Int)

/** sameNameExists 면 이름이 같은 정류장이 또 있으니 번호·방면을 같이 보여 준다. */
@Serializable
data class StopResponse(
    val cityCode: String,
    val nodeId: String,
    val name: String,
    val number: String? = null,
    val lat: Double? = null,
    val lng: Double? = null,
    val sameNameExists: Boolean = false,
)

@Serializable
data class StopSearchResponse(
    val cityCode: String,
    val keyword: String,
    val status: SearchStatus,
    val source: String,
    val stops: List<StopResponse>,
    val suggestions: List<Suggestion> = emptyList(),
)

/** 비슷한 번호의 노선을 구분하도록 기점(startStopName) ↔ 종점(endStopName)을 같이 보여 준다. */
@Serializable
data class RouteResponse(
    val cityCode: String,
    val routeId: String,
    val routeNo: String,
    val routeType: String? = null,
    val startStopName: String? = null,
    val endStopName: String? = null,
    val firstBusTime: String? = null,
    val lastBusTime: String? = null,
    val intervalMin: Int? = null,
)

@Serializable
data class RouteSearchResponse(
    val cityCode: String,
    val keyword: String? = null,
    val status: SearchStatus,
    val source: String,
    val routes: List<RouteResponse>,
    val suggestions: List<Suggestion> = emptyList(),
)

@Serializable
data class RouteStopResponse(
    val nodeId: String,
    val name: String,
    val number: String? = null,
    val order: Int,
    val upDownCode: String? = null,
)

/** 노선의 한 방향. name 은 "광주역 방면" */
@Serializable
data class RouteDirectionResponse(val upDownCode: String? = null, val name: String, val stops: List<RouteStopResponse>)

@Serializable
data class RouteDetailResponse(
    val status: RouteDetailStatus,
    val source: String,
    val fetchedAt: String? = null,
    val route: RouteResponse? = null,
    val directions: List<RouteDirectionResponse> = emptyList(),
)

/** nodeOrder 를 노선 상세의 정류장 order 와 맞춰 버스 위치를 그린다. */
@Serializable
data class BusLocationResponse(
    val vehicleNo: String? = null,
    val nodeId: String? = null,
    val nodeName: String? = null,
    val nodeOrder: Int? = null,
)

@Serializable
data class BusLocationsResponse(
    val cityCode: String,
    val routeId: String,
    val status: RealtimeStatus,
    val fetchedAt: String? = null,
    val buses: List<BusLocationResponse> = emptyList(),
)

/** arrivalMinutes 가 0이면 "곧 도착" */
@Serializable
data class ArrivalResponse(
    val routeId: String? = null,
    val routeNo: String? = null,
    val routeType: String? = null,
    /** 저상·일반 등 차량 종류. 도시에 따라 없다. */
    val vehicleType: String? = null,
    val remainingStops: Int? = null,
    val arrivalSeconds: Int? = null,
    val arrivalMinutes: Int? = null,
    val expectedAt: String? = null,
)

@Serializable
data class ArrivalLookupResponse(
    val cityCode: String,
    val nodeId: String,
    val routeId: String? = null,
    val status: RealtimeStatus,
    val fetchedAt: String? = null,
    val arrivals: List<ArrivalResponse> = emptyList(),
)

/** 이름은 검색 결과에서 복사해 두어 TAGO 가 안 될 때도 즐겨찾기를 보여 줄 수 있게 한다. */
@Serializable
data class AddFavoriteRequest(
    val type: FavoriteType,
    val cityCode: String? = null,
    val nodeId: String? = null,
    val nodeName: String? = null,
    val nodeNo: String? = null,
    val routeId: String? = null,
    val routeNo: String? = null,
    val routeType: String? = null,
    val direction: String? = null,
    val alias: String? = null,
)

/** 빈 값이나 null 이면 별칭을 지운다. */
@Serializable
data class UpdateFavoriteRequest(val alias: String?)

@Serializable
data class ReorderFavoritesRequest(val favoriteIds: List<Long>)

@Serializable
data class FavoriteResponse(
    val id: Long,
    val type: FavoriteType,
    val cityCode: String,
    val nodeId: String? = null,
    val nodeName: String? = null,
    val nodeNo: String? = null,
    val routeId: String? = null,
    val routeNo: String? = null,
    val routeType: String? = null,
    val direction: String? = null,
    val alias: String? = null,
    val sortOrder: Int,
)

/** runningBusCount 는 ROUTE 즐겨찾기에서만 온다. */
@Serializable
data class FavoriteRealtime(
    val status: RealtimeStatus,
    val fetchedAt: String? = null,
    val arrivals: List<ArrivalResponse> = emptyList(),
    val runningBusCount: Int? = null,
)

@Serializable
data class FavoriteRealtimeResponse(val favorite: FavoriteResponse, val realtime: FavoriteRealtime)
