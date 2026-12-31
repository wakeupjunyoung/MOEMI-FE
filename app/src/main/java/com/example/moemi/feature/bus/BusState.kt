package com.example.moemi.feature.bus

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.example.moemi.data.remote.AddFavoriteRequest
import com.example.moemi.data.remote.FavoriteRealtimeResponse
import com.example.moemi.data.remote.FavoriteType
import com.example.moemi.data.remote.MoemiApi
import com.example.moemi.data.remote.ReorderFavoritesRequest
import com.example.moemi.data.remote.UpdateFavoriteRequest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalTime

/** 정류장 상세를 여는 데 필요한 값. 이름·번호는 검색 결과나 즐겨찾기에서 가져온다. */
data class StopRef(val cityCode: String?, val nodeId: String, val name: String, val number: String?)

/** 노선 상세를 여는 데 필요한 값. direction 은 즐겨찾기에 저장한 방향("광주역 방면")으로, 있으면 그 방향부터 보여 준다. */
data class RouteRef(
    val cityCode: String?,
    val routeId: String,
    val routeNo: String,
    val routeType: String?,
    val direction: String? = null,
)

/** 버스 탭 안에서 열려 있는 화면 */
sealed interface BusPage {
    data object Home : BusPage
    data class Search(val keyword: String) : BusPage
    data class Stop(val stop: StopRef) : BusPage
    data class Route(val route: RouteRef) : BusPage
}

/**
 * 기능 4 버스 탭의 상태. 즐겨찾기는 서버(/api/transit/favorites)에 저장되어 앱을 다시 열어도 남는다.
 * 실시간 정보 조회가 실패해도 즐겨찾기 목록은 그대로 두고 상태만 바꾼다.
 */
class BusState(private val scope: CoroutineScope) {
    private val api get() = MoemiApi.service

    /** 사용자가 정한 순서의 즐겨찾기와 실시간 정보 */
    var favorites by mutableStateOf<List<FavoriteRealtimeResponse>>(emptyList())
        private set

    /** 한 번이라도 서버에서 받아 왔는지 */
    var loaded by mutableStateOf(false)
        private set

    var refreshing by mutableStateOf(false)
        private set

    /** 마지막으로 실시간 정보를 받은 시각 (앱 기준) */
    var refreshedAt by mutableStateOf<LocalTime?>(null)
        private set

    var error by mutableStateOf<String?>(null)
        private set

    /** 즐겨찾기 추가·삭제 결과를 잠깐 보여 줄 문구 */
    var message by mutableStateOf<String?>(null)

    val pages = mutableStateListOf<BusPage>(BusPage.Home)
    val page: BusPage get() = pages.last()

    // 순서 변경과 새로고침이 엇갈려 옛 순서로 덮어쓰지 않게 차례로 보낸다.
    private val mutex = Mutex()

    fun open(page: BusPage) {
        pages.add(page)
    }

    fun back(): Boolean {
        if (pages.size <= 1) return false
        pages.removeAt(pages.lastIndex)
        return true
    }

    fun refresh() = request {
        refreshing = true
        try {
            favorites = api.favoritesRealtime()
            loaded = true
            refreshedAt = LocalTime.now()
        } finally {
            refreshing = false
        }
    }

    /** STOP 은 정류장, ROUTE 는 노선, STOP_ROUTE 는 정류장+노선이 같으면 같은 즐겨찾기로 본다. */
    fun favoriteId(type: FavoriteType, nodeId: String? = null, routeId: String? = null): Long? =
        favorites.map { it.favorite }.firstOrNull {
            it.type == type &&
                (type == FavoriteType.ROUTE || it.nodeId == nodeId) &&
                (type == FavoriteType.STOP || it.routeId == routeId)
        }?.id

    fun add(request: AddFavoriteRequest) = request {
        api.addFavorite(request)
        favorites = api.favoritesRealtime()
        refreshedAt = LocalTime.now()
        message = "즐겨찾기에 추가했어요"
    }

    /**
     * "우리집 앞 - 302번" 같은 정류장+노선 즐겨찾기. 양방향 노선을 헷갈리지 않도록
     * 노선 상세에서 이 정류장이 속한 방향("광주역 방면")을 찾아 같이 저장한다.
     */
    fun addStopRoute(stop: StopRef, routeId: String, routeNo: String, routeType: String?) = request {
        val direction = runCatching {
            api.routeDetail(routeId, stop.cityCode).directions.firstOrNull { d -> d.stops.any { it.nodeId == stop.nodeId } }?.name
        }.getOrNull()
        api.addFavorite(
            AddFavoriteRequest(
                FavoriteType.STOP_ROUTE, cityCode = stop.cityCode, nodeId = stop.nodeId, nodeName = stop.name,
                nodeNo = stop.number, routeId = routeId, routeNo = routeNo, routeType = routeType, direction = direction,
            )
        )
        favorites = api.favoritesRealtime()
        refreshedAt = LocalTime.now()
        message = "즐겨찾기에 추가했어요"
    }

    fun remove(favoriteId: Long) {
        val before = favorites
        favorites = before.filterNot { it.favorite.id == favoriteId }
        request(onError = { favorites = before }) {
            api.removeFavorite(favoriteId)
            message = "즐겨찾기에서 뺐어요"
        }
    }

    fun rename(favoriteId: Long, alias: String) = request {
        val updated = api.updateFavorite(favoriteId, UpdateFavoriteRequest(alias.trim().ifEmpty { null }))
        favorites = favorites.map { if (it.favorite.id == favoriteId) it.copy(favorite = updated) else it }
    }

    /** 끌어서 옮기는 동안 화면에서만 순서를 바꾼다. 손을 떼면 [saveOrder] 로 서버에 보낸다. */
    fun move(from: Int, to: Int) {
        if (from !in favorites.indices || to !in favorites.indices) return
        favorites = favorites.toMutableList().apply { add(to, removeAt(from)) }
    }

    fun saveOrder() {
        val ids = favorites.map { it.favorite.id }
        request(onError = { refresh() }) { api.reorderFavorites(ReorderFavoritesRequest(ids)) }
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
}
