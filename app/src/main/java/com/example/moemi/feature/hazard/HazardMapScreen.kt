package com.example.moemi.feature.hazard

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.moemi.data.GeoPoint
import com.example.moemi.data.HazardRepository
import com.example.moemi.data.remote.HazardResponse
import com.example.moemi.data.remote.HazardSearchResponse
import com.example.moemi.data.remote.HazardSearchStatus
import com.example.moemi.data.remote.HazardState
import com.example.moemi.data.remote.MoemiApi
import com.example.moemi.feature.schedule.Places
import com.example.moemi.ui.components.AppChip
import com.example.moemi.ui.components.AppIcons
import com.example.moemi.ui.components.StatusBadge
import com.example.moemi.ui.components.rememberToday
import com.example.moemi.ui.theme.AccidentBg
import com.example.moemi.ui.theme.AccidentFg
import com.example.moemi.ui.theme.AccidentPin
import com.example.moemi.ui.theme.Border
import com.example.moemi.ui.theme.CautionBg
import com.example.moemi.ui.theme.CautionDot
import com.example.moemi.ui.theme.CautionFg
import com.example.moemi.ui.theme.ConstructionBg
import com.example.moemi.ui.theme.ConstructionFg
import com.example.moemi.ui.theme.ConstructionPin
import com.example.moemi.ui.theme.EndedBg
import com.example.moemi.ui.theme.EndedFg
import com.example.moemi.ui.theme.EndedPin
import com.example.moemi.ui.theme.Primary
import com.example.moemi.ui.theme.PrimarySoft
import com.example.moemi.ui.theme.SheetHandle
import com.example.moemi.ui.theme.TextPrimary
import com.example.moemi.ui.theme.TextSecondary
import com.example.moemi.ui.theme.TextTertiary
import com.naver.maps.geometry.LatLng
import com.naver.maps.map.CameraAnimation
import com.naver.maps.map.CameraPosition
import com.naver.maps.map.CameraUpdate
import com.naver.maps.map.compose.CircleOverlay
import com.naver.maps.map.compose.ExperimentalNaverMapApi
import com.naver.maps.map.compose.MapProperties
import com.naver.maps.map.compose.MapType
import com.naver.maps.map.compose.MapUiSettings
import com.naver.maps.map.compose.Marker
import com.naver.maps.map.compose.NaverMap
import com.naver.maps.map.compose.rememberCameraPositionState
import com.naver.maps.map.compose.rememberMarkerState
import com.naver.maps.map.util.MarkerIcons
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/** 서버 HazardType과 이름이 같다. */
enum class HazardType(val label: String, val pin: Color, val badgeBg: Color, val badgeFg: Color) {
    CONSTRUCTION("공사", ConstructionPin, ConstructionBg, ConstructionFg),
    CONTROL("통제", CautionDot, CautionBg, CautionFg),
    ACCIDENT("사고", AccidentPin, AccidentBg, AccidentFg),
    OTHER("기타", Primary, PrimarySoft, Primary),
}

data class Hazard(
    val id: String,
    val type: HazardType,
    val title: String,
    val distanceM: Int,
    val period: String,
    val ended: Boolean,
    val position: LatLng,
)

private val radiusOptions = listOf(500, 1000, 2000)
private const val DEFAULT_ZOOM = 14.0
/** 지도를 이만큼 넘게 옮기고 멈추면 그 가운데로 위험 정보를 다시 찾는다. */
private const val RESEARCH_DISTANCE_M = 300.0
private val SheetHeight = 300.dp
/** 접었을 때는 손잡이와 제목 줄만 보인다. */
private val SheetPeekHeight = 64.dp

private val hourMinute = DateTimeFormatter.ofPattern("HH:mm")

private val GeoPointSaver = listSaver<GeoPoint, Double>(
    save = { listOf(it.lat, it.lng) },
    restore = { GeoPoint(it[0], it[1]) },
)

private fun GeoPoint.toLatLng() = LatLng(lat, lng)

private fun formatDistance(m: Int) = if (m < 1000) "${m}m" else "%.1fkm".format(m / 1000f)

private fun HazardResponse.toUi(today: LocalDate) = Hazard(
    id = id,
    type = HazardType.entries.firstOrNull { it.name == type } ?: HazardType.OTHER,
    title = title,
    distanceM = distanceM,
    period = periodText(startAt?.let(LocalDateTime::parse), endAt?.let(LocalDateTime::parse), state, today),
    ended = state == HazardState.ENDED,
    position = LatLng(lat, lng),
)

/** "9.15 ~ 9.30 · 진행 중", "오늘 10:00 ~ 18:00 · 진행 중", "13:40 발생 · 진행 중" */
private fun periodText(start: LocalDateTime?, end: LocalDateTime?, state: HazardState, today: LocalDate): String {
    fun day(t: LocalDateTime) = "${t.monthValue}.${t.dayOfMonth}"
    fun dayTime(t: LocalDateTime) = if (t.toLocalDate() == today) t.format(hourMinute) else "${day(t)} ${t.format(hourMinute)}"
    val period = when {
        start != null && end != null && start.toLocalDate() == end.toLocalDate() ->
            (if (start.toLocalDate() == today) "오늘" else day(start)) + " ${start.format(hourMinute)} ~ ${end.format(hourMinute)}"
        start != null && end != null -> "${day(start)} ~ ${day(end)}"
        start != null -> "${dayTime(start)} 발생"
        end != null -> "~ ${day(end)}"
        else -> null
    }
    val stateLabel = when (state) {
        HazardState.ACTIVE -> "진행 중"
        HazardState.SCHEDULED -> "예정"
        HazardState.ENDED -> "종료됨"
    }
    return listOfNotNull(period, stateLabel).joinToString(" · ")
}

/** 기능 3 — 지도 기반 주변 위험 알리미. 지도를 끌어 옮기면 그 주변의 위험 정보를 다시 찾는다. */
@OptIn(ExperimentalNaverMapApi::class)
@Composable
fun HazardMapScreen(modifier: Modifier = Modifier) {
    var typeFilter by rememberSaveable { mutableStateOf<HazardType?>(null) }
    var radius by rememberSaveable { mutableIntStateOf(1000) }
    var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    var satellite by rememberSaveable { mutableStateOf(false) }
    var sheetExpanded by rememberSaveable { mutableStateOf(true) }
    val sheetHeight by animateDpAsState(if (sheetExpanded) SheetHeight else SheetPeekHeight, label = "sheet")
    // 마지막으로 위험 정보를 찾은 지점 (반경 원의 가운데)
    var center by rememberSaveable(stateSaver = GeoPointSaver) { mutableStateOf(HazardRepository.DEFAULT_CENTER) }
    val camera = rememberCameraPositionState {
        position = CameraPosition(HazardRepository.DEFAULT_CENTER.toLatLng(), DEFAULT_ZOOM)
    }

    val context = LocalContext.current
    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current

    val today = rememberToday()
    var result by remember { mutableStateOf<HazardSearchResponse?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var searchMessage by remember { mutableStateOf<String?>(null) }
    var reloadCount by remember { mutableIntStateOf(0) }

    // 지도를 끌다가 멈추면, 충분히 옮겨졌을 때만 그 가운데로 다시 찾는다.
    LaunchedEffect(camera) {
        snapshotFlow { camera.isMoving }.filter { !it }.collect {
            val target = camera.position.target
            if (target.distanceTo(center.toLatLng()) > RESEARCH_DISTANCE_M) {
                center = GeoPoint(target.latitude, target.longitude)
            }
        }
    }

    LaunchedEffect(center, reloadCount) {
        error = null
        result = null
        try {
            // 반경 칩은 화면에서 거르므로 가장 넓은 반경으로 한 번만 받아 둔다.
            result = HazardRepository.search(center, radiusOptions.max())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            error = MoemiApi.messageOf(e)
        }
    }
    val hazards = remember(result) { result?.hazards.orEmpty().map { it.toUi(today) } }
    val loading = result == null && error == null
    val canRetry = error != null || result?.status == HazardSearchStatus.FAILED

    val visible = hazards
        .filter { typeFilter == null || it.type == typeFilter }
        .filter { it.distanceM <= radius }
        .sortedWith(compareBy<Hazard> { it.ended }.thenBy { it.distanceM })
    val activeCount = visible.count { !it.ended }

    fun moveTo(target: LatLng) {
        coroutineScope.launch { camera.animate(CameraUpdate.scrollTo(target), CameraAnimation.Easing) }
    }

    fun focusOn(h: Hazard) {
        selectedId = h.id
        moveTo(h.position)
    }

    fun searchPlace() {
        focusManager.clearFocus()
        val text = query.trim()
        if (text.isEmpty()) return
        coroutineScope.launch {
            val found = Places.geocode(context, text)
            if (found == null) {
                searchMessage = "'$text' 위치를 찾지 못했어요"
            } else {
                searchMessage = null
                moveTo(LatLng(found.first, found.second))
            }
        }
    }

    Box(modifier.fillMaxSize()) {
        NaverMap(
            modifier = Modifier.fillMaxSize(),
            cameraPositionState = camera,
            properties = MapProperties(mapType = if (satellite) MapType.Hybrid else MapType.Basic),
            uiSettings = MapUiSettings(
                isZoomControlEnabled = false,
                isCompassEnabled = false,
                isScaleBarEnabled = false,
                isTiltGesturesEnabled = false,
            ),
            // 지도 가운데와 네이버 로고가 검색창·목록 시트에 가리지 않게
            contentPadding = PaddingValues(top = 120.dp, bottom = sheetHeight),
            onMapClick = { _, _ -> focusManager.clearFocus() },
        ) {
            CircleOverlay(
                center = center.toLatLng(),
                radius = radius.toDouble(),
                color = Primary.copy(alpha = 0.08f),
                outlineWidth = 1.5.dp,
                outlineColor = Primary,
            )
            visible.forEach { h ->
                key(h.id) {
                    val selected = h.id == selectedId
                    Marker(
                        state = rememberMarkerState(key = h.id, position = h.position),
                        icon = MarkerIcons.BLACK,
                        iconTintColor = if (h.ended) EndedPin else h.type.pin,
                        width = if (selected) 34.dp else 26.dp,
                        height = if (selected) 44.dp else 34.dp,
                        captionText = if (selected) h.title else h.type.label,
                        captionTextSize = if (selected) 13.sp else 11.sp,
                        alpha = if (h.ended) 0.6f else 1f,
                        zIndex = if (selected) 1 else 0,
                        onClick = {
                            selectedId = h.id
                            sheetExpanded = true
                            val index = visible.indexOf(h)
                            if (index >= 0) coroutineScope.launch { listState.animateScrollToItem(index) }
                            true
                        },
                    )
                }
            }
        }

        // 검색 + 필터
        Column(Modifier.statusBarsPadding().padding(top = 10.dp)) {
            SearchBar(
                query = query,
                onQueryChange = { query = it },
                onSearch = ::searchPlace,
                onLocate = {
                    focusManager.clearFocus()
                    val here = Places.lastLocation(context)
                    moveTo(here?.let { LatLng(it.first, it.second) } ?: HazardRepository.DEFAULT_CENTER.toLatLng())
                }
            )
            searchMessage?.let {
                Text(
                    it,
                    modifier = Modifier
                        .padding(start = 16.dp, top = 6.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color.White)
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    fontSize = 12.sp,
                    color = CautionFg
                )
            }
            Row(
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(start = 16.dp, end = 16.dp, top = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                AppChip("전체", typeFilter == null, { typeFilter = null })
                HazardType.entries.forEach { t ->
                    AppChip(t.label, typeFilter == t, { typeFilter = t })
                }
                AppChip("반경 ${formatDistance(radius)}", false, {
                    radius = radiusOptions[(radiusOptions.indexOf(radius) + 1) % radiusOptions.size]
                })
                AppChip(if (satellite) "일반 지도" else "위성 지도", satellite, { satellite = !satellite })
            }
        }

        // 하단 목록 시트
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(sheetHeight)
                .shadow(12.dp, RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp))
                .clip(RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp))
                .background(Color.White)
        ) {
            // 손잡이·제목 줄을 누르면 시트를 접거나 편다.
            Column(Modifier.fillMaxWidth().clickable { sheetExpanded = !sheetExpanded }) {
            Box(
                Modifier
                    .padding(top = 10.dp)
                    .align(Alignment.CenterHorizontally)
                    .size(36.dp, 5.dp)
                    .clip(RoundedCornerShape(2.5.dp))
                    .background(SheetHandle)
            )
            Row(
                Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("주변 위험 정보 ${activeCount}건", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.weight(1f))
                Row(
                    Modifier.clip(RoundedCornerShape(8.dp)).clickable(enabled = !loading) { reloadCount++ }.padding(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(if (loading) "불러오는 중…" else "새로고침", fontSize = 12.sp, color = TextTertiary)
                    Spacer(Modifier.width(4.dp))
                    Icon(AppIcons.Refresh, "새로고침", tint = TextTertiary, modifier = Modifier.size(14.dp))
                }
            }
            }
            LazyColumn(Modifier.weight(1f), state = listState) {
                if (visible.isEmpty()) {
                    item {
                        val message = when {
                            loading -> "불러오는 중…"
                            error != null -> "$error\n눌러서 다시 시도"
                            result?.status == HazardSearchStatus.FAILED -> "불러오지 못함 · 다시 시도"
                            result?.status == HazardSearchStatus.UNSUPPORTED_REGION -> "이 지역은 아직 지원하지 않습니다"
                            else -> "이 주변에 등록된 정보가 없습니다\n지도를 끌어서 다른 곳을 살펴보세요"
                        }
                        Text(
                            message,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = canRetry) { reloadCount++ }
                                .padding(vertical = 40.dp),
                            textAlign = TextAlign.Center,
                            fontSize = 13.sp,
                            color = TextTertiary
                        )
                    }
                }
                itemsIndexed(visible, key = { _, h -> h.id }) { _, h ->
                    HazardRow(h, h.id == selectedId) { focusOn(h) }
                }
                item { Spacer(Modifier.height(12.dp)) }
            }
        }
    }
}

@Composable
private fun SearchBar(query: String, onQueryChange: (String) -> Unit, onSearch: () -> Unit, onLocate: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Row(
        Modifier
            .padding(horizontal = 16.dp)
            .fillMaxWidth()
            .height(48.dp)
            .shadow(4.dp, shape)
            .clip(shape)
            .background(Color.White)
            .border(1.dp, Border, shape)
            .padding(start = 12.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(AppIcons.Search, null, tint = TextSecondary, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(10.dp))
        Box(Modifier.weight(1f)) {
            if (query.isEmpty()) Text("주소·장소 검색", fontSize = 15.sp, color = TextTertiary)
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                textStyle = TextStyle(fontSize = 15.sp, color = TextPrimary),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onSearch() }),
                modifier = Modifier.fillMaxWidth()
            )
        }
        Box(
            Modifier.size(40.dp).clip(RoundedCornerShape(50)).clickable(onClick = onLocate),
            contentAlignment = Alignment.Center
        ) {
            Icon(AppIcons.Locate, "내 위치", tint = Primary, modifier = Modifier.size(22.dp))
        }
    }
}

@Composable
private fun HazardRow(hazard: Hazard, selected: Boolean, onClick: () -> Unit) {
    Column(
        Modifier
            .padding(horizontal = 8.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) PrimarySoft else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (hazard.ended) {
                StatusBadge("종료", EndedBg, EndedFg)
            } else {
                StatusBadge(hazard.type.label, hazard.type.badgeBg, hazard.type.badgeFg)
            }
            Spacer(Modifier.width(8.dp))
            Text(
                hazard.title,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                color = if (hazard.ended) TextTertiary else TextPrimary,
                maxLines = 1
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            "${formatDistance(hazard.distanceM)} · ${hazard.period}",
            fontSize = 12.sp,
            color = if (hazard.ended) TextTertiary else TextSecondary
        )
    }
}
