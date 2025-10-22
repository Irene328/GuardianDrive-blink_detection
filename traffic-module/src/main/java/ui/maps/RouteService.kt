package com.example.traffic.routing

import android.util.Log
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.Response
import retrofit2.http.*
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import com.google.android.gms.maps.model.LatLng
import com.google.gson.GsonBuilder
import com.example.traffic.network.TrafficRepository
import com.google.maps.android.PolyUtil
import java.util.concurrent.TimeUnit
import kotlin.math.*

object RouteService {
    private const val GOOGLE_MAPS_BASE_URL = "https://maps.googleapis.com/"
    private const val GOOGLE_MAPS_API_KEY = "AIzaSyASncQr_eazKd_KREMUVyy36a6OcNKABZ8" // 替換為您的 API 金鑰

    private val loggingInterceptor = HttpLoggingInterceptor().apply {
        level = HttpLoggingInterceptor.Level.BODY
    }

    private val okHttpClient = OkHttpClient.Builder()
        .addInterceptor(loggingInterceptor)
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    private val gson = GsonBuilder()
        .setLenient()
        .setPrettyPrinting()
        .create()

    private val retrofit = Retrofit.Builder()
        .baseUrl(GOOGLE_MAPS_BASE_URL)
        .client(okHttpClient)
        .addConverterFactory(GsonConverterFactory.create(gson))
        .build()

    private val directionsApi: GoogleDirectionsApi = retrofit.create(GoogleDirectionsApi::class.java)

    interface GoogleDirectionsApi {
        @GET("maps/api/directions/json")
        suspend fun getDirections(
            @Query("origin") origin: String,
            @Query("destination") destination: String,
            @Query("waypoints") waypoints: String? = null,
            @Query("alternatives") alternatives: Boolean = true,
            @Query("avoid") avoid: String? = null,
            @Query("departure_time") departureTime: String? = null,
            @Query("traffic_model") trafficModel: String = "best_guess",
            @Query("key") apiKey: String = GOOGLE_MAPS_API_KEY
        ): Response<GoogleDirectionsResponse>

        @GET("maps/api/directions/json")
        suspend fun getDirectionsWithTraffic(
            @Query("origin") origin: String,
            @Query("destination") destination: String,
            @Query("departure_time") departureTime: String = "now",
            @Query("traffic_model") trafficModel: String = "best_guess",
            @Query("alternatives") alternatives: Boolean = true,
            @Query("key") apiKey: String = GOOGLE_MAPS_API_KEY
        ): Response<GoogleDirectionsResponse>
    }

    /**
     * 規劃基本路線
     */
    suspend fun planRoute(request: RouteRequest): RouteResponse {
        return try {
            Log.d("RouteService", "開始路線規劃")
            Log.d("RouteService", "起點: ${request.origin}")
            Log.d("RouteService", "終點: ${request.destination}")

            val originStr = "${request.origin.latitude},${request.origin.longitude}"
            val destinationStr = "${request.destination.latitude},${request.destination.longitude}"

            val waypointsStr = if (request.waypoints.isNotEmpty()) {
                request.waypoints.joinToString("|") { "${it.latitude},${it.longitude}" }
            } else null

            val response = if (request.departureTime != null) {
                directionsApi.getDirectionsWithTraffic(
                    origin = originStr,
                    destination = destinationStr,
                    departureTime = if (request.departureTime == 0L) "now" else request.departureTime.toString(),
                    trafficModel = request.trafficModel
                )
            } else {
                directionsApi.getDirections(
                    origin = originStr,
                    destination = destinationStr,
                    waypoints = waypointsStr,
                    alternatives = true
                )
            }

            if (response.isSuccessful) {
                val googleResponse = response.body()!!

                if (googleResponse.status == "OK") {
                    val routes = googleResponse.routes.map { convertToRoute(it) }
                    Log.d("RouteService", "成功取得 ${routes.size} 條路線")

                    RouteResponse(
                        routes = routes,
                        status = "OK"
                    )
                } else {
                    Log.e("RouteService", "Google Directions API 錯誤: ${googleResponse.status}")
                    RouteResponse(
                        status = "ERROR",
                        errorMessage = googleResponse.error_message ?: "路線規劃失敗"
                    )
                }
            } else {
                Log.e("RouteService", "HTTP 錯誤: ${response.code()}")
                RouteResponse(
                    status = "ERROR",
                    errorMessage = "網路請求失敗: ${response.code()}"
                )
            }
        } catch (e: Exception) {
            Log.e("RouteService", "路線規劃異常", e)
            RouteResponse(
                status = "ERROR",
                errorMessage = "路線規劃異常: ${e.message}"
            )
        }
    }

    /**
     * 規劃避開交通事件的路線
     */
    suspend fun planRouteAvoidingTraffic(
        request: RouteRequest,
        trafficEvents: List<TrafficRepository.TrafficEvent>
    ): RouteResponse {
        return try {
            Log.d("RouteService", "規劃避開交通事件的路線")

            // 先取得基本路線
            val basicResponse = planRoute(request)
            if (basicResponse.status != "OK" || basicResponse.routes.isEmpty()) {
                return basicResponse
            }

            // 分析哪些路線會經過交通事件
            val routesWithTrafficAnalysis = basicResponse.routes.map { route ->
                analyzeTrafficEventsOnRoute(route, trafficEvents)
            }

            // 如果主要路線有交通事件，嘗試規劃替代路線
            val mainRoute = routesWithTrafficAnalysis.first()
            if (mainRoute.hasTrafficEvents && request.avoidTrafficEvents) {
                Log.d("RouteService", "主要路線有交通事件，規劃替代路線")

                // 嘗試使用不同的路線選項
                val alternativeResponse = planAlternativeRoute(request, trafficEvents)
                if (alternativeResponse.status == "OK" && alternativeResponse.routes.isNotEmpty()) {
                    val combinedRoutes = mutableListOf<Route>()
                    combinedRoutes.addAll(alternativeResponse.routes)
                    combinedRoutes.addAll(routesWithTrafficAnalysis)

                    return RouteResponse(
                        routes = combinedRoutes.distinctBy { it.summary }.take(3),
                        status = "OK"
                    )
                }
            }

            RouteResponse(
                routes = routesWithTrafficAnalysis,
                status = "OK"
            )

        } catch (e: Exception) {
            Log.e("RouteService", "避開交通事件路線規劃異常", e)
            RouteResponse(
                status = "ERROR",
                errorMessage = "路線規劃異常: ${e.message}"
            )
        }
    }

    /**
     * 規劃替代路線
     */
    private suspend fun planAlternativeRoute(
        request: RouteRequest,
        trafficEvents: List<TrafficRepository.TrafficEvent>
    ): RouteResponse {
        return try {
            val originStr = "${request.origin.latitude},${request.origin.longitude}"
            val destinationStr = "${request.destination.latitude},${request.destination.longitude}"

            // 嘗試避開高速公路或收費道路
            val response = directionsApi.getDirections(
                origin = originStr,
                destination = destinationStr,
                alternatives = true,
                avoid = "highways" // 避開高速公路
            )

            if (response.isSuccessful) {
                val googleResponse = response.body()!!
                if (googleResponse.status == "OK") {
                    val routes = googleResponse.routes.map { convertToRoute(it) }
                    return RouteResponse(routes = routes, status = "OK")
                }
            }

            // 如果避開高速公路失敗，嘗試避開收費道路
            val tollResponse = directionsApi.getDirections(
                origin = originStr,
                destination = destinationStr,
                alternatives = true,
                avoid = "tolls"
            )

            if (tollResponse.isSuccessful) {
                val googleResponse = tollResponse.body()!!
                if (googleResponse.status == "OK") {
                    val routes = googleResponse.routes.map { convertToRoute(it) }
                    return RouteResponse(routes = routes, status = "OK")
                }
            }

            RouteResponse(status = "ERROR", errorMessage = "無法找到替代路線")

        } catch (e: Exception) {
            Log.e("RouteService", "規劃替代路線異常", e)
            RouteResponse(status = "ERROR", errorMessage = "替代路線規劃失敗")
        }
    }

    /**
     * 分析路線上的交通事件
     */
    private fun analyzeTrafficEventsOnRoute(
        route: Route,
        trafficEvents: List<TrafficRepository.TrafficEvent>
    ): Route {
        try {
            if (route.overview_polyline?.points.isNullOrEmpty()) {
                return route
            }

            // 解碼路線的多邊形
            val routePoints = PolyUtil.decode(route.overview_polyline!!.points)
            val affectedEvents = mutableListOf<String>()

            // 檢查每個交通事件是否在路線附近
            trafficEvents.forEach { event ->
                val eventLocation = extractEventLocation(event)
                if (eventLocation != null) {
                    // 檢查事件是否在路線 500 公尺範圍內
                    val isNearRoute = routePoints.any { routePoint ->
                        calculateDistance(routePoint, eventLocation) <= 0.5 // 500 公尺
                    }

                    if (isNearRoute) {
                        affectedEvents.add(event.EventID)
                        Log.d("RouteService", "發現路線上的交通事件: ${event.EventTitle}")
                    }
                }
            }

            return route.copy(
                hasTrafficEvents = affectedEvents.isNotEmpty(),
                affectedEvents = affectedEvents
            )

        } catch (e: Exception) {
            Log.e("RouteService", "分析路線交通事件異常", e)
            return route
        }
    }

    /**
     * 從交通事件中提取位置
     */
    private fun extractEventLocation(event: TrafficRepository.TrafficEvent): LatLng? {
        return try {
            // 優先使用已處理的座標
            if (event.PositionLat != null && event.PositionLon != null) {
                return LatLng(event.PositionLat, event.PositionLon)
            }

            // 從 Geometry 解析
            if (!event.Geometry.isNullOrEmpty()) {
                val pointPattern = """POINT\s*\(\s*([0-9.-]+)\s+([0-9.-]+)\s*\)""".toRegex()
                val match = pointPattern.find(event.Geometry)
                if (match != null) {
                    val lon = match.groupValues[1].toDoubleOrNull()
                    val lat = match.groupValues[2].toDoubleOrNull()
                    if (lon != null && lat != null) {
                        return LatLng(lat, lon)
                    }
                }
            }

            // 從 Positions 解析
            if (!event.Positions.isNullOrEmpty()) {
                val parts = event.Positions.split(",")
                if (parts.size >= 2) {
                    val lat = parts[0].trim().toDoubleOrNull()
                    val lon = parts[1].trim().toDoubleOrNull()
                    if (lat != null && lon != null) {
                        return LatLng(lat, lon)
                    }
                }
            }

            null
        } catch (e: Exception) {
            Log.e("RouteService", "提取事件位置異常", e)
            null
        }
    }

    /**
     * 計算兩點間距離（公里）
     */
    private fun calculateDistance(from: LatLng, to: LatLng): Double {
        val earthRadius = 6371.0

        val latDistance = Math.toRadians(to.latitude - from.latitude)
        val lonDistance = Math.toRadians(to.longitude - from.longitude)

        val a = sin(latDistance / 2) * sin(latDistance / 2) +
                cos(Math.toRadians(from.latitude)) * cos(Math.toRadians(to.latitude)) *
                sin(lonDistance / 2) * sin(lonDistance / 2)

        val c = 2 * atan2(sqrt(a), sqrt(1 - a))

        return earthRadius * c
    }

    /**
     * 轉換 Google 路線為內部路線格式
     */
    private fun convertToRoute(googleRoute: GoogleRoute): Route {
        val totalDistance = googleRoute.legs.sumOf { it.distance?.value ?: 0 }
        val totalDuration = googleRoute.legs.sumOf { it.duration?.value ?: 0 }

        val legs = googleRoute.legs.map { googleLeg ->
            RouteLeg(
                distance = googleLeg.distance?.let { Distance(it.text, it.value) },
                duration = googleLeg.duration?.let { Distance(it.text, it.value) },
                duration_in_traffic = googleLeg.duration_in_traffic?.let { Distance(it.text, it.value) },
                end_address = googleLeg.end_address,
                end_location = googleLeg.end_location?.let { Location(it.lat, it.lng) },
                start_address = googleLeg.start_address,
                start_location = googleLeg.start_location?.let { Location(it.lat, it.lng) },
                steps = googleLeg.steps.map { googleStep ->
                    RouteStep(
                        distance = googleStep.distance?.let { Distance(it.text, it.value) },
                        duration = googleStep.duration?.let { Distance(it.text, it.value) },
                        end_location = googleStep.end_location?.let { Location(it.lat, it.lng) },
                        html_instructions = googleStep.html_instructions,
                        polyline = googleStep.polyline?.let { OverviewPolyline(it.points) },
                        start_location = googleStep.start_location?.let { Location(it.lat, it.lng) },
                        travel_mode = googleStep.travel_mode,
                        maneuver = googleStep.maneuver
                    )
                }
            )
        }

        return Route(
            summary = googleRoute.summary,
            legs = legs,
            waypoint_order = googleRoute.waypoint_order,
            overview_polyline = googleRoute.overview_polyline?.let { OverviewPolyline(it.points) },
            bounds = googleRoute.bounds?.let {
                Bounds(
                    northeast = it.northeast?.let { ne -> Location(ne.lat, ne.lng) },
                    southwest = it.southwest?.let { sw -> Location(sw.lat, sw.lng) }
                )
            },
            copyrights = googleRoute.copyrights,
            warnings = googleRoute.warnings,
            totalDistance = totalDistance,
            totalDuration = totalDuration
        )
    }

    /**
     * 檢查用戶是否偏離路線
     */
    fun isOffRoute(currentPosition: LatLng, route: Route, toleranceMeters: Double = 100.0): Boolean {
        return try {
            if (route.overview_polyline?.points.isNullOrEmpty()) {
                return false
            }

            val routePoints = PolyUtil.decode(route.overview_polyline!!.points)

            // 找到最接近當前位置的路線點
            val minDistance = routePoints.minOfOrNull { routePoint ->
                calculateDistance(currentPosition, routePoint) * 1000 // 轉換為公尺
            } ?: Double.MAX_VALUE

            minDistance > toleranceMeters

        } catch (e: Exception) {
            Log.e("RouteService", "檢查是否偏離路線異常", e)
            false
        }
    }

    /**
     * 取得路線上的下一個轉彎指示
     */
    fun getNextInstruction(currentPosition: LatLng, route: Route): RouteStep? {
        return try {
            // 簡化實作：返回第一個步驟
            route.legs.firstOrNull()?.steps?.firstOrNull()
        } catch (e: Exception) {
            Log.e("RouteService", "取得下一個指示異常", e)
            null
        }
    }
}