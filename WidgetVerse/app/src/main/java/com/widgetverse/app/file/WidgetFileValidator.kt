package com.widgetverse.app.file

import com.widgetverse.app.model.EmbeddedAsset
import com.widgetverse.app.model.TapAction
import com.widgetverse.app.model.WidgetFileBundle
import com.widgetverse.app.model.WidgetFileDocument
import com.widgetverse.app.model.WidgetLimits
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.MissingFieldException
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import java.util.Base64

sealed class ValidationResult {
    data class Valid(
        val widgets: List<WidgetFileDocument>,
        val bundleName: String? = null
    ) : ValidationResult() {
        val document: WidgetFileDocument get() = widgets.first()
    }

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
            return ValidationResult.Invalid("File is empty (0 bytes).")
        }
        if (bytes.size > WidgetLimits.MAX_FILE_BYTES) {
            return ValidationResult.Invalid(
                "File size (${bytes.size / 1024} KB) exceeds the maximum allowed 2048 KB (2 MB)."
            )
        }
        val text = try {
            bytes.toString(Charsets.UTF_8)
        } catch (e: Exception) {
            return ValidationResult.Invalid("File is not valid UTF-8 text.")
        }
        return validateJsonString(text)
    }

    @OptIn(ExperimentalSerializationApi::class)
    fun validateJsonString(rawJson: String): ValidationResult {
        val trimmed = rawJson.trim()
        if (trimmed.isEmpty()) {
            return ValidationResult.Invalid("File is empty.")
        }
        if (trimmed.toByteArray(Charsets.UTF_8).size > WidgetLimits.MAX_FILE_BYTES) {
            return ValidationResult.Invalid("File exceeds the 2 MB size limit.")
        }

        val bundle = try {
            json.decodeFromString<WidgetFileBundle>(trimmed)
        } catch (e: MissingFieldException) {
            val fields = e.missingFields.joinToString(", ") { "'$it'" }
            return ValidationResult.Invalid("Missing required field(s): $fields.")
        } catch (e: SerializationException) {
            return ValidationResult.Invalid(describeSerializationError(e.message))
        } catch (e: IllegalArgumentException) {
            return ValidationResult.Invalid("Invalid JSON syntax: ${e.message ?: "could not parse file"}.")
        }

        return validateBundle(bundle)
    }

    private fun describeSerializationError(raw: String?): String {
        if (raw.isNullOrBlank()) return "Malformed JSON structure."
        val unknownKeyMatch = Regex("Encountered an unknown key '([^']+)'").find(raw)
        if (unknownKeyMatch != null) {
            val key = unknownKeyMatch.groupValues[1]
            val path = Regex("at path: (\\$\\S*)").find(raw)?.groupValues?.get(1)
            return if (path != null) {
                "Field '$path.$key' is not a recognized WidgetVerse field."
            } else {
                "Unknown field '$key' is not supported by WidgetVerse."
            }
        }
        val pathMatch = Regex("at path: (\\$\\S*)").find(raw)?.groupValues?.get(1)
        val firstLine = raw.lineSequence().firstOrNull()?.trim().orEmpty()
        return if (pathMatch != null) {
            "Invalid value at '$pathMatch': $firstLine"
        } else {
            "Invalid JSON field: $firstLine"
        }
    }

    fun validateBundle(bundle: WidgetFileBundle): ValidationResult {
        if (bundle.formatVersion != WidgetLimits.SUPPORTED_FORMAT_VERSION) {
            return ValidationResult.Invalid(
                "Field 'formatVersion' is ${bundle.formatVersion}, but only version ${WidgetLimits.SUPPORTED_FORMAT_VERSION} is supported."
            )
        }

        bundle.bundleName?.let { bName ->
            if (bName.length > WidgetLimits.MAX_NAME_LENGTH) {
                return ValidationResult.Invalid("Field 'bundleName' exceeds ${WidgetLimits.MAX_NAME_LENGTH} characters.")
            }
            if (containsUnsafeContent(bName)) {
                return ValidationResult.Invalid("Field 'bundleName' contains disallowed content.")
            }
        }

        // Validate top-level shared assets
        if (bundle.assets.size > WidgetLimits.MAX_ASSETS) {
            return ValidationResult.Invalid("Field 'assets' has ${bundle.assets.size} images; maximum allowed is ${WidgetLimits.MAX_ASSETS}.")
        }
        for ((assetId, asset) in bundle.assets) {
            validateAsset("assets['$assetId']", assetId, asset)?.let { return ValidationResult.Invalid(it) }
        }

        // Multi-widget bundle mode
        if (bundle.widgets != null) {
            if (bundle.widgets.isEmpty()) {
                return ValidationResult.Invalid("Field 'widgets' cannot be empty; include 1 to ${WidgetLimits.MAX_WIDGETS_PER_FILE} widgets.")
            }
            if (bundle.widgets.size > WidgetLimits.MAX_WIDGETS_PER_FILE) {
                return ValidationResult.Invalid("Field 'widgets' has ${bundle.widgets.size} items; maximum allowed per file is ${WidgetLimits.MAX_WIDGETS_PER_FILE}.")
            }
            val resolved = mutableListOf<WidgetFileDocument>()
            bundle.widgets.forEachIndexed { index, widget ->
                val mergedAssets = bundle.assets + widget.assets
                if (mergedAssets.size > WidgetLimits.MAX_ASSETS) {
                    return ValidationResult.Invalid(
                        "Field 'widgets[$index].assets' combined with shared 'assets' exceeds ${WidgetLimits.MAX_ASSETS} images."
                    )
                }
                val normalized = widget.copy(
                    formatVersion = bundle.formatVersion,
                    assets = mergedAssets
                )
                validateDocument(normalized, prefix = "widgets[$index].")?.let { err ->
                    return ValidationResult.Invalid(err)
                }
                resolved.add(normalized)
            }
            return ValidationResult.Valid(resolved, bundle.bundleName)
        }

        // Legacy single-widget mode
        val name = bundle.name
            ?: return ValidationResult.Invalid("Missing required field 'name' (or provide 'widgets' array for multi-widget files).")
        val kind = bundle.kind
            ?: return ValidationResult.Invalid("Missing required field 'kind' ('fusion' or 'freeform').")
        val size = bundle.size
            ?: return ValidationResult.Invalid("Missing required field 'size' ({columns, rows}).")
        val style = bundle.style
            ?: return ValidationResult.Invalid("Missing required field 'style'.")

        val singleDoc = WidgetFileDocument(
            formatVersion = bundle.formatVersion,
            id = bundle.id,
            name = name,
            description = bundle.description,
            kind = kind,
            size = size,
            style = style,
            fusion = bundle.fusion,
            freeform = bundle.freeform,
            assets = bundle.assets
        )
        validateDocument(singleDoc, prefix = "")?.let { err ->
            return ValidationResult.Invalid(err)
        }
        return ValidationResult.Valid(listOf(singleDoc), bundle.bundleName)
    }

    fun validateDocument(doc: WidgetFileDocument, prefix: String = ""): String? {
        if (doc.formatVersion != WidgetLimits.SUPPORTED_FORMAT_VERSION) {
            return "Field '${prefix}formatVersion' is ${doc.formatVersion}; must be ${WidgetLimits.SUPPORTED_FORMAT_VERSION}."
        }
        if (doc.name.isBlank() || doc.name.length > WidgetLimits.MAX_NAME_LENGTH) {
            return "Field '${prefix}name' must be 1 to ${WidgetLimits.MAX_NAME_LENGTH} characters."
        }
        if (containsUnsafeContent(doc.name)) {
            return "Field '${prefix}name' contains disallowed script or URI scheme."
        }
        doc.description?.let { desc ->
            if (desc.length > WidgetLimits.MAX_DESCRIPTION_LENGTH) {
                return "Field '${prefix}description' exceeds ${WidgetLimits.MAX_DESCRIPTION_LENGTH} characters."
            }
            if (containsUnsafeContent(desc)) {
                return "Field '${prefix}description' contains disallowed content."
            }
        }
        if (doc.id != null && doc.id.length > WidgetLimits.MAX_NAME_LENGTH) {
            return "Field '${prefix}id' exceeds ${WidgetLimits.MAX_NAME_LENGTH} characters."
        }
        if (doc.kind !in WidgetLimits.ALLOWED_KINDS) {
            return "Field '${prefix}kind' is '${doc.kind}'; allowed values: ${WidgetLimits.ALLOWED_KINDS.joinToString(", ")}."
        }
        if (doc.size.columns !in WidgetLimits.MIN_GRID_SPAN..WidgetLimits.MAX_GRID_SPAN) {
            return "Field '${prefix}size.columns' is ${doc.size.columns}; must be between ${WidgetLimits.MIN_GRID_SPAN} and ${WidgetLimits.MAX_GRID_SPAN}."
        }
        if (doc.size.rows !in WidgetLimits.MIN_GRID_SPAN..WidgetLimits.MAX_GRID_SPAN) {
            return "Field '${prefix}size.rows' is ${doc.size.rows}; must be between ${WidgetLimits.MIN_GRID_SPAN} and ${WidgetLimits.MAX_GRID_SPAN}."
        }

        // Style validation
        if (doc.style.pack !in WidgetLimits.ALLOWED_STYLE_PACKS) {
            return "Field '${prefix}style.pack' is '${doc.style.pack}'; allowed values: ${WidgetLimits.ALLOWED_STYLE_PACKS.joinToString(", ")}."
        }
        val namedColors = listOf(
            "style.backgroundColor" to doc.style.backgroundColor,
            "style.surfaceColor" to doc.style.surfaceColor,
            "style.accentColor" to doc.style.accentColor,
            "style.textColor" to doc.style.textColor,
            "style.secondaryTextColor" to doc.style.secondaryTextColor,
            "style.borderColor" to doc.style.borderColor
        )
        for ((field, hex) in namedColors) {
            if (!hexColorRegex.matches(hex)) {
                return "Field '${prefix}$field' ('$hex') is invalid; expected #RRGGBB or #AARRGGBB."
            }
        }
        if (doc.style.cornerRadiusDp !in 0..40) {
            return "Field '${prefix}style.cornerRadiusDp' is ${doc.style.cornerRadiusDp}; must be 0..40."
        }
        if (doc.style.borderWidthDp !in 0..6) {
            return "Field '${prefix}style.borderWidthDp' is ${doc.style.borderWidthDp}; must be 0..6."
        }

        // Assets validation
        if (doc.assets.size > WidgetLimits.MAX_ASSETS) {
            return "Field '${prefix}assets' has ${doc.assets.size} images; maximum is ${WidgetLimits.MAX_ASSETS}."
        }
        for ((assetId, asset) in doc.assets) {
            validateAsset("${prefix}assets['$assetId']", assetId, asset)?.let { return it }
        }

        // Kind-specific validation
        when (doc.kind) {
            "fusion" -> {
                val fusion = doc.fusion
                    ?: return "Missing required field '${prefix}fusion' when kind is 'fusion'."
                if (fusion.layout !in WidgetLimits.ALLOWED_FUSION_LAYOUTS) {
                    return "Field '${prefix}fusion.layout' is '${fusion.layout}'; allowed values: ${WidgetLimits.ALLOWED_FUSION_LAYOUTS.joinToString(", ")}."
                }
                if (fusion.modules.isEmpty() || fusion.modules.size > WidgetLimits.MAX_FUSION_MODULES) {
                    return "Field '${prefix}fusion.modules' has ${fusion.modules.size} modules; must be 1 to ${WidgetLimits.MAX_FUSION_MODULES}."
                }
                val seenIds = mutableSetOf<String>()
                fusion.modules.forEachIndexed { idx, module ->
                    val modPrefix = "${prefix}fusion.modules[$idx]"
                    if (module.id.isBlank() || module.id.length > WidgetLimits.MAX_NAME_LENGTH) {
                        return "Field '$modPrefix.id' must be 1 to ${WidgetLimits.MAX_NAME_LENGTH} characters."
                    }
                    if (!seenIds.add(module.id)) {
                        return "Field '$modPrefix.id' ('${module.id}') is duplicated in the same widget."
                    }
                    if (module.type !in WidgetLimits.ALLOWED_MODULE_TYPES) {
                        return "Field '$modPrefix.type' is '${module.type}'; allowed values: ${WidgetLimits.ALLOWED_MODULE_TYPES.joinToString(", ")}."
                    }
                    if (module.weight !in 0.25f..4.0f) {
                        return "Field '$modPrefix.weight' is ${module.weight}; must be between 0.25 and 4.0."
                    }
                    module.tapAction?.let { action ->
                        validateTapAction("$modPrefix.tapAction", action)?.let { return it }
                    }
                    for ((key, value) in module.config) {
                        if (key.length > WidgetLimits.MAX_NAME_LENGTH) {
                            return "Field '$modPrefix.config.$key' key name is too long (max ${WidgetLimits.MAX_NAME_LENGTH})."
                        }
                        val content = value.content
                        if (content.length > WidgetLimits.MAX_TEXT_LENGTH) {
                            return "Field '$modPrefix.config.$key' exceeds ${WidgetLimits.MAX_TEXT_LENGTH} characters."
                        }
                        if (containsUnsafeContent(content)) {
                            return "Field '$modPrefix.config.$key' contains disallowed script or URI scheme."
                        }
                        if (key == "assetId" && content.isNotBlank() && content !in doc.assets) {
                            return "Field '$modPrefix.config.assetId' references '$content', which is missing from 'assets'."
                        }
                    }
                    // Module-specific config validation
                    when (module.type) {
                        "weather" -> {
                            val unit = module.config["unit"]?.content
                            if (unit != null && unit !in WidgetLimits.ALLOWED_WEATHER_UNITS) {
                                return "Field '$modPrefix.config.unit' is '$unit'; must be 'C' or 'F'."
                            }
                        }
                        "app_shortcuts" -> {
                            val pkgs = module.config["packages"]?.content.orEmpty()
                                .split(',')
                                .map { it.trim() }
                                .filter { it.isNotEmpty() }
                            if (pkgs.size > WidgetLimits.MAX_SHORTCUT_PACKAGES) {
                                return "Field '$modPrefix.config.packages' has ${pkgs.size} apps; maximum is ${WidgetLimits.MAX_SHORTCUT_PACKAGES}."
                            }
                            pkgs.forEach { pkg ->
                                if (!packageNameRegex.matches(pkg)) {
                                    return "Field '$modPrefix.config.packages' contains invalid Android package name '$pkg'."
                                }
                            }
                        }
                    }
                }
            }

            "freeform" -> {
                val freeform = doc.freeform
                    ?: return "Missing required field '${prefix}freeform' when kind is 'freeform'."
                if (freeform.layers.isEmpty() || freeform.layers.size > WidgetLimits.MAX_FREEFORM_LAYERS) {
                    return "Field '${prefix}freeform.layers' has ${freeform.layers.size} layers; must be 1 to ${WidgetLimits.MAX_FREEFORM_LAYERS}."
                }
                val seenIds = mutableSetOf<String>()
                freeform.layers.forEachIndexed { idx, layer ->
                    val layerPrefix = "${prefix}freeform.layers[$idx]"
                    if (layer.id.isBlank() || layer.id.length > WidgetLimits.MAX_NAME_LENGTH) {
                        return "Field '$layerPrefix.id' must be 1 to ${WidgetLimits.MAX_NAME_LENGTH} characters."
                    }
                    if (!seenIds.add(layer.id)) {
                        return "Field '$layerPrefix.id' ('${layer.id}') is duplicated."
                    }
                    if (layer.type !in WidgetLimits.ALLOWED_LAYER_TYPES) {
                        return "Field '$layerPrefix.type' is '${layer.type}'; allowed values: ${WidgetLimits.ALLOWED_LAYER_TYPES.joinToString(", ")}."
                    }
                    if (layer.x !in 0f..1f || layer.y !in 0f..1f) {
                        return "Field '$layerPrefix.x/y' (${layer.x}, ${layer.y}) must be between 0.0 and 1.0."
                    }
                    if (layer.width !in 0.02f..1f || layer.height !in 0.02f..1f) {
                        return "Field '$layerPrefix.width/height' (${layer.width}, ${layer.height}) must be between 0.02 and 1.0."
                    }
                    if (layer.rotation !in -360f..360f || layer.opacity !in 0f..1f || layer.zIndex !in 0..1000) {
                        return "Field '$layerPrefix' transform (rotation/opacity/zIndex) is out of range."
                    }
                    layer.tapAction?.let { action ->
                        validateTapAction("$layerPrefix.tapAction", action)?.let { return it }
                    }
                    layer.text?.let { text ->
                        if (text.length > WidgetLimits.MAX_TEXT_LENGTH || containsUnsafeContent(text)) {
                            return "Field '$layerPrefix.text' is too long or contains disallowed content."
                        }
                    }
                    layer.fontSizeSp?.let { size ->
                        if (size !in 8f..96f) return "Field '$layerPrefix.fontSizeSp' is $size; must be 8..96."
                    }
                    layer.fontWeight?.let { fw ->
                        if (fw !in WidgetLimits.ALLOWED_FONT_WEIGHTS) {
                            return "Field '$layerPrefix.fontWeight' is '$fw'; allowed values: ${WidgetLimits.ALLOWED_FONT_WEIGHTS.joinToString(", ")}."
                        }
                    }
                    layer.textAlign?.let { align ->
                        if (align !in WidgetLimits.ALLOWED_TEXT_ALIGNS) {
                            return "Field '$layerPrefix.textAlign' is '$align'; allowed values: ${WidgetLimits.ALLOWED_TEXT_ALIGNS.joinToString(", ")}."
                        }
                    }
                    val colorChecks = listOf(
                        "color" to layer.color,
                        "fillColor" to layer.fillColor,
                        "strokeColor" to layer.strokeColor,
                        "trackColor" to layer.trackColor,
                        "indicatorColor" to layer.indicatorColor
                    )
                    for ((cName, cVal) in colorChecks) {
                        if (cVal != null && !hexColorRegex.matches(cVal)) {
                            return "Field '$layerPrefix.$cName' ('$cVal') is invalid; expected #RRGGBB or #AARRGGBB."
                        }
                    }
                    if (layer.type == "shape") {
                        val shape = layer.shapeType ?: "rounded_rect"
                        if (shape !in WidgetLimits.ALLOWED_SHAPE_TYPES) {
                            return "Field '$layerPrefix.shapeType' is '$shape'; allowed values: ${WidgetLimits.ALLOWED_SHAPE_TYPES.joinToString(", ")}."
                        }
                    }
                    if (layer.type == "image") {
                        val assetId = layer.assetId
                        if (assetId.isNullOrBlank() || assetId !in doc.assets) {
                            return "Field '$layerPrefix.assetId' references '$assetId', which is missing from 'assets'."
                        }
                    }
                    if (layer.type == "icon") {
                        val iconName = layer.iconName ?: "star"
                        if (iconName !in WidgetLimits.ALLOWED_ICON_NAMES) {
                            return "Field '$layerPrefix.iconName' is '$iconName'; allowed values: ${WidgetLimits.ALLOWED_ICON_NAMES.joinToString(", ")}."
                        }
                    }
                    layer.progress?.let { p ->
                        if (p !in 0f..1f) return "Field '$layerPrefix.progress' is $p; must be 0.0..1.0."
                    }
                }
            }
        }
        return null
    }

    private fun validateTapAction(fieldPath: String, action: TapAction): String? {
        if (action.type !in WidgetLimits.ALLOWED_TAP_ACTION_TYPES) {
            return "Field '$fieldPath.type' is '${action.type}'; allowed values: ${WidgetLimits.ALLOWED_TAP_ACTION_TYPES.joinToString(", ")}."
        }
        if (action.type == "open_app_package") {
            val pkg = action.packageName
            if (pkg.isNullOrBlank() || !packageNameRegex.matches(pkg)) {
                return "Field '$fieldPath.packageName' ('$pkg') is not a valid Android package name."
            }
        }
        return null
    }

    private fun validateAsset(fieldPath: String, assetId: String, asset: EmbeddedAsset): String? {
        if (assetId.isBlank() || assetId.length > WidgetLimits.MAX_NAME_LENGTH) {
            return "Field '$fieldPath' has an invalid asset ID."
        }
        if (asset.mimeType !in WidgetLimits.ALLOWED_IMAGE_MIME_TYPES) {
            return "Field '$fieldPath.mimeType' is '${asset.mimeType}'; allowed: ${WidgetLimits.ALLOWED_IMAGE_MIME_TYPES.joinToString(", ")}."
        }
        val cleanBase64 = asset.dataBase64.trim()
        if (cleanBase64.isEmpty()) {
            return "Field '$fieldPath.dataBase64' is empty."
        }
        val decoded = try {
            Base64.getDecoder().decode(cleanBase64)
        } catch (e: IllegalArgumentException) {
            return "Field '$fieldPath.dataBase64' is not valid Base64."
        }
        if (decoded.isEmpty() || decoded.size > WidgetLimits.MAX_ASSET_DECODED_BYTES) {
            return "Field '$fieldPath.dataBase64' decoded size (${decoded.size / 1024} KB) exceeds the 512 KB limit."
        }
        if (!matchesImageMagicBytes(asset.mimeType, decoded)) {
            return "Field '$fieldPath.dataBase64' bytes do not match declared mimeType '${asset.mimeType}'."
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
