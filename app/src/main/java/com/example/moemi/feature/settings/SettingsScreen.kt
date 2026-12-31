package com.example.moemi.feature.settings

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.example.moemi.BuildConfig
import com.example.moemi.data.LifeIndexRepository
import com.example.moemi.data.Region
import com.example.moemi.feature.schedule.ScheduleState
import com.example.moemi.reminder.ReminderNotifications
import com.example.moemi.reminder.ReminderScheduler
import com.example.moemi.ui.components.AppCard
import com.example.moemi.ui.components.AppIcons
import com.example.moemi.ui.components.ClickableIcon
import com.example.moemi.ui.components.HorizontalLine
import com.example.moemi.ui.theme.Background
import com.example.moemi.ui.theme.CautionFg
import com.example.moemi.ui.theme.GoodFg
import com.example.moemi.ui.theme.Primary
import com.example.moemi.ui.theme.TextPrimary
import com.example.moemi.ui.theme.TextSecondary
import com.example.moemi.ui.theme.TextTertiary
import kotlinx.coroutines.CancellationException

/** 앱이 쓰는 데이터와 그 데이터를 쓰는 화면. 공공누리 출처 표시를 여기에 모아 둔다. */
private data class DataSource(val provider: String, val service: String, val usedIn: String)

private val dataSources = listOf(
    DataSource("기상청", "생활기상지수 조회서비스 (공공데이터포털)", "생활 캘린더, 준비물 추천, 홈 생활지수"),
    DataSource("기상청", "단기예보 조회서비스 (공공데이터포털)", "홈 날씨"),
    DataSource("국가교통정보센터", "돌발상황정보 (ITS 국가교통정보센터)", "지도 · 주변 위험 정보"),
    DataSource("국토교통부", "TAGO 버스 정류소·노선·도착·위치 정보 (공공데이터포털)", "버스"),
    DataSource("ODsay LAB", "대중교통 길찾기", "일정 · 이동 시간 계산"),
    DataSource("NAVER Cloud Platform", "NAVER Maps", "지도"),
)

/** 홈 오른쪽 위 설정 아이콘으로 여는 개인 설정 */
@Composable
fun SettingsScreen(
    region: Region,
    onRegionChange: (Region) -> Unit,
    schedule: ScheduleState,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var regions by remember { mutableStateOf(listOf(region)) }
    LaunchedEffect(Unit) {
        try {
            regions = LifeIndexRepository.regions()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // 목록을 못 받아도 지금 지역은 그대로 보여 준다.
        }
        if (schedule.reminderSettings == null) schedule.loadReminderSettings()
    }

    // 시스템 설정에서 권한을 바꾸고 돌아오면 다시 확인한다.
    var permissionCheck by remember { mutableIntStateOf(0) }
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) { permissionCheck++ }
    }
    val canNotify = remember(permissionCheck) { ReminderNotifications.canPost(context) }
    val canExact = remember(permissionCheck) { ReminderScheduler.canScheduleExact(context) }

    Column(
        modifier
            .fillMaxSize()
            .background(Background)
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 24.dp)
    ) {
        Row(
            Modifier.fillMaxWidth().padding(start = 6.dp, end = 20.dp, top = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ClickableIcon(AppIcons.Back, TextPrimary, onClick = onBack, contentDescription = "뒤로")
            Text("설정", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
        }

        SectionTitle("기본 설정")
        AppCard(Modifier.padding(horizontal = 16.dp)) {
            RegionRow(region, regions, onRegionChange)
        }

        SectionTitle("알림")
        AppCard(Modifier.padding(horizontal = 16.dp)) {
            val settings = schedule.reminderSettings
            SettingRow(
                title = "일정 준비 알림",
                subtitle = "일정 시작이나 출발 전에 알려 드려요",
            ) {
                Switch(
                    checked = settings?.enabled == true,
                    enabled = settings != null,
                    onCheckedChange = { on ->
                        settings?.let { schedule.saveReminderSettings(on, it.anchor, it.defaultOffsetsMinutes) }
                    },
                    colors = SwitchDefaults.colors(checkedTrackColor = Primary)
                )
            }
            HorizontalLine(Modifier.padding(horizontal = 16.dp))
            SettingRow(
                title = "휴대폰 알림",
                subtitle = if (canNotify) "허용됨" else "꺼져 있어요 · 눌러서 켜기",
                subtitleColor = if (canNotify) GoodFg else CautionFg,
                onClick = {
                    context.startActivity(
                        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                    )
                },
            )
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                HorizontalLine(Modifier.padding(horizontal = 16.dp))
                SettingRow(
                    title = "정확한 시각에 알림",
                    subtitle = if (canExact) "허용됨" else "허용하지 않으면 몇 분 늦게 올 수 있어요",
                    subtitleColor = if (canExact) GoodFg else CautionFg,
                    onClick = {
                        context.startActivity(
                            Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}"))
                        )
                    },
                )
            }
        }

        SectionTitle("앱 정보")
        AppCard(Modifier.padding(horizontal = 16.dp)) {
            SettingRow(title = "버전") {
                Text(BuildConfig.VERSION_NAME, fontSize = 14.sp, color = TextSecondary)
            }
        }

        SectionTitle("데이터 출처")
        AppCard(Modifier.padding(horizontal = 16.dp)) {
            dataSources.forEachIndexed { i, source ->
                if (i > 0) HorizontalLine(Modifier.padding(horizontal = 16.dp))
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
                    Text(source.provider, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
                    Text(source.service, fontSize = 12.sp, color = TextSecondary)
                    Spacer(Modifier.height(4.dp))
                    Text("사용: ${source.usedIn}", fontSize = 12.sp, color = Primary)
                }
            }
        }
        Text(
            "공공데이터는 공공누리 제1유형(출처표시) 조건에 따라 이용합니다.",
            modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 10.dp),
            fontSize = 11.sp,
            color = TextTertiary
        )
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        modifier = Modifier.padding(start = 20.dp, top = 22.dp, bottom = 8.dp),
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold,
        color = TextSecondary
    )
}

@Composable
private fun ColumnScope.SettingRow(
    title: String,
    subtitle: String? = null,
    subtitleColor: Color = TextSecondary,
    onClick: (() -> Unit)? = null,
    trailing: @Composable () -> Unit = {
        if (onClick != null) Icon(AppIcons.ChevronRight, null, tint = TextTertiary, modifier = Modifier.size(14.dp))
    },
) {
    Row(
        Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 15.sp, color = TextPrimary)
            subtitle?.let { Text(it, fontSize = 12.sp, color = subtitleColor) }
        }
        Spacer(Modifier.width(8.dp))
        trailing()
    }
}

@Composable
private fun RegionRow(region: Region, regions: List<Region>, onChange: (Region) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        Row(
            Modifier.fillMaxWidth().clickable { expanded = true }.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text("내 지역", fontSize = 15.sp, color = TextPrimary)
                Text("홈 날씨, 생활 캘린더, 준비물 추천에 써요", fontSize = 12.sp, color = TextSecondary)
            }
            Text(
                region.name,
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).padding(horizontal = 4.dp),
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                color = Primary
            )
            Icon(AppIcons.ChevronDown, null, tint = TextSecondary, modifier = Modifier.size(16.dp))
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            regions.forEach { r ->
                DropdownMenuItem(
                    text = {
                        Text(
                            r.name,
                            fontSize = 14.sp,
                            fontWeight = if (r == region) FontWeight.Bold else FontWeight.Normal,
                            color = if (r == region) Primary else TextPrimary
                        )
                    },
                    onClick = {
                        expanded = false
                        if (r != region) onChange(r)
                    }
                )
            }
        }
    }
}
