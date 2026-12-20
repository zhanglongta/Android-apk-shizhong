package com.example.data

import android.annotation.SuppressLint
import android.content.Context
import android.location.LocationManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.math.roundToInt

data class CityOption(
    val name: String,
    val admin: String,
    val lat: Double,
    val lon: Double,
)

/**
 * Lightweight Open-Meteo weather & geocoding client using HttpURLConnection + org.json.
 * Includes full Chinese provincial capitals, municipalities, SARs, and major cities.
 */
object WeatherClient {

    val PRESET_CITIES = listOf(
        // 直辖市
        CityOption("北京", "直辖市", 39.9042, 116.4074),
        CityOption("上海", "直辖市", 31.2304, 121.4737),
        CityOption("天津", "直辖市", 39.3434, 117.3616),
        CityOption("重庆", "直辖市", 29.4316, 106.9123),
        // 华北 / 东北
        CityOption("石家庄", "河北", 38.0428, 114.5149),
        CityOption("太原", "山西", 37.8706, 112.5489),
        CityOption("呼和浩特", "内蒙古", 40.8426, 111.7492),
        CityOption("沈阳", "辽宁", 41.8057, 123.4315),
        CityOption("大连", "辽宁", 38.9140, 121.6147),
        CityOption("长春", "吉林", 43.8171, 125.3235),
        CityOption("哈尔滨", "黑龙江", 45.8038, 126.5350),
        // 华东
        CityOption("南京", "江苏", 32.0603, 118.7969),
        CityOption("苏州", "江苏", 31.2989, 120.5853),
        CityOption("无锡", "江苏", 31.4912, 120.3119),
        CityOption("杭州", "浙江", 30.2741, 120.1551),
        CityOption("宁波", "浙江", 29.8683, 121.5440),
        CityOption("合肥", "安徽", 31.8206, 117.2272),
        CityOption("福州", "福建", 26.0745, 119.2965),
        CityOption("厦门", "福建", 24.4798, 118.0894),
        CityOption("南昌", "江西", 28.6829, 115.8582),
        CityOption("济南", "山东", 36.6512, 117.1201),
        CityOption("青岛", "山东", 36.0671, 120.3826),
        // 华中 / 华南
        CityOption("郑州", "河南", 34.7466, 113.6253),
        CityOption("武汉", "湖北", 30.5928, 114.3055),
        CityOption("长沙", "湖南", 28.2282, 112.9388),
        CityOption("广州", "广东", 23.1291, 113.2644),
        CityOption("深圳", "广东", 22.5431, 114.0579),
        CityOption("东莞", "广东", 23.0207, 113.7518),
        CityOption("佛山", "广东", 23.0215, 113.1214),
        CityOption("珠海", "广东", 22.2710, 113.5767),
        CityOption("南宁", "广西", 22.8170, 108.3665),
        CityOption("海口", "海南", 20.0440, 110.1999),
        CityOption("三亚", "海南", 18.2528, 109.5119),
        // 西南 / 西北
        CityOption("成都", "四川", 30.5728, 104.0668),
        CityOption("贵阳", "贵州", 26.6470, 106.6302),
        CityOption("昆明", "云南", 24.8801, 102.8329),
        CityOption("拉萨", "西藏", 29.6525, 91.1721),
        CityOption("西安", "陕西", 34.3416, 108.9398),
        CityOption("兰州", "甘肃", 36.0611, 103.8343),
        CityOption("西宁", "青海", 36.6171, 101.7782),
        CityOption("银川", "宁夏", 38.4872, 106.2309),
        CityOption("乌鲁木齐", "新疆", 43.8256, 87.6168),
        // 港澳台
        CityOption("香港", "特别行政区", 22.3193, 114.1694),
        CityOption("澳门", "特别行政区", 22.1987, 113.5439),
        CityOption("台北", "台湾", 25.0330, 121.5654),
    )

    suspend fun fetchWeather(cityName: String, lat: Double, lon: Double): Result<CachedWeather> =
        withContext(Dispatchers.IO) {
            var conn: HttpURLConnection? = null
            try {
                val urlStr =
                    "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon" +
                        "&current=temperature_2m,relative_humidity_2m,weather_code,wind_speed_10m" +
                        "&daily=temperature_2m_max,temperature_2m_min&timezone=auto&forecast_days=1"
                conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 6000
                    readTimeout = 6000
                }
                if (conn.responseCode !in 200..299) {
                    return@withContext Result.failure(IllegalStateException("天气服务响应异常"))
                }
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                val root = JSONObject(body)
                val current = root.getJSONObject("current")
                val daily = root.optJSONObject("daily")
                val tempC = current.optDouble("temperature_2m", 0.0).roundToInt()
                val humidity = current.optInt("relative_humidity_2m", 0)
                val wind = current.optDouble("wind_speed_10m", 0.0).roundToInt()
                val code = current.optInt("weather_code", 0)
                val minArr = daily?.optJSONArray("temperature_2m_min")
                val maxArr = daily?.optJSONArray("temperature_2m_max")
                val minC = minArr?.optDouble(0, tempC.toDouble())?.roundToInt() ?: tempC
                val maxC = maxArr?.optDouble(0, tempC.toDouble())?.roundToInt() ?: tempC

                Result.success(
                    CachedWeather(
                        cityName = cityName,
                        tempC = tempC,
                        tempMinC = minC,
                        tempMaxC = maxC,
                        humidity = humidity,
                        windKmh = wind,
                        weatherCode = code,
                        conditionText = wmoToChinese(code),
                        updatedAtMillis = System.currentTimeMillis(),
                    )
                )
            } catch (_: Exception) {
                Result.failure(IllegalStateException("无法获取天气，请检查网络"))
            } finally {
                conn?.disconnect()
            }
        }

    suspend fun searchCity(query: String): Result<List<CityOption>> =
        withContext(Dispatchers.IO) {
            val trimmed = query.trim()
            if (trimmed.isEmpty()) return@withContext Result.success(PRESET_CITIES)

            // Instant local filter first so offline or Chinese partial queries always match
            val localMatches = PRESET_CITIES.filter {
                it.name.contains(trimmed, ignoreCase = true) ||
                    it.admin.contains(trimmed, ignoreCase = true)
            }

            var conn: HttpURLConnection? = null
            try {
                val encoded = URLEncoder.encode(trimmed, "UTF-8")
                val urlStr =
                    "https://geocoding-api.open-meteo.com/v1/search?name=$encoded&count=15&language=zh&format=json"
                conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 5000
                    readTimeout = 5000
                }
                if (conn.responseCode !in 200..299) {
                    return@withContext Result.success(localMatches)
                }
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                val root = JSONObject(body)
                val arr = root.optJSONArray("results")
                    ?: return@withContext Result.success(localMatches)
                val list = mutableListOf<CityOption>()
                val seen = HashSet<String>()
                for (item in localMatches) {
                    if (seen.add("${item.name}-${item.admin}")) list.add(item)
                }
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val name = obj.optString("name", "")
                    if (name.isBlank()) continue
                    val admin = listOfNotNull(
                        obj.optString("admin1").takeIf { it.isNotBlank() },
                        obj.optString("country").takeIf { it.isNotBlank() },
                    ).joinToString(" · ")
                    if (seen.add("$name-$admin")) {
                        list.add(
                            CityOption(
                                name = name,
                                admin = admin,
                                lat = obj.optDouble("latitude"),
                                lon = obj.optDouble("longitude"),
                            )
                        )
                    }
                }
                Result.success(list)
            } catch (_: Exception) {
                Result.success(localMatches)
            } finally {
                conn?.disconnect()
            }
        }

    /** Uses last known coarse/network location when permission is already granted. */
    @SuppressLint("MissingPermission")
    fun getLastKnownLocation(context: Context): Pair<Double, Double>? {
        return try {
            val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
            val loc = lm.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
                ?: lm.getLastKnownLocation(LocationManager.PASSIVE_PROVIDER)
                ?: lm.getLastKnownLocation(LocationManager.GPS_PROVIDER)
            loc?.let { it.latitude to it.longitude }
        } catch (_: SecurityException) {
            null
        }
    }

    fun wmoToChinese(code: Int): String = when (code) {
        0 -> "晴"
        1 -> "大部晴"
        2 -> "多云"
        3 -> "阴"
        45, 48 -> "雾"
        51, 53, 55 -> "毛毛雨"
        56, 57 -> "冻雨"
        61 -> "小雨"
        63 -> "中雨"
        65 -> "大雨"
        66, 67 -> "冻雨"
        71 -> "小雪"
        73 -> "中雪"
        75 -> "大雪"
        77 -> "雪粒"
        80, 81, 82 -> "阵雨"
        85, 86 -> "阵雪"
        95, 96, 99 -> "雷阵雨"
        else -> "多云"
    }
}
