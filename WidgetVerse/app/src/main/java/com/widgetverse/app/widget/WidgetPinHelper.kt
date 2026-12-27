package com.widgetverse.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import androidx.glance.appwidget.updateAll

object WidgetPinHelper {

    suspend fun requestPinToHomeScreen(context: Context): Boolean {
        // Refresh any existing WidgetVerse widgets first
        try {
            WidgetVerseGlanceWidget().updateAll(context)
        } catch (_: Exception) {
        }

        val appWidgetManager = AppWidgetManager.getInstance(context)
        if (!appWidgetManager.isRequestPinAppWidgetSupported) {
            return false
        }

        val provider = ComponentName(context, WidgetVerseGlanceReceiver::class.java)
        val callbackIntent = Intent(context, WidgetVerseGlanceReceiver::class.java).apply {
            action = AppWidgetManager.ACTION_APPWIDGET_UPDATE
        }
        val successCallback = PendingIntent.getBroadcast(
            context,
            0,
            callbackIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return appWidgetManager.requestPinAppWidget(provider, null, successCallback)
    }
}
