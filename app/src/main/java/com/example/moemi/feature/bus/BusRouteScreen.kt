package com.example.moemi.feature.bus

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.moemi.data.remote.AddFavoriteRequest
import com.example.moemi.data.remote.BusLocationsResponse
import com.example.moemi.data.remote.FavoriteType
import com.example.moemi.data.remote.MoemiApi
import com.example.moemi.data.remote.RealtimeStatus
import com.example.moemi.data.remote.RouteDetailResponse
import com.example.moemi.data.remote.RouteDetailStatus
import com.example.moemi.ui.components.AppCard
import com.example.moemi.ui.components.AppChip
import com.example.moemi.ui.components.AppIcons
import com.example.moemi.ui.components.HorizontalLine
import com.example.moemi.ui.theme.Background
import com.example.moemi.ui.theme.BorderStrong
import com.example.moemi.ui.theme.CautionFg
import com.example.moemi.ui.theme.NormalFg
import com.example.moemi.ui.theme.Primary
import com.example.moemi.ui.theme.TextPrimary
import com.example.moemi.ui.theme.TextSecondary
import com.example.moemi.ui.theme.TextTertiary
import kotlinx.coroutines.CancellationException

/** 노선 상세: 방향을 골라 정류장 순서와 운행 중인 버스 위치를 본다. 노선 즐겨찾기는 고른 방향으로 저장한다. */
@Composable
fun BusRouteScreen(state: BusState, route: RouteRef, modifier: Modifier = Modifier) {
    var detail by remember(route) { mutableStateOf<RouteDetailResponse?>(null) }
    var detailFailed by remember(route) { mutableStateOf(false) }
    var locations by remember(route) { mutableStateOf<BusLocationsResponse?>(null) }
    var retry by remember { mutableIntStateOf(0) }
    // 사용자가 고르기 전에는 null
    var pickedDirection by rememberSaveable(route.routeId) { mutableStateOf<Int?>(null) }

    LaunchedEffect(route, retry) {
        detailFailed = false
        try {
            detail = MoemiApi.service.routeDetail(route.routeId, route.cityCode)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            detailFailed = true
        }
    }
    PollWhileVisible(route) {
        try {
            locations = MoemiApi.service.busLocations(route.routeId, route.cityCode)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // 한 번 실패했다고 보이던 위치를 지우지 않는다. 조회 시각이 같이 보이고, 다음 주기에 다시 받는다.
        }
    }

    val info = detail?.route
    val directions = detail?.directions.orEmpty()
    val directionIndex = pickedDirection ?: directions.indexOfFirst { it.name == route.direction }.coerceAtLeast(0)
    val direction = directions.getOrNull(directionIndex)
    val favoriteId = state.favoriteId(FavoriteType.ROUTE, routeId = route.routeId)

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
                Row(verticalAlignment = Alignment.CenterVertically) {
                    RouteBadge(route.routeNo, routeColorOf(route.routeType ?: info?.routeType))
                    Spacer(Modifier.width(8.dp))
                    Text(direction?.name ?: "노선", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                }
            },
            onBack = { state.back() },
            trailing = {
                StarButton(favoriteId != null) {
                    if (favoriteId != null) state.remove(favoriteId)
                    else state.add(
                        AddFavoriteRequest(
                            FavoriteType.ROUTE, cityCode = route.cityCode, routeId = route.routeId,
                            routeNo = route.routeNo, routeType = route.routeType ?: info?.routeType, direction = direction?.name,
                        )
                    )
                }
            }
        )
        state.message?.let { Text(it, fontSize = 13.sp, color = Primary, modifier = Modifier.padding(start = 20.dp, top = 4.dp)) }
        state.error?.let { Text(it, fontSize = 13.sp, color = CautionFg, modifier = Modifier.padding(start = 20.dp, top = 4.dp)) }

        Column(Modifier.padding(horizontal = 16.dp)) {
            // 노선 정보
            info?.let {
                Spacer(Modifier.height(12.dp))
                AppCard {
                    Column(Modifier.padding(16.dp)) {
                        Text("${it.startStopName ?: "?"} ↔ ${it.endStopName ?: "?"}", fontSize = 15.sp, color = TextPrimary)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            listOfNotNull(
                                it.routeType,
                                if (it.firstBusTime != null || it.lastBusTime != null) "첫차 ${it.firstBusTime ?: "-"} · 막차 ${it.lastBusTime ?: "-"}" else null,
                                it.intervalMin?.let { m -> "배차 ${m}분" },
                            ).joinToString(" · "),
                            fontSize = 12.sp,
                            color = TextSecondary
                        )
                    }
                }
            }

            when {
                detailFailed -> {
                    Spacer(Modifier.height(12.dp))
                    MessageCard("노선 정보를 불러오지 못했어요", "다시 시도") { retry++ }
                }
                detail == null -> {
                    Spacer(Modifier.height(12.dp))
                    MessageCard("불러오는 중…")
                }
                detail!!.status == RouteDetailStatus.NOT_FOUND -> {
                    Spacer(Modifier.height(12.dp))
                    MessageCard("운행 정보 없음 · 노선이 바뀌었는지 확인해 주세요")
                }
                detail!!.status == RouteDetailStatus.FAILED -> {
                    Spacer(Modifier.height(12.dp))
                    MessageCard("노선 정보를 불러오지 못했어요", "다시 시도") { retry++ }
                }
                else -> {
                    if (detail!!.status == RouteDetailStatus.STALE) {
                        Text(
                            "최신 정보가 아닐 수 있어요 (마지막으로 받은 노선)",
                            fontSize = 12.sp,
                            color = NormalFg,
                            modifier = Modifier.padding(start = 4.dp, top = 10.dp)
                        )
                    }
                    // 방향 선택
                    Row(
                        Modifier.padding(top = 16.dp).horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        directions.forEachIndexed { i, d -> AppChip(d.name, i == directionIndex, { pickedDirection = i }) }
                    }
                    val buses = locations
                    SectionTitle(
                        "정류장",
                        when {
                            buses == null -> null
                            buses.status == RealtimeStatus.AVAILABLE ->
                                "운행 중 ${buses.buses.size}대" + (clockOf(buses.fetchedAt)?.let { " · $it 조회" } ?: "")
                            buses.status == RealtimeStatus.NO_BUS -> "지금 운행 중인 버스가 없어요"
                            else -> "버스 위치를 불러올 수 없어요"
                        }
                    )
                    direction?.let { d ->
                        val busOrders = buses?.buses.orEmpty().mapNotNull { it.nodeOrder }.toSet()
                        AppCard {
                            d.stops.forEachIndexed { i, stop ->
                                if (i > 0) HorizontalLine(Modifier.padding(start = 44.dp, end = 16.dp))
                                val hasBus = stop.order in busOrders
                                Row(
                                    Modifier
                                        .fillMaxWidth()
                                        .clickable { state.open(BusPage.Stop(StopRef(route.cityCode, stop.nodeId, stop.name, stop.number))) }
                                        .padding(horizontal = 16.dp, vertical = 11.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(Modifier.width(20.dp), contentAlignment = Alignment.Center) {
                                        if (hasBus) {
                                            Icon(AppIcons.Bus, contentDescription = "버스 위치", tint = Primary, modifier = Modifier.size(18.dp))
                                        } else {
                                            Box(Modifier.size(8.dp).clip(CircleShape).background(BorderStrong))
                                        }
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            stop.name,
                                            fontSize = 14.sp,
                                            fontWeight = if (hasBus) FontWeight.Bold else FontWeight.Normal,
                                            color = TextPrimary
                                        )
                                        stop.number?.let { Text("정류장 $it", fontSize = 11.sp, color = TextTertiary) }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
