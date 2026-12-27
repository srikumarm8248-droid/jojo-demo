package com.widgetverse.app.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonPrimitive

object WidgetLimits {
    const val SUPPORTED_FORMAT_VERSION = 1
    const val MAX_FILE_BYTES = 2 * 1024 * 1024 // 2 MB
    const val MAX_WIDGETS_PER_FILE = 10
    const val MAX_NAME_LENGTH = 80
    const val MAX_DESCRIPTION_LENGTH = 240
    const val MAX_TEXT_LENGTH = 500
    const val MIN_GRID_SPAN = 1
    const val MAX_GRID_SPAN = 6
    const val MAX_FUSION_MODULES = 3
    const val MAX_FREEFORM_LAYERS = 50
    const val MAX_ASSETS = 10
    const val MAX_ASSET_DECODED_BYTES = 512 * 1024 // 512 KB
    const val MAX_SHORTCUT_PACKAGES = 4

    val ALLOWED_KINDS = setOf("fusion", "freeform")
    val ALLOWED_STYLE_PACKS = setOf("match_phone", "minimal", "glass", "neon", "amoled", "retro")
    val ALLOWED_FUSION_LAYOUTS = setOf("row", "column", "grid")
    val ALLOWED_MODULE_TYPES = setOf(
        "clock",
        "weather",
        "battery",
        "music",
        "calendar",
        "app_shortcuts",
        "greeting",
        "notes",
        "todo",
        "photos",
        "step_count"
    )
    val ALLOWED_WEATHER_UNITS = setOf("C", "F")
    val ALLOWED_LAYER_TYPES = setOf("text", "shape", "image", "icon", "progress_bar")
    val ALLOWED_SHAPE_TYPES = setOf("rect", "rounded_rect", "circle", "pill")
    val ALLOWED_TAP_ACTION_TYPES = setOf("none", "open_module_app", "open_app_package", "open_widgetverse")
    val ALLOWED_IMAGE_MIME_TYPES = setOf("image/png", "image/jpeg", "image/webp")
    val ALLOWED_FONT_WEIGHTS = setOf("normal", "medium", "bold")
    val ALLOWED_TEXT_ALIGNS = setOf("start", "center", "end")
    val ALLOWED_ICON_NAMES = setOf(
        "clock", "battery", "music", "weather", "calendar",
        "note", "check", "bolt", "heart", "star"
    )
}

/**
 * Top-level .wvjson file. Supports:
 * 1) Legacy single-widget format (`name`, `kind`, `size`, `style`, `fusion`/`freeform`)
 * 2) Multi-widget bundle format (`widgets: [...]` with shared `assets`)
 */
@Serializable
data class WidgetFileBundle(
    val formatVersion: Int,
    val bundleName: String? = null,
    val widgets: List<WidgetFileDocument>? = null,
    // Single-widget fields (kept for full backward compatibility)
    val id: String? = null,
    val name: String? = null,
    val description: String? = null,
    val kind: String? = null,
    val size: WidgetSize? = null,
    val style: WidgetStyle? = null,
    val fusion: FusionConfig? = null,
    val freeform: FreeformConfig? = null,
    val assets: Map<String, EmbeddedAsset> = emptyMap()
)

@Serializable
data class WidgetFileDocument(
    val formatVersion: Int = WidgetLimits.SUPPORTED_FORMAT_VERSION,
    val id: String? = null,
    val name: String,
    val description: String? = null,
    val kind: String,
    val size: WidgetSize,
    val style: WidgetStyle,
    val fusion: FusionConfig? = null,
    val freeform: FreeformConfig? = null,
    val assets: Map<String, EmbeddedAsset> = emptyMap()
)

@Serializable
data class WidgetSize(
    val columns: Int = 4,
    val rows: Int = 2
)

@Serializable
data class WidgetStyle(
    val pack: String = "minimal",
    val useWallpaperColors: Boolean = false,
    val backgroundColor: String = "#FF111827",
    val surfaceColor: String = "#FF1F2937",
    val accentColor: String = "#FF38BDF8",
    val textColor: String = "#FFF8FAFC",
    val secondaryTextColor: String = "#FFCBD5E1",
    val cornerRadiusDp: Int = 24,
    val borderWidthDp: Int = 1,
    val borderColor: String = "#33FFFFFF"
)

@Serializable
data class FusionConfig(
    val layout: String = "row",
    val modules: List<FusionModule> = emptyList()
)

@Serializable
data class FusionModule(
    val id: String,
    val type: String,
    val weight: Float = 1.0f,
    val tapAction: TapAction? = null,
    val config: Map<String, JsonPrimitive> = emptyMap()
)

@Serializable
data class FreeformConfig(
    val canvasWidth: Int = 400,
    val canvasHeight: Int = 200,
    val layers: List<FreeformLayer> = emptyList()
)

@Serializable
data class FreeformLayer(
    val id: String,
    val type: String,
    val x: Float = 0f,
    val y: Float = 0f,
    val width: Float = 0.5f,
    val height: Float = 0.25f,
    val rotation: Float = 0f,
    val opacity: Float = 1f,
    val zIndex: Int = 0,
    val groupId: String? = null,
    val locked: Boolean = false,
    val hidden: Boolean = false,
    val tapAction: TapAction? = null,
    // Text fields
    val text: String? = null,
    val fontSizeSp: Float? = null,
    val fontWeight: String? = null,
    val textAlign: String? = null,
    val color: String? = null,
    // Shape fields
    val shapeType: String? = null,
    val fillColor: String? = null,
    val strokeColor: String? = null,
    val strokeWidthDp: Int? = null,
    val cornerRadiusDp: Int? = null,
    // Image fields
    val assetId: String? = null,
    val scaleType: String? = null,
    // Icon fields
    val iconName: String? = null,
    // Progress bar fields
    val progress: Float? = null,
    val trackColor: String? = null,
    val indicatorColor: String? = null
)

@Serializable
data class TapAction(
    val type: String = "none",
    val packageName: String? = null
)

@Serializable
data class EmbeddedAsset(
    val mimeType: String,
    val dataBase64: String
)
