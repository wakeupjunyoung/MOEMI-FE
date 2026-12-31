package com.example.moemi.feature.bus

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import com.example.moemi.data.remote.FavoriteType
import com.example.moemi.data.remote.MoemiApi
import com.example.moemi.data.remote.RouteSearchResponse
import com.example.moemi.data.remote.SearchStatus
import com.example.moemi.data.remote.StopSearchResponse
import com.example.moemi.data.remote.Suggestion
import com.example.moemi.ui.components.AppCard
import com.example.moemi.ui.components.AppChip
import com.example.moemi.ui.components.HorizontalLine
import com.example.moemi.ui.theme.Background
import com.example.moemi.ui.theme.CautionFg
import com.example.moemi.ui.theme.Primary
import com.example.moemi.ui.theme.TextPrimary
import com.example.moemi.ui.theme.TextSecondary
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

private enum class SearchTab(val label: String) { STOP("정류장"), ROUTE("노선") }

/** 노선번호·정류장 이름·정류장 번호 검색 결과. 같은 이름 정류장은 번호로, 노선은 기점↔종점으로 구분한다. */
@Composable
fun BusSearchScreen(state: BusState, keyword: String, modifier: Modifier = Modifier) {
    var query by rememberSaveable(keyword) { mutableStateOf(keyword) }
    var stops by remember(query) { mutableStateOf<StopSearchResponse?>(null) }
    var routes by remember(query) { mutableStateOf<RouteSearchResponse?>(null) }
    var error by remember(query) { mutableStateOf<String?>(null) }
    var retry by remember { mutableIntStateOf(0) }
    var tab by rememberSaveable { mutableStateOf<SearchTab?>(null) }

    LaunchedEffect(query, retry) {
        error = null
        try {
            coroutineScope {
                val s = async { MoemiApi.service.searchStops(query) }
                val r = async { MoemiApi.service.searchRoutes(query) }
                stops = s.await()
                routes = r.await()
            }
            // 숫자만 쓰면 노선번호일 가능성이 높으니 결과가 있으면 노선 탭부터 보여 준다.
            if (tab == null) {
                tab = if (query.all { it.isDigit() } && routes?.routes?.isNotEmpty() == true || stops?.stops.isNullOrEmpty())
                    SearchTab.ROUTE else SearchTab.STOP
            }
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            error = MoemiApi.messageOf(e)
        }
    }

    Column(
        modifier
            .fillMaxSize()
            .background(Background)
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 24.dp)
    ) {
        BusPageHeader(
            title = { Text("'$query' 검색 결과", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = TextPrimary) },
            onBack = { state.back() }
        )

        Row(
            Modifier.padding(start = 20.dp, top = 12.dp, bottom = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SearchTab.entries.forEach { t ->
                val count = when (t) {
                    SearchTab.STOP -> stops?.stops?.size
                    SearchTab.ROUTE -> routes?.routes?.size
                }
                AppChip("${t.label}${count?.let { " $it" } ?: ""}", (tab ?: SearchTab.STOP) == t, { tab = t })
            }
        }

        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
            when {
                error != null -> MessageCard(error!!, "다시 시도") { retry++ }
                stops == null || routes == null -> MessageCard("검색하는 중…")
                (tab ?: SearchTab.STOP) == SearchTab.STOP -> StopResults(state, stops!!, onSuggestion = { query = it; tab = null }) { retry++ }
                else -> RouteResults(state, routes!!, onSuggestion = { query = it; tab = null }) { retry++ }
            }
        }
    }
}

@Composable
private fun StopResults(state: BusState, result: StopSearchResponse, onSuggestion: (String) -> Unit, onRetry: () -> Unit) {
    when (result.status) {
        SearchStatus.FAILED -> MessageCard("정류장을 검색하지 못했어요", "다시 시도", onRetry)
        SearchStatus.EMPTY -> EmptyResult("정류장", result.suggestions, onSuggestion)
        SearchStatus.OK -> AppCard {
            result.stops.forEachIndexed { i, stop ->
                if (i > 0) HorizontalLine(Modifier.padding(horizontal = 16.dp))
                val ref = StopRef(stop.cityCode, stop.nodeId, stop.name, stop.number)
                val favoriteId = state.favoriteId(FavoriteType.STOP, nodeId = stop.nodeId)
                Row(
                    Modifier.fillMaxWidth().clickable { state.open(BusPage.Stop(ref)) }.padding(start = 16.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(stop.name, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                        Spacer(Modifier.height(2.dp))
                        Text(
                            listOfNotNull(
                                stop.number?.let { "정류장 $it" },
                                if (stop.sameNameExists) "같은 이름 정류장이 있어요 · 번호를 확인하세요" else null,
                            ).joinToString(" · ").ifEmpty { "정류장 번호 없음" },
                            fontSize = 12.sp,
                            color = if (stop.sameNameExists) Primary else TextSecondary
                        )
                    }
                    StarButton(favoriteId != null) {
                        if (favoriteId != null) state.remove(favoriteId)
                        else state.add(
                            AddFavoriteRequest(
                                FavoriteType.STOP, cityCode = stop.cityCode, nodeId = stop.nodeId,
                                nodeName = stop.name, nodeNo = stop.number,
                            )
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RouteResults(state: BusState, result: RouteSearchResponse, onSuggestion: (String) -> Unit, onRetry: () -> Unit) {
    when (result.status) {
        SearchStatus.FAILED -> MessageCard("노선을 검색하지 못했어요", "다시 시도", onRetry)
        SearchStatus.EMPTY -> EmptyResult("노선", result.suggestions, onSuggestion)
        SearchStatus.OK -> AppCard {
            result.routes.forEachIndexed { i, route ->
                if (i > 0) HorizontalLine(Modifier.padding(horizontal = 16.dp))
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable { state.open(BusPage.Route(RouteRef(route.cityCode, route.routeId, route.routeNo, route.routeType))) }
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RouteBadge(route.routeNo, routeColorOf(route.routeType))
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            "${route.startStopName ?: "?"} ↔ ${route.endStopName ?: "?"}",
                            fontSize = 14.sp,
                            color = TextPrimary
                        )
                        route.routeType?.let { Text(it, fontSize = 12.sp, color = TextSecondary) }
                    }
                    Text("방향 선택", fontSize = 12.sp, color = Primary)
                }
            }
        }
    }
}

/** 결과가 없을 때: 결과가 있는 비슷한 검색어를 제안하거나, 없다고 분명히 알려 준다. */
@Composable
private fun EmptyResult(kind: String, suggestions: List<Suggestion>, onSuggestion: (String) -> Unit) {
    AppCard {
        Column(Modifier.padding(16.dp)) {
            Text("$kind 검색 결과가 없어요", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
            Spacer(Modifier.height(4.dp))
            if (suggestions.isEmpty()) {
                Text("철자를 확인하거나 정류장 번호·노선번호로 검색해 보세요", fontSize = 13.sp, color = TextSecondary)
            } else {
                Text("이 검색어를 찾으셨나요?", fontSize = 13.sp, color = TextSecondary)
                Spacer(Modifier.height(10.dp))
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    suggestions.forEach { AppChip("${it.keyword} (${it.resultCount})", false, { onSuggestion(it.keyword) }) }
                }
            }
        }
    }
}

@Composable
fun MessageCard(message: String, action: String? = null, onAction: () -> Unit = {}) {
    AppCard {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(message, fontSize = 14.sp, color = if (action != null) CautionFg else TextSecondary, modifier = Modifier.weight(1f))
            action?.let {
                Text(
                    it,
                    modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable(onClick = onAction).padding(4.dp),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = Primary
                )
            }
        }
    }
}
