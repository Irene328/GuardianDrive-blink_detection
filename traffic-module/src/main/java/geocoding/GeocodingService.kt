// 檔案：geocoding/GeocodingService.kt
package com.example.traffic.geocoding

import android.util.Log
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.Response
import retrofit2.http.GET
import retrofit2.http.Query
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import com.google.gson.annotations.SerializedName
import com.google.android.gms.maps.model.LatLng
import java.util.concurrent.TimeUnit

// === Google Geocoding API 資料模型 ===
data class GeocodingResponse(
    @SerializedName("results")
    val results: List<GeocodingResult>,
    @SerializedName("status")
    val status: String
)

data class GeocodingResult(
    @SerializedName("formatted_address")
    val formattedAddress: String,
    @SerializedName("geometry")
    val geometry: Geometry,
    @SerializedName("place_id")
    val placeId: String,
    @SerializedName("types")
    val types: List<String>,
    @SerializedName("address_components")
    val addressComponents: List<AddressComponent>? = null
)

data class Geometry(
    @SerializedName("location")
    val location: LatLngResult,
    @SerializedName("location_type")
    val locationType: String? = null
)

data class LatLngResult(
    @SerializedName("lat")
    val lat: Double,
    @SerializedName("lng")
    val lng: Double
)

data class AddressComponent(
    @SerializedName("long_name")
    val longName: String,
    @SerializedName("short_name")
    val shortName: String,
    @SerializedName("types")
    val types: List<String>
)

// === Google Places API 自動完成資料模型 ===
data class PlacesAutocompleteResponse(
    @SerializedName("predictions")
    val predictions: List<PlacePrediction>,
    @SerializedName("status")
    val status: String
)

data class PlacePrediction(
    @SerializedName("description")
    val description: String,
    @SerializedName("place_id")
    val placeId: String,
    @SerializedName("structured_formatting")
    val structuredFormatting: StructuredFormatting? = null,
    @SerializedName("types")
    val types: List<String>? = null
)

data class StructuredFormatting(
    @SerializedName("main_text")
    val mainText: String,
    @SerializedName("secondary_text")
    val secondaryText: String? = null
)

// === API 介面 ===
interface GeocodingApiService {
    @GET("geocode/json")
    suspend fun geocodeAddress(
        @Query("address") address: String,
        @Query("key") apiKey: String,
        @Query("language") language: String = "zh-TW",
        @Query("region") region: String = "tw",
        @Query("components") components: String = "country:TW"
    ): Response<GeocodingResponse>

    @GET("geocode/json")
    suspend fun reverseGeocode(
        @Query("latlng") latLng: String,
        @Query("key") apiKey: String,
        @Query("language") language: String = "zh-TW",
        @Query("result_type") resultType: String = "street_address|route|political"
    ): Response<GeocodingResponse>
}

interface PlacesApiService {
    @GET("place/autocomplete/json")
    suspend fun getPlaceAutocomplete(
        @Query("input") input: String,
        @Query("key") apiKey: String,
        @Query("language") language: String = "zh-TW",
        @Query("components") components: String = "country:tw",
        @Query("types") types: String = "establishment|geocode",
        @Query("location") location: String? = null,
        @Query("radius") radius: Int = 50000
    ): Response<PlacesAutocompleteResponse>

    @GET("place/details/json")
    suspend fun getPlaceDetails(
        @Query("place_id") placeId: String,
        @Query("key") apiKey: String,
        @Query("fields") fields: String = "geometry,formatted_address,name",
        @Query("language") language: String = "zh-TW"
    ): Response<GeocodingResponse>
}

// === 地理編碼服務 ===
object GeocodingService {

    // 請替換成您的 Google Maps API 金鑰
    private const val API_KEY = "AIzaSyASncQr_eazKd_KREMUVyy36a6OcNKABZ8"
    private const val GEOCODING_BASE_URL = "https://maps.googleapis.com/maps/api/"

    // 快取機制
    private val geocodingCache = mutableMapOf<String, GeocodingResult>()
    private val reverseGeocodingCache = mutableMapOf<String, String>()

    private val loggingInterceptor = HttpLoggingInterceptor().apply {
        level = HttpLoggingInterceptor.Level.BODY
    }

    private val okHttpClient = OkHttpClient.Builder()
        .addInterceptor(loggingInterceptor)
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    private val retrofit = Retrofit.Builder()
        .baseUrl(GEOCODING_BASE_URL)
        .client(okHttpClient)
        .addConverterFactory(GsonConverterFactory.create())
        .build()

    private val geocodingApi = retrofit.create(GeocodingApiService::class.java)
    private val placesApi = retrofit.create(PlacesApiService::class.java)

    // === 地址轉座標 ===
    suspend fun geocodeAddress(address: String): GeocodingResult? {
        return try {
            // 檢查快取
            val cacheKey = address.trim().lowercase()
            geocodingCache[cacheKey]?.let { return it }

            Log.d("GeocodingService", "地理編碼查詢: $address")

            val response = geocodingApi.geocodeAddress(
                address = address,
                apiKey = API_KEY
            )

            when {
                response.isSuccessful -> {
                    val geocodingResponse = response.body()
                    if (geocodingResponse?.status == "OK" && geocodingResponse.results.isNotEmpty()) {
                        val result = geocodingResponse.results.first()

                        // 檢查結果是否在台灣範圍內
                        if (isInTaiwan(result.geometry.location.lat, result.geometry.location.lng)) {
                            geocodingCache[cacheKey] = result
                            Log.d("GeocodingService", "地理編碼成功: ${result.formattedAddress}")
                            result
                        } else {
                            Log.w("GeocodingService", "地址不在台灣範圍內")
                            null
                        }
                    } else {
                        Log.w("GeocodingService", "地理編碼無結果: ${geocodingResponse?.status}")
                        null
                    }
                }
                else -> {
                    Log.e("GeocodingService", "地理編碼 API 錯誤: ${response.code()}")
                    null
                }
            }
        } catch (e: Exception) {
            Log.e("GeocodingService", "地理編碼異常: ${e.message}", e)
            null
        }
    }

    // === 座標轉地址 ===
    suspend fun reverseGeocode(latLng: LatLng): String? {
        return try {
            val cacheKey = "${latLng.latitude},${latLng.longitude}"
            reverseGeocodingCache[cacheKey]?.let { return it }

            Log.d("GeocodingService", "反向地理編碼查詢: $latLng")

            val response = geocodingApi.reverseGeocode(
                latLng = "${latLng.latitude},${latLng.longitude}",
                apiKey = API_KEY
            )

            when {
                response.isSuccessful -> {
                    val geocodingResponse = response.body()
                    if (geocodingResponse?.status == "OK" && geocodingResponse.results.isNotEmpty()) {
                        val address = geocodingResponse.results.first().formattedAddress
                        reverseGeocodingCache[cacheKey] = address
                        Log.d("GeocodingService", "反向地理編碼成功: $address")
                        address
                    } else {
                        Log.w("GeocodingService", "反向地理編碼無結果")
                        null
                    }
                }
                else -> {
                    Log.e("GeocodingService", "反向地理編碼 API 錯誤: ${response.code()}")
                    null
                }
            }
        } catch (e: Exception) {
            Log.e("GeocodingService", "反向地理編碼異常: ${e.message}", e)
            null
        }
    }

    // === 地點自動完成 ===
    suspend fun getPlaceAutocomplete(query: String, userLocation: LatLng? = null): List<PlacePrediction> {
        return try {
            if (query.length < 2) return emptyList()

            Log.d("GeocodingService", "地點自動完成查詢: $query")

            val locationBias = userLocation?.let { "${it.latitude},${it.longitude}" }

            val response = placesApi.getPlaceAutocomplete(
                input = query,
                apiKey = API_KEY,
                location = locationBias
            )

            when {
                response.isSuccessful -> {
                    val placesResponse = response.body()
                    if (placesResponse?.status == "OK") {
                        Log.d("GeocodingService", "自動完成成功: ${placesResponse.predictions.size} 筆結果")
                        placesResponse.predictions
                    } else {
                        Log.w("GeocodingService", "自動完成無結果: ${placesResponse?.status}")
                        emptyList()
                    }
                }
                else -> {
                    Log.e("GeocodingService", "自動完成 API 錯誤: ${response.code()}")
                    emptyList()
                }
            }
        } catch (e: Exception) {
            Log.e("GeocodingService", "自動完成異常: ${e.message}", e)
            emptyList()
        }
    }

    // === 根據 Place ID 取得詳細資訊 ===
    suspend fun getPlaceDetails(placeId: String): GeocodingResult? {
        return try {
            Log.d("GeocodingService", "取得地點詳細資訊: $placeId")

            val response = placesApi.getPlaceDetails(
                placeId = placeId,
                apiKey = API_KEY
            )

            when {
                response.isSuccessful -> {
                    val detailsResponse = response.body()
                    if (detailsResponse?.status == "OK" && detailsResponse.results.isNotEmpty()) {
                        val result = detailsResponse.results.first()
                        Log.d("GeocodingService", "地點詳細資訊成功: ${result.formattedAddress}")
                        result
                    } else {
                        Log.w("GeocodingService", "地點詳細資訊無結果")
                        null
                    }
                }
                else -> {
                    Log.e("GeocodingService", "地點詳細資訊 API 錯誤: ${response.code()}")
                    null
                }
            }
        } catch (e: Exception) {
            Log.e("GeocodingService", "地點詳細資訊異常: ${e.message}", e)
            null
        }
    }

    // === 智慧地址搜尋（結合多種方法）===
    suspend fun smartAddressSearch(
        query: String,
        userLocation: LatLng? = null
    ): List<LocationSearchResult> {
        val results = mutableListOf<LocationSearchResult>()

        try {
            // 1. 先使用自動完成 API
            val predictions = getPlaceAutocomplete(query, userLocation)

            // 處理前 5 個預測結果
            predictions.take(5).forEach { prediction ->
                val placeDetails = getPlaceDetails(prediction.placeId)
                if (placeDetails != null) {
                    results.add(
                        LocationSearchResult(
                            name = prediction.structuredFormatting?.mainText ?: prediction.description,
                            address = placeDetails.formattedAddress,
                            location = LatLng(
                                placeDetails.geometry.location.lat,
                                placeDetails.geometry.location.lng
                            ),
                            placeId = prediction.placeId
                        )
                    )
                }
            }

            // 2. 如果自動完成結果不足，嘗試直接地理編碼
            if (results.size < 3) {
                val geocodingResult = geocodeAddress(query)
                if (geocodingResult != null) {
                    val isDuplicate = results.any {
                        it.placeId == geocodingResult.placeId
                    }

                    if (!isDuplicate) {
                        results.add(
                            LocationSearchResult(
                                name = extractLocationName(geocodingResult),
                                address = geocodingResult.formattedAddress,
                                location = LatLng(
                                    geocodingResult.geometry.location.lat,
                                    geocodingResult.geometry.location.lng
                                ),
                                placeId = geocodingResult.placeId
                            )
                        )
                    }
                }
            }

            Log.d("GeocodingService", "智慧搜尋完成: ${results.size} 筆結果")

        } catch (e: Exception) {
            Log.e("GeocodingService", "智慧搜尋異常: ${e.message}", e)
        }

        return results.take(10) // 限制最多 10 筆結果
    }

    // === 輔助方法 ===
    private fun isInTaiwan(lat: Double, lng: Double): Boolean {
        // 台灣本島和離島的大概範圍
        return lat in 21.5..25.5 && lng in 119.0..122.5
    }

    private fun extractLocationName(result: GeocodingResult): String {
        // 嘗試從地址組件中提取最適合的名稱
        val components = result.addressComponents ?: return result.formattedAddress

        // 優先順序：establishment -> point_of_interest -> route -> political
        val preferredTypes = listOf(
            "establishment",
            "point_of_interest",
            "route",
            "subpremise",
            "premise",
            "political"
        )

        for (type in preferredTypes) {
            val component = components.find { it.types.contains(type) }
            if (component != null) {
                return component.longName
            }
        }

        // 如果找不到合適的組件，返回格式化地址的第一部分
        return result.formattedAddress.split(",").firstOrNull()?.trim()
            ?: result.formattedAddress
    }

    // === 清除快取 ===
    fun clearCache() {
        geocodingCache.clear()
        reverseGeocodingCache.clear()
        Log.d("GeocodingService", "地理編碼快取已清除")
    }

    // === 取得快取統計 ===
    fun getCacheStats(): Map<String, Int> {
        return mapOf(
            "geocoding_cache_size" to geocodingCache.size,
            "reverse_geocoding_cache_size" to reverseGeocodingCache.size
        )
    }
}

// === 擴展的 LocationSearchResult 資料類別 ===
data class LocationSearchResult(
    val name: String,
    val address: String,
    val location: LatLng,
    val placeId: String? = null,
    val types: List<String>? = null,
    val isFromCache: Boolean = false
)