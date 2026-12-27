package com.widgetverse.app.file

import com.widgetverse.app.model.EmbeddedAsset
import com.widgetverse.app.model.TapAction
import com.widgetverse.app.model.WidgetFileDocument
import com.widgetverse.app.model.WidgetLimits
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import java.util.Base64

sealed class ValidationResult {
    data class Valid(val document: WidgetFileDocument) : ValidationResult()
    data class Invalid(val userMessage: String) : ValidationResult()
}

object WidgetFileValidator {

    val json = Json {
        ignoreUnknownKeys = false
        isLenient = false
        encodeDefaults = true
    }

    private val hexColorRegex = Regex("^#([0-9A-Fa-f]{6}|[0-9A-Fa-f]{8})$")
    private val packageNameRegex = Regex("^[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z][a-zA-Z0-9_]*)+$")
    private val unsafeSchemeRegex = Regex("(?i)(javascript:|file:|content:|intent:|data:text/html|<script)")

    fun validateBytes(bytes: ByteArray): ValidationResult {
        if (bytes.isEmpty()) {
            return ValidationResult.Invalid("This widget file is empty.")
        }
        if (bytes.size > WidgetLimits.MAX_FILE_BYTES) {
            return ValidationResult.Invalid("This file is too large (max 2 MB).")
        }
        val text = try {
            bytes.toString(Charsets.UTF_8)
        } catch (e: Exception) {
            return ValidationResult.Invalid("This file is not readable UTF-8 text.")
        }
        return validateJsonString(text)
    }

    fun validateJsonString(rawJson: String): ValidationResult {
        val trimmed = rawJson.trim()
        if (trimmed.isEmpty()) {
            return ValidationResult.Invalid("This widget file is empty.")
        }
        if (trimmed.toByteArray(Charsets.UTF_8).size > WidgetLimits.MAX_FILE_BYTES) {
            return ValidationResult.Invalid("This file is too large (max 2 MB).")
        }

        val doc = try {
            json.decodeFromString<WidgetFileDocument>(trimmed)
        } catch (e: SerializationException) {
            return ValidationResult.Invalid("This widget file is broken or has unsupported fields.")
        } catch (e: IllegalArgumentException) {
            return ValidationResult.Invalid("This widget file could not be read.")
        }

        return validateDocument(doc)
    }

    fun validateDocument(doc: WidgetFileDocument): ValidationResult {
        if (doc.formatVersion != WidgetLimits.SUPPORTED_FORMAT_VERSION) {
            return ValidationResult.Invalid(
                "Unsupported widget file version (${doc.formatVersion}). Supported version: ${WidgetLimits.SUPPORTED_FORMAT_VERSION}."
            )
        }

        if (doc.name.isBlank() || doc.name.length > WidgetLimits.MAX_NAME_LENGTH) {
            return ValidationResult.Invalid("Widget name must be 1 to ${WidgetLimits.MAX_NAME_LENGTH} characters.")
        }
        if (containsUnsafeContent(doc.name)) {
            return ValidationResult.Invalid("Widget name contains disallowed content.")
        }

        doc.description?.let { desc ->
            if (desc.length > WidgetLimits.MAX_DESCRIPTION_LENGTH) {
                return ValidationResult.Invalid("Description is too long (max ${WidgetLimits.MAX_DESCRIPTION_LENGTH} characters).")
            }
            if (containsUnsafeContent(desc)) {
                return ValidationResult.Invalid("Description contains disallowed content.")
            }
        }

        if (doc.id != null && doc.id.length > WidgetLimits.MAX_NAME_LENGTH) {
            return ValidationResult.Invalid("Widget ID is too long.")
        }

        if (doc.kind !in WidgetLimits.ALLOWED_KINDS) {
            return ValidationResult.Invalid("Unknown widget kind '${doc.kind}'.")
        }

        if (doc.size.columns !in WidgetLimits.MIN_GRID_SPAN..WidgetLimits.MAX_GRID_SPAN ||
            doc.size.rows !in WidgetLimits.MIN_GRID_SPAN..WidgetLimits.MAX_GRID_SPAN
        ) {
            return ValidationResult.Invalid("Widget size must be between 1x1 and 6x6.")
        }

        // Style validation
        if (doc.style.pack !in WidgetLimits.ALLOWED_STYLE_PACKS) {
            return ValidationResult.Invalid("Unknown style pack '${doc.style.pack}'.")
        }
        val styleColors = listOf(
            doc.style.backgroundColor,
            doc.style.surfaceColor,
            doc.style.accentColor,
            doc.style.textColor,
            doc.style.secondaryTextColor,
            doc.style.borderColor
        )
        if (styleColors.any { !hexColorRegex.matches(it) }) {
            return ValidationResult.Invalid("One or more style colors are invalid. Use #RRGGBB or #AARRGGBB.")
        }
        if (doc.style.cornerRadiusDp !in 0..40 || doc.style.borderWidthDp !in 0..6) {
            return ValidationResult.Invalid("Corner radius or border width is out of range.")
        }

        // Assets validation
        if (doc.assets.size > WidgetLimits.MAX_ASSETS) {
            return ValidationResult.Invalid("Too many embedded images (max ${WidgetLimits.MAX_ASSETS}).")
        }
        for ((assetId, asset) in doc.assets) {
            if (assetId.isBlank() || assetId.length > WidgetLimits.MAX_NAME_LENGTH) {
                return ValidationResult.Invalid("Invalid image asset ID.")
            }
            val assetError = validateAsset(assetId, asset)
            if (assetError != null) return ValidationResult.Invalid(assetError)
        }

        // Kind-specific validation
        when (doc.kind) {
            "fusion" -> {
                val fusion = doc.fusion
                    ?: return ValidationResult.Invalid("Fusion widget is missing its 'fusion' section.")
                if (fusion.layout !in WidgetLimits.ALLOWED_FUSION_LAYOUTS) {
                    return ValidationResult.Invalid("Unknown fusion layout '${fusion.layout}'.")
                }
                if (fusion.modules.isEmpty() || fusion.modules.size > WidgetLimits.MAX_FUSION_MODULES) {
                    return ValidationResult.Invalid("Fusion widgets must have 1 to ${WidgetLimits.MAX_FUSION_MODULES} modules.")
                }
                val seenIds = mutableSetOf<String>()
                for (module in fusion.modules) {
                    if (module.id.isBlank() || module.id.length > WidgetLimits.MAX_NAME_LENGTH || !seenIds.add(module.id)) {
                        return ValidationResult.Invalid("Each module must have a unique, short ID.")
                    }
                    if (module.type !in WidgetLimits.ALLOWED_MODULE_TYPES) {
                        return ValidationResult.Invalid("Unsupported module type '${module.type}'.")
                    }
                    if (module.weight !in 0.25f..4.0f) {
                        return ValidationResult.Invalid("Module weight must be between 0.25 and 4.0.")
                    }
                    module.tapAction?.let { action ->
                        validateTapAction(action)?.let { return ValidationResult.Invalid(it) }
                    }
                    for ((key, value) in module.config) {
                        if (key.length > WidgetLimits.MAX_NAME_LENGTH) {
                            return ValidationResult.Invalid("Module config key is too long.")
                        }
                        val content = value.content
                        if (content.length > WidgetLimits.MAX_TEXT_LENGTH) {
                            return ValidationResult.Invalid("Text in '${module.type}' is too long (max ${WidgetLimits.MAX_TEXT_LENGTH} characters).")
                        }
                        if (containsUnsafeContent(content)) {
                            return ValidationResult.Invalid("Module '${module.type}' contains disallowed content.")
                        }
                        if (key == "assetId" && content.isNotBlank() && content !in doc.assets) {
                            return ValidationResult.Invalid("Module '${module.type}' references missing image '$content'.")
                        }
                    }
                }
            }

            "freeform" -> {
                val freeform = doc.freeform
                    ?: return ValidationResult.Invalid("Free-form widget is missing its 'freeform' section.")
                if (freeform.layers.isEmpty() || freeform.layers.size > WidgetLimits.MAX_FREEFORM_LAYERS) {
                    return ValidationResult.Invalid("Free-form widgets must have 1 to ${WidgetLimits.MAX_FREEFORM_LAYERS} layers.")
                }
                val seenIds = mutableSetOf<String>()
                for (layer in freeform.layers) {
                    if (layer.id.isBlank() || layer.id.length > WidgetLimits.MAX_NAME_LENGTH || !seenIds.add(layer.id)) {
                        return ValidationResult.Invalid("Each layer must have a unique, short ID.")
                    }
                    if (layer.type !in WidgetLimits.ALLOWED_LAYER_TYPES) {
                        return ValidationResult.Invalid("Unsupported layer type '${layer.type}'.")
                    }
                    if (layer.x !in 0f..1f || layer.y !in 0f..1f ||
                        layer.width !in 0.02f..1f || layer.height !in 0.02f..1f
                    ) {
                        return ValidationResult.Invalid("Layer '${layer.id}' position or size is out of bounds.")
                    }
                    if (layer.rotation !in -360f..360f || layer.opacity !in 0f..1f || layer.zIndex !in 0..1000) {
                        return ValidationResult.Invalid("Layer '${layer.id}' transform is out of range.")
                    }
                    layer.tapAction?.let { action ->
                        validateTapAction(action)?.let { return ValidationResult.Invalid(it) }
                    }
                    layer.text?.let { text ->
                        if (text.length > WidgetLimits.MAX_TEXT_LENGTH || containsUnsafeContent(text)) {
                            return ValidationResult.Invalid("Layer '${layer.id}' text is invalid or too long.")
                        }
                    }
                    layer.fontSizeSp?.let { size ->
                        if (size !in 8f..96f) return ValidationResult.Invalid("Font size must be 8..96 sp.")
                    }
                    layer.fontWeight?.let { fw ->
                        if (fw !in WidgetLimits.ALLOWED_FONT_WEIGHTS) return ValidationResult.Invalid("Invalid font weight '$fw'.")
                    }
                    layer.textAlign?.let { align ->
                        if (align !in WidgetLimits.ALLOWED_TEXT_ALIGNS) return ValidationResult.Invalid("Invalid text align '$align'.")
                    }
                    listOfNotNull(layer.color, layer.fillColor, layer.strokeColor, layer.trackColor, layer.indicatorColor)
                        .forEach { c ->
                            if (!hexColorRegex.matches(c)) {
                                return ValidationResult.Invalid("Invalid color '$c' in layer '${layer.id}'.")
                            }
                        }
                    if (layer.type == "shape") {
                        val shape = layer.shapeType ?: "rounded_rect"
                        if (shape !in WidgetLimits.ALLOWED_SHAPE_TYPES) {
                            return ValidationResult.Invalid("Unsupported shapeType '$shape'.")
                        }
                    }
                    if (layer.type == "image") {
                        val assetId = layer.assetId
                        if (assetId.isNullOrBlank() || assetId !in doc.assets) {
                            return ValidationResult.Invalid("Image layer '${layer.id}' references missing asset '$assetId'.")
                        }
                    }
                    if (layer.type == "icon") {
                        val iconName = layer.iconName ?: "star"
                        if (iconName !in WidgetLimits.ALLOWED_ICON_NAMES) {
                            return ValidationResult.Invalid("Unsupported icon '$iconName'.")
                        }
                    }
                    layer.progress?.let { p ->
                        if (p !in 0f..1f) return ValidationResult.Invalid("Progress must be between 0.0 and 1.0.")
                    }
                }
            }
        }

        return ValidationResult.Valid(doc)
    }

    private fun validateTapAction(action: TapAction): String? {
        if (action.type !in WidgetLimits.ALLOWED_TAP_ACTION_TYPES) {
            return "Unsupported tap action '${action.type}'."
        }
        if (action.type == "open_app_package") {
            val pkg = action.packageName
            if (pkg.isNullOrBlank() || !packageNameRegex.matches(pkg)) {
                return "Invalid app package name in tap action."
            }
        }
        return null
    }

    private fun validateAsset(assetId: String, asset: EmbeddedAsset): String? {
        if (asset.mimeType !in WidgetLimits.ALLOWED_IMAGE_MIME_TYPES) {
            return "Image '$assetId' has unsupported type '${asset.mimeType}'."
        }
        val cleanBase64 = asset.dataBase64.trim()
        if (cleanBase64.isEmpty()) {
            return "Image '$assetId' is empty."
        }
        val decoded = try {
            Base64.getDecoder().decode(cleanBase64)
        } catch (e: IllegalArgumentException) {
            return "Image '$assetId' has invalid Base64 data."
        }
        if (decoded.isEmpty() || decoded.size > WidgetLimits.MAX_ASSET_DECODED_BYTES) {
            return "Image '$assetId' exceeds the 512 KB image limit."
        }
        if (!matchesImageMagicBytes(asset.mimeType, decoded)) {
            return "Image '$assetId' does not match its declared image format."
        }
        return null
    }

    private fun matchesImageMagicBytes(mimeType: String, bytes: ByteArray): Boolean {
        return when (mimeType) {
            "image/png" -> bytes.size >= 8 &&
                bytes[0] == 0x89.toByte() && bytes[1] == 0x50.toByte() &&
                bytes[2] == 0x4E.toByte() && bytes[3] == 0x47.toByte()
            "image/jpeg" -> bytes.size >= 3 &&
                bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte() && bytes[2] == 0xFF.toByte()
            "image/webp" -> bytes.size >= 12 &&
                bytes[0] == 'R'.code.toByte() && bytes[1] == 'I'.code.toByte() &&
                bytes[2] == 'F'.code.toByte() && bytes[3] == 'F'.code.toByte() &&
                bytes[8] == 'W'.code.toByte() && bytes[9] == 'E'.code.toByte() &&
                bytes[10] == 'B'.code.toByte() && bytes[11] == 'P'.code.toByte()
            else -> false
        }
    }

    private fun containsUnsafeContent(text: String): Boolean {
        return unsafeSchemeRegex.containsMatchIn(text)
    }
}
