package com.widgetverse.app.file

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import com.widgetverse.app.data.WidgetDao
import com.widgetverse.app.data.WidgetDesignEntity
import com.widgetverse.app.model.EmbeddedAsset
import com.widgetverse.app.model.WidgetFileDocument
import com.widgetverse.app.model.WidgetLimits
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Base64
import java.util.UUID

class WidgetFileRepository(
    private val context: Context,
    private val dao: WidgetDao
) {
    private val prettyJson = Json {
        prettyPrint = true
        encodeDefaults = true
        ignoreUnknownKeys = false
    }

    suspend fun importFromUri(uri: Uri): ValidationResult = withContext(Dispatchers.IO) {
        try {
            val bytes = context.contentResolver.openInputStream(uri)?.use { input ->
                val buffer = ByteArray(8192)
                val out = ByteArrayOutputStream()
                var total = 0
                while (true) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    total += read
                    if (total > WidgetLimits.MAX_FILE_BYTES) {
                        return@withContext ValidationResult.Invalid("This file is too large (max 2 MB).")
                    }
                    out.write(buffer, 0, read)
                }
                out.toByteArray()
            } ?: return@withContext ValidationResult.Invalid("Could not open this file.")

            WidgetFileValidator.validateBytes(bytes)
        } catch (e: SecurityException) {
            ValidationResult.Invalid("Permission to read this file was denied.")
        } catch (e: Exception) {
            ValidationResult.Invalid("Could not read this widget file.")
        }
    }

    suspend fun importFromAssetSample(fileName: String): ValidationResult = withContext(Dispatchers.IO) {
        try {
            val bytes = context.assets.open("samples/$fileName").use { it.readBytes() }
            WidgetFileValidator.validateBytes(bytes)
        } catch (e: Exception) {
            ValidationResult.Invalid("Could not load sample file '$fileName'.")
        }
    }

    suspend fun saveDesign(document: WidgetFileDocument): WidgetDesignEntity = withContext(Dispatchers.IO) {
        val designId = UUID.randomUUID().toString()
        val normalizedDoc = document.copy(id = designId)

        // Also cache decoded assets on disk for fast rendering
        if (normalizedDoc.assets.isNotEmpty()) {
            val assetDir = File(context.filesDir, "widget_assets/$designId")
            assetDir.mkdirs()
            normalizedDoc.assets.forEach { (assetId, asset) ->
                val ext = when (asset.mimeType) {
                    "image/png" -> "png"
                    "image/webp" -> "webp"
                    else -> "jpg"
                }
                val bytes = Base64.getDecoder().decode(asset.dataBase64.trim())
                File(assetDir, "$assetId.$ext").writeBytes(bytes)
            }
        }

        val entity = WidgetDesignEntity(
            id = designId,
            name = normalizedDoc.name,
            description = normalizedDoc.description.orEmpty(),
            kind = normalizedDoc.kind,
            stylePack = normalizedDoc.style.pack,
            columns = normalizedDoc.size.columns,
            rows = normalizedDoc.size.rows,
            documentJson = WidgetFileValidator.json.encodeToString(normalizedDoc),
            updatedAtMillis = System.currentTimeMillis()
        )
        dao.upsertDesign(entity)
        entity
    }

    suspend fun exportDesignJson(designId: String): String? = withContext(Dispatchers.IO) {
        val entity = dao.getDesignById(designId) ?: return@withContext null
        val doc = WidgetFileValidator.json.decodeFromString<WidgetFileDocument>(entity.documentJson)
        val mergedAssets = doc.assets.toMutableMap()

        // Ensure any cached disk assets are bundled back into the single .wvjson file
        val assetDir = File(context.filesDir, "widget_assets/$designId")
        if (assetDir.exists()) {
            assetDir.listFiles()?.forEach { file ->
                val assetId = file.nameWithoutExtension
                if (assetId !in mergedAssets && mergedAssets.size < WidgetLimits.MAX_ASSETS) {
                    val bytes = file.readBytes()
                    if (bytes.size <= WidgetLimits.MAX_ASSET_DECODED_BYTES) {
                        val mime = when (file.extension.lowercase()) {
                            "png" -> "image/png"
                            "webp" -> "image/webp"
                            else -> "image/jpeg"
                        }
                        mergedAssets[assetId] = EmbeddedAsset(
                            mimeType = mime,
                            dataBase64 = Base64.getEncoder().encodeToString(bytes)
                        )
                    }
                }
            }
        }

        val exportDoc = doc.copy(assets = mergedAssets)
        prettyJson.encodeToString(exportDoc)
    }

    suspend fun createShareUri(designId: String): Uri? = withContext(Dispatchers.IO) {
        val entity = dao.getDesignById(designId) ?: return@withContext null
        val jsonText = exportDesignJson(designId) ?: return@withContext null
        val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val safeName = entity.name
            .replace(Regex("[^a-zA-Z0-9._-]"), "_")
            .trim('_')
            .ifEmpty { "widget_design" }
            .take(40)
        val outFile = File(exportDir, "$safeName.wvjson")
        outFile.writeText(jsonText, Charsets.UTF_8)

        FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            outFile
        )
    }

    suspend fun writeExportToUri(designId: String, targetUri: Uri): Boolean = withContext(Dispatchers.IO) {
        val jsonText = exportDesignJson(designId) ?: return@withContext false
        try {
            context.contentResolver.openOutputStream(targetUri)?.use { out ->
                out.write(jsonText.toByteArray(Charsets.UTF_8))
            }
            true
        } catch (e: Exception) {
            false
        }
    }
}
