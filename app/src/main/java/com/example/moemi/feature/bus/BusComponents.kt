package com.example.moemi.feature.bus

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.example.moemi.data.remote.ArrivalResponse
import com.example.moemi.data.remote.RealtimeStatus
import com.example.moemi.ui.components.AppIcons
import com.example.moemi.ui.components.ClickableIcon
import com.example.moemi.ui.theme.CautionFg
import com.example.moemi.ui.theme.EndedPin
import com.example.moemi.ui.theme.NormalFg
import com.example.moemi.ui.theme.Primary
import com.example.moemi.ui.theme.TextPrimary
import com.example.moemi.ui.theme.TextSecondary
import com.example.moemi.ui.theme.TextTertiary
import kotlinx.coroutines.delay
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

private val TrunkGreen = Color(0xFF2E9E5B)
private val StarYellow = Color(0xFFF5B400)

/** 도착 정보 자동 새로고침 주기. TAGO 호출 한도를 생각해 30초로 둔다. */
const val REFRESH_INTERVAL_MS = 30_000L

val ClockFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm:ss")

/** 서버가 준 조회 시각(yyyy-MM-ddTHH:mm:ss)을 "14:32:10" 으로 */
fun clockOf(fetchedAt: String?): String? =
    fetchedAt?.let { runCatching { LocalDateTime.parse(it).format(ClockFormat) }.getOrNull() }

/** Badge color of a bus route; ended routes are greyed out. */
enum class RouteColor(val color: Color) { TRUNK(TrunkGreen), BRANCH(Primary), ENDED(EndedPin) }

/** TAGO 노선 유형(간선버스, 지선버스 …)으로 배지 색을 정한다. */
fun routeColorOf(routeType: String?): RouteColor =
    if (routeType?.contains("간선") == true) RouteColor.TRUNK else RouteColor.BRANCH

@Composable
fun RouteBadge(routeNo: String, color: RouteColor) {
    Box(
        Modifier
            .height(22.dp)
            .clip(RoundedCornerShape(5.dp))
            .background(color.color)
            .padding(horizontal = 7.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(routeNo, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White)
    }
}

/** 버스 한 대의 도착 예정. 5분 안이면 강조한다. */
@Composable
fun ArrivalRow(arrival: ArrivalResponse, trailing: @Composable () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        RouteBadge(arrival.routeNo ?: "?", routeColorOf(arrival.routeType))
        Spacer(Modifier.weight(1f))
        val minutes = arrival.arrivalMinutes
        if (minutes == null) {
            Text("도착 정보 없음", fontSize = 13.sp, color = TextTertiary)
        } else {
            Text(
                if (minutes == 0) "곧 도착" else "${minutes}분",
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = if (minutes <= 5) Primary else TextPrimary
            )
            arrival.remainingStops?.let {
                Spacer(Modifier.width(8.dp))
                Text("${it}정거장 전", fontSize = 12.sp, color = TextSecondary)
            }
        }
        trailing()
    }
}

/**
 * 실시간 정보가 없을 때 보여 줄 한 줄. AVAILABLE 이면 아무것도 그리지 않는다.
 * 어떤 상태든 즐겨찾기 자체는 남아 있다.
 */
@Composable
fun RealtimeStatusRow(status: RealtimeStatus, onRetry: () -> Unit) {
    val (text, color) = when (status) {
        RealtimeStatus.AVAILABLE -> return
        RealtimeStatus.NO_BUS -> "도착 예정 버스가 없어요" to TextSecondary
        RealtimeStatus.NOT_SUPPORTED -> "이 지역은 실시간 정보를 제공하지 않아요" to TextSecondary
        RealtimeStatus.ROUTE_NOT_FOUND -> "운행 정보 없음 · 노선 변경을 확인해 주세요" to CautionFg
        RealtimeStatus.FAILED -> "실시간 정보를 불러올 수 없어요" to NormalFg
    }
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        if (status == RealtimeStatus.FAILED || status == RealtimeStatus.ROUTE_NOT_FOUND) {
            Icon(AppIcons.Warning, contentDescription = null, tint = color, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(6.dp))
        }
        Text(text, fontSize = 13.sp, color = color, modifier = Modifier.weight(1f))
        if (status == RealtimeStatus.FAILED) {
            Text(
                "다시 시도",
                modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable(onClick = onRetry).padding(4.dp),
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = Primary
            )
        }
    }
}

/** 즐겨찾기 별. 채워져 있으면 이미 즐겨찾기한 항목이다. */
@Composable
fun StarButton(selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.size(36.dp).clip(RoundedCornerShape(50)).clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            AppIcons.Star,
            contentDescription = if (selected) "즐겨찾기 해제" else "즐겨찾기 추가",
            tint = if (selected) StarYellow else TextTertiary.copy(alpha = 0.5f),
            modifier = Modifier.size(22.dp)
        )
    }
}

/** 뒤로 가기 + 제목 + 오른쪽 버튼 */
@Composable
fun BusPageHeader(title: @Composable () -> Unit, onBack: () -> Unit, trailing: @Composable () -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().padding(start = 6.dp, end = 10.dp, top = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ClickableIcon(AppIcons.Back, TextPrimary, onClick = onBack, contentDescription = "뒤로")
        Box(Modifier.weight(1f)) { title() }
        trailing()
    }
}

/** 화면이 보이는 동안만 [interval] 마다 [block] 을 부른다. 앱이 뒤로 가면 멈춰 불필요한 API 호출을 막는다. */
@Composable
fun PollWhileVisible(key: Any?, interval: Long = REFRESH_INTERVAL_MS, block: suspend () -> Unit) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val current by rememberUpdatedState(block)
    LaunchedEffect(key, lifecycleOwner) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                current()
                delay(interval)
            }
        }
    }
}
