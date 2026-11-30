# Study guide: how my apps work and how to explain them

This guide helps me understand and present both assignments:
**Vizitinė kortelė (CV Card)** and **FoxCam (photo editor)**.
Read it top to bottom once, then use sections 6–8 to practise before the defence.

---

## 1. The big picture (start every explanation here)

There are **two apps in one Android Studio project**, split into 4 Gradle modules:

```
:app           CV business card app       lt.vilniustech.gsk.mkdf_23_3.dovydas
:foxcam        camera + photo editor app  lt.vilniustech.gsk.mkdf_23_3.foxcam
:photostudio   library: camera, editor, ML Kit fox filter, photo history  (used by BOTH apps)
:designsystem  library: the "space fox" theme, colours, cards              (used by BOTH apps)
```

**Why modules?** The photo editor is written once in `:photostudio`. FoxCam is just a thin shell around it,
and the CV app opens the same editor from its Home screen ("Photo studio"). No copy-paste, one place to fix bugs.

**Tech stack in one sentence:** Kotlin + Jetpack Compose (Material 3) for UI, ViewModels for state,
Room + DataStore for storage, Navigation Compose for screens, CameraX for the camera,
Google ML Kit for face detection, Coil for internet images, ZXing for QR codes.

### 30-second pitch

> **EN:** "It's my digital business card. It shows my photo, contacts, CV and portfolio, lets people contact me
> by email, works in Lithuanian and English, adapts to phones and tablets, and can share my contact by QR code or NFC.
> The second assignment is a photo studio module: an in-app camera and editor with stickers, text, frames, drawing,
> filters, undo/redo, photo history and a fox face filter using ML Kit. The same module powers a separate app,
> FoxCam, and is built into the business card."
>
> **LT:** „Tai mano skaitmeninė vizitinė kortelė: nuotrauka, kontaktai, CV ir portfolio, susisiekimo forma per
> el. paštą, lietuvių ir anglų kalbos, prisitaiko prie telefono ir planšetės, dalijimasis QR kodu ir NFC.
> Antra užduotis – fotostudijos modulis: kamera programėlės viduje ir redaktorius su objektais, tekstu, rėmeliais,
> piešimu, filtrais, atšaukimu, istorija ir lapės veido filtru su ML Kit. Tą patį modulį naudoja atskira
> programėlė FoxCam ir vizitinė kortelė.“

---

## 2. Core concepts you must be able to explain

| Concept | Plain explanation | Where in my code |
|---|---|---|
| **Jetpack Compose** | UI is written as Kotlin functions marked `@Composable`. They *describe* what the screen looks like for the current data. | every `*Screen.kt` |
| **State & recomposition** | When a value read by a composable changes (`mutableStateOf`, `collectAsStateWithLifecycle`), Compose re-runs that function and redraws only what changed. I never update views by hand. | `StudioViewModel.kt` (`var captured by mutableStateOf`) |
| **`remember`** | Keeps a value across recompositions of the same screen. Used to fix the "Use photo acts as Retake" bug (section 5). | `PhotoStudio.kt` |
| **ViewModel** | Holds screen state and logic; survives screen rotation. Screens only display state and call ViewModel functions. | `HomeViewModel`, `CvViewModel`, `PortfolioViewModel`, `StudioViewModel` |
| **ViewModel factory / AppContainer** | One place that creates the database and repositories and passes them to ViewModels (manual dependency injection). | `CvApplication.kt` |
| **Coroutines / suspend** | Slow work (database, files, image processing) runs off the main thread so the UI doesn't freeze. `viewModelScope.launch`, `withContext(Dispatchers.IO/Default)`. | `ProfileRepository.kt`, `StudioViewModel.kt` |
| **Flow** | A stream of values over time. Room returns `Flow<List<...>>`, so the list on screen updates automatically when data changes. | `data/Daos.kt` |
| **Intent** | A message asking Android to do something, often in another app (open browser, email app, camera app). | `ui/common/Intents.kt` |
| **FileProvider** | Safely gives another app temporary access to one of my private files via a `content://` URI. | camera photo (`HomeScreen.kt`), email attachment (`io/PhotoStorage.kt`) |
| **Navigation Compose** | A `NavHost` with routes (`"home"`, `"cv"`, `"camera"`, `"editor"`...); `navigate()` goes forward, `popBackStack()` goes back. | `ui/CvApp.kt`, `photostudio/PhotoStudio.kt` |
| **Runtime permission** | Dangerous permissions (camera) must be asked while the app runs, not only declared in the manifest. | `CameraScreen.kt`, `HomeScreen.kt` |
| **Resources & localisation** | Texts live in `res/values/strings.xml` (EN) and `res/values-lt/strings.xml` (LT); Android picks the right file by language. | `strings.xml` |

---

## 3. Assignment 1 – CV Card, requirement by requirement

For each one: **what the user does → what happens in code → which file**.

### 3.1 Business card screen (photo, email, buttons)
- `HomeScreen.kt` shows photo, name, email, links and buttons *View CV*, *View portfolio*, *Share*, *Photo studio*, *Contact*.
- Buttons don't navigate themselves; they call lambdas from `HomeActions` that `CvApp.kt` provides. **Why:** the
  screen doesn't need to know about navigation, so it's easier to reuse and test.

### 3.2 Data storage (entries survive restart)
- **Room** (SQLite database `cv.db`) with two tables: `cv_entries`, `portfolio_items` (`data/Entities.kt`).
- DAO (`data/Daos.kt`): `@Query("SELECT * FROM cv_entries ORDER BY id")` returns a `Flow`, plus `@Insert`, `@Delete`.
- User taps *Add* → dialog → ViewModel calls `dao.insert(...)` in a coroutine → Room writes to disk →
  the `Flow` emits a new list → Compose redraws the list. **That's the whole data loop.**
- Built-in entries come from `strings.xml` (so they translate), only user-added entries are in the database.
- **Profile photo path** is stored with **Preferences DataStore** (key/value storage, `ProfileRepository.kt`) –
  a database table for one string would be overkill.

**Q: Why Room and not SharedPreferences?** Structured lists with several fields, queries, and automatic UI updates
through Flow. DataStore is the modern replacement of SharedPreferences and I use it for the single photo path.

### 3.3 Contact form → email via Intent
```kotlin
// ui/common/Intents.kt
val intent = Intent(Intent.ACTION_SENDTO).apply {
    data = Uri.parse("mailto:")              // only email apps handle mailto:
    putExtra(Intent.EXTRA_EMAIL, arrayOf(to))
    putExtra(Intent.EXTRA_SUBJECT, subject)
    putExtra(Intent.EXTRA_TEXT, body)
}
startExternal(intent, R.string.error_no_email_app)  // catches ActivityNotFoundException
```
- The form validates fields first (`RequiredTextField.kt`). My app doesn't send email itself – it opens the user's
  email app pre-filled; the user presses Send. **No internet permission or passwords needed.**
- If no email app exists → `ActivityNotFoundException` is caught and a message is shown instead of crashing.

### 3.4 Localisation LT/EN with a switch
- All texts are in `strings.xml` (EN default) and `values-lt/strings.xml`.
- `LanguageMenu.kt` calls `AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags("lt"))`.
  Android restarts the activity in the new language and **remembers the choice** itself.
- That's why `MainActivity` is an `AppCompatActivity`. `res/xml/locales_config.xml` also shows the language in
  Android 13+ system settings (per-app language).

### 3.5 Adaptive UI (phones, tablets, rotation)
- `CvApp.kt`: width < 600dp → bottom `NavigationBar`; ≥ 600dp → side `NavigationRail`.
- Home on a wide screen → two columns (`BoxWithConstraints`).
- CV/portfolio use `LazyVerticalGrid(GridCells.Adaptive(...))` – the number of columns follows the width.
- Edge-to-edge with `WindowInsets.safeDrawing` so nothing hides under the status bar, camera notch or keyboard.

### 3.6 (+1) Camera for the profile photo
- `ActivityResultContracts.TakePicture` opens the **system camera app**, which writes into a file I created
  (`ProfileRepository.newPhotoFile()`), shared through `FileProvider`.
- Because the photo studio declares the `CAMERA` permission, Android refuses to start the camera app until that
  permission is granted, so `HomeScreen.kt` asks for it first (this was a real crash I fixed).

### 3.7 (+1) Coil images with placeholder, error and retry
- `PortfolioImage.kt` uses `SubcomposeAsyncImage`: loading → placeholder + spinner; error → error image + *Try again*.
- Retry works by changing a key so Coil starts a new request.

### 3.8 Extra: QR and NFC sharing
- **QR:** ZXing turns text (vCard or link) into a bit matrix → drawn as a bitmap (`share/QrCode.kt`).
- **NFC:** the phone *pretends to be an NFC tag* (Host Card Emulation, `NdefHostApduService.kt`). Another phone
  reads it like a sticker tag, so it doesn't need my app. It's active only while the Share screen is open.
- **iPhone trick:** iPhones only react to NFC links, not vCards, so for iPhone the tag holds a link to
  `dovydas.vcf` hosted on Cloudflare (`worker.js` sets `Content-Type: text/vcard` so Safari shows "Add contact").

### 3.9 Publishing
- Release build with R8 (shrinks/obfuscates code), signed with my upload key (`keystore.properties`, not in git),
  uploaded as an AAB to Play Console closed testing. Privacy policy at `.../privacy.html`. Details: `PUBLISHING.md`.

---

## 4. Assignment 2 – FoxCam / photo studio

### 4.1 Screen flow
```
Camera ──take photo──► Review ──Use photo──► Editor ◄──open── History
   ▲                     │                     │
   └─────Retake──────────┘                     └──Save / Email / Use as profile photo
```
Defined in `photostudio/PhotoStudio.kt` (a `NavHost`). One shared `StudioViewModel` holds everything.

### 4.2 In-app camera (CameraX) – `camera/CameraScreen.kt`
- Asks for `CAMERA` permission; shows an explanation card if refused.
- `PreviewView` (classic Android view) inside Compose via `AndroidView`.
- Binds two **use cases** to the screen's lifecycle: `Preview` (live picture) and `ImageCapture` (take photo).
  Binding to the lifecycle means the camera turns off automatically when the screen closes.
- Front/back switch and 3 s / 10 s timer. After capture: rotate the image upright, **mirror front-camera shots**
  (so it looks like the preview), scale down to max 2048 px to save memory.

### 4.3 The editor's data model – the most important idea
`editor/EditorModel.kt`. The photo itself is **never changed** while editing. Everything the user adds is a
**layer** in a list:

```kotlin
sealed interface Layer          // Stroke (drawing), Image (sticker), Text, Frame
data class EditorDoc(val filter: PhotoFilter, val layers: List<Layer>)
```
- Positions are stored **relative to the photo (0..1)**, not in screen pixels. So the same document can be drawn
  small on screen and at full resolution when saving – everything lands in the same place.
- `EditorDoc` is **immutable**: every edit creates a new copy. That makes undo/redo trivial (section 4.4).
- Moving/resizing/rotating: `pointerInput` + `awaitEachGesture`, `calculatePan/Zoom/Rotation` (two fingers).
  `hitTest` finds which layer was touched (frames only at their edge, so you can still touch things inside).

### 4.4 (+1) Undo / redo – `EditHistory`
- Two stacks of `EditorDoc`: past and future. `commit` pushes the current doc to past and clears future;
  `undo` moves one step back, `redo` one forward. Limit 50 steps.
- **A whole drag is one step:** during a gesture I call `preview()` (updates the screen, no history), and at the
  end `endGesture()` saves one step. Otherwise dragging a sticker would create 100 undo steps.
- Covered by unit tests: `photostudio/src/test/.../EditHistoryTest.kt` (6 tests).

### 4.5 Drawing, rendering, filters – `editor/Rendering.kt`
- `drawLayers()` draws the filtered photo + all layers on a Compose `Canvas`.
- **Filters:** sepia and B&W are a `ColorMatrix` (a 4×5 matrix that mixes R,G,B,A for every pixel).
  **Sharpen** is a 3×3 convolution: each pixel = 5×itself − its 4 neighbours, which boosts edges.
- **Save:** `renderDocument()` draws the *same* layers onto a full-resolution bitmap with `CanvasDrawScope`
  (off the main thread), then `saveToGallery()` writes it to `Pictures/FoxCam` via `MediaStore`.
- **Email:** `render(stamp)` adds the band "Dovydas Gencevičius · MKDF23/3" (`drawStamp`) **automatically**, then
  `sendByEmail()` shares the JPEG through `FileProvider` with `ACTION_SEND` + a `mailto:` selector (email apps only).

### 4.6 (+1) ML Kit fox filter – `face/FoxFace.kt`
1. Tap 🐾 **Fox** → `StudioViewModel.foxify()`.
2. ML Kit `FaceDetector` (accurate mode, all landmarks) runs **on the device** – the photo is never uploaded.
   The model is **bundled in the app**, so it works offline right after install.
3. For each face: bounding box, `NOSE_BASE` landmark, and `headEulerAngleZ` (head tilt).
4. I compute the head's "up" direction from the tilt and place **fox ears above the head** and the **nose on the
   nose landmark**, rotated by the same angle.
5. The result is **normal sticker layers**, committed as one undo step → user can move, resize, delete or undo them.

> Say: "ML Kit gives me the geometry, my code decides where the fox parts go. Because they're ordinary layers,
> the fox filter automatically works with undo, saving and emailing."

### 4.7 (+1) Photo history with favourites and categories – `history/`
- Room table stores only the **gallery URI**, date, favourite flag and category (Selfie / Mirror / Fun / Other),
  not the image itself. Grid with filter chips; open a photo again in the editor, star it, change category, delete.

### 4.8 (+1) Integrated into the CV app
- `PhotoStudio(config = StudioConfig(stamp, album, onUseAsProfilePhoto = ...))`. The CV app passes a callback, so
  the editor shows a *Use as profile photo* button; FoxCam passes nothing, so the button is hidden.
  **Same code, different configuration.**

---

## 5. A real bug I fixed (great story for the defence)

**Symptom:** pressing *Use photo* behaved like *Retake*, and *Retake* threw me out of the studio.

**Cause:** the Review screen read `vm.captured` live. *Use photo* hands the photo to the editor and clears
`captured` → Compose recomposed the Review screen while it was still animating out → it saw "no photo" →
my safety code called `popBackStack()` → back to camera. *Retake* cleared it **and** popped, so the safety code
popped a second time → left the studio.

**Fix (`PhotoStudio.kt`):**
```kotlin
val captured = remember { vm.captured }                 // read once when the screen opens
val retake = dropUnlessResumed { nav.popBackStack() }   // ignore taps while the screen is leaving
```
**Lesson:** in Compose a screen can recompose during its exit animation, so it must not react to state that the
*next* screen changes. Also guard navigation buttons against double taps.

---

## 6. Questions the teacher may ask (with short answers)

1. **Why Compose and not XML layouts?** Less code, UI follows state automatically, it's Google's recommended toolkit.
2. **What is a ViewModel for?** Keeps state through rotation and separates logic from UI.
3. **How does data survive closing the app?** Room writes to an SQLite file in app storage; DataStore writes a small file.
4. **What happens if there's no email app?** `ActivityNotFoundException` is caught, a message is shown.
5. **How does the language switch work without restarting the phone?** `AppCompatDelegate.setApplicationLocales` recreates the activity with the new locale and stores the choice.
6. **How is the layout adaptive?** Window width breakpoints at 600dp: bottom bar vs navigation rail, 1 vs 2 columns, adaptive grids.
7. **Why CameraX instead of the camera intent in assignment 2?** The task requires taking the photo inside my app; CameraX handles device differences and lifecycle.
8. **How do you keep the photo quality when saving?** Layers are stored in relative coordinates and re-drawn at full resolution, not a screenshot of the screen.
9. **How does undo work?** Immutable document snapshots in two stacks; a drag is saved as one step.
10. **Does face detection send my photo to the internet?** No, ML Kit runs on the device with a bundled model.
11. **Why are the stickers PNG files?** The task asked for objects from image files; they're in `res/drawable-nodpi` so Android doesn't rescale them.
12. **What permissions does the app need and why?** `CAMERA` (photo studio and profile photo), NFC (sharing), `WRITE_EXTERNAL_STORAGE` only on Android 9 and older for saving to the gallery.
13. **How does NFC work without my app on the other phone?** My phone emulates a standard NFC Forum Type 4 tag holding an NDEF message.
14. **What is FileProvider and why is it needed?** Android blocks sharing raw file paths; FileProvider gives a temporary `content://` permission.
15. **What would you improve?** UI tests for the editor, more ML Kit effects (e.g. face contours), cloud backup of the CV.

---

## 7. Demo script (about 3 minutes)

1. Open the CV app → Home: photo, contacts. Tap email → email app opens.
2. CV → *Add* an entry → close the app from Recents → reopen: entry is still there.
3. Top bar **LT/EN** → switch language.
4. Rotate the phone → navigation moves to the side.
5. Portfolio → images load (turn on airplane mode → error + *Try again*).
6. Share → QR code; scan with another phone (or NFC tap).
7. Contact → fill the form → *Send* → email app pre-filled.
8. Home → **Photo studio** → selfie → *Use photo* → 🐾 Fox → add a sticker, text, frame, draw, apply sepia →
   **Undo/Redo** → *Save* → *History* (star it) → *Email* (show the name band in the attachment) →
   *Use as profile photo* → back on Home with the new photo.
9. Mention FoxCam: same studio as a separate app.

---

## 8. Practise by changing code (best way to learn)

Do one at a time, run the app, then undo with Git (**Git → Rollback**) if you don't want to keep it.

1. **Easy:** add a new greeting preset in the text dialog (`studio_greeting_*` in both `strings.xml`, list in `TextDialog`).
2. **Easy:** add a 9th colour to the palette in `EditorScreen.kt`.
3. **Medium:** add a new filter to `PhotoFilter` (e.g. "Cold": boost blue in a `ColorMatrix`) – see how the filter list updates itself.
4. **Medium:** add a CV section (new value in `CvSection`) and see how the database stores it.
5. **Harder:** change `FoxFace.foxLayers` so the ears are 20% bigger and add `Sticker.GLASSES` on the eyes
   (`FaceLandmark.LEFT_EYE` / `RIGHT_EYE`).
6. **Read a test:** open `EditHistoryTest.kt`, read `wholeDragIsOneUndoStep`, and explain it out loud.

**Tip for learning:** in Android Studio, Ctrl+Click any function to jump to it, and put a breakpoint
(click left of a line number) in `StudioViewModel.foxify()` then run with Debug ▶ to watch the values of
`faces`, the tilt and the layer positions.
