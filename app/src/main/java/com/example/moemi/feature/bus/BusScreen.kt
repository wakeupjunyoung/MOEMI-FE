package com.example.moemi.feature.bus

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.example.moemi.data.remote.FavoriteRealtimeResponse
import com.example.moemi.data.remote.FavoriteResponse
import com.example.moemi.data.remote.FavoriteType
import com.example.moemi.data.remote.RealtimeStatus
import com.example.moemi.ui.components.AppCard
import com.example.moemi.ui.components.AppIcons
import com.example.moemi.ui.components.HorizontalLine
import com.example.moemi.ui.theme.Background
import com.example.moemi.ui.theme.Border
import com.example.moemi.ui.theme.BorderStrong
import com.example.moemi.ui.theme.CautionDot
import com.example.moemi.ui.theme.CautionFg
import com.example.moemi.ui.theme.MoemiTheme
import com.example.moemi.ui.theme.Primary
import com.example.moemi.ui.theme.TextPrimary
import com.example.moemi.ui.theme.TextSecondary
import com.example.moemi.ui.theme.TextTertiary

/** 카드에 보여 줄 도착 정보 수. 정류장 즐겨찾기는 노선이 많아 가장 빠른 것만 보인다. */
private const val MAX_ARRIVALS = 4

/** 기능 4 — 버스 탭. 즐겨찾기 / 검색 결과 / 정류장 / 노선 화면을 오간다. */
@Composable
fun BusScreen(state: BusState, modifier: Modifier = Modifier) {
    when (val page = state.page) {
        BusPage.Home -> BusHomeScreen(state, modifier)
        is BusPage.Search -> BusSearchScreen(state, page.keyword, modifier)
        is BusPage.Stop -> BusStopScreen(state, page.stop, modifier)
        is BusPage.Route -> BusRouteScreen(state, page.route, modifier)
    }
    // 추가·삭제 결과 문구는 잠깐 보였다가 사라진다.
    LaunchedEffect(state.message) {
        if (state.message != null) {
            kotlinx.coroutines.delay(2_000)
            state.message = null
        }
    }
}

/** 즐겨찾기 목록. 앱을 열자마자 자주 타는 버스의 도착 정보를 본다. */
@Composable
private fun BusHomeScreen(state: BusState, modifier: Modifier = Modifier) {
    var editing by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var renaming by remember { mutableStateOf<FavoriteResponse?>(null) }

    PollWhileVisible(Unit) { state.refresh() }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Background)
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .padding(bottom = 24.dp)
    ) {
        // 헤더
        Row(
            Modifier.fillMaxWidth().padding(start = 4.dp, top = 20.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("버스", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
            Spacer(Modifier.weight(1f))
            if (state.favorites.isNotEmpty()) {
                Text(
                    if (editing) "완료" else "편집",
                    modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { editing = !editing }.padding(6.dp),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = Primary
                )
            }
        }

        Spacer(Modifier.height(14.dp))
        SearchBox(query, onChange = { query = it }, onSearch = {
            if (query.isNotBlank()) state.open(BusPage.Search(query.trim()))
        })

        // 즐겨찾기 헤더
        Row(
            Modifier.fillMaxWidth().padding(start = 4.dp, top = 22.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("즐겨찾기", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
            Spacer(Modifier.weight(1f))
            Text(
                when {
                    state.refreshing && state.refreshedAt == null -> "불러오는 중…"
                    state.refreshedAt != null -> "${state.refreshedAt!!.format(ClockFormat)} 조회 · 30초마다 갱신"
                    else -> ""
                },
                fontSize = 11.sp,
                color = TextTertiary
            )
            Spacer(Modifier.width(6.dp))
            Icon(
                AppIcons.Refresh,
                contentDescription = "새로고침",
                tint = Primary,
                modifier = Modifier.size(20.dp).clip(RoundedCornerShape(50)).clickable { state.refresh() }
            )
        }

        state.error?.let { ErrorLine(it, onRetry = state::refresh) }
        state.message?.let { Text(it, fontSize = 13.sp, color = Primary, modifier = Modifier.padding(start = 4.dp, bottom = 8.dp)) }

        if (state.loaded && state.favorites.isEmpty()) {
            AppCard {
                Text(
                    "자주 타는 버스나 정류장을 검색해서\n별을 누르면 여기서 바로 볼 수 있어요",
                    modifier = Modifier.padding(20.dp),
                    fontSize = 14.sp,
                    color = TextSecondary
                )
            }
        }

        FavoriteList(state, editing, onRename = { renaming = it })
    }

    renaming?.let { favorite ->
        AliasDialog(
            initial = favorite.alias.orEmpty(),
            onDismiss = { renaming = null },
            onConfirm = {
                state.rename(favorite.id, it)
                renaming = null
            }
        )
    }
}

/** 편집 모드에서는 손잡이를 끌어 순서를 바꾸고, 손을 떼면 서버에 저장한다. */
@Composable
private fun FavoriteList(state: BusState, editing: Boolean, onRename: (FavoriteResponse) -> Unit) {
    val spacing = 12.dp
    val spacingPx = with(LocalDensity.current) { spacing.toPx() }
    val heights = remember { mutableStateMapOf<Long, Int>() }
    var draggingId by remember { mutableStateOf<Long?>(null) }
    var dragOffset by remember { mutableFloatStateOf(0f) }

    Column(verticalArrangement = Arrangement.spacedBy(spacing)) {
        state.favorites.forEach { item ->
            val id = item.favorite.id
            val dragging = draggingId == id
            val dragHandle = Modifier.pointerInput(id) {
                detectDragGestures(
                    onDragStart = { draggingId = id; dragOffset = 0f },
                    onDragEnd = { draggingId = null; dragOffset = 0f; state.saveOrder() },
                    onDragCancel = { draggingId = null; dragOffset = 0f; state.saveOrder() },
                ) { change, amount ->
                    change.consume()
                    dragOffset += amount.y
                    val list = state.favorites
                    val index = list.indexOfFirst { it.favorite.id == id }
                    // 옆 카드의 절반을 넘어가면 자리를 바꾼다.
                    if (dragOffset > 0 && index < list.lastIndex) {
                        val next = heights[list[index + 1].favorite.id] ?: return@detectDragGestures
                        if (dragOffset > next / 2f) {
                            state.move(index, index + 1)
                            dragOffset -= next + spacingPx
                        }
                    } else if (dragOffset < 0 && index > 0) {
                        val prev = heights[list[index - 1].favorite.id] ?: return@detectDragGestures
                        if (-dragOffset > prev / 2f) {
                            state.move(index, index - 1)
                            dragOffset += prev + spacingPx
                        }
                    }
                }
            }
            Box(
                Modifier
                    .onSizeChanged { heights[id] = it.height }
                    .zIndex(if (dragging) 1f else 0f)
                    .graphicsLayer {
                        translationY = if (dragging) dragOffset else 0f
                        shadowElevation = if (dragging) 8f else 0f
                    }
            ) {
                FavoriteCard(
                    item = item,
                    editing = editing,
                    dragHandle = if (editing) dragHandle else Modifier,
                    onOpen = { openFavorite(state, item.favorite) },
                    onRemove = { state.remove(id) },
                    onRename = { onRename(item.favorite) },
                    onRetry = state::refresh,
                )
            }
        }
    }
}

private fun openFavorite(state: BusState, favorite: FavoriteResponse) {
    when (favorite.type) {
        FavoriteType.ROUTE -> state.open(
            BusPage.Route(RouteRef(favorite.cityCode, favorite.routeId ?: return, favorite.routeNo ?: "", favorite.routeType, favorite.direction))
        )
        FavoriteType.STOP, FavoriteType.STOP_ROUTE -> state.open(
            BusPage.Stop(StopRef(favorite.cityCode, favorite.nodeId ?: return, favorite.nodeName ?: "정류장", favorite.nodeNo))
        )
    }
}

@Composable
private fun SearchBox(query: String, onChange: (String) -> Unit, onSearch: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(shape)
            .background(Color.White)
            .border(1.dp, Border, shape)
            .padding(start = 14.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(AppIcons.Search, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(10.dp))
        Box(Modifier.weight(1f)) {
            if (query.isEmpty()) Text("노선번호 또는 정류장 검색", fontSize = 15.sp, color = TextTertiary)
            BasicTextField(
                value = query,
                onValueChange = { onChange(it.take(30)) },
                singleLine = true,
                textStyle = TextStyle(fontSize = 15.sp, color = TextPrimary),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onSearch() }),
                modifier = Modifier.fillMaxWidth()
            )
        }
        if (query.isNotBlank()) {
            Text(
                "검색",
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onSearch).padding(8.dp),
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = Primary
            )
        }
    }
}

/** 별칭이 있으면 별칭을 제목으로 쓰고, 원래 이름은 설명에 남긴다. */
private fun FavoriteResponse.titleText(): String = alias ?: when (type) {
    FavoriteType.STOP, FavoriteType.STOP_ROUTE -> nodeName ?: "정류장"
    FavoriteType.ROUTE -> direction ?: "${routeNo}번"
}

private fun FavoriteResponse.descriptionText(): String = listOfNotNull(
    if (alias != null && type != FavoriteType.ROUTE) nodeName else null,
    if (type != FavoriteType.STOP) direction else null,
    nodeNo?.let { "정류장 $it" },
    if (type == FavoriteType.ROUTE) routeType else null,
).joinToString(" · ").ifEmpty { if (type == FavoriteType.STOP) "정류장" else "노선" }

@Composable
private fun FavoriteCard(
    item: FavoriteRealtimeResponse,
    editing: Boolean,
    dragHandle: Modifier,
    onOpen: () -> Unit,
    onRemove: () -> Unit,
    onRename: () -> Unit,
    onRetry: () -> Unit,
) {
    val favorite = item.favorite
    val realtime = item.realtime
    AppCard(Modifier.clickable(enabled = !editing, onClick = onOpen)) {
        Row(Modifier.padding(start = 8.dp, end = 16.dp, top = 14.dp), verticalAlignment = Alignment.Top) {
            Icon(
                AppIcons.DragHandle,
                contentDescription = "순서 바꾸기",
                tint = if (editing) TextSecondary else BorderStrong,
                modifier = dragHandle.padding(top = 2.dp).size(26.dp).padding(4.dp)
            )
            Spacer(Modifier.width(2.dp))
            Column(Modifier.weight(1f).clickable(enabled = editing, onClick = onRename)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (favorite.type != FavoriteType.STOP && favorite.routeNo != null) {
                        RouteBadge(favorite.routeNo, routeColorOf(favorite.routeType))
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(favorite.titleText(), fontSize = 16.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    if (editing) "눌러서 이름 바꾸기" else favorite.descriptionText(),
                    fontSize = 12.sp,
                    color = if (editing) Primary else TextSecondary
                )
            }
            if (editing) {
                Icon(
                    AppIcons.Close,
                    contentDescription = "삭제",
                    tint = CautionDot,
                    modifier = Modifier.size(24.dp).clip(RoundedCornerShape(50)).clickable(onClick = onRemove)
                )
            } else {
                Icon(AppIcons.Star, contentDescription = "즐겨찾기", tint = Color(0xFFF5B400), modifier = Modifier.size(20.dp))
            }
        }
        HorizontalLine(Modifier.padding(start = 32.dp, end = 16.dp, top = 14.dp))

        Column(Modifier.padding(start = 32.dp, end = 16.dp, top = 6.dp, bottom = 10.dp)) {
            if (realtime.status != RealtimeStatus.AVAILABLE) {
                RealtimeStatusRow(realtime.status, onRetry)
            } else if (favorite.type == FavoriteType.ROUTE) {
                Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("지금 운행 중", fontSize = 13.sp, color = TextSecondary)
                    Spacer(Modifier.weight(1f))
                    Text("${realtime.runningBusCount ?: 0}대", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                }
            } else {
                realtime.arrivals.take(MAX_ARRIVALS).forEach { ArrivalRow(it) }
            }
            clockOf(realtime.fetchedAt)?.let {
                Text("$it 조회", fontSize = 11.sp, color = TextTertiary, modifier = Modifier.padding(bottom = 2.dp))
            }
        }
    }
}

@Composable
private fun ErrorLine(message: String, onRetry: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(start = 4.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(message, fontSize = 13.sp, color = CautionFg, modifier = Modifier.weight(1f))
        Text(
            "다시 시도",
            modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable(onClick = onRetry).padding(4.dp),
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            color = Primary
        )
    }
}

@Composable
private fun AliasDialog(initial: String, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var text by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("즐겨찾기 이름") },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it.take(30) },
                label = { Text("예: 우리집 앞 (비우면 원래 이름)") },
                singleLine = true
            )
        },
        confirmButton = { TextButton(onClick = { onConfirm(text) }) { Text("저장") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("취소") } }
    )
}

@Preview(showBackground = true, widthDp = 390, heightDp = 780)
@Composable
private fun BusScreenPreview() {
    val scope = rememberCoroutineScope()
    MoemiTheme { BusScreen(remember { BusState(scope) }) }
}
