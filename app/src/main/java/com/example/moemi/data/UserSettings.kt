package com.example.moemi.data

import android.content.Context

/** 설정 화면에서 고른 개인 설정. 기기에만 저장한다. */
object UserSettings {

    private const val PREFS = "moemi_settings"
    private const val KEY_REGION_CODE = "region_code"
    private const val KEY_REGION_NAME = "region_name"

    /** 홈 날씨·생활 캘린더·준비물 추천이 쓰는 지역. 고른 적이 없으면 기본 지역 */
    fun region(context: Context): Region {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val code = prefs.getString(KEY_REGION_CODE, null) ?: return LifeIndexRepository.DEFAULT_REGION
        val name = prefs.getString(KEY_REGION_NAME, null) ?: return LifeIndexRepository.DEFAULT_REGION
        return Region(code, name)
    }

    fun saveRegion(context: Context, region: Region) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY_REGION_CODE, region.code)
            .putString(KEY_REGION_NAME, region.name)
            .apply()
    }
}
