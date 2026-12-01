# Study guide: the photo app (camera + editor)

This guide covers only the **camera / photo editing assignment**: the FoxCam app and the photo studio
built into the CV app. Read it top to bottom once, then use sections 8–10 to practise before the defence.

---

## 1. The big picture

```
:photostudio   library – ALL camera, editor, ML Kit and history code lives here
:foxcam        app "FoxCam" (lt.vilniustech.gsk.mkdf_23_3.foxcam) – just shows the studio
:app           CV card app – opens the same studio from Home ("Photo studio")
:designsystem  shared "space fox" theme
```

**Why a library module?** The editor is written once. FoxCam (`foxcam/.../MainActivity.kt`) is only a few lines:
it calls `PhotoStudio(StudioConfig(stamp = ..., album = "FoxCam"))`. The CV app calls the same function with one
extra option (*Use as profile photo*). Same code, different configuration.

**Tech:** Kotlin, Jetpack Compose, ViewModel, Navigation Compose, **CameraX**, **Google ML Kit** face detection,
Room (history), MediaStore (gallery), FileProvider + Intent (email).

### 30-second pitch

> **EN:** "FoxCam is a selfie app with its own camera inside the app. After taking a photo you can retake it or
> edit it: add stickers from image files, greeting text, a stylish frame you can move and resize, draw with your
> finger in any colour and width, and apply filters like sepia, black & white and sharpen. Everything can be
> undone, saved to the gallery, and emailed – the email version automatically gets my name, surname and group.
> Extras: a fox face filter with ML Kit, undo/redo, photo history with favourites and categories, and the same
> studio is built into my business card app."
>
> **LT:** „FoxCam – asmenukių programėlė su kamera pačioje programėlėje. Nusifotografavus galima fotografuoti iš
> naujo arba redaguoti: uždėti objektus iš paveikslėlių failų, sveikinimo tekstą, stilizuotą rėmelį, kurį galima
> tempti ir keisti dydį, piešti pirštu pasirinkta spalva ir storiu, taikyti filtrus – sepiją, nespalvotą,
> ryškinimą. Viską galima atšaukti, išsaugoti galerijoje ir išsiųsti el. paštu – tada automatiškai uždedamas mano
> vardas, pavardė ir grupė. Papildomai: lapės veido filtras su ML Kit, atšaukimas/pakartojimas, nuotraukų istorija
> su žymėmis ir kategorijomis, o ta pati studija integruota į vizitinės kortelės programėlę.“

---

## 2. Requirements → where they are

Paths are inside `photostudio/src/main/java/lt/vilniustech/gsk/mkdf_23_3/photostudio/`.

| Requirement | How | File |
|---|---|---|
| Camera controlled **from my app**, take-photo button | CameraX preview + shutter, front/back, 3/10 s timer | `camera/CameraScreen.kt` |
| Show the photo, retake or use it | Review screen with *Retake* / *Use photo* | `camera/ReviewScreen.kt`, `PhotoStudio.kt` |
| Edit mode with tools | Toolbar: Move, Draw, Stickers, Text, Frame, Colour, Filter, Fox | `editor/EditorScreen.kt` |
| Email with name, surname, group added automatically | `drawStamp` band, then `ACTION_SEND` via FileProvider | `editor/Rendering.kt`, `io/PhotoStorage.kt` |
| Glasses, bunny ears… **from image files** | PNGs in `res/drawable-nodpi/sticker_*.png` | `editor/EditorModel.kt` (`Sticker`) |
| Greeting text | Dialog with presets or own text | `EditorScreen.kt` (`TextDialog`) |
| Stylized frame, movable, resizable | 3 styles: Classic, Neon, Fox corners | `Rendering.kt` (`drawFrameLayer`) |
| Draw with finger | `pointerInput` + `awaitEachGesture` → `Path` | `EditorScreen.kt` (`EditorCanvas`) |
| Colour and line width | 8-colour palette + width slider | `EditorScreen.kt` (`PanelContent`) |
| Filters (sepia, B&W, sharpen) | `ColorMatrix` + 3×3 convolution (+ Fox glow, Night) | `Rendering.kt` (`applyFilter`, `sharpen`) |
| Save all changes to a file | Full-resolution re-render → MediaStore `Pictures/FoxCam` | `Rendering.kt` (`renderDocument`), `io/PhotoStorage.kt` |
| *(+1)* ML Kit | Fox ears + nose placed on detected faces | `face/FoxFace.kt` |
| *(+1)* Undo/redo | Immutable snapshots, 50 steps, unit tests | `editor/EditorModel.kt` (`EditHistory`) |
| *(+1)* Integrated into the CV app | `StudioConfig.onUseAsProfilePhoto` | `PhotoStudio.kt`, `app/.../ui/CvApp.kt` |
| *(+1)* History + favourites + categories | Room table of gallery URIs | `history/` |

---

## 3. Concepts you must be able to explain

| Concept | Plain explanation | Where |
|---|---|---|
| **Compose + state** | Screens are `@Composable` functions describing UI for the current state. When a `mutableStateOf` value changes, Compose re-runs (recomposes) the functions that read it. | `StudioViewModel` (`var captured by mutableStateOf`) |
| **`remember`** | Keeps a value across recompositions of the same screen. Key to the bug fix in section 7. | `PhotoStudio.kt` |
| **ViewModel** | One `StudioViewModel` for the whole studio: photo, document, history, tool, colour. Survives rotation. | `StudioViewModel.kt` |
| **Coroutines** | Heavy work (rendering, saving, ML Kit, filters) runs on background threads: `viewModelScope.launch`, `withContext(Dispatchers.Default)`. UI never freezes. | `StudioViewModel.kt` (`runBusy`) |
| **Navigation Compose** | `NavHost` with routes `camera`, `review`, `editor`, `history`. | `PhotoStudio.kt` |
| **Runtime permission** | `CAMERA` is "dangerous": declared in the manifest **and** asked at runtime. | `CameraScreen.kt` |
| **Lifecycle** | CameraX is bound to the screen's lifecycle, so the camera stops automatically when you leave. | `CameraScreen.kt` |
| **FileProvider** | Gives the email app temporary read access to my private file through a `content://` URI. | `io/PhotoStorage.kt` |
| **MediaStore** | Android's gallery database; apps add images without needing storage permission (Android 10+). | `io/PhotoStorage.kt` |

---

## 4. Camera – `camera/CameraScreen.kt`, `ReviewScreen.kt`

**What happens step by step:**
1. **Permission.** If `CAMERA` isn't granted, the screen asks for it; if refused, an explanation card with a button.
2. **Preview.** CameraX's `PreviewView` is a classic Android View, embedded in Compose with `AndroidView`.
   `FIT_CENTER` so the preview shows exactly what will be captured.
3. **Use cases.** `Preview` (live image) + `ImageCapture` (photo, max ~2048×1536 via `ResolutionSelector`) are bound with
   `cameraProvider.bindToLifecycle(lifecycleOwner, selector, preview, imageCapture)`.
   Switching camera = `unbindAll()` and bind again with the other `CameraSelector`. If a device lacks one camera, it falls back.
4. **Timer.** 0 / 3 / 10 s countdown – handy for selfies at arm's length or in a mirror.
5. **Capture.** `takePicture` returns an `ImageProxy` in memory (no temporary file). Then on a background thread:
   - rotate by `imageInfo.rotationDegrees` (the sensor is sideways in most phones),
   - **mirror front-camera photos** so they look like the preview,
   - scale to max 2048 px (`scaledToMax`) to save memory.
6. **Review.** Shows the photo: *Retake* → back to camera; *Use photo* → editor.
7. **Cleanup.** `DisposableEffect { onDispose { provider?.unbindAll() } }` releases the camera.

> **Q: Why CameraX and not the camera intent?** The task says the camera must be controlled from my app.
> CameraX also hides differences between phone manufacturers and handles the lifecycle.

---

## 5. The editor

### 5.1 Data model – the most important idea (`editor/EditorModel.kt`)
The photo is **never modified** while editing. Everything added is a **layer**:

```kotlin
sealed interface Layer        // Stroke (drawing), Image (sticker), Text, Frame
data class EditorDoc(val filter: PhotoFilter, val layers: List<Layer>)
```
- `sealed interface` = a fixed set of layer types; `when (layer)` must handle every type, the compiler checks it.
- Positions and sizes are **relative to the photo (0..1)**, not screen pixels. The same document is drawn small on
  screen and at full resolution when saving, and everything lands in the same place.
- `EditorDoc` is **immutable** (`data class` + `copy`): every change makes a new document. That's what makes undo easy.

### 5.2 Gestures (`EditorScreen.kt`, `EditorCanvas`)
- **Draw mode:** finger down → new `Stroke` with current colour & width; every move adds a point; finger up → done.
- **Move mode:** `hitTest` finds the touched layer (frames only near their edge, so things inside can still be touched);
  `calculatePan()`, `calculateZoom()`, `calculateRotation()` give one-finger drag and two-finger pinch/rotate.
- Selected layer gets a dashed outline, a size slider and a delete button. Colour/width changes apply to the selected layer too.

### 5.3 Undo / redo (+1) – `EditHistory`
- Two stacks: **past** and **future**. `commit(newDoc)`: current → past, future cleared. `undo`: current → future, pop past.
  `redo`: the opposite. Limit 50 steps.
- **A whole drag = one step:** during a gesture → `preview()` (screen updates, no history); at the end → `endGesture()`
  saves one step. Otherwise moving a sticker would create hundreds of undo steps.
- Unit tests: `photostudio/src/test/.../EditHistoryTest.kt` – 6 tests (e.g. `wholeDragIsOneUndoStep`, `newCommitClearsRedo`).

### 5.4 Drawing it – `editor/Rendering.kt`
- `drawLayers()` draws photo + layers in order (later layers on top) on a Compose `Canvas`.
- Frames: Classic (double border), Neon (glowing gradient), Corners (fox-style corner brackets).

### 5.5 Filters
- **Sepia / B&W:** `ColorMatrix` – a 4×5 matrix that computes new R,G,B,A from old ones for every pixel.
  B&W = `setSaturation(0f)`: every channel becomes the same weighted mix (≈ 0.21 R + 0.72 G + 0.07 B),
  because our eyes see green as brightest.
- **Sharpen:** 3×3 convolution. For each pixel: `5 × centre − up − down − left − right`, clamped to 0..255.
  Flat areas stay the same (5−4 = 1×), edges get stronger. Runs on a background thread.
- The filter is applied once to make a preview bitmap; layers are drawn on top, so filters don't recolour stickers.

### 5.6 Save – "save all changes to a file"
- `renderDocument()` draws the **same layers** onto a new full-resolution bitmap with `CanvasDrawScope` (off the main thread).
  It is a re-render, **not a screenshot**, so quality is the original photo's quality.
- `saveToGallery()` inserts into MediaStore with `RELATIVE_PATH = Pictures/FoxCam` and `IS_PENDING = 1`, writes the JPEG,
  then sets `IS_PENDING = 0` so the gallery never shows a half-written file. On Android 9 and older it asks for storage permission.
- The saved photo is also added to the history (section 6.3).

### 5.7 Email with name, surname, group
- `render(stamp)` = the same render plus `drawStamp()`: a dark band with **"Dovydas Gencevičius · MKDF23/3"**.
  The user doesn't do anything – it's added automatically, and only to the emailed copy (saved photos stay clean).
- `sendByEmail()`: JPEG into the cache folder → `FileProvider` URI → `Intent.ACTION_SEND` with the attachment,
  subject and text. A `mailto:` **selector** limits the choice to email apps; if none answers, falls back to the share sheet.

---

## 6. Extras (+1 each)

### 6.1 ML Kit fox filter – `face/FoxFace.kt`
1. Tap 🐾 **Fox** (end of the toolbar) → `StudioViewModel.foxify()`.
2. ML Kit `FaceDetector` (accurate mode, all landmarks) runs **on the device**; the model is bundled in the app,
   so it works offline and the photo is never uploaded.
3. For each face ML Kit returns: bounding box, `NOSE_BASE` landmark, `headEulerAngleZ` (head tilt).
4. My code: compute the head's "up" direction from the tilt (`sin`/`cos`), put **ears** above the head along it, the
   **nose with whiskers** on the nose landmark, both rotated by the tilt and sized from the face width.
5. They are added as **normal sticker layers in one undo step** → can be moved, resized, deleted, undone, saved, emailed.

> Say: "ML Kit gives me geometry; my code decides where the fox parts go. Because they're ordinary layers, the
> fox filter automatically works with everything else."

### 6.2 Undo/redo – section 5.3.

### 6.3 History with favourites and categories – `history/`
- Room table `SavedPhoto`: gallery **URI**, date, favourite, category (Selfie / Mirror / Fun / Other).
  Only the link is stored, not the image (the image is in the gallery).
- Category is guessed: front camera → Selfie, back camera → Mirror; user can change it.
- Grid with filter chips (All / ★ / categories); tap → open in editor again, star, change category, delete.

### 6.4 Integration into the CV app
```kotlin
data class StudioConfig(
    val stamp: String,                                     // name on emailed photos
    val album: String,                                     // Pictures/<album>
    val onUseAsProfilePhoto: ((Bitmap) -> Unit)? = null,   // only the CV app sets this
)
```
The CV app passes `onUseAsProfilePhoto`, so the editor shows the *Use as profile photo* button and the photo
becomes the card photo. FoxCam passes `null` → no button.

---

## 7. A real bug I fixed (good defence story)

**Symptom:** *Use photo* behaved like *Retake*; *Retake* threw me out of the studio.

**Cause:** the Review screen read `vm.captured` live. *Use photo* gives the photo to the editor and clears
`captured`. Compose recomposed the Review screen while it was still animating out → it saw "no photo" → my
safety code called `popBackStack()` → back to camera. *Retake* cleared it **and** popped, so the safety code popped
a second time → left the studio.

**Fix (`PhotoStudio.kt`):**
```kotlin
val captured = remember { vm.captured }                 // read once when the screen opens
val retake = dropUnlessResumed { nav.popBackStack() }   // ignore taps while the screen is leaving
```
**Lesson:** a Compose screen can still recompose during its exit animation, so it must not react to state the
*next* screen changes; and navigation buttons should ignore double taps.

---

## 8. Questions the teacher may ask

1. **How does your app control the camera?** CameraX: `Preview` + `ImageCapture` bound to the lifecycle; my own shutter button calls `takePicture`.
2. **Why are front-camera photos mirrored?** So the saved photo matches the mirrored preview people expect from a selfie.
3. **How do stickers come from image files?** PNGs in `res/drawable-nodpi` (no rescaling by screen density), decoded once and cached.
4. **How can the frame be moved and resized?** It's a layer with position/size; drag moves it, pinch or slider resizes it.
5. **How is drawing stored?** As a list of points + colour + width (a `Stroke` layer), not as pixels – so it can be undone and re-rendered sharply.
6. **How do filters work?** Colour matrix for sepia/B&W, convolution kernel for sharpen.
7. **Why doesn't saving lose quality?** Re-render at full resolution from relative coordinates, not a screen capture.
8. **How is the name added to emails?** `drawStamp` during the email render – automatic, only on the emailed copy.
9. **How does undo work?** Immutable document snapshots in two stacks; a drag counts as one step; tested with unit tests.
10. **Does ML Kit send the photo to Google?** No, on-device with a bundled model.
11. **What happens if the user denies the camera permission?** An explanation card with a button to ask again; no crash.
12. **How is the studio reused in two apps?** Library module + `StudioConfig` parameters.
13. **Where are saved photos?** Gallery, `Pictures/FoxCam` (or `Pictures/CvCard` from the CV app), via MediaStore.
14. **What would you improve?** Live fox filter on the camera preview, more ML Kit effects (contours, smile detection), UI tests.

---

## 9. Demo script (about 2–3 minutes)

1. Open **FoxCam** → camera asks permission → live preview. Switch front/back, show the 3 s timer.
2. Take a selfie → **Retake** → take again → **Use photo**.
3. 🐾 **Fox** → ears and nose on the face; move the ears a bit.
4. **Stickers** → glasses; pinch to resize and rotate.
5. **Text** → "Su gimtadieniu!"; **Frame** → Neon; drag its edge, resize.
6. **Draw** → pick colour and width, draw a heart.
7. **Filter** → Sepia, B&W, Sharpen.
8. **Undo** a few times, **Redo**.
9. **Save** → open the Gallery to show `Pictures/FoxCam`. **History** → star it, change category.
10. **Email** → show the attachment has the name band.
11. Open the CV app → **Photo studio** → *Use as profile photo* → Home shows the new photo.

---

## 10. Practise by changing code

Do one at a time, run, then **Git → Rollback** if you don't want to keep it.

1. **Easy:** add a greeting preset (`studio_greeting_*` in both `photostudio/.../strings.xml`, list in `TextDialog`).
2. **Easy:** add a 9th colour to the palette in `EditorScreen.kt`.
3. **Medium:** new filter "Cold" in `PhotoFilter` with a `ColorMatrix` that boosts blue – see the filter list update itself.
4. **Medium:** change the timer options from 3/10 s to 2/5/10 s in `CameraScreen.kt`.
5. **Harder:** in `FoxFace.foxLayers`, make the ears 20% bigger and add `Sticker.GLASSES` between
   `FaceLandmark.LEFT_EYE` and `RIGHT_EYE`.
6. **Read a test:** open `EditHistoryTest.kt`, read `wholeDragIsOneUndoStep`, explain it out loud.

**Debugging tip:** put a breakpoint (click left of a line number) in `StudioViewModel.foxify()`, run with
**Debug ▶**, tap Fox and look at `faces`, `headEulerAngleZ` and the layer positions.
