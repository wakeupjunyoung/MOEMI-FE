package com.example.moemi.feature.schedule

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.LocationManager
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

/** 이동 시간 제안에 필요한 좌표. 장소는 이름으로 찾고, 출발지는 휴대폰의 마지막 위치를 쓴다. */
object Places {

    /** 장소 이름 → (위도, 경도). 찾지 못하거나 기기에 지오코더가 없으면 null */
    suspend fun geocode(context: Context, place: String): Pair<Double, Double>? {
        if (place.isBlank() || !Geocoder.isPresent()) return null
        return withContext(Dispatchers.IO) {
            runCatching {
                @Suppress("DEPRECATION")
                Geocoder(context, Locale.KOREA).getFromLocationName(place, 1)?.firstOrNull()?.let { it.latitude to it.longitude }
            }.getOrNull()
        }
    }

    fun hasLocationPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    /** 권한이 없거나 아직 위치를 받은 적이 없으면 null */
    @SuppressLint("MissingPermission") // 바로 위에서 권한을 확인한다.
    fun lastLocation(context: Context): Pair<Double, Double>? {
        if (!hasLocationPermission(context)) return null
        val manager = context.getSystemService(LocationManager::class.java) ?: return null
        return runCatching {
            manager.getProviders(true)
                .mapNotNull { manager.getLastKnownLocation(it) }
                .maxByOrNull { it.time }
                ?.let { it.latitude to it.longitude }
        }.getOrNull()
    }
}
