package com.example.moemi.data.remote

import android.content.Context
import com.example.moemi.BuildConfig
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.HttpException
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import retrofit2.create
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query
import java.io.IOException
import java.util.concurrent.TimeUnit

/** MOEMI-BE 엔드포인트 (컨트롤러 기준) */
interface MoemiService {

    @GET("api/life-index/regions")
    suspend fun regions(): List<RegionResponse>

    /** from/to를 생략하면 서버가 오늘부터 예보 일수만큼 돌려준다. refresh=true면 캐시를 무시하고 기상청을 다시 조회한다. */
    @GET("api/life-index")
    suspend fun lifeIndex(
        @Query("regionCode") regionCode: String,
        @Query("from") from: String? = null,
        @Query("to") to: String? = null,
        @Query("refresh") refresh: Boolean = false,
    ): LifeIndexCalendarResponse

    /** 홈 날씨 카드: 현재 기온·날씨, 오늘 최저/최고, 앞으로 12시간 */
    @GET("api/weather")
    suspend fun weather(@Query("regionCode") regionCode: String): WeatherResponse

    /** 날짜(+일정)의 체크리스트를 돌려준다. 처음이면 생활수치 추천 항목을 넣어 만든다. */
    @POST("api/checklists")
    suspend fun openChecklist(@Body request: OpenChecklistRequest): ChecklistResponse

    @GET("api/checklists")
    suspend fun checklists(@Query("date") date: String): List<ChecklistResponse>

    @GET("api/checklists/{checklistId}")
    suspend fun checklist(@Path("checklistId") checklistId: Long): ChecklistResponse

    /** regionCode를 주면 그 지역으로 바꾼 뒤 추천을 다시 계산한다. */
    @POST("api/checklists/{checklistId}/recommendations")
    suspend fun refreshRecommendations(
        @Path("checklistId") checklistId: Long,
        @Query("regionCode") regionCode: String? = null,
    ): ChecklistResponse

    @POST("api/checklists/{checklistId}/items")
    suspend fun addItem(@Path("checklistId") checklistId: Long, @Body request: AddItemRequest): ChecklistResponse

    @PATCH("api/checklists/{checklistId}/items/{itemId}")
    suspend fun updateItem(
        @Path("checklistId") checklistId: Long,
        @Path("itemId") itemId: Long,
        @Body request: UpdateItemRequest,
    ): ChecklistResponse

    @DELETE("api/checklists/{checklistId}/items/{itemId}")
    suspend fun removeItem(@Path("checklistId") checklistId: Long, @Path("itemId") itemId: Long): ChecklistResponse

    /** radius 100~5000m. type은 생략하면 전체, 여러 개면 반복해서 보낸다. */
    @GET("api/hazards")
    suspend fun hazards(
        @Query("lat") lat: Double,
        @Query("lng") lng: Double,
        @Query("radius") radius: Int,
        @Query("type") types: List<String>? = null,
    ): HazardSearchResponse

    // ── 기능 4: 버스 (cityCode 를 생략하면 서버의 기본 도시) ──

    @GET("api/transit/stops")
    suspend fun searchStops(@Query("keyword") keyword: String): StopSearchResponse

    @GET("api/transit/routes")
    suspend fun searchRoutes(@Query("keyword") keyword: String): RouteSearchResponse

    /** routeId 를 주면 그 노선의 도착 정보만 */
    @GET("api/transit/stops/{nodeId}/arrivals")
    suspend fun arrivals(
        @Path("nodeId") nodeId: String,
        @Query("cityCode") cityCode: String? = null,
        @Query("routeId") routeId: String? = null,
    ): ArrivalLookupResponse

    @GET("api/transit/stops/{nodeId}/routes")
    suspend fun routesOfStop(@Path("nodeId") nodeId: String, @Query("cityCode") cityCode: String? = null): RouteSearchResponse

    @GET("api/transit/routes/{routeId}")
    suspend fun routeDetail(@Path("routeId") routeId: String, @Query("cityCode") cityCode: String? = null): RouteDetailResponse

    @GET("api/transit/routes/{routeId}/locations")
    suspend fun busLocations(@Path("routeId") routeId: String, @Query("cityCode") cityCode: String? = null): BusLocationsResponse

    /** 즐겨찾기와 실시간 정보. 화면이 보이는 동안 30초 정도마다 부른다. */
    @GET("api/transit/favorites/realtime")
    suspend fun favoritesRealtime(): List<FavoriteRealtimeResponse>

    @POST("api/transit/favorites")
    suspend fun addFavorite(@Body request: AddFavoriteRequest): FavoriteResponse

    @PATCH("api/transit/favorites/{favoriteId}")
    suspend fun updateFavorite(@Path("favoriteId") favoriteId: Long, @Body request: UpdateFavoriteRequest): FavoriteResponse

    @DELETE("api/transit/favorites/{favoriteId}")
    suspend fun removeFavorite(@Path("favoriteId") favoriteId: Long)

    /** 기기의 즐겨찾기 전체를 새 순서대로 보낸다. */
    @PUT("api/transit/favorites/order")
    suspend fun reorderFavorites(@Body request: ReorderFavoritesRequest): List<FavoriteResponse>

    // ── 기능 5: 일정 (바꾼 뒤에는 예정 알림을 다시 받아야 한다) ──

    @GET("api/schedules")
    suspend fun calendar(@Query("from") from: String, @Query("to") to: String): List<CalendarDayResponse>

    @GET("api/schedules/timeline")
    suspend fun timeline(@Query("date") date: String): TimelineResponse

    @GET("api/schedules/{scheduleId}")
    suspend fun schedule(@Path("scheduleId") scheduleId: Long): ScheduleResponse

    @POST("api/schedules")
    suspend fun createSchedule(@Body request: ScheduleRequest): ScheduleResponse

    @PUT("api/schedules/{scheduleId}")
    suspend fun updateSchedule(@Path("scheduleId") scheduleId: Long, @Body request: ScheduleRequest): ScheduleResponse

    @DELETE("api/schedules/{scheduleId}")
    suspend fun deleteSchedule(@Path("scheduleId") scheduleId: Long)

    /** 저장하지 않고 문장에서 일정 후보를 읽는다. */
    @POST("api/schedules/parse")
    suspend fun parseSchedule(@Body request: ParseRequest): ScheduleCandidateResponse

    @POST("api/schedules/travel-time")
    suspend fun travelTime(@Body request: TravelTimeRequest): TravelEstimate

    // ── 기능 6: 일정 준비 알림 ──

    @GET("api/reminders/settings")
    suspend fun reminderSettings(): ReminderSettingsResponse

    @PUT("api/reminders/settings")
    suspend fun updateReminderSettings(@Body request: ReminderSettingsRequest): ReminderSettingsResponse

    @PUT("api/reminders/schedules/{scheduleId}")
    suspend fun updateScheduleReminder(
        @Path("scheduleId") scheduleId: Long,
        @Body request: ScheduleReminderRequest,
    ): ScheduleReminderResponse
}

object MoemiApi {
    internal val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
    }

    /** init 전에는 헤더 없이 보낸다. */
    @Volatile
    private var deviceId: String? = null

    fun init(context: Context) {
        deviceId = DeviceId.get(context)
    }

    private val client = OkHttpClient.Builder()
        // 배포 서버가 깨어나는 데 시간이 걸릴 수 있어 넉넉히 둔다.
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .addInterceptor { chain ->
            val request = chain.request().newBuilder()
            deviceId?.let { request.header(DeviceId.HEADER, it) }
            chain.proceed(request.build())
        }
        .build()

    val service: MoemiService by lazy {
        Retrofit.Builder()
            .baseUrl(BuildConfig.BASE_URL)
            .client(client)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create()
    }

    /** 서버가 보낸 에러 본문. 본문은 한 번만 읽을 수 있으니 code 와 message 가 둘 다 필요하면 이것을 쓴다. */
    fun errorOf(error: Throwable): ErrorResponse? = (error as? HttpException)?.response()?.errorBody()?.string()
        ?.let { body -> runCatching { json.decodeFromString<ErrorResponse>(body) }.getOrNull() }

    /** 화면에 보여줄 에러 문구. 서버가 보낸 ErrorResponse.message가 있으면 그대로 쓴다. */
    fun messageOf(error: Throwable): String = when (error) {
        is HttpException -> errorOf(error)?.message ?: "서버 오류가 발생했어요 (${error.code()})"
        is IOException -> "서버에 연결할 수 없어요. 네트워크를 확인해 주세요."
        else -> "알 수 없는 오류가 발생했어요."
    }
}
