package com.widgetverse.app.widget

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.os.BatteryManager
import android.widget.RemoteViews
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.action.actionStartActivity as actionStartIntentActivity
import androidx.glance.appwidget.AndroidRemoteViews
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.widgetverse.app.MainActivity
import com.widgetverse.app.R
import com.widgetverse.app.data.WeatherCacheEntity
import com.widgetverse.app.data.WidgetDatabase
import com.widgetverse.app.file.WidgetFileValidator
import com.widgetverse.app.model.FusionModule
import com.widgetverse.app.model.WidgetFileDocument
import com.widgetverse.app.weather.OpenMeteoClient
import kotlinx.serialization.json.booleanOrNull
import java.text.SimpleDateFormat
import java.util.Base64
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

class WidgetVerseGlanceReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = WidgetVerseGlanceWidget()
}

class WidgetVerseGlanceWidget : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val db = WidgetDatabase.getInstance(context).widgetDao()
        val appWidgetId = GlanceAppWidgetManager(context).getAppWidgetId(id)
        val assignedId = db.getDesignIdForAppWidget(appWidgetId)
        val entity = assignedId?.let { db.getDesignById(it) } ?: db.getLatestDesign()

        val doc = entity?.let {
            try {
                WidgetFileValidator.json.decodeFromString<WidgetFileDocument>(it.documentJson)
            } catch (_: Exception) {
                null
            }
        }

        val batteryInfo = readBatteryInfo(context)

        // Load or fetch weather for any weather module
        val weatherMap = mutableMapOf<String, WeatherCacheEntity>()
        doc?.fusion?.modules?.filter { it.type == "weather" }?.forEach { mod ->
            val city = mod.config["city"]?.content?.ifBlank { "Bengaluru" } ?: "Bengaluru"
            val unit = mod.config["unit"]?.content?.ifBlank { "C" } ?: "C"
            val key = OpenMeteoClient.cacheKey(city, unit)
            val cached = db.getWeather(key)
            if (cached != null) {
                weatherMap[key] = cached
            } else {
                val fresh = OpenMeteoClient.fetchWeather(city, unit)
                if (fresh != null) {
                    db.upsertWeather(fresh)
                    weatherMap[key] = fresh
                }
            }
        }

        provideContent {
            if (doc == null) {
                EmptyWidgetContent()
            } else if (doc.kind == "freeform") {
                val bitmap = renderFreeformBitmap(doc)
                Box(
                    modifier = GlanceModifier
                        .fillMaxSize()
                        .clickable(actionStartActivity<MainActivity>()),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        provider = ImageProvider(bitmap),
                        contentDescription = doc.name,
                        modifier = GlanceModifier.fillMaxSize()
                    )
                }
            } else {
                FusionWidgetContent(context, doc, batteryInfo, weatherMap)
            }
        }
    }

    @Composable
    private fun EmptyWidgetContent() {
        Box(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(Color(0xFF111827))
                .cornerRadius(24.dp)
                .padding(16.dp)
                .clickable(actionStartActivity<MainActivity>()),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "WidgetVerse",
                    style = TextStyle(
                        color = ColorProvider(Color.White),
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                )
                Spacer(modifier = GlanceModifier.height(4.dp))
                Text(
                    text = "Tap to pick or import a .wvjson widget",
                    style = TextStyle(
                        color = ColorProvider(Color(0xFFCBD5E1)),
                        fontSize = 12.sp
                    )
                )
            }
        }
    }

    @Composable
    private fun FusionWidgetContent(
        context: Context,
        doc: WidgetFileDocument,
        battery: BatteryInfo,
        weatherMap: Map<String, WeatherCacheEntity>
    ) {
        val bg = parseColorSafe(doc.style.backgroundColor, Color(0xFF111827))
        val surface = parseColorSafe(doc.style.surfaceColor, Color(0xFF1F2937))
        val accent = parseColorSafe(doc.style.accentColor, Color(0xFF38BDF8))
        val textPrimary = parseColorSafe(doc.style.textColor, Color.White)
        val textSecondary = parseColorSafe(doc.style.secondaryTextColor, Color(0xFFCBD5E1))
        val modules = doc.fusion?.modules.orEmpty()
        val isColumn = doc.fusion?.layout == "column"

        Box(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(bg)
                .cornerRadius(doc.style.cornerRadiusDp.dp)
                .padding(12.dp)
                .clickable(actionStartActivity<MainActivity>())
        ) {
            if (isColumn) {
                Column(modifier = GlanceModifier.fillMaxSize()) {
                    modules.forEachIndexed { index, mod ->
                        Box(
                            modifier = GlanceModifier
                                .defaultWeight()
                                .fillMaxWidth()
                                .background(surface)
                                .cornerRadius(16.dp)
                                .padding(10.dp)
                        ) {
                            FusionModuleView(context, doc, mod, battery, weatherMap, accent, textPrimary, textSecondary)
                        }
                        if (index < modules.lastIndex) {
                            Spacer(modifier = GlanceModifier.height(8.dp))
                        }
                    }
                }
            } else {
                Row(modifier = GlanceModifier.fillMaxSize()) {
                    modules.forEachIndexed { index, mod ->
                        Box(
                            modifier = GlanceModifier
                                .defaultWeight()
                                .fillMaxSize()
                                .background(surface)
                                .cornerRadius(16.dp)
                                .padding(10.dp)
                        ) {
                            FusionModuleView(context, doc, mod, battery, weatherMap, accent, textPrimary, textSecondary)
                        }
                        if (index < modules.lastIndex) {
                            Spacer(modifier = GlanceModifier.width(8.dp))
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun FusionModuleView(
        context: Context,
        doc: WidgetFileDocument,
        module: FusionModule,
        battery: BatteryInfo,
        weatherMap: Map<String, WeatherCacheEntity>,
        accent: Color,
        textPrimary: Color,
        textSecondary: Color
    ) {
        when (module.type) {
            "clock" -> {
                val use24 = module.config["use24Hour"]?.booleanOrNull ?: false
                val showDate = module.config["showDate"]?.booleanOrNull ?: true
                val quote = module.config["quote"]?.content.orEmpty()
                val dateStr = SimpleDateFormat("EEE, MMM d", Locale.getDefault()).format(Date())

                val clockRv = RemoteViews(context.packageName, R.layout.widget_text_clock).apply {
                    setTextColor(R.id.widget_text_clock, textPrimary.toArgb())
                    if (use24) {
                        setCharSequence(R.id.widget_text_clock, "setFormat12Hour", "HH:mm")
                        setCharSequence(R.id.widget_text_clock, "setFormat24Hour", "HH:mm")
                    } else {
                        setCharSequence(R.id.widget_text_clock, "setFormat12Hour", "h:mm a")
                        setCharSequence(R.id.widget_text_clock, "setFormat24Hour", "h:mm a")
                    }
                }

                Column(
                    modifier = GlanceModifier.fillMaxSize(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AndroidRemoteViews(clockRv)
                    if (showDate) {
                        Text(
                            text = dateStr,
                            style = TextStyle(color = ColorProvider(accent), fontSize = 12.sp)
                        )
                    }
                    if (quote.isNotBlank()) {
                        Spacer(modifier = GlanceModifier.height(4.dp))
                        Text(
                            text = quote,
                            maxLines = 2,
                            style = TextStyle(color = ColorProvider(textSecondary), fontSize = 11.sp)
                        )
                    }
                }
            }

            "weather" -> {
                val city = module.config["city"]?.content?.ifBlank { "Bengaluru" } ?: "Bengaluru"
                val unit = module.config["unit"]?.content?.ifBlank { "C" } ?: "C"
                val cached = weatherMap[OpenMeteoClient.cacheKey(city, unit)]

                Column(
                    modifier = GlanceModifier.fillMaxSize(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = (cached?.city ?: city).uppercase(Locale.getDefault()),
                        maxLines = 1,
                        style = TextStyle(
                            color = ColorProvider(accent),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                    )
                    Text(
                        text = if (cached != null) "${cached.temperature.roundToInt()}°${cached.unit}" else "--°$unit",
                        style = TextStyle(
                            color = ColorProvider(textPrimary),
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold
                        )
                    )
                    Text(
                        text = cached?.conditionText ?: "Offline — tap to sync",
                        maxLines = 1,
                        style = TextStyle(color = ColorProvider(textSecondary), fontSize = 11.sp)
                    )
                }
            }

            "battery" -> {
                Column(
                    modifier = GlanceModifier.fillMaxSize(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "BATTERY",
                        style = TextStyle(
                            color = ColorProvider(accent),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                    )
                    Text(
                        text = "${battery.level}%",
                        style = TextStyle(
                            color = ColorProvider(textPrimary),
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Bold
                        )
                    )
                    Text(
                        text = if (battery.isCharging) "Charging" else "On battery",
                        style = TextStyle(color = ColorProvider(textSecondary), fontSize = 11.sp)
                    )
                }
            }

            "app_shortcuts" -> {
                val pkgs = module.config["packages"]?.content.orEmpty()
                    .split(',')
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                    .take(4)

                Column(
                    modifier = GlanceModifier.fillMaxSize(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "SHORTCUTS",
                        style = TextStyle(color = ColorProvider(accent), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    )
                    Spacer(modifier = GlanceModifier.height(4.dp))
                    if (pkgs.isEmpty()) {
                        Text(
                            text = "No apps configured",
                            style = TextStyle(color = ColorProvider(textSecondary), fontSize = 11.sp)
                        )
                    } else {
                        pkgs.forEach { pkg ->
                            val pm = context.packageManager
                            val label = try {
                                val appInfo = pm.getApplicationInfo(pkg, 0)
                                pm.getApplicationLabel(appInfo).toString()
                            } catch (_: Exception) {
                                pkg.substringAfterLast('.').replaceFirstChar { it.uppercase() }
                            }
                            val launchIntent = pm.getLaunchIntentForPackage(pkg)
                            val rowModifier = if (launchIntent != null) {
                                GlanceModifier.fillMaxWidth().padding(vertical = 2.dp)
                                    .clickable(actionStartIntentActivity(launchIntent))
                            } else {
                                GlanceModifier.fillMaxWidth().padding(vertical = 2.dp)
                            }
                            Box(modifier = rowModifier) {
                                Text(
                                    text = "▸ $label",
                                    maxLines = 1,
                                    style = TextStyle(color = ColorProvider(textPrimary), fontSize = 11.sp)
                                )
                            }
                        }
                    }
                }
            }

            "greeting" -> {
                val name = module.config["name"]?.content.orEmpty()
                val customMsg = module.config["message"]?.content.orEmpty()
                val assetId = module.config["assetId"]?.content.orEmpty()
                val photoBitmap = decodeAssetBitmap(doc, assetId)
                val greetingText = buildTimeGreeting(name)

                Row(
                    modifier = GlanceModifier.fillMaxSize(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (photoBitmap != null) {
                        Image(
                            provider = ImageProvider(photoBitmap),
                            contentDescription = "Greeting photo",
                            contentScale = ContentScale.Crop,
                            modifier = GlanceModifier.size(44.dp).cornerRadius(22.dp)
                        )
                        Spacer(modifier = GlanceModifier.width(8.dp))
                    }
                    Column(modifier = GlanceModifier.defaultWeight()) {
                        Text(
                            text = greetingText,
                            maxLines = 2,
                            style = TextStyle(
                                color = ColorProvider(textPrimary),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                        )
                        if (customMsg.isNotBlank()) {
                            Text(
                                text = customMsg,
                                maxLines = 2,
                                style = TextStyle(color = ColorProvider(textSecondary), fontSize = 11.sp)
                            )
                        }
                    }
                }
            }

            "photos" -> {
                val assetId = module.config["assetId"]?.content.orEmpty()
                val caption = module.config["caption"]?.content.orEmpty()
                val photoBitmap = decodeAssetBitmap(doc, assetId)
                Column(modifier = GlanceModifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                    if (photoBitmap != null) {
                        Image(
                            provider = ImageProvider(photoBitmap),
                            contentDescription = caption.ifBlank { "Photo" },
                            contentScale = ContentScale.Crop,
                            modifier = GlanceModifier.defaultWeight().fillMaxWidth().cornerRadius(12.dp)
                        )
                    } else {
                        Text(
                            text = "No photo embedded",
                            style = TextStyle(color = ColorProvider(textSecondary), fontSize = 11.sp)
                        )
                    }
                    if (caption.isNotBlank()) {
                        Spacer(modifier = GlanceModifier.height(4.dp))
                        Text(
                            text = caption,
                            maxLines = 1,
                            style = TextStyle(color = ColorProvider(textPrimary), fontSize = 11.sp)
                        )
                    }
                }
            }

            "todo" -> {
                val title = module.config["title"]?.content?.ifBlank { "To-Do" } ?: "To-Do"
                val items = module.config["items"]?.content.orEmpty()
                    .lines()
                    .filter { it.isNotBlank() }
                    .take(3)
                Column(modifier = GlanceModifier.fillMaxSize()) {
                    Text(
                        text = title,
                        style = TextStyle(
                            color = ColorProvider(accent),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    )
                    Spacer(modifier = GlanceModifier.height(4.dp))
                    items.forEach { item ->
                        Text(
                            text = "• $item",
                            maxLines = 1,
                            style = TextStyle(color = ColorProvider(textPrimary), fontSize = 11.sp)
                        )
                    }
                }
            }

            "notes" -> {
                val title = module.config["title"]?.content?.ifBlank { "Note" } ?: "Note"
                val body = module.config["body"]?.content.orEmpty()
                Column(modifier = GlanceModifier.fillMaxSize()) {
                    Text(
                        text = title,
                        style = TextStyle(color = ColorProvider(accent), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    )
                    Text(
                        text = body,
                        maxLines = 3,
                        style = TextStyle(color = ColorProvider(textPrimary), fontSize = 11.sp)
                    )
                }
            }

            "music" -> {
                Column(modifier = GlanceModifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                    Text("MUSIC", style = TextStyle(color = ColorProvider(accent), fontSize = 10.sp, fontWeight = FontWeight.Bold))
                    Text("Tap to open player", style = TextStyle(color = ColorProvider(textPrimary), fontSize = 12.sp))
                }
            }

            "calendar" -> {
                val today = SimpleDateFormat("EEEE, MMM d", Locale.getDefault()).format(Date())
                Column(modifier = GlanceModifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                    Text("CALENDAR", style = TextStyle(color = ColorProvider(accent), fontSize = 10.sp, fontWeight = FontWeight.Bold))
                    Text(today, style = TextStyle(color = ColorProvider(textPrimary), fontSize = 12.sp, fontWeight = FontWeight.Bold))
                }
            }

            "step_count" -> {
                val goal = module.config["dailyGoal"]?.content ?: "8000"
                Column(modifier = GlanceModifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                    Text("STEPS", style = TextStyle(color = ColorProvider(accent), fontSize = 10.sp, fontWeight = FontWeight.Bold))
                    Text("Goal: $goal", style = TextStyle(color = ColorProvider(textPrimary), fontSize = 12.sp, fontWeight = FontWeight.Bold))
                }
            }
        }
    }

    private fun buildTimeGreeting(name: String): String {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val base = when (hour) {
            in 5..11 -> "Good morning"
            in 12..16 -> "Good afternoon"
            in 17..20 -> "Good evening"
            else -> "Good night"
        }
        return if (name.isBlank()) base else "$base, $name"
    }

    private fun decodeAssetBitmap(doc: WidgetFileDocument, assetId: String): Bitmap? {
        if (assetId.isBlank()) return null
        val asset = doc.assets[assetId] ?: return null
        return try {
            val bytes = Base64.getDecoder().decode(asset.dataBase64.trim())
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        } catch (_: Exception) {
            null
        }
    }

    private fun renderFreeformBitmap(doc: WidgetFileDocument): Bitmap {
        val width = 800
        val height = ((800f * doc.size.rows) / doc.size.columns.coerceAtLeast(1)).toInt().coerceIn(240, 900)
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = parseAndroidColorSafe(doc.style.backgroundColor, android.graphics.Color.parseColor("#111827"))
        }
        val radius = doc.style.cornerRadiusDp * 2.5f
        canvas.drawRoundRect(RectF(0f, 0f, width.toFloat(), height.toFloat()), radius, radius, bgPaint)

        val layers = doc.freeform?.layers.orEmpty().filter { !it.hidden }.sortedBy { it.zIndex }
        for (layer in layers) {
            val left = layer.x * width
            val top = layer.y * height
            val right = (layer.x + layer.width) * width
            val bottom = (layer.y + layer.height) * height
            val rect = RectF(left, top, right, bottom)
            val alpha = (layer.opacity * 255).toInt().coerceIn(0, 255)

            when (layer.type) {
                "shape" -> {
                    val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = parseAndroidColorSafe(layer.fillColor ?: doc.style.surfaceColor, android.graphics.Color.DKGRAY)
                        this.alpha = alpha
                    }
                    val r = (layer.cornerRadiusDp ?: 16) * 2.2f
                    when (layer.shapeType) {
                        "circle" -> canvas.drawOval(rect, fill)
                        "pill" -> canvas.drawRoundRect(rect, rect.height() / 2f, rect.height() / 2f, fill)
                        "rect" -> canvas.drawRect(rect, fill)
                        else -> canvas.drawRoundRect(rect, r, r, fill)
                    }
                }

                "text" -> {
                    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = parseAndroidColorSafe(layer.color ?: doc.style.textColor, android.graphics.Color.WHITE)
                        this.alpha = alpha
                        textSize = (layer.fontSizeSp ?: 18f) * 2.2f
                        isFakeBoldText = layer.fontWeight == "bold"
                    }
                    canvas.drawText(layer.text.orEmpty(), left, top + paint.textSize, paint)
                }

                "progress_bar" -> {
                    val track = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = parseAndroidColorSafe(layer.trackColor ?: "#33FFFFFF", android.graphics.Color.GRAY)
                        this.alpha = alpha
                    }
                    val ind = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = parseAndroidColorSafe(layer.indicatorColor ?: doc.style.accentColor, android.graphics.Color.CYAN)
                        this.alpha = alpha
                    }
                    val r = rect.height() / 2f
                    canvas.drawRoundRect(rect, r, r, track)
                    val p = (layer.progress ?: 0.5f).coerceIn(0f, 1f)
                    canvas.drawRoundRect(RectF(left, top, left + rect.width() * p, bottom), r, r, ind)
                }

                "image" -> {
                    val asset = layer.assetId?.let { doc.assets[it] }
                    if (asset != null) {
                        try {
                            val bytes = Base64.getDecoder().decode(asset.dataBase64.trim())
                            val imgBmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                            if (imgBmp != null) {
                                val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.alpha = alpha }
                                canvas.drawBitmap(imgBmp, null, rect, paint)
                            }
                        } catch (_: Exception) {
                        }
                    }
                }
            }
        }
        return bitmap
    }

    private fun parseColorSafe(hex: String, fallback: Color): Color {
        return try {
            Color(android.graphics.Color.parseColor(hex))
        } catch (_: Exception) {
            fallback
        }
    }

    private fun parseAndroidColorSafe(hex: String, fallback: Int): Int {
        return try {
            android.graphics.Color.parseColor(hex)
        } catch (_: Exception) {
            fallback
        }
    }

    private data class BatteryInfo(val level: Int, val isCharging: Boolean)

    private fun readBatteryInfo(context: Context): BatteryInfo {
        val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val status = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val pct = if (level >= 0 && scale > 0) (level * 100) / scale else 85
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL
        return BatteryInfo(pct, charging)
    }
}
