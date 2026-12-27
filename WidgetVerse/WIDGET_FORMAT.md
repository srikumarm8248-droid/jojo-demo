# WidgetVerse File Format Specification (`.wvjson`)

**Format Version:** `1` (`WidgetLimits.SUPPORTED_FORMAT_VERSION`)  
**File Extension:** `.wvjson`  
**MIME Types:** `application/vnd.widgetverse+json`, `application/json`  
**Encoding:** UTF-8 JSON (strict schema: `ignoreUnknownKeys = false`, unknown fields are rejected)

`.wvjson` is a **pure data** format. It contains no executable code, no scripts, and no arbitrary URIs (`javascript:`, `file:`, `content:`, `intent:`, `data:text/html`, and `<script` are rejected).

---

## 1. Hard Limits & Allowed Values (`WidgetLimits`)

| Rule / Field | Exact Constraint |
| :--- | :--- |
| Max total file size | `2,097,152` bytes (2 MB) |
| `formatVersion` | Must be `1` |
| `widgets` (bundle mode) | `1..10` widgets per file |
| `kind` | `"fusion"` or `"freeform"` |
| `name` | Required, non-blank, `1..80` chars |
| `description` | Optional, max `240` chars |
| `id` | Optional, max `80` chars |
| `size.columns` / `size.rows` | Integer `1..6` |
| `style.pack` | `"match_phone"`, `"minimal"`, `"glass"`, `"neon"`, `"amoled"`, `"retro"` |
| Style & layer colors | `#RRGGBB` or `#AARRGGBB` |
| `style.cornerRadiusDp` | `0..40` |
| `style.borderWidthDp` | `0..6` |
| `fusion.layout` | `"row"`, `"column"`, `"grid"` |
| `fusion.modules` | `1..3` modules per widget |
| `fusion.modules[].weight` | `0.25..4.0` |
| `freeform.layers` | `1..50` layers per widget |
| `freeform.layers[].x` / `y` | `0.0..1.0` |
| `freeform.layers[].width` / `height` | `0.02..1.0` |
| `freeform.layers[].rotation` | `-360.0..360.0` |
| `freeform.layers[].opacity` | `0.0..1.0` |
| `freeform.layers[].zIndex` | `0..1000` |
| `assets` | Max `10` images per widget; each decoded image `1..524,288` bytes (512 KB) |
| `assets[].mimeType` | `"image/png"`, `"image/jpeg"`, `"image/webp"` (magic bytes verified) |
| Text / config string values | Max `500` chars |

---

## 2. Two Supported File Layouts

### A. Single-Widget File (v1, backward-compatible)

```json
{
  "formatVersion": 1,
  "id": "optional-id",
  "name": "Morning Focus",
  "description": "Optional description",
  "kind": "fusion",
  "size": { "columns": 4, "rows": 2 },
  "style": { "pack": "minimal" },
  "fusion": { "layout": "row", "modules": [] },
  "assets": {}
}
```

### B. Multi-Widget Bundle File (v1)

Put multiple widgets in `widgets` (up to 10) and optionally share `assets` at the top level:

```json
{
  "formatVersion": 1,
  "bundleName": "Amber Home Pack",
  "widgets": [
    {
      "name": "Clock & Weather",
      "kind": "fusion",
      "size": { "columns": 4, "rows": 2 },
      "style": { "pack": "glass" },
      "fusion": {
        "layout": "row",
        "modules": [
          { "id": "m1", "type": "clock", "config": { "use24Hour": false, "showDate": true } },
          { "id": "m2", "type": "weather", "config": { "city": "Bengaluru", "unit": "C" } }
        ]
      }
    },
    {
      "name": "Greeting Card",
      "kind": "fusion",
      "size": { "columns": 4, "rows": 2 },
      "style": { "pack": "minimal" },
      "fusion": {
        "layout": "row",
        "modules": [
          {
            "id": "m3",
            "type": "greeting",
            "config": { "name": "Amber", "message": "Make today count.", "assetId": "avatar" }
          }
        ]
      }
    }
  ],
  "assets": {
    "avatar": { "mimeType": "image/png", "dataBase64": "..." }
  }
}
```

---

## 3. Style Object (`style`)

| Field | Type | Default | Allowed / Notes |
| :--- | :--- | :--- | :--- |
| `pack` | `string` | `"minimal"` | `"match_phone"`, `"minimal"`, `"glass"`, `"neon"`, `"amoled"`, `"retro"` |
| `useWallpaperColors` | `boolean` | `false` | Uses Material You / wallpaper colors when `true` |
| `backgroundColor` | `string` | `"#FF111827"` | `#RRGGBB` or `#AARRGGBB` |
| `surfaceColor` | `string` | `"#FF1F2937"` | `#RRGGBB` or `#AARRGGBB` |
| `accentColor` | `string` | `"#FF38BDF8"` | `#RRGGBB` or `#AARRGGBB` |
| `textColor` | `string` | `"#FFF8FAFC"` | `#RRGGBB` or `#AARRGGBB` |
| `secondaryTextColor` | `string` | `"#FFCBD5E1"` | `#RRGGBB` or `#AARRGGBB` |
| `cornerRadiusDp` | `int` | `24` | `0..40` |
| `borderWidthDp` | `int` | `1` | `0..6` |
| `borderColor` | `string` | `"#33FFFFFF"` | `#RRGGBB` or `#AARRGGBB` |

---

## 4. Fusion Modules (`fusion.modules[]`)

Allowed `type` values (11 total):
`"clock"`, `"weather"`, `"battery"`, `"music"`, `"calendar"`, `"app_shortcuts"`, `"greeting"`, `"notes"`, `"todo"`, `"photos"`, `"step_count"`

| `type` | `config` Keys & Allowed Values |
| :--- | :--- |
| `clock` | `use24Hour` (bool), `showDate` (bool), `quote` (string, max 500) |
| `weather` | `city` (string, e.g. `"Bengaluru"`), `unit` (`"C"` or `"F"`) — powered by Open-Meteo + Room cache |
| `battery` | `showPercentage` (bool), `showChargingStatus` (bool), `showTemperature` (bool) |
| `app_shortcuts` | `packages` (comma-separated Android package names, max `4`, e.g. `"com.whatsapp,com.android.chrome"`) |
| `greeting` | `name` (string), `message` (string), `assetId` (optional key in `assets` for photo) |
| `photos` | `assetId` (key in `assets`), `caption` (string) |
| `notes` | `title` (string), `body` (string, max 500) |
| `todo` | `title` (string), `items` (newline-separated items, max 500) |
| `music` | `showAlbumArt` (bool), `showControls` (bool) |
| `calendar` | `maxEvents` (int), `showTime` (bool) |
| `step_count` | `dailyGoal` (int/string, e.g. `"8000"`) |

`tapAction` (optional on modules & layers):
- `type`: `"none"`, `"open_module_app"`, `"open_app_package"`, `"open_widgetverse"`
- `packageName`: required valid Android package name when `type == "open_app_package"`

---

## 5. Free-Form Layers (`freeform.layers[]`)

Allowed `type` values: `"text"`, `"shape"`, `"image"`, `"icon"`, `"progress_bar"`

Common fields: `id` (unique string), `type`, `x`, `y` (`0.0..1.0`), `width`, `height` (`0.02..1.0`), `rotation` (`-360..360`), `opacity` (`0..1`), `zIndex` (`0..1000`), `groupId` (nullable string), `locked` (bool), `hidden` (bool), `tapAction`.

Type-specific fields:
- `"text"`: `text`, `fontSizeSp` (`8..96`), `fontWeight` (`"normal"`, `"medium"`, `"bold"`), `textAlign` (`"start"`, `"center"`, `"end"`), `color`
- `"shape"`: `shapeType` (`"rect"`, `"rounded_rect"`, `"circle"`, `"pill"`), `fillColor`, `strokeColor`, `strokeWidthDp`, `cornerRadiusDp`
- `"image"`: `assetId` (must exist in `assets`), `scaleType`, `cornerRadiusDp`
- `"icon"`: `iconName` (`"clock"`, `"battery"`, `"music"`, `"weather"`, `"calendar"`, `"note"`, `"check"`, `"bolt"`, `"heart"`, `"star"`), `color`
- `"progress_bar"`: `progress` (`0.0..1.0`), `trackColor`, `indicatorColor`, `cornerRadiusDp`
