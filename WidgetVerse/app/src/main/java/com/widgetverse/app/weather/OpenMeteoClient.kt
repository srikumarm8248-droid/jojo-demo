package com.widgetverse.app.weather

import com.widgetverse.app.data.WeatherCacheEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale

object OpenMeteoClient {

    fun cacheKey(city: String, unit: String): String {
        val cleanCity = city.trim().ifEmpty { "Bengaluru" }.lowercase(Locale.ROOT)
        val cleanUnit = if (unit.equals("F", ignoreCase = true)) "F" else "C"
        return "$cleanCity|$cleanUnit"
    }

    suspend fun fetchWeather(cityInput: String, unitInput: String): WeatherCacheEntity? =
        withContext(Dispatchers.IO) {
            val city = cityInput.trim().ifEmpty { "Bengaluru" }
            val unit = if (unitInput.equals("F", ignoreCase = true)) "F" else "C"
            val encodedCity = URLEncoder.encode(city, "UTF-8")

            try {
                // 1. Geocode city name -> lat/lon
                val geoUrl = "https://geocoding-api.open-meteo.com/v1/search?name=$encodedCity&count=1&language=en&format=json"
                val geoJson = getJson(geoUrl) ?: return@withContext null
                val results = geoJson.optJSONArray("results") ?: return@withContext null
                if (results.length() == 0) return@withContext null
                val first = results.getJSONObject(0)
                val lat = first.getDouble("latitude")
                val lon = first.getDouble("longitude")
                val resolvedName = first.optString("name", city)

                // 2. Fetch current weather
                val tempUnitParam = if (unit == "F") "fahrenheit" else "celsius"
                val forecastUrl =
                    "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon" +
                        "&current=temperature_2m,weather_code&temperature_unit=$tempUnitParam"
                val weatherJson = getJson(forecastUrl) ?: return@withContext null
                val current = weatherJson.optJSONObject("current") ?: return@withContext null
                val temp = current.getDouble("temperature_2m")
                val code = current.optInt("weather_code", 0)

                WeatherCacheEntity(
                    cacheKey = cacheKey(city, unit),
                    city = resolvedName,
                    unit = unit,
                    temperature = temp,
                    weatherCode = code,
                    conditionText = wmoConditionText(code),
                    updatedAtMillis = System.currentTimeMillis()
                )
            } catch (_: Exception) {
                null
            }
        }

    private fun getJson(urlStr: String): JSONObject? {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            connectTimeout = 8000
            readTimeout = 8000
            requestMethod = "GET"
            setRequestProperty("User-Agent", "WidgetVerse/1.0")
        }
        return try {
            if (conn.responseCode in 200..299) {
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                JSONObject(body)
            } else {
                null
            }
        } finally {
            conn.disconnect()
        }
    }

    fun wmoConditionText(code: Int): String = when (code) {
        0 -> "Clear"
        1, 2 -> "Partly Cloudy"
        3 -> "Cloudy"
        45, 48 -> "Fog"
        51, 53, 55, 56, 57 -> "Drizzle"
        61, 63, 65, 66, 67, 80, 81, 82 -> "Rain"
        71, 73, 75, 77, 85, 86 -> "Snow"
        95, 96, 99 -> "Thunderstorm"
        else -> "Clear"
    }
}
