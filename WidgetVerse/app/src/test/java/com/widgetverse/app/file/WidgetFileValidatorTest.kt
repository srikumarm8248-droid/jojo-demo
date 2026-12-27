package com.widgetverse.app.file

import com.widgetverse.app.model.WidgetLimits
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Base64

class WidgetFileValidatorTest {

    private fun readSample(name: String): ByteArray {
        val candidates = listOf(
            File("samples/$name"),
            File("../samples/$name"),
            File("src/main/assets/samples/$name"),
            File("app/src/main/assets/samples/$name")
        )
        val file = candidates.firstOrNull { it.exists() }
            ?: error("Sample file $name not found from ${File(".").absolutePath}")
        return file.readBytes()
    }

    @Test
    fun sampleClockWithQuote_isValid() {
        val result = WidgetFileValidator.validateBytes(readSample("clock_with_quote.wvjson"))
        assertTrue("Expected valid, got $result", result is ValidationResult.Valid)
        val doc = (result as ValidationResult.Valid).document
        assertEquals("fusion", doc.kind)
        assertEquals(1, doc.fusion?.modules?.size)
        assertEquals("clock", doc.fusion?.modules?.first()?.type)
    }

    @Test
    fun sampleBatteryStatus_isValid() {
        val result = WidgetFileValidator.validateBytes(readSample("battery_status.wvjson"))
        assertTrue("Expected valid, got $result", result is ValidationResult.Valid)
        val doc = (result as ValidationResult.Valid).document
        assertEquals("amoled", doc.style.pack)
        assertEquals("battery", doc.fusion?.modules?.first()?.type)
    }

    @Test
    fun sampleThreeModuleFusion_isValid() {
        val result = WidgetFileValidator.validateBytes(readSample("fusion_three_modules.wvjson"))
        assertTrue("Expected valid, got $result", result is ValidationResult.Valid)
        val doc = (result as ValidationResult.Valid).document
        assertEquals(3, doc.fusion?.modules?.size)
    }

    @Test
    fun multiWidgetBundleWithWeatherShortcutsAndGreeting_isValid() {
        val tinyPng = byteArrayOf(
            0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
            0x00, 0x00, 0x00, 0x0D, 0x49, 0x48, 0x44, 0x52
        )
        val b64 = Base64.getEncoder().encodeToString(tinyPng)
        val json = """
            {
              "formatVersion": 1,
              "bundleName": "Daily Pack",
              "widgets": [
                {
                  "name": "Weather + Shortcuts",
                  "kind": "fusion",
                  "size": { "columns": 4, "rows": 2 },
                  "style": { "pack": "glass" },
                  "fusion": {
                    "layout": "row",
                    "modules": [
                      { "id": "w1", "type": "weather", "config": { "city": "Chennai", "unit": "C" } },
                      { "id": "s1", "type": "app_shortcuts", "config": { "packages": "com.whatsapp,com.android.chrome" } }
                    ]
                  }
                },
                {
                  "name": "Greeting Photo",
                  "kind": "fusion",
                  "size": { "columns": 4, "rows": 2 },
                  "style": { "pack": "minimal" },
                  "fusion": {
                    "layout": "row",
                    "modules": [
                      { "id": "g1", "type": "greeting", "config": { "name": "Amber", "message": "Have a great day", "assetId": "avatar" } }
                    ]
                  }
                }
              ],
              "assets": {
                "avatar": { "mimeType": "image/png", "dataBase64": "$b64" }
              }
            }
        """.trimIndent()
        val result = WidgetFileValidator.validateJsonString(json)
        assertTrue("Expected valid, got $result", result is ValidationResult.Valid)
        val valid = result as ValidationResult.Valid
        assertEquals(2, valid.widgets.size)
        assertEquals("Daily Pack", valid.bundleName)
        assertTrue(valid.widgets[1].assets.containsKey("avatar"))
    }

    @Test
    fun rejectsUnsupportedFormatVersion_withExactField() {
        val json = """
            {
              "formatVersion": 99,
              "name": "Future Widget",
              "kind": "fusion",
              "size": { "columns": 2, "rows": 2 },
              "style": { "pack": "minimal" },
              "fusion": { "layout": "row", "modules": [ { "id": "m1", "type": "clock" } ] }
            }
        """.trimIndent()
        val result = WidgetFileValidator.validateJsonString(json) as ValidationResult.Invalid
        assertTrue(result.userMessage.contains("formatVersion"))
    }

    @Test
    fun rejectsInvalidWeatherUnit_withExactField() {
        val json = """
            {
              "formatVersion": 1,
              "name": "Bad Weather",
              "kind": "fusion",
              "size": { "columns": 2, "rows": 2 },
              "style": { "pack": "minimal" },
              "fusion": {
                "layout": "row",
                "modules": [
                  { "id": "w1", "type": "weather", "config": { "city": "Delhi", "unit": "K" } }
                ]
              }
            }
        """.trimIndent()
        val result = WidgetFileValidator.validateJsonString(json) as ValidationResult.Invalid
        assertTrue("Got: ${result.userMessage}", result.userMessage.contains("fusion.modules[0].config.unit"))
    }

    @Test
    fun rejectsInvalidColor_withExactField() {
        val json = """
            {
              "formatVersion": 1,
              "name": "Bad Color",
              "kind": "fusion",
              "size": { "columns": 2, "rows": 2 },
              "style": { "pack": "minimal", "backgroundColor": "red" },
              "fusion": { "layout": "row", "modules": [ { "id": "m1", "type": "clock" } ] }
            }
        """.trimIndent()
        val result = WidgetFileValidator.validateJsonString(json) as ValidationResult.Invalid
        assertTrue("Got: ${result.userMessage}", result.userMessage.contains("style.backgroundColor"))
    }

    @Test
    fun rejectsUnknownField_withFieldName() {
        val json = """
            {
              "formatVersion": 1,
              "name": "Unknown Key",
              "bogusField": true,
              "kind": "fusion",
              "size": { "columns": 2, "rows": 2 },
              "style": { "pack": "minimal" },
              "fusion": { "layout": "row", "modules": [ { "id": "m1", "type": "clock" } ] }
            }
        """.trimIndent()
        val result = WidgetFileValidator.validateJsonString(json) as ValidationResult.Invalid
        assertTrue("Got: ${result.userMessage}", result.userMessage.contains("bogusField"))
    }

    @Test
    fun rejectsBrokenJson() {
        val result = WidgetFileValidator.validateJsonString("{ not valid json ")
        assertTrue(result is ValidationResult.Invalid)
    }

    @Test
    fun rejectsOversizedFile() {
        val oversized = ByteArray(WidgetLimits.MAX_FILE_BYTES + 10) { 'a'.code.toByte() }
        val result = WidgetFileValidator.validateBytes(oversized)
        assertTrue(result is ValidationResult.Invalid)
    }

    @Test
    fun rejectsMoreThanThreeFusionModules() {
        val json = """
            {
              "formatVersion": 1,
              "name": "Too Many",
              "kind": "fusion",
              "size": { "columns": 4, "rows": 2 },
              "style": { "pack": "minimal" },
              "fusion": {
                "layout": "row",
                "modules": [
                  { "id": "m1", "type": "clock" },
                  { "id": "m2", "type": "battery" },
                  { "id": "m3", "type": "notes" },
                  { "id": "m4", "type": "todo" }
                ]
              }
            }
        """.trimIndent()
        val result = WidgetFileValidator.validateJsonString(json) as ValidationResult.Invalid
        assertTrue(result.userMessage.contains("fusion.modules"))
    }

    @Test
    fun rejectsUnsafeScriptContent() {
        val json = """
            {
              "formatVersion": 1,
              "name": "<script>alert(1)</script>",
              "kind": "fusion",
              "size": { "columns": 2, "rows": 2 },
              "style": { "pack": "minimal" },
              "fusion": { "layout": "row", "modules": [ { "id": "m1", "type": "clock" } ] }
            }
        """.trimIndent()
        val result = WidgetFileValidator.validateJsonString(json) as ValidationResult.Invalid
        assertTrue(result.userMessage.contains("name"))
    }

    @Test
    fun rejectsFakePngMagicBytes() {
        val fakeB64 = Base64.getEncoder().encodeToString("not-a-png".toByteArray())
        val json = """
            {
              "formatVersion": 1,
              "name": "Bad Image",
              "kind": "freeform",
              "size": { "columns": 2, "rows": 2 },
              "style": { "pack": "minimal" },
              "freeform": {
                "layers": [
                  { "id": "img1", "type": "image", "x": 0.1, "y": 0.1, "width": 0.5, "height": 0.5, "assetId": "bad" }
                ]
              },
              "assets": {
                "bad": { "mimeType": "image/png", "dataBase64": "$fakeB64" }
              }
            }
        """.trimIndent()
        val result = WidgetFileValidator.validateJsonString(json) as ValidationResult.Invalid
        assertTrue(result.userMessage.contains("assets['bad']"))
    }
}
