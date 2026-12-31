package com.example.moemi.feature.bus

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.moemi.data.remote.AddFavoriteRequest
import com.example.moemi.data.remote.ArrivalLookupResponse
import com.example.moemi.data.remote.FavoriteType
import com.example.moemi.data.remote.MoemiApi
import com.example.moemi.data.remote.RealtimeStatus
import com.example.moemi.data.remote.RouteSearchResponse
import com.example.moemi.data.remote.SearchStatus
import com.example.moemi.ui.components.AppCard
import com.example.moemi.ui.components.AppIcons
import com.example.moemi.ui.components.HorizontalLine
import com.example.moemi.ui.theme.Background
import com.example.moemi.ui.theme.CautionFg
import com.example.moemi.ui.theme.Primary
import com.example.moemi.ui.theme.TextPrimary
import com.example.moemi.ui.theme.TextSecondary
import com.example.moemi.ui.theme.TextTertiary
import kotlinx.coroutines.CancellationException

/** 정류장 상세: 실시간 도착 정보(30초마다 갱신)와 지나는 노선. 노선마다 "이 정류장 - 노선" 즐겨찾기를 할 수 있다. */
@Composable
fun BusStopScreen(state: BusState, stop: StopRef, modifier: Modifier = Modifier) {
    var arrivals by remember(stop) { mutableStateOf<ArrivalLookupResponse?>(null) }
    var arrivalsFailed by remember(stop) { mutableStateOf(false) }
    var routes by remember(stop) { mutableStateOf<RouteSearchResponse?>(null) }
    var routesFailed by remember(stop) { mutableStateOf(false) }
    var routesRetry by remember { mutableIntStateOf(0) }
    var arrivalsRetry by remember { mutableIntStateOf(0) }

    PollWhileVisible(Pair(stop, arrivalsRetry)) {
        try {
            arrivals = MoemiApi.service.arrivals(stop.nodeId, stop.cityCode)
            arrivalsFailed = false
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            // 서버에 못 붙으면 TAGO 실패와 같은 안내를 보여 준다.
            arrivalsFailed = true
        }
    }
    LaunchedEffect(stop, routesRetry) {
        routesFailed = false
        try {
            routes = MoemiApi.service.routesOfStop(stop.nodeId, stop.cityCode)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            routesFailed = true
        }
    }

    val stopFavoriteId = state.favoriteId(FavoriteType.STOP, nodeId = stop.nodeId)

    Column(
        modifier
            .fillMaxSize()
            .background(Background)
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 24.dp)
    ) {
        BusPageHeader(
            title = {
                Column {
                    Text(stop.name, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                    stop.number?.let { Text("정류장 $it", fontSize = 12.sp, color = TextSecondary) }
                }
            },
            onBack = { state.back() },
            trailing = {
                StarButton(stopFavoriteId != null) {
                    if (stopFavoriteId != null) state.remove(stopFavoriteId)
                    else state.add(
                        AddFavoriteRequest(
                            FavoriteType.STOP, cityCode = stop.cityCode, nodeId = stop.nodeId,
                            nodeName = stop.name, nodeNo = stop.number,
                        )
                    )
                }
            }
        )
        state.message?.let { Text(it, fontSize = 13.sp, color = Primary, modifier = Modifier.padding(start = 20.dp, top = 4.dp)) }
        state.error?.let { Text(it, fontSize = 13.sp, color = CautionFg, modifier = Modifier.padding(start = 20.dp, top = 4.dp)) }

        Column(Modifier.padding(horizontal = 16.dp)) {
            SectionTitle("도착 정보", clockOf(arrivals?.fetchedAt)?.let { "$it 조회 · 30초마다 갱신" })
            AppCard {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                    val current = arrivals
                    when {
                        arrivalsFailed -> RealtimeStatusRow(RealtimeStatus.FAILED) { arrivalsRetry++ }
                        current == null -> Text("불러오는 중…", fontSize = 13.sp, color = TextSecondary, modifier = Modifier.padding(vertical = 8.dp))
                        current.status != RealtimeStatus.AVAILABLE -> RealtimeStatusRow(current.status) { arrivalsRetry++ }
                        else -> current.arrivals.forEachIndexed { i, arrival ->
                            if (i > 0) HorizontalLine()
                            ArrivalRow(arrival) {
                                val routeId = arrival.routeId
                                if (routeId != null) {
                                    val id = state.favoriteId(FavoriteType.STOP_ROUTE, stop.nodeId, routeId)
                                    Spacer(Modifier.width(4.dp))
                                    StarButton(id != null) {
                                        if (id != null) state.remove(id)
                                        else state.addStopRoute(stop, routeId, arrival.routeNo ?: "", arrival.routeType)
                                    }
                                }
                            }
                        }
                    }
                }
            }
            Text(
                "노선 옆 별을 누르면 '이 정류장 - 노선'으로 즐겨찾기해요",
                fontSize = 11.sp,
                color = TextTertiary,
                modifier = Modifier.padding(start = 4.dp, top = 8.dp)
            )

            SectionTitle("지나는 노선", routes?.routes?.size?.let { "${it}개" })
            val result = routes
            when {
                routesFailed -> MessageCard("노선을 불러오지 못했어요", "다시 시도") { routesRetry++ }
                result == null -> MessageCard("불러오는 중…")
                result.status == SearchStatus.FAILED -> MessageCard("노선을 불러오지 못했어요", "다시 시도") { routesRetry++ }
                result.routes.isEmpty() -> MessageCard("이 정류장을 지나는 노선 정보가 없어요")
                else -> AppCard {
                    result.routes.forEachIndexed { i, route ->
                        if (i > 0) HorizontalLine(Modifier.padding(horizontal = 16.dp))
                        val id = state.favoriteId(FavoriteType.STOP_ROUTE, stop.nodeId, route.routeId)
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable {
                                    state.open(BusPage.Route(RouteRef(route.cityCode, route.routeId, route.routeNo, route.routeType)))
                                }
                                .padding(start = 16.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RouteBadge(route.routeNo, routeColorOf(route.routeType))
                            Spacer(Modifier.width(10.dp))
                            Text(
                                "${route.startStopName ?: "?"} ↔ ${route.endStopName ?: "?"}",
                                fontSize = 13.sp,
                                color = TextSecondary,
                                modifier = Modifier.weight(1f)
                            )
                            StarButton(id != null) {
                                if (id != null) state.remove(id)
                                else state.addStopRoute(stop, route.routeId, route.routeNo, route.routeType)
                            }
                            Icon(AppIcons.ChevronRight, contentDescription = null, tint = TextTertiary, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SectionTitle(title: String, trailing: String?) {
    Row(
        Modifier.fillMaxWidth().padding(start = 4.dp, top = 22.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = TextPrimary, modifier = Modifier.weight(1f))
        trailing?.let { Text(it, fontSize = 11.sp, color = TextTertiary) }
    }
}
