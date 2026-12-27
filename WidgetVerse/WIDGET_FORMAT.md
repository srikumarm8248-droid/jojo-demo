# WidgetVerse File Format Specification (`.wvjson`)

**Format Version:** `1`  
**File Extension:** `.wvjson`  
**MIME Types:** `application/vnd.widgetverse+json`, `application/json`  
**Encoding:** UTF-8 JSON  

`.wvjson` is a **pure data** format for sharing, importing, and exporting WidgetVerse widget designs. It contains **no executable code, no scripts, and no arbitrary URIs**.

---

## 1. Hard Limits & Validation Rules

Every `.wvjson` file is validated before preview or import. Files that break these rules are rejected with a clear, user-friendly error message:

| Rule | Limit |
| :--- | :--- |
| Max file size | **2 MB** (`2,097,152` bytes) |
| `formatVersion` | Must be `1` (integer) |
| `kind` | Must be `"fusion"` or `"freeform"` |
| `name` | Required, non-empty, max **80** characters |
| `description` | Optional, max **240** characters |
| `size.columns` | Integer `1..6` (typical: `2` or `4`) |
| `size.rows` | Integer `1..6` (typical: `2` or `4`) |
| `style.pack` | `"match_phone"`, `"minimal"`, `"glass"`, `"neon"`, `"amoled"`, or `"retro"` |
| `fusion.modules` | Required when `kind == "fusion"`; **1 to 3** modules |
| `freeform.layers` | Required when `kind == "freeform"`; **1 to 50** layers |
| `assets` | Optional map; max **10** images; each decoded image max **512 KB** |
| Allowed image MIME types | `"image/png"`, `"image/jpeg"`, `"image/webp"` |
| Color format | Hex string `#RRGGBB` or `#AARRGGBB` |
| Text fields | Max **500** characters |
| Tap actions | Declarative only (`"none"`, `"open_module_app"`, `"open_app_package"`, `"open_widgetverse"`) |

---

## 2. Top-Level Structure

```json
{
  "formatVersion": 1,
  "id": "optional-uuid-or-slug",
  "name": "Morning Focus",
  "description": "Clock, weather, and daily to-do in one 4x2 widget.",
  "kind": "fusion",
  "size": {
    "columns": 4,
    "rows": 2
  },
  "style": {
    "pack": "glass",
    "useWallpaperColors": false,
    "backgroundColor": "#CC1A1D26",
    "surfaceColor": "#33FFFFFF",
    "accentColor": "#7DD3FC",
    "textColor": "#F8FAFC",
    "secondaryTextColor": "#CBD5E1",
    "cornerRadiusDp": 24,
    "borderWidthDp": 1,
    "borderColor": "#44FFFFFF"
  },
  "fusion": {
    "layout": "row",
    "modules": []
  },
  "freeform": null,
  "assets": {}
}
```

### Top-Level Fields

| Field | Type | Required | Description |
| :--- | :--- | :--- | :--- |
| `formatVersion` | `int` | Yes | Must be `1`. |
| `id` | `string` | No | Optional identifier. A new local ID is generated on import if needed. |
| `name` | `string` | Yes | Display name of the widget (1–80 chars). |
| `description` | `string` | No | Short description (max 240 chars). |
| `kind` | `string` | Yes | `"fusion"` or `"freeform"`. |
| `size` | `object` | Yes | `{ "columns": 1..6, "rows": 1..6 }`. |
| `style` | `object` | Yes | Visual theme and color overrides. |
| `fusion` | `object` | If `kind == "fusion"` | Fusion widget configuration (1–3 modules). |
| `freeform` | `object` | If `kind == "freeform"` | Free-form canvas configuration (1–50 layers). |
| `assets` | `object` | No | Embedded Base64 images keyed by `assetId`. |

---

## 3. Style Object (`style`)

| Field | Type | Default | Description |
| :--- | :--- | :--- | :--- |
| `pack` | `string` | `"minimal"` | `"match_phone"`, `"minimal"`, `"glass"`, `"neon"`, `"amoled"`, `"retro"` |
| `useWallpaperColors` | `boolean` | `false` | When `true`, uses Material You / wallpaper colors on the device. |
| `backgroundColor` | `string` | Pack default | `#RRGGBB` or `#AARRGGBB` |
| `surfaceColor` | `string` | Pack default | `#RRGGBB` or `#AARRGGBB` |
| `accentColor` | `string` | Pack default | `#RRGGBB` or `#AARRGGBB` |
| `textColor` | `string` | Pack default | `#RRGGBB` or `#AARRGGBB` |
| `secondaryTextColor` | `string` | Pack default | `#RRGGBB` or `#AARRGGBB` |
| `cornerRadiusDp` | `int` | `24` | `0..40` |
| `borderWidthDp` | `int` | `1` | `0..6` |
| `borderColor` | `string` | `"#00000000"` | `#RRGGBB` or `#AARRGGBB` |

---

## 4. Fusion Widgets (`fusion`)

A fusion widget combines **1 to 3** modules in a single widget.

```json
"fusion": {
  "layout": "row",
  "modules": [
    {
      "id": "mod-clock",
      "type": "clock",
      "weight": 1,
      "tapAction": { "type": "open_module_app" },
      "config": {
        "showSeconds": false,
        "use24Hour": false,
        "showDate": true,
        "quote": "Small steps every day."
      }
    }
  ]
}
```

- `layout`: `"row"` (side-by-side), `"column"` (stacked), or `"grid"` (1 large + 2 small).
- `modules`: Array of **1 to 3** module objects:
  - `id`: Unique string within the widget (max 80 chars).
  - `type`: One of the 10 supported module types below.
  - `weight`: Positive number `0.25..4.0` (relative size).
  - `tapAction`: Optional tap behavior (`{ "type": "open_module_app" }`).
  - `config`: Key-value map of strings/booleans/numbers for that module.

### Supported Fusion Module Types & Config Keys

| `type` | Permission Needed | Supported `config` Keys |
| :--- | :--- | :--- |
| `clock` | None | `use24Hour` (bool), `showDate` (bool), `quote` (string, optional quote text) |
| `weather` | Optional `COARSE_LOCATION` (only if `useLocation=true`) | `city` (string), `unit` (`"C"` or `"F"`), `useLocation` (bool) |
| `battery` | None | `showPercentage` (bool), `showChargingStatus` (bool), `showTemperature` (bool) |
| `music` | Optional Notification Access (when enabled) | `showAlbumArt` (bool), `showControls` (bool) |
| `calendar` | `READ_CALENDAR` (only when added) | `maxEvents` (1..3), `showTime` (bool) |
| `app_shortcuts` | None | `packages` (comma-separated Android package names, max 4) |
| `notes` | None | `title` (string), `body` (string, max 500 chars) |
| `todo` | None | `title` (string), `items` (newline-separated items, max 500 chars) |
| `photos` | None (uses Photo Picker) | `assetId` (string referencing `assets`), `caption` (string) |
| `step_count` | `ACTIVITY_RECOGNITION` (Android 10+, only when added) | `dailyGoal` (int, default `8000`) |

---

## 5. Free-Form Widgets (`freeform`)

A free-form widget renders **1 to 50** positioned layers on a normalized canvas (`0.0` to `1.0` coordinates, so it scales cleanly to any widget size).

```json
"freeform": {
  "canvasWidth": 400,
  "canvasHeight": 200,
  "layers": [
    {
      "id": "layer-1",
      "type": "shape",
      "x": 0.04,
      "y": 0.08,
      "width": 0.92,
      "height": 0.84,
      "rotation": 0,
      "opacity": 1.0,
      "zIndex": 0,
      "groupId": null,
      "shapeType": "rounded_rect",
      "fillColor": "#1E293B",
      "strokeColor": "#38BDF8",
      "strokeWidthDp": 2,
      "cornerRadiusDp": 20
    },
    {
      "id": "layer-2",
      "type": "text",
      "x": 0.10,
      "y": 0.25,
      "width": 0.80,
      "height": 0.50,
      "text": "Stay focused.",
      "fontSizeSp": 20,
      "fontWeight": "bold",
      "textAlign": "center",
      "color": "#F8FAFC"
    }
  ]
}
```

### Supported `layer.type` Values

- `"text"`: `text`, `fontSizeSp` (`8..96`), `fontWeight` (`"normal"`, `"medium"`, `"bold"`), `textAlign` (`"start"`, `"center"`, `"end"`), `color`
- `"shape"`: `shapeType` (`"rect"`, `"rounded_rect"`, `"circle"`, `"pill"`), `fillColor`, `strokeColor`, `strokeWidthDp`, `cornerRadiusDp`
- `"image"`: `assetId` (must exist in `assets`), `scaleType` (`"crop"`, `"fit"`), `cornerRadiusDp`
- `"icon"`: `iconName` (`"clock"`, `"battery"`, `"music"`, `"weather"`, `"calendar"`, `"note"`, `"check"`, `"bolt"`, `"heart"`, `"star"`), `color`
- `"progress_bar"`: `progress` (`0.0..1.0`), `trackColor`, `indicatorColor`, `cornerRadiusDp`

### Common Layer Fields

- `id` (string, required), `type` (string, required)
- `x`, `y` (`0.0..1.0`), `width`, `height` (`0.02..1.0`)
- `rotation` (`-360.0..360.0`), `opacity` (`0.0..1.0`), `zIndex` (`0..1000`)
- `groupId` (optional string), `locked` (bool), `hidden` (bool)
- `tapAction`: `{ "type": "none" | "open_widgetverse" | "open_app_package", "packageName": "optional.pkg" }`

---

## 6. Embedded Images (`assets`)

To keep a widget design in **one portable `.wvjson` file**, images are stored in `assets`:

```json
"assets": {
  "hero-photo": {
    "mimeType": "image/png",
    "dataBase64": "iVBORw0KGgoAAAANSUhEUgAAAAEAAAAB..."
  }
}
```

- `mimeType` must be `"image/png"`, `"image/jpeg"`, or `"image/webp"`.
- `dataBase64` must be valid Base64 (no `data:...;base64,` prefix required, though stripped if standard) and decode to **≤ 512 KB**.
- Total number of entries in `assets` must be **≤ 10**.
