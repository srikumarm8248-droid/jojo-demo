package com.widgetverse.app.weather

import android.content.Context
import androidx.glance.appwidget.updateAll
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.widgetverse.app.data.WidgetDatabase
import com.widgetverse.app.file.WidgetFileValidator
import com.widgetverse.app.model.WidgetFileDocument
import com.widgetverse.app.widget.WidgetVerseGlanceWidget
import java.util.concurrent.TimeUnit

class WeatherSyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val dao = WidgetDatabase.getInstance(applicationContext).widgetDao()
        val designs = dao.getAllDesignsOnce()
        val targets = mutableSetOf<Pair<String, String>>()

        designs.forEach { entity ->
            val doc = try {
                WidgetFileValidator.json.decodeFromString<WidgetFileDocument>(entity.documentJson)
            } catch (_: Exception) {
                null
            }
            doc?.fusion?.modules?.forEach { mod ->
                if (mod.type == "weather") {
                    val city = mod.config["city"]?.content?.ifBlank { "Bengaluru" } ?: "Bengaluru"
                    val unit = mod.config["unit"]?.content?.ifBlank { "C" } ?: "C"
                    targets.add(city to unit)
                }
            }
        }

        if (targets.isEmpty()) return Result.success()

        var anyUpdated = false
        for ((city, unit) in targets) {
            val fetched = OpenMeteoClient.fetchWeather(city, unit)
            if (fetched != null) {
                dao.upsertWeather(fetched)
                anyUpdated = true
            }
        }

        if (anyUpdated) {
            try {
                WidgetVerseGlanceWidget().updateAll(applicationContext)
            } catch (_: Exception) {
            }
        }

        return Result.success()
    }

    companion object {
        private const val PERIODIC_NAME = "widgetverse_weather_sync"

        fun schedulePeriodic(context: Context) {
            val request = PeriodicWorkRequestBuilder<WeatherSyncWorker>(30, TimeUnit.MINUTES).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                PERIODIC_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        }

        fun syncNow(context: Context) {
            val request = OneTimeWorkRequestBuilder<WeatherSyncWorker>().build()
            WorkManager.getInstance(context).enqueue(request)
        }
    }
}
