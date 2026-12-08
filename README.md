# Inkora

Inkora is an Android floating annotation and screenshot app with a pixel-retro interface. Draw over other apps, add text and visual tools, then save the screen to a chosen folder and session.

## Contents

- [Highlights](#highlights)
- [Install and permissions](#install-and-permissions)
- [Floating orb gestures](#floating-orb-gestures)
- [Save controls and files](#save-controls-and-files)
- [Annotation toolbar](#annotation-toolbar)
- [More Tools](#more-tools)
- [Floating gallery and preview](#floating-gallery-and-preview)
- [Build and test](#build-and-test)
- [GitHub Actions release](#github-actions-release)
- [Project layout](#project-layout)

## Highlights

- Draw and annotate over other apps with an always-available floating toolbar.
- Use pressure-aware brushes, custom brush presets, shapes, a laser pointer, and multiple eraser modes.
- Add text, sticky notes, stickers, timestamps, images, and a movable fill tool.
- Add speed and taper ink effects, study tape, a ruler, zoom/pan, pressure curves, and focus mode.
- Place a floating stopwatch or countdown widget on screen.
- Save captures as PNG, WEBP, or JPG into named sessions and browse them in a floating gallery.
- Choose whether the toolbar's Save action includes the status bar or crops it from the saved image.

### Gesture quick reference

| Control | Single tap | Quick double tap | Long press |
| --- | --- | --- | --- |
| **Floating orb** | Open the annotation toolbar. | Capture the full screen with the current save settings. | Open save, session, format, Gallery, and Files controls. |
| **Toolbar SAVE** | Save the regular full-screen image, including the status bar. | Save with the top status-bar area cropped. | — |
| **Toolbar ERASE** | Select the eraser. | Clear all annotations. | — |
| **Toolbar EYE** | Hide annotations and pause annotation input; use the floating eye control to restore them. | Toggle finger-input blocking; tap the crossed-out finger badge to restore finger passthrough. | — |
| **Toolbar hide (`>>`)** | Collapse the toolbar and keep the canvas active. | — | Flip between horizontal and vertical toolbar layouts. |
| **Active shortcut above MORE** | Turn off/toggle the corresponding More tool, reset zoom, or toggle FloatCalc, depending on the shortcut. | — | — |
| **Timer/countdown preview** | — | — | Drag to place the floating widget at the chosen position. |

## Install and permissions

Inkora targets Android 7.0 (API 24) and later. The setup flow requests the permissions needed for the selected capture mode:

- **Android 11 (API 30) and later:** enable Inkora's accessibility service for screen capture and accessibility overlays.
- **Android 7–10 (API 24–29):** grant **Display over other apps** permission and approve Android's MediaProjection screen-capture prompt.
- **Notifications:** Android 13 and later may request notification permission so the foreground capture service can run.
- **All Files Access:** the setup flow offers this optional permission for managing session folders and deleting captures. You can skip it.
- **Save folder:** optionally choose a folder through Android's system folder picker. If no valid folder access is available, captures use Inkora's default Pictures location.

Follow the in-app prompts when enabling the floating tools. The floating tools automatically hide on the lock screen. You can turn them on or off from Inkora's Quick Settings tile or notification controls.

## Floating orb gestures

The orb is the small floating shutter shown over other apps.

| Gesture | Action |
| --- | --- |
| **Single tap** | Open the floating annotation toolbar. |
| **Quick double tap** | Capture the full screen and save it using the current session, folder, and format. |
| **Hold for about 440 ms** | Open the control panel for save location, session, format, Gallery, and Files. |
| **Drag and release** | Move the orb. Releasing near the left or right screen edge docks it there; otherwise it stays at the chosen position. |

Moving the orb cancels tap actions. The control panel also contains an Inkora guide with gesture tips.

## Save controls and files

Long-press the orb to open the control panel:

- **Save location:** choose a folder using Android's folder picker.
- **Current session:** create a named session. Inkora keeps a separate shot counter for each session.
- **Capture format:** choose PNG, WEBP, or JPG.
- **Gallery:** open captures in the floating gallery.
- **Google Files:** open the current session's folder in a compatible Files app, when available.
- **Guide:** review the gesture guide from the control panel's info button.

Saved names use a numbered pattern such as `Session_Name_001.png`. With a valid selected folder, Inkora saves into a session subfolder there. Otherwise it uses the default `Pictures/Inkora/<session>` location.

### Save button gestures

The toolbar's **SAVE** button has two capture modes:

- **Single tap:** save the regular full-screen capture, including system UI such as the status bar.
- **Quick double tap:** crop the top status-bar inset from the saved image (including the display-cutout safe area where applicable). The screenshot is cropped after capture; the screen layout itself is not changed.

Both modes save to the same current folder and session, use the same selected format and shot numbering, and capture the annotations while hiding the toolbar chrome. A single tap is dispatched after the double-tap recognition window has passed. Only the top status-bar inset is cropped; other system UI remains as captured.

The orb's quick double tap is separate: it performs the regular full-screen capture.

## Annotation toolbar

The toolbar can be moved and docked vertically or horizontally. Its main controls are:

| Tool | What it does |
| --- | --- |
| **Brush** | Choose from the brush catalog and variants; adjust size, opacity, pressure response, and available brush-specific controls. Save, reset, and delete custom presets. Pen brushes also offer Neon and Scale options. |
| **Erase** | Select Pixel, Stroke, or Lasso erasing; adjust diameter where applicable and enable auto-deselect. Double-tap **ERASE** to clear all annotations. |
| **Laser** | Draw a temporary presentation pointer as a trail, spotlight dot, or dashed line; configure its color and fade. |
| **Shapes** | Place shapes with configurable line style, width, and fill. |
| **Lasso** | Select annotation content for selection actions. |
| **Sticky** | Create a sticky note and edit its text, paper color, and text size. |
| **Color** | Choose a color from swatches or the spectrum; use the screen color sampler where available. |
| **Save** | Save a screenshot. See [Save button gestures](#save-button-gestures). |
| **More** | Open the additional tools listed below. |
| **Undo / Redo** | Move backward or forward through annotation changes. |
| **Eye** | Single tap hides annotations and pauses annotation input; use the floating eye control to restore them. Double-tap toggles finger-input blocking. When enabled, finger touches are blocked instead of passing through to the app underneath, a crossed-out finger badge appears above Eye, and stylus input continues to work. Double-tap Eye again or tap the badge to restore normal finger passthrough. |

If Brush, Erase, or Lasso is not active, its first tap selects it and the next tap opens its settings; tapping an already active one toggles its settings dialog. Selecting Shapes or Laser opens its settings immediately. Color opens the color picker; Sticky creates a note and opens its editor. The toolbar's hide control has two gestures: **single tap** collapses the toolbar while leaving the annotation canvas active; **long press** flips the toolbar between horizontal and vertical. Use the grip to move it. The stylus status pill toggles the stylus-pointer overlay.

## More Tools

Open **MORE** from the toolbar to access these groups:

### Insert & Content

- **Text:** place formatted text with Sans, Serif, or Mono font, size, bold, italic, underline, and alignment options.
- **Insert:** add an image from Photos, a sticky note, a sticker, or a date/time stamp.
- **Stickers:** choose a sticker to place on the annotation canvas.
- **Fill:** configure and use the fill tool on the canvas.

### Time Tools

- **Timer:** place a stopwatch that counts upward.
- **Countdown:** set hours, minutes, and seconds, then place the countdown.
- In either dialog, hold and drag the preview to position the widget or choose **Place at center**. The floating widget can be dragged, started or paused, reset, and closed. A finished countdown is visibly marked.

### Ink Tools

- **Speed:** configure a speed-responsive stroke, including width, sensitivity, thinning, smoothing, and top speed.
- **Taper:** configure tapered strokes, including width, sensitivity, thinning, smoothing, and tip width.
- **Tape:** configure the study tape's layout, pattern, width, and color. Draw it over notes to cover them; tap covered tape to peel or restore it. Use the lasso to select tape, then move, resize, recolor, copy, duplicate, or delete it with the selection actions. The dialog also provides reveal-all and cover-all actions.
- Active More tools show a shortcut above **MORE**: **Fill** returns to the previous tool; **Ruler** toggles the ruler off; **Zoom** resets to 100%; **Focus** exits focus mode; **Speed**, **Taper**, and **Tape** return to the previous tool; **Calculator** sends FloatCalc its toggle command. The Calculator shortcut is shown according to Inkora's tap-driven state and is removed on the next toggle tap. Existing lasso selections and their selection actions remain available while Speed, Taper, or Tape is active.

### View & Assist

- **Ruler:** show or hide the on-screen ruler.
- **Zoom:** configure canvas zoom and pan mode; reset to 100% when needed.
- **Pressure:** enable and edit response curves for pressure, velocity, and tilt, with presets or a custom curve.
- **Gestures:** toggle finger drawing and hold-to-straighten. Configure primary/secondary stylus barrel clicks for None, Switch Eraser, Previous Tool, Lasso, Undo, Redo, or Pen/Brush; configure a held stylus button for None, Erase, or Lasso.
- **Focus:** toggle focus mode.

### Utilities

- **Paste:** paste available clipboard content.
- **Clear All:** open the clear-all confirmation dialog.
- **Calculator:** toggle the external FloatCalc floating calculator directly over Inkora. Its shortcut appears above **MORE** while active; tap it again to hide the calculator. FloatCalc must be installed, and it handles its own overlay permission request.

## Floating gallery and preview

- After saving, a quick preview appears temporarily. Open it to view the capture; the preview also offers delete and share actions.
- Open **Gallery** from the orb control panel to browse images in the selected gallery folder.
- The gallery grid floats over other apps and can be moved or resized. Select an image to open the floating viewer. In the viewer, **pinch** to zoom, **double-tap** to zoom in or reset, and drag to pan while zoomed. At the default zoom, swipe horizontally to change images; hold-drag or drag vertically to move the viewer. The viewer can also be resized, and its delete action removes the current image.
- The gallery folder is a browsing setting and is separate from the capture save folder.

## Build and test

The project is an Android application built with Kotlin, Jetpack Compose, Android's MediaProjection/Accessibility APIs, and Jetpack Ink rendering components.

Requirements for a local development build:

- JDK 21
- Android SDK/platform and build tools required by the Gradle project
- A release keystore and credentials for a signed release APK

Build the signed release APK from the repository root:

```bash
bash ./build.sh
```

The script writes `Inkora-release.apk` to the repository root. Supply signing credentials through the build script's supported environment variables; never commit keystores or credentials.

Run the unit tests with:

```bash
./gradlew :app:testDebugUnitTest
```

## GitHub Actions release

The [release workflow](./.github/workflows/build-release-apk.yml) runs on pushes to `main` and can also be started manually from the Actions tab. It builds and signs the release APK, uploads `Inkora-release.apk` as a workflow artifact, and creates a GitHub Release.

Configure these repository Actions secrets for signing:

- `INKORA_KEYSTORE_BASE64`
- `INKORA_STORE_PASSWORD`
- `INKORA_KEY_PASSWORD`

The keystore is decoded only into the runner's temporary directory. Do not put secret values in this README, source code, or workflow logs.

## Project layout

- `app/src/main/java/com/example/annotation/` — annotation models, brush catalog, ink engine, geometry, and rendering.
- `app/src/main/java/com/example/ui/` — Compose toolbar, dialogs, floating controls, and retro UI components.
- `app/src/main/java/com/example/service/` — floating services, capture pipeline, overlay lifecycle, and preview/gallery presentation.
- `app/src/main/java/com/example/data/` — capture preferences, file storage, gallery access, and settings models.
- `app/src/test/java/` — Robolectric unit tests.
- `build.sh` — signed release APK build and verification script.
- `.github/workflows/build-release-apk.yml` — GitHub Actions release build.
