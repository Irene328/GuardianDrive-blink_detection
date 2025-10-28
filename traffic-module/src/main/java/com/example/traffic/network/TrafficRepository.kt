package com.example.traffic.network

import android.util.Log
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.Response
import retrofit2.http.*
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import com.google.gson.GsonBuilder
import com.google.gson.annotations.SerializedName
import com.google.gson.JsonElement
import java.util.concurrent.TimeUnit

object TrafficRepository {
    const val TDX_BASE_URL = "https://tdx.transportdata.tw/"

    // 請替換成您的實際 TDX API 金鑰
    const val CLIENT_ID = "B1129017-780a53f2-ef41-4252"
    const val CLIENT_SECRET = "0ea02a7a-5e9e-4aa8-9fc4-080a41dff144"

    // Token 快取機制
    private var cachedToken: String? = null
    private var tokenExpireTime: Long = 0

    private val loggingInterceptor = HttpLoggingInterceptor().apply {
        level = HttpLoggingInterceptor.Level.BODY
    }

    // 建立標準 Gson 解析器（加入容錯處理）
    private val gson = GsonBuilder()
        .setLenient() // 允許寬鬆的 JSON 解析
        .setPrettyPrinting()
        .serializeNulls() // 包含 null 值
        .create()

    private val okHttpClient = OkHttpClient.Builder()
        .addInterceptor(loggingInterceptor)
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .addInterceptor { chain ->
            val request = chain.request().newBuilder()
                .addHeader("User-Agent", "TrafficApp/1.0")
                .addHeader("Accept", "application/json")
                .build()
            chain.proceed(request)
        }
        .build()

    // 統一的 Retrofit 實例
    private val retrofit = Retrofit.Builder()
        .baseUrl(TDX_BASE_URL)
        .client(okHttpClient)
        .addConverterFactory(GsonConverterFactory.create(gson))
        .build()

    val tokenApi: TokenApiService = retrofit.create(TokenApiService::class.java)
    val dataApi: DataApiService = retrofit.create(DataApiService::class.java)

    // === Token API 介面 ===
    interface TokenApiService {
        @POST("auth/realms/TDXConnect/protocol/openid-connect/token")
        @FormUrlEncoded
        suspend fun getAccessToken(
            @Field("grant_type") grantType: String,
            @Field("client_id") clientId: String,
            @Field("client_secret") clientSecret: String
        ): Response<TokenResponse>
    }

    // === 資料 API 介面（擴展到全台灣）===
    interface DataApiService {
        // 桃園市即時交通事件
        @GET("api/basic/v1/Traffic/RoadEvent/LiveEvent/City/Taoyuan")
        suspend fun getTaoyuanLiveEvents(
            @Header("Authorization") authorization: String,
            @Query("\$top") top: Int = 30,
            @Query("\$format") format: String = "JSON"
        ): Response<JsonElement>

        // 台北市即時交通事件
        @GET("api/basic/v1/Traffic/RoadEvent/LiveEvent/City/Taipei")
        suspend fun getTaipeiLiveEvents(
            @Header("Authorization") authorization: String,
            @Query("\$top") top: Int = 30,
            @Query("\$format") format: String = "JSON"
        ): Response<JsonElement>

        // 新北市即時交通事件
        @GET("api/basic/v1/Traffic/RoadEvent/LiveEvent/City/NewTaipei")
        suspend fun getNewTaipeiLiveEvents(
            @Header("Authorization") authorization: String,
            @Query("\$top") top: Int = 30,
            @Query("\$format") format: String = "JSON"
        ): Response<JsonElement>

        // 台中市即時交通事件
        @GET("api/basic/v1/Traffic/RoadEvent/LiveEvent/City/Taichung")
        suspend fun getTaichungLiveEvents(
            @Header("Authorization") authorization: String,
            @Query("\$top") top: Int = 30,
            @Query("\$format") format: String = "JSON"
        ): Response<JsonElement>

        // 台南市即時交通事件
        @GET("api/basic/v1/Traffic/RoadEvent/LiveEvent/City/Tainan")
        suspend fun getTainanLiveEvents(
            @Header("Authorization") authorization: String,
            @Query("\$top") top: Int = 30,
            @Query("\$format") format: String = "JSON"
        ): Response<JsonElement>

        // 高雄市即時交通事件
        @GET("api/basic/v1/Traffic/RoadEvent/LiveEvent/City/Kaohsiung")
        suspend fun getKaohsiungLiveEvents(
            @Header("Authorization") authorization: String,
            @Query("\$top") top: Int = 30,
            @Query("\$format") format: String = "JSON"
        ): Response<JsonElement>

        // 新竹市即時交通事件
        @GET("api/basic/v1/Traffic/RoadEvent/LiveEvent/City/Hsinchu")
        suspend fun getHsinchuLiveEvents(
            @Header("Authorization") authorization: String,
            @Query("\$top") top: Int = 20,
            @Query("\$format") format: String = "JSON"
        ): Response<JsonElement>

        // 新竹縣即時交通事件
        @GET("api/basic/v1/Traffic/RoadEvent/LiveEvent/County/HsinchuCounty")
        suspend fun getHsinchuCountyLiveEvents(
            @Header("Authorization") authorization: String,
            @Query("\$top") top: Int = 20,
            @Query("\$format") format: String = "JSON"
        ): Response<JsonElement>

        // 宜蘭縣即時交通事件
        @GET("api/basic/v1/Traffic/RoadEvent/LiveEvent/County/YilanCounty")
        suspend fun getYilanLiveEvents(
            @Header("Authorization") authorization: String,
            @Query("\$top") top: Int = 20,
            @Query("\$format") format: String = "JSON"
        ): Response<JsonElement>

        // 苗栗縣即時交通事件
        @GET("api/basic/v1/Traffic/RoadEvent/LiveEvent/County/MiaoliCounty")
        suspend fun getMiaoliLiveEvents(
            @Header("Authorization") authorization: String,
            @Query("\$top") top: Int = 20,
            @Query("\$format") format: String = "JSON"
        ): Response<JsonElement>

        // 彰化縣即時交通事件
        @GET("api/basic/v1/Traffic/RoadEvent/LiveEvent/County/ChanghuaCounty")
        suspend fun getChanghuaLiveEvents(
            @Header("Authorization") authorization: String,
            @Query("\$top") top: Int = 20,
            @Query("\$format") format: String = "JSON"
        ): Response<JsonElement>

        // 南投縣即時交通事件
        @GET("api/basic/v1/Traffic/RoadEvent/LiveEvent/County/NantouCounty")
        suspend fun getNantouLiveEvents(
            @Header("Authorization") authorization: String,
            @Query("\$top") top: Int = 20,
            @Query("\$format") format: String = "JSON"
        ): Response<JsonElement>

        // 雲林縣即時交通事件
        @GET("api/basic/v1/Traffic/RoadEvent/LiveEvent/County/YunlinCounty")
        suspend fun getYunlinLiveEvents(
            @Header("Authorization") authorization: String,
            @Query("\$top") top: Int = 20,
            @Query("\$format") format: String = "JSON"
        ): Response<JsonElement>

        // 嘉義市即時交通事件
        @GET("api/basic/v1/Traffic/RoadEvent/LiveEvent/City/ChiayiCity")
        suspend fun getChiayiCityLiveEvents(
            @Header("Authorization") authorization: String,
            @Query("\$top") top: Int = 15,
            @Query("\$format") format: String = "JSON"
        ): Response<JsonElement>

        // 嘉義縣即時交通事件
        @GET("api/basic/v1/Traffic/RoadEvent/LiveEvent/County/ChiayiCounty")
        suspend fun getChiayiCountyLiveEvents(
            @Header("Authorization") authorization: String,
            @Query("\$top") top: Int = 20,
            @Query("\$format") format: String = "JSON"
        ): Response<JsonElement>

        // 屏東縣即時交通事件
        @GET("api/basic/v1/Traffic/RoadEvent/LiveEvent/County/PingtungCounty")
        suspend fun getPingtungLiveEvents(
            @Header("Authorization") authorization: String,
            @Query("\$top") top: Int = 20,
            @Query("\$format") format: String = "JSON"
        ): Response<JsonElement>

        // 基隆市即時交通事件
        @GET("api/basic/v1/Traffic/RoadEvent/LiveEvent/City/Keelung")
        suspend fun getKeelungLiveEvents(
            @Header("Authorization") authorization: String,
            @Query("\$top") top: Int = 15,
            @Query("\$format") format: String = "JSON"
        ): Response<JsonElement>

        // 花蓮縣即時交通事件
        @GET("api/basic/v1/Traffic/RoadEvent/LiveEvent/County/HualienCounty")
        suspend fun getHualienLiveEvents(
            @Header("Authorization") authorization: String,
            @Query("\$top") top: Int = 20,
            @Query("\$format") format: String = "JSON"
        ): Response<JsonElement>

        // 台東縣即時交通事件
        @GET("api/basic/v1/Traffic/RoadEvent/LiveEvent/County/TaitungCounty")
        suspend fun getTaitungLiveEvents(
            @Header("Authorization") authorization: String,
            @Query("\$top") top: Int = 20,
            @Query("\$format") format: String = "JSON"
        ): Response<JsonElement>

        // 澎湖縣即時交通事件
        @GET("api/basic/v1/Traffic/RoadEvent/LiveEvent/County/PenghuCounty")
        suspend fun getPenghuLiveEvents(
            @Header("Authorization") authorization: String,
            @Query("\$top") top: Int = 10,
            @Query("\$format") format: String = "JSON"
        ): Response<JsonElement>

        // 金門縣即時交通事件
        @GET("api/basic/v1/Traffic/RoadEvent/LiveEvent/County/KinmenCounty")
        suspend fun getKinmenLiveEvents(
            @Header("Authorization") authorization: String,
            @Query("\$top") top: Int = 10,
            @Query("\$format") format: String = "JSON"
        ): Response<JsonElement>

        // 連江縣即時交通事件
        @GET("api/basic/v1/Traffic/RoadEvent/LiveEvent/County/LienchiangCounty")
        suspend fun getLienchiangLiveEvents(
            @Header("Authorization") authorization: String,
            @Query("\$top") top: Int = 10,
            @Query("\$format") format: String = "JSON"
        ): Response<JsonElement>

        // 高速公路即時交通事件
        @GET("api/basic/v1/Traffic/RoadEvent/LiveEvent/Freeway")
        suspend fun getFreewayLiveEvents(
            @Header("Authorization") authorization: String,
            @Query("\$top") top: Int = 50,
            @Query("\$format") format: String = "JSON"
        ): Response<JsonElement>

        // 省道即時交通事件
        @GET("api/basic/v1/Traffic/RoadEvent/LiveEvent/Highway")
        suspend fun getHighwayLiveEvents(
            @Header("Authorization") authorization: String,
            @Query("\$top") top: Int = 50,
            @Query("\$format") format: String = "JSON"
        ): Response<JsonElement>
    }

    // === 資料模型（根據TDX API文件修正）===
    data class TokenResponse(
        @SerializedName("access_token")
        val access_token: String,
        @SerializedName("token_type")
        val token_type: String,
        @SerializedName("expires_in")
        val expires_in: Int
    )

    // 交通事件（根據API文件修正，處理混合型別欄位）
    data class TrafficEvent(
        @SerializedName("EventID")
        val EventID: String = "",
        @SerializedName("EventTitle")
        val EventTitle: String = "",
        @SerializedName("Description")
        val Description: String? = null,
        @SerializedName("EventType")
        val EventType: String? = null,
        @SerializedName("EventSubType")
        val EventSubType: String? = null,
        @SerializedName("EventStep")
        val EventStep: String? = null,
        @SerializedName("EffectiveTime")
        val EffectiveTime: String? = null,
        @SerializedName("ExpireTime")
        val ExpireTime: String? = null,
        @SerializedName("UpdateTime")
        val UpdateTime: String? = null,
        @SerializedName("Positions")
        val Positions: String? = null,
        @SerializedName("Geometry")
        val Geometry: String? = null,
        @SerializedName("LocationType")
        val LocationType: String? = null,
        @SerializedName("Location")
        val Location: LocationInfo? = null,
        @SerializedName("Impact")
        val Impact: ImpactInfo? = null,
        @SerializedName("WebURL")
        val WebURL: String? = null,
        @SerializedName("Source")
        val Source: String? = null,
        @SerializedName("PublishTime")
        val PublishTime: String? = null,
        @SerializedName("LastUpdateTime")
        val LastUpdateTime: String? = null,
        // 處理後的欄位
        val PositionLat: Double? = null,
        val PositionLon: Double? = null,
        val City: String = "",
        val District: String = "",
        val RoadName: String = ""
    )

    // 位置資訊（根據API文件）
    data class LocationInfo(
        @SerializedName("FreeExpressHighway")
        val FreeExpressHighway: HighwayInfo? = null,
        @SerializedName("CityRoad")
        val CityRoad: CityRoadInfo? = null,
        @SerializedName("Intersection")
        val Intersection: IntersectionInfo? = null,
        @SerializedName("Address")
        val Address: AddressInfo? = null,
        @SerializedName("Place")
        val Place: PlaceInfo? = null
    )

    data class HighwayInfo(
        @SerializedName("Road")
        val Road: String? = null,
        @SerializedName("Direction")
        val Direction: String? = null,
        @SerializedName("StartKM")
        val StartKM: String? = null,
        @SerializedName("EndKM")
        val EndKM: String? = null,
        @SerializedName("SectionStart")
        val SectionStart: String? = null,
        @SerializedName("SectionEnd")
        val SectionEnd: String? = null,
        @SerializedName("Interchange")
        val Interchange: String? = null
    )

    data class CityRoadInfo(
        @SerializedName("Roadways")
        val Roadways: List<RoadwayInfo>? = null
    )

    data class RoadwayInfo(
        @SerializedName("City")
        val City: String? = null,
        @SerializedName("Town")
        val Town: String? = null,
        @SerializedName("Road")
        val Road: String? = null,
        @SerializedName("Direction")
        val Direction: String? = null,
        @SerializedName("SectionStart")
        val SectionStart: String? = null,
        @SerializedName("SectionEnd")
        val SectionEnd: String? = null
    )

    data class IntersectionInfo(
        @SerializedName("City")
        val City: String? = null,
        @SerializedName("Roads")
        val Roads: List<String>? = null
    )

    data class AddressInfo(
        @SerializedName("City")
        val City: String? = null,
        @SerializedName("Town")
        val Town: String? = null,
        @SerializedName("Road")
        val Road: String? = null
    )

    data class PlaceInfo(
        @SerializedName("POI")
        val POI: String? = null
    )

    data class ImpactInfo(
        @SerializedName("Description")
        val Description: String? = null,
        @SerializedName("Severity")
        val Severity: String? = null,
        @SerializedName("BlockWay")
        val BlockWay: String? = null,
        @SerializedName("BlockedLanes")
        val BlockedLanes: String? = null
    )

    // === Token 取得方法（改進錯誤處理）===
    suspend fun getAccessToken(): String? {
        return try {
            // 檢查快取
            val currentTime = System.currentTimeMillis()
            if (cachedToken != null && currentTime < tokenExpireTime) {
                Log.d("TrafficRepository", "使用快取 Token")
                return cachedToken
            }

            Log.d("TrafficRepository", "請求新 Token")
            Log.d("TrafficRepository", "CLIENT_ID: $CLIENT_ID")
            Log.d("TrafficRepository", "CLIENT_SECRET 長度: ${CLIENT_SECRET.length}")

            val response = tokenApi.getAccessToken(
                grantType = "client_credentials",
                clientId = CLIENT_ID,
                clientSecret = CLIENT_SECRET
            )

            Log.d("TrafficRepository", "Token 回應碼: ${response.code()}")
            Log.d("TrafficRepository", "Token 回應訊息: ${response.message()}")

            when {
                response.isSuccessful -> {
                    val tokenData = response.body()
                    if (tokenData != null && tokenData.access_token.isNotEmpty()) {
                        // 快取 Token（提前5分鐘過期）
                        cachedToken = tokenData.access_token
                        tokenExpireTime = currentTime + (tokenData.expires_in - 300) * 1000

                        Log.d("TrafficRepository", "Token 取得成功")
                        Log.d("TrafficRepository", "Token 前10字符: ${tokenData.access_token.take(10)}...")
                        Log.d("TrafficRepository", "有效期: ${tokenData.expires_in} 秒")

                        tokenData.access_token
                    } else {
                        Log.e("TrafficRepository", "Token 資料為空")
                        null
                    }
                }
                response.code() == 401 -> {
                    Log.e("TrafficRepository", "401 認證失敗 - 請檢查 CLIENT_ID 和 CLIENT_SECRET")
                    val errorBody = response.errorBody()?.string()
                    Log.e("TrafficRepository", "錯誤詳情: $errorBody")
                    null
                }
                response.code() == 400 -> {
                    Log.e("TrafficRepository", "400 請求格式錯誤")
                    val errorBody = response.errorBody()?.string()
                    Log.e("TrafficRepository", "錯誤詳情: $errorBody")
                    null
                }
                else -> {
                    Log.e("TrafficRepository", "HTTP ${response.code()}: ${response.message()}")
                    val errorBody = response.errorBody()?.string()
                    Log.e("TrafficRepository", "錯誤詳情: $errorBody")
                    null
                }
            }
        } catch (e: Exception) {
            Log.e("TrafficRepository", "Token 取得異常: ${e.message}", e)
            null
        }
    }

    // === 主要資料取得方法（修正版 - 解決 suspend 函數問題）===
    suspend fun getTrafficEvents(): List<TrafficEvent> {
        Log.d("TrafficRepository", "開始取得全台灣 TDX 交通事件資料")

        try {
            // 步驟 1: 取得 Token
            val token = getAccessToken()
            if (token == null) {
                Log.e("TrafficRepository", "無法取得 Token")
                throw Exception("API 認證失敗：無法取得 Access Token，請檢查 API 金鑰")
            }

            Log.d("TrafficRepository", "Token 取得成功，開始請求全台灣交通資料")

            val allEvents = mutableListOf<TrafficEvent>()
            var successCount = 0
            var failCount = 0

            // 步驟 2: 逐一請求各縣市端點
            try {
                Log.d("TrafficRepository", "正在請求: 桃園市即時事件")
                val taoyuanResponse = dataApi.getTaoyuanLiveEvents("Bearer $token", 30)
                if (taoyuanResponse.isSuccessful) {
                    val events = parseJsonToEvents(taoyuanResponse.body(), "桃園市即時事件")
                    allEvents.addAll(events)
                    successCount++
                    Log.d("TrafficRepository", "桃園市即時事件成功解析 ${events.size} 筆")
                } else {
                    Log.e("TrafficRepository", "桃園市即時事件失敗: ${taoyuanResponse.code()}")
                    failCount++
                }
            } catch (e: Exception) {
                Log.e("TrafficRepository", "桃園市即時事件異常: ${e.message}")
                failCount++
            }

            try {
                Log.d("TrafficRepository", "正在請求: 台北市即時事件")
                val taipeiResponse = dataApi.getTaipeiLiveEvents("Bearer $token", 30)
                if (taipeiResponse.isSuccessful) {
                    val events = parseJsonToEvents(taipeiResponse.body(), "台北市即時事件")
                    allEvents.addAll(events)
                    successCount++
                    Log.d("TrafficRepository", "台北市即時事件成功解析 ${events.size} 筆")
                } else {
                    Log.e("TrafficRepository", "台北市即時事件失敗: ${taipeiResponse.code()}")
                    failCount++
                }
            } catch (e: Exception) {
                Log.e("TrafficRepository", "台北市即時事件異常: ${e.message}")
                failCount++
            }

            try {
                Log.d("TrafficRepository", "正在請求: 新北市即時事件")
                val newTaipeiResponse = dataApi.getNewTaipeiLiveEvents("Bearer $token", 30)
                if (newTaipeiResponse.isSuccessful) {
                    val events = parseJsonToEvents(newTaipeiResponse.body(), "新北市即時事件")
                    allEvents.addAll(events)
                    successCount++
                    Log.d("TrafficRepository", "新北市即時事件成功解析 ${events.size} 筆")
                } else {
                    Log.w("TrafficRepository", "新北市即時事件失敗: ${newTaipeiResponse.code()}")
                }
            } catch (e: Exception) {
                Log.w("TrafficRepository", "新北市即時事件異常: ${e.message}")
            }

            try {
                Log.d("TrafficRepository", "正在請求: 台中市即時事件")
                val taichungResponse = dataApi.getTaichungLiveEvents("Bearer $token", 30)
                if (taichungResponse.isSuccessful) {
                    val events = parseJsonToEvents(taichungResponse.body(), "台中市即時事件")
                    allEvents.addAll(events)
                    successCount++
                    Log.d("TrafficRepository", "台中市即時事件成功解析 ${events.size} 筆")
                } else {
                    Log.e("TrafficRepository", "台中市即時事件失敗: ${taichungResponse.code()}")
                    failCount++
                }
            } catch (e: Exception) {
                Log.e("TrafficRepository", "台中市即時事件異常: ${e.message}")
                failCount++
            }

            try {
                Log.d("TrafficRepository", "正在請求: 台南市即時事件")
                val tainanResponse = dataApi.getTainanLiveEvents("Bearer $token", 30)
                if (tainanResponse.isSuccessful) {
                    val events = parseJsonToEvents(tainanResponse.body(), "台南市即時事件")
                    allEvents.addAll(events)
                    successCount++
                    Log.d("TrafficRepository", "台南市即時事件成功解析 ${events.size} 筆")
                } else {
                    Log.e("TrafficRepository", "台南市即時事件失敗: ${tainanResponse.code()}")
                    failCount++
                }
            } catch (e: Exception) {
                Log.e("TrafficRepository", "台南市即時事件異常: ${e.message}")
                failCount++
            }

            try {
                Log.d("TrafficRepository", "正在請求: 高雄市即時事件")
                val kaohsiungResponse = dataApi.getKaohsiungLiveEvents("Bearer $token", 30)
                if (kaohsiungResponse.isSuccessful) {
                    val events = parseJsonToEvents(kaohsiungResponse.body(), "高雄市即時事件")
                    allEvents.addAll(events)
                    successCount++
                    Log.d("TrafficRepository", "高雄市即時事件成功解析 ${events.size} 筆")
                } else {
                    Log.e("TrafficRepository", "高雄市即時事件失敗: ${kaohsiungResponse.code()}")
                    failCount++
                }
            } catch (e: Exception) {
                Log.e("TrafficRepository", "高雄市即時事件異常: ${e.message}")
                failCount++
            }

            // 其他縣市 - 設為 WARN 等級
            try {
                Log.d("TrafficRepository", "正在請求: 新竹市即時事件")
                val hsinchuResponse = dataApi.getHsinchuLiveEvents("Bearer $token", 20)
                if (hsinchuResponse.isSuccessful) {
                    val events = parseJsonToEvents(hsinchuResponse.body(), "新竹市即時事件")
                    allEvents.addAll(events)
                    successCount++
                    Log.d("TrafficRepository", "新竹市即時事件成功解析 ${events.size} 筆")
                } else {
                    Log.w("TrafficRepository", "新竹市即時事件失敗: ${hsinchuResponse.code()}")
                }
            } catch (e: Exception) {
                Log.w("TrafficRepository", "新竹市即時事件異常: ${e.message}")
            }

            try {
                Log.d("TrafficRepository", "正在請求: 基隆市即時事件")
                val keelungResponse = dataApi.getKeelungLiveEvents("Bearer $token", 15)
                if (keelungResponse.isSuccessful) {
                    val events = parseJsonToEvents(keelungResponse.body(), "基隆市即時事件")
                    allEvents.addAll(events)
                    successCount++
                    Log.d("TrafficRepository", "基隆市即時事件成功解析 ${events.size} 筆")
                } else {
                    Log.w("TrafficRepository", "基隆市即時事件失敗: ${keelungResponse.code()}")
                }
            } catch (e: Exception) {
                Log.w("TrafficRepository", "基隆市即時事件異常: ${e.message}")
            }

            // 高速公路和省道
            try {
                Log.d("TrafficRepository", "正在請求: 高速公路即時事件")
                val freewayResponse = dataApi.getFreewayLiveEvents("Bearer $token", 50)
                if (freewayResponse.isSuccessful) {
                    val events = parseJsonToEvents(freewayResponse.body(), "高速公路即時事件")
                    allEvents.addAll(events)
                    successCount++
                    Log.d("TrafficRepository", "高速公路即時事件成功解析 ${events.size} 筆")
                } else {
                    Log.e("TrafficRepository", "高速公路事件失敗: ${freewayResponse.code()}")
                    failCount++
                }
            } catch (e: Exception) {
                Log.e("TrafficRepository", "高速公路事件異常: ${e.message}")
                failCount++
            }

            try {
                Log.d("TrafficRepository", "正在請求: 省道即時事件")
                val highwayResponse = dataApi.getHighwayLiveEvents("Bearer $token", 50)
                if (highwayResponse.isSuccessful) {
                    val events = parseJsonToEvents(highwayResponse.body(), "省道即時事件")
                    allEvents.addAll(events)
                    successCount++
                    Log.d("TrafficRepository", "省道即時事件成功解析 ${events.size} 筆")
                } else {
                    Log.e("TrafficRepository", "省道事件失敗: ${highwayResponse.code()}")
                    failCount++
                }
            } catch (e: Exception) {
                Log.e("TrafficRepository", "省道事件異常: ${e.message}")
                failCount++
            }

            Log.d("TrafficRepository", "API 請求結果: 成功 $successCount 個，失敗 $failCount 個重要端點")

            // 檢查是否有足夠的資料
            if (allEvents.isEmpty()) {
                Log.w("TrafficRepository", "所有端點都沒有取得資料")
                return emptyList()
            }

            if (failCount > 3) {
                Log.w("TrafficRepository", "警告：超過3個重要端點失敗")
            }

            // 去重複並過濾有效事件
            val uniqueEvents = allEvents
                .distinctBy { it.EventID }
                .filter { it.EventID.isNotEmpty() }

            Log.d("TrafficRepository", "全台灣總計取得 ${uniqueEvents.size} 筆有效交通事件")

            // 記錄各縣市事件數量
            val cityStats = uniqueEvents.groupBy { it.City }
                .mapValues { it.value.size }
                .toList()
                .sortedByDescending { it.second }
                .take(10)

            Log.d("TrafficRepository", "前10名事件數量地區:")
            cityStats.forEach { (city, count) ->
                Log.d("TrafficRepository", "  $city: $count 筆")
            }

            return uniqueEvents

        } catch (e: Exception) {
            Log.e("TrafficRepository", "整體流程異常: ${e.message}", e)
            throw e
        }
    }

    // === 彈性 JSON 解析方法 ===
    private fun parseJsonToEvents(jsonElement: JsonElement?, apiName: String): List<TrafficEvent> {
        return try {
            if (jsonElement == null) {
                Log.w("TrafficRepository", "$apiName: JSON 元素為空")
                return emptyList()
            }

            val events = mutableListOf<TrafficEvent>()

            when {
                // 情況1: JsonObject 包含 LiveEvents 陣列
                jsonElement.isJsonObject -> {
                    val jsonObject = jsonElement.asJsonObject
                    Log.d("TrafficRepository", "$apiName: 解析為 JsonObject")

                    // 檢查是否有 LiveEvents
                    if (jsonObject.has("LiveEvents")) {
                        val liveEventsArray = jsonObject.getAsJsonArray("LiveEvents")
                        Log.d("TrafficRepository", "$apiName: 找到 LiveEvents 陣列，包含 ${liveEventsArray.size()} 筆")

                        liveEventsArray.forEach { eventElement ->
                            try {
                                val event = gson.fromJson(eventElement, TrafficEvent::class.java)
                                if (event.EventID.isNotEmpty()) {
                                    events.add(processEvent(event))
                                } else {
                                    Log.w("TrafficRepository", "$apiName: 事件 ID 為空，跳過")
                                }
                            } catch (e: Exception) {
                                Log.w("TrafficRepository", "$apiName: 解析單一事件失敗: ${e.message}")
                                // 嘗試部分解析，至少取得基本資訊
                                try {
                                    val eventObj = eventElement.asJsonObject
                                    val eventId = eventObj.get("EventID")?.asString ?: ""
                                    val eventTitle = eventObj.get("EventTitle")?.asString ?: ""
                                    val description = eventObj.get("Description")?.asString

                                    if (eventId.isNotEmpty()) {
                                        val basicEvent = TrafficEvent(
                                            EventID = eventId,
                                            EventTitle = eventTitle,
                                            Description = description
                                        )
                                        events.add(processEvent(basicEvent))
                                        Log.d("TrafficRepository", "$apiName: 部分解析成功 - ID: $eventId")
                                    }
                                } catch (e2: Exception) {
                                    Log.e("TrafficRepository", "$apiName: 部分解析也失敗: ${e2.message}")
                                }
                            }
                        }
                    }

                    // 檢查是否有 Events
                    if (jsonObject.has("Events")) {
                        val eventsArray = jsonObject.getAsJsonArray("Events")
                        Log.d("TrafficRepository", "$apiName: 找到 Events 陣列，包含 ${eventsArray.size()} 筆")

                        eventsArray.forEach { eventElement ->
                            try {
                                val event = gson.fromJson(eventElement, TrafficEvent::class.java)
                                if (event.EventID.isNotEmpty()) {
                                    events.add(processEvent(event))
                                } else {
                                    Log.w("TrafficRepository", "$apiName: 事件 ID 為空，跳過")
                                }
                            } catch (e: Exception) {
                                Log.w("TrafficRepository", "$apiName: 解析單一事件失敗: ${e.message}")
                                // 嘗試部分解析
                                try {
                                    val eventObj = eventElement.asJsonObject
                                    val eventId = eventObj.get("EventID")?.asString ?: ""
                                    val eventTitle = eventObj.get("EventTitle")?.asString ?: ""
                                    val description = eventObj.get("Description")?.asString

                                    if (eventId.isNotEmpty()) {
                                        val basicEvent = TrafficEvent(
                                            EventID = eventId,
                                            EventTitle = eventTitle,
                                            Description = description
                                        )
                                        events.add(processEvent(basicEvent))
                                        Log.d("TrafficRepository", "$apiName: 部分解析成功 - ID: $eventId")
                                    }
                                } catch (e2: Exception) {
                                    Log.e("TrafficRepository", "$apiName: 部分解析也失敗: ${e2.message}")
                                }
                            }
                        }
                    }

                    // 如果沒有找到 LiveEvents 或 Events，檢查是否整個物件就是一個事件
                    if (events.isEmpty() && jsonObject.has("EventID")) {
                        Log.d("TrafficRepository", "$apiName: 嘗試解析為單一事件")
                        try {
                            val event = gson.fromJson(jsonObject, TrafficEvent::class.java)
                            events.add(processEvent(event))
                        } catch (e: Exception) {
                            Log.w("TrafficRepository", "$apiName: 解析為單一事件失敗: ${e.message}")
                        }
                    }
                }

                // 情況2: JsonArray 直接包含事件
                jsonElement.isJsonArray -> {
                    val jsonArray = jsonElement.asJsonArray
                    Log.d("TrafficRepository", "$apiName: 解析為 JsonArray，包含 ${jsonArray.size()} 筆")

                    jsonArray.forEach { eventElement ->
                        try {
                            val event = gson.fromJson(eventElement, TrafficEvent::class.java)
                            if (event.EventID.isNotEmpty()) {
                                events.add(processEvent(event))
                            } else {
                                Log.w("TrafficRepository", "$apiName: 事件 ID 為空，跳過")
                            }
                        } catch (e: Exception) {
                            Log.w("TrafficRepository", "$apiName: 解析陣列中的事件失敗: ${e.message}")
                            // 嘗試部分解析
                            try {
                                val eventObj = eventElement.asJsonObject
                                val eventId = eventObj.get("EventID")?.asString ?: ""
                                val eventTitle = eventObj.get("EventTitle")?.asString ?: ""
                                val description = eventObj.get("Description")?.asString

                                if (eventId.isNotEmpty()) {
                                    val basicEvent = TrafficEvent(
                                        EventID = eventId,
                                        EventTitle = eventTitle,
                                        Description = description
                                    )
                                    events.add(processEvent(basicEvent))
                                    Log.d("TrafficRepository", "$apiName: 部分解析成功 - ID: $eventId")
                                }
                            } catch (e2: Exception) {
                                Log.e("TrafficRepository", "$apiName: 部分解析也失敗: ${e2.message}")
                            }
                        }
                    }
                }

                else -> {
                    Log.w("TrafficRepository", "$apiName: 不支援的 JSON 格式")
                }
            }

            Log.d("TrafficRepository", "$apiName: 成功解析 ${events.size} 筆事件")

            // 顯示第一筆事件的詳細資訊
            if (events.isNotEmpty()) {
                val firstEvent = events.first()
                Log.d("TrafficRepository", "$apiName 第一筆事件:")
                Log.d("TrafficRepository", "  ID: ${firstEvent.EventID}")
                Log.d("TrafficRepository", "  標題: ${firstEvent.EventTitle}")
                Log.d("TrafficRepository", "  描述: ${firstEvent.Description}")
            }

            events

        } catch (e: Exception) {
            Log.e("TrafficRepository", "$apiName JSON 解析錯誤: ${e.message}", e)
            emptyList()
        }
    }

    // === 處理事件（添加座標和位置資訊）===
    private fun processEvent(event: TrafficEvent): TrafficEvent {
        val (lat, lon) = extractCoordinates(event)
        val (city, district, roadName) = extractLocationInfo(event)

        return event.copy(
            PositionLat = lat,
            PositionLon = lon,
            City = city,
            District = district,
            RoadName = roadName
        )
    }

    // === 座標解析（改進）===
    private fun extractCoordinates(event: TrafficEvent): Pair<Double?, Double?> {
        try {
            // 從 Geometry 解析 POINT 格式: POINT(121.123 24.456)
            if (!event.Geometry.isNullOrEmpty()) {
                val pointPattern = """POINT\s*\(\s*([0-9.-]+)\s+([0-9.-]+)\s*\)""".toRegex()
                val match = pointPattern.find(event.Geometry)
                if (match != null) {
                    val lon = match.groupValues[1].toDoubleOrNull()
                    val lat = match.groupValues[2].toDoubleOrNull()
                    if (lon != null && lat != null &&
                        lat in 21.0..26.0 && lon in 119.0..122.0) { // 台灣座標範圍
                        Log.d("TrafficRepository", "從 Geometry 解析座標: lat=$lat, lon=$lon")
                        return Pair(lat, lon)
                    }
                }
            }

            // 從 Positions 解析: "24.123,121.456" 或 "121.456,24.123"
            if (!event.Positions.isNullOrEmpty()) {
                val parts = event.Positions.split(",")
                if (parts.size >= 2) {
                    val num1 = parts[0].trim().toDoubleOrNull()
                    val num2 = parts[1].trim().toDoubleOrNull()

                    if (num1 != null && num2 != null) {
                        // 判斷哪個是緯度（台灣緯度約21-26）
                        val (lat, lon) = if (num1 in 21.0..26.0 && num2 in 119.0..122.0) {
                            Pair(num1, num2) // 第一個是緯度
                        } else if (num2 in 21.0..26.0 && num1 in 119.0..122.0) {
                            Pair(num2, num1) // 第二個是緯度
                        } else {
                            return Pair(null, null)
                        }

                        Log.d("TrafficRepository", "從 Positions 解析座標: lat=$lat, lon=$lon")
                        return Pair(lat, lon)
                    }
                }
            }
        } catch (e: Exception) {
            Log.w("TrafficRepository", "座標解析錯誤: ${e.message}")
        }

        return Pair(null, null)
    }

    // === 位置資訊解析（改進 - 支援全台灣）===
    private fun extractLocationInfo(event: TrafficEvent): Triple<String, String, String> {
        var city = ""
        var district = ""
        var roadName = ""

        try {
            val location = event.Location

            // 從各種位置資訊中提取
            location?.FreeExpressHighway?.let { highway ->
                city = "高速公路"
                roadName = highway.Road ?: ""
            }

            location?.CityRoad?.Roadways?.firstOrNull()?.let { roadway ->
                city = roadway.City ?: ""
                district = roadway.Town ?: ""
                roadName = roadway.Road ?: ""
            }

            location?.Intersection?.let { intersection ->
                city = intersection.City ?: ""
                roadName = intersection.Roads?.joinToString(" × ") ?: ""
            }

            location?.Address?.let { address ->
                city = address.City ?: ""
                district = address.Town ?: ""
                roadName = address.Road ?: ""
            }

            location?.Place?.let { place ->
                roadName = place.POI ?: ""
            }

            // 從標題和描述推測位置 - 擴展到全台灣
            if (city.isEmpty()) {
                val title = event.EventTitle
                val desc = event.Description ?: ""
                val combinedText = "$title $desc"

                // 六都
                when {
                    combinedText.contains("桃園") -> city = "桃園市"
                    combinedText.contains("台北") || combinedText.contains("臺北") -> city = "台北市"
                    combinedText.contains("新北") -> city = "新北市"
                    combinedText.contains("台中") || combinedText.contains("臺中") -> city = "台中市"
                    combinedText.contains("台南") || combinedText.contains("臺南") -> city = "台南市"
                    combinedText.contains("高雄") -> city = "高雄市"

                    // 其他市
                    combinedText.contains("新竹市") -> city = "新竹市"
                    combinedText.contains("基隆") -> city = "基隆市"
                    combinedText.contains("嘉義市") -> city = "嘉義市"

                    // 縣
                    combinedText.contains("新竹縣") -> city = "新竹縣"
                    combinedText.contains("苗栗") -> city = "苗栗縣"
                    combinedText.contains("彰化") -> city = "彰化縣"
                    combinedText.contains("南投") -> city = "南投縣"
                    combinedText.contains("雲林") -> city = "雲林縣"
                    combinedText.contains("嘉義縣") -> city = "嘉義縣"
                    combinedText.contains("屏東") -> city = "屏東縣"
                    combinedText.contains("宜蘭") -> city = "宜蘭縣"
                    combinedText.contains("花蓮") -> city = "花蓮縣"
                    combinedText.contains("台東") || combinedText.contains("臺東") -> city = "台東縣"
                    combinedText.contains("澎湖") -> city = "澎湖縣"
                    combinedText.contains("金門") -> city = "金門縣"
                    combinedText.contains("連江") || combinedText.contains("馬祖") -> city = "連江縣"

                    // 道路類型
                    combinedText.contains("國道") || combinedText.contains("高速公路") -> city = "高速公路"
                    combinedText.contains("省道") || combinedText.contains("台") && (
                            combinedText.contains("線") || combinedText.contains("號")
                            ) -> city = "省道"
                }
            }

        } catch (e: Exception) {
            Log.w("TrafficRepository", "位置資訊解析錯誤: ${e.message}")
        }

        return Triple(city, district, roadName)
    }

    // === 工具方法 ===
    fun clearTokenCache() {
        cachedToken = null
        tokenExpireTime = 0
        Log.d("TrafficRepository", "Token 快取已清除")
    }

    fun isTokenValid(): Boolean {
        return cachedToken != null && System.currentTimeMillis() < tokenExpireTime
    }

    suspend fun validateCredentials(): Boolean {
        return try {
            clearTokenCache()
            val token = getAccessToken()
            token != null
        } catch (e: Exception) {
            Log.e("TrafficRepository", "憑證驗證失敗: ${e.message}", e)
            false
        }
    }

    // === 額外的便利方法 ===

    /**
     * 取得特定城市的交通事件
     */
    suspend fun getTrafficEventsByCity(cityName: String): List<TrafficEvent> {
        return try {
            val allEvents = getTrafficEvents()
            allEvents.filter { event ->
                event.City.contains(cityName, ignoreCase = true) ||
                        event.EventTitle.contains(cityName, ignoreCase = true) ||
                        event.Description?.contains(cityName, ignoreCase = true) == true
            }
        } catch (e: Exception) {
            Log.e("TrafficRepository", "取得城市交通事件失敗: ${e.message}", e)
            emptyList()
        }
    }

    /**
     * 檢查 API 連接狀態
     */
    suspend fun checkApiConnection(): Boolean {
        return try {
            val token = getAccessToken()
            if (token != null) {
                // 嘗試簡單的 API 呼叫來驗證連接
                val response = dataApi.getTaoyuanLiveEvents("Bearer $token", 1)
                response.isSuccessful
            } else {
                false
            }
        } catch (e: Exception) {
            Log.e("TrafficRepository", "API 連接檢查失敗: ${e.message}", e)
            false
        }
    }

    /**
     * 事件嚴重程度枚舉
     */
    enum class EventSeverity {
        LOW,     // 輕微 - 施工、維修等
        MEDIUM,  // 中等 - 壅塞、緩慢等
        HIGH,    // 嚴重 - 事故、車禍等
        CRITICAL // 非常嚴重 - 道路封閉、中斷等
    }
}