package com.widgetverse.app.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.widgetverse.app.model.FreeformLayer
import com.widgetverse.app.model.FusionModule
import com.widgetverse.app.model.WidgetFileDocument
import kotlinx.serialization.json.booleanOrNull
import java.text.SimpleDateFormat
import java.util.Base64
import java.util.Date
import java.util.Locale

@Composable
fun WidgetPreviewCard(
    document: WidgetFileDocument,
    modifier: Modifier = Modifier
) {
    val bgColor = parseComposeColor(document.style.backgroundColor, Color(0xFF111827))
    val surfaceColor = parseComposeColor(document.style.surfaceColor, Color(0xFF1F2937))
    val accentColor = parseComposeColor(document.style.accentColor, Color(0xFF38BDF8))
    val textColor = parseComposeColor(document.style.textColor, Color.White)
    val secondaryText = parseComposeColor(document.style.secondaryTextColor, Color(0xFFCBD5E1))
    val borderColor = parseComposeColor(document.style.borderColor, Color.Transparent)
    val cornerRadius = document.style.cornerRadiusDp.dp
    val ratio = (document.size.columns.toFloat() / document.size.rows.coerceAtLeast(1).toFloat())
        .coerceIn(0.8f, 2.5f)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(ratio)
            .clip(RoundedCornerShape(cornerRadius))
            .background(bgColor)
            .then(
                if (document.style.borderWidthDp > 0) {
                    Modifier.border(
                        width = document.style.borderWidthDp.dp,
                        color = borderColor,
                        shape = RoundedCornerShape(cornerRadius)
                    )
                } else {
                    Modifier
                }
            )
            .padding(12.dp)
    ) {
        if (document.kind == "fusion") {
            val modules = document.fusion?.modules.orEmpty()
            val isColumn = document.fusion?.layout == "column"
            if (isColumn) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    modules.forEach { module ->
                        Box(
                            modifier = Modifier
                                .weight(module.weight.coerceAtLeast(0.25f))
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(surfaceColor)
                                .padding(10.dp)
                        ) {
                            FusionModulePreview(module, accentColor, textColor, secondaryText)
                        }
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    modules.forEach { module ->
                        Box(
                            modifier = Modifier
                                .weight(module.weight.coerceAtLeast(0.25f))
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(16.dp))
                                .background(surfaceColor)
                                .padding(10.dp)
                        ) {
                            FusionModulePreview(module, accentColor, textColor, secondaryText)
                        }
                    }
                }
            }
        } else {
            FreeformPreviewCanvas(document = document, surfaceColor = surfaceColor, accentColor = accentColor, textColor = textColor)
        }
    }
}

@Composable
private fun FusionModulePreview(
    module: FusionModule,
    accent: Color,
    textPrimary: Color,
    textSecondary: Color
) {
    when (module.type) {
        "clock" -> {
            val use24 = module.config["use24Hour"]?.booleanOrNull ?: false
            val showDate = module.config["showDate"]?.booleanOrNull ?: true
            val quote = module.config["quote"]?.content.orEmpty()
            val now = remember { Date() }
            val timeStr = remember(use24) {
                SimpleDateFormat(if (use24) "HH:mm" else "h:mm a", Locale.getDefault()).format(now)
            }
            val dateStr = remember {
                SimpleDateFormat("EEE, MMM d", Locale.getDefault()).format(now)
            }
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = timeStr,
                    color = textPrimary,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
                if (showDate) {
                    Text(text = dateStr, color = accent, fontSize = 12.sp, maxLines = 1)
                }
                if (quote.isNotBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = quote,
                        color = textSecondary,
                        fontSize = 11.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        "battery" -> {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.Center
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.BatteryChargingFull,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.size(4.dp))
                    Text("BATTERY", color = accent, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
                Text("88%", color = textPrimary, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                Text("Charging", color = textSecondary, fontSize = 11.sp)
            }
        }

        "todo" -> {
            val title = module.config["title"]?.content?.ifBlank { "To-Do" } ?: "To-Do"
            val items = module.config["items"]?.content.orEmpty()
                .lines()
                .filter { it.isNotBlank() }
                .take(3)
            Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
                Text(title, color = accent, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                Spacer(modifier = Modifier.height(4.dp))
                items.forEach { item ->
                    Text(
                        text = "• $item",
                        color = textPrimary,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        "notes" -> {
            val title = module.config["title"]?.content?.ifBlank { "Note" } ?: "Note"
            val body = module.config["body"]?.content.orEmpty()
            Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
                Text(title, color = accent, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                Text(body, color = textPrimary, fontSize = 11.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
            }
        }

        else -> {
            val icon = when (module.type) {
                "weather" -> Icons.Default.WbSunny
                "music" -> Icons.Default.MusicNote
                "calendar" -> Icons.Default.Schedule
                "step_count" -> Icons.Default.CheckCircle
                else -> Icons.Default.Star
            }
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.Start
            ) {
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = module.type.replace('_', ' ').replaceFirstChar { it.uppercase() },
                    color = textPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun FreeformPreviewCanvas(
    document: WidgetFileDocument,
    surfaceColor: Color,
    accentColor: Color,
    textColor: Color
) {
    val layers = document.freeform?.layers.orEmpty().filter { !it.hidden }.sortedBy { it.zIndex }
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val totalW = maxWidth
        val totalH = maxHeight
        layers.forEach { layer ->
            FreeformLayerPreview(
                layer = layer,
                document = document,
                modifier = Modifier
                    .offset(x = totalW * layer.x, y = totalH * layer.y)
                    .size(width = totalW * layer.width, height = totalH * layer.height)
                    .rotate(layer.rotation)
                    .alpha(layer.opacity),
                surfaceColor = surfaceColor,
                accentColor = accentColor,
                textColor = textColor
            )
        }
    }
}

@Composable
private fun FreeformLayerPreview(
    layer: FreeformLayer,
    document: WidgetFileDocument,
    modifier: Modifier,
    surfaceColor: Color,
    accentColor: Color,
    textColor: Color
) {
    when (layer.type) {
        "shape" -> {
            val fill = parseComposeColor(layer.fillColor ?: "", surfaceColor)
            val shape = when (layer.shapeType) {
                "circle" -> CircleShape
                "pill" -> RoundedCornerShape(50)
                "rect" -> RoundedCornerShape(0.dp)
                else -> RoundedCornerShape((layer.cornerRadiusDp ?: 16).dp)
            }
            Box(modifier = modifier.clip(shape).background(fill))
        }

        "text" -> {
            val c = parseComposeColor(layer.color ?: "", textColor)
            Box(modifier = modifier, contentAlignment = Alignment.CenterStart) {
                Text(
                    text = layer.text.orEmpty(),
                    color = c,
                    fontSize = (layer.fontSizeSp ?: 16f).sp,
                    fontWeight = if (layer.fontWeight == "bold") FontWeight.Bold else FontWeight.Normal,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        "progress_bar" -> {
            val track = parseComposeColor(layer.trackColor ?: "", Color.White.copy(alpha = 0.2f))
            val ind = parseComposeColor(layer.indicatorColor ?: "", accentColor)
            val p = (layer.progress ?: 0.5f).coerceIn(0f, 1f)
            Canvas(modifier = modifier) {
                val r = size.height / 2f
                drawRoundRect(color = track, cornerRadius = CornerRadius(r, r))
                drawRoundRect(
                    color = ind,
                    size = Size(size.width * p, size.height),
                    cornerRadius = CornerRadius(r, r)
                )
            }
        }

        "image" -> {
            val asset = layer.assetId?.let { document.assets[it] }
            val imageBitmap = remember(layer.assetId, asset?.dataBase64) {
                asset?.let {
                    try {
                        val bytes = Base64.getDecoder().decode(it.dataBase64.trim())
                        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
                    } catch (_: Exception) {
                        null
                    }
                }
            }
            if (imageBitmap != null) {
                Image(
                    bitmap = imageBitmap,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = modifier.clip(RoundedCornerShape((layer.cornerRadiusDp ?: 12).dp))
                )
            }
        }

        "icon" -> {
            Icon(
                imageVector = Icons.Default.Star,
                contentDescription = layer.iconName,
                tint = parseComposeColor(layer.color ?: "", accentColor),
                modifier = modifier
            )
        }
    }
}

private fun parseComposeColor(hex: String, fallback: Color): Color {
    if (hex.isBlank()) return fallback
    return try {
        Color(android.graphics.Color.parseColor(hex))
    } catch (_: Exception) {
        fallback
    }
}
