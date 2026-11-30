# Vizitinė kortelė (CV Card)

Android programėlė – mano vizitinė kortelė: nuotrauka, kontaktai, CV, portfolio ir „Susisiekti su manimi“ forma.
Kotlin + Jetpack Compose (Material 3), lietuvių ir anglų kalbomis.

## Užduoties reikalavimai ir kur jie įgyvendinti

| Reikalavimas | Kaip įgyvendinta | Failai |
|---|---|---|
| Vizitinė kortelė: el. paštas, nuotrauka, mygtukai CV ir portfolio | Pradžios ekranas su nuotrauka, vardu, el. paštu (paspaudus atidaro el. pašto programėlę), GitHub, vieta ir mygtukais *Peržiūrėti CV*, *Peržiūrėti portfolio*, *Susisiekti* | `ui/home/HomeScreen.kt` |
| Data Storage: vartotojas prideda CV / portfolio įrašus, jie išlieka po perkrovimo | **Room** (SQLite) duomenų bazė `cv.db`: lentelės `cv_entries` ir `portfolio_items`. Mygtukas *Pridėti* atidaro formą, savo įrašus galima ištrinti. Nuotraukos kelias saugomas **Preferences DataStore** | `data/AppDatabase.kt`, `data/Daos.kt`, `data/Entities.kt`, `data/ProfileRepository.kt` |
| Kontaktų forma – laiškas per kitą app'są (Intent) | Forma (vardas, el. paštas, telefonas, klausimas) su validacija; *Siųsti* – `Intent.ACTION_SENDTO` su `mailto:`, gavėju, tema ir tekstu. Nėra el. pašto programėlės – rodomas pranešimas | `ui/contact/ContactScreen.kt`, `ui/common/Intents.kt` |
| Lokalizavimas LT / EN + perjungiklis | Visi tekstai `res/values/strings.xml` (EN) ir `res/values-lt/strings.xml` (LT). Viršutinėje juostoje mygtukas **LT / EN** su meniu (Lietuvių / English / Sistemos kalba). Naudojamas `AppCompatDelegate.setApplicationLocales`, pasirinkimas išsaugomas; Android 13+ kalba matoma ir sistemos nustatymuose (`locales_config.xml`) | `ui/common/LanguageMenu.kt` |
| UI skirtingiems ekranams, vertikaliai ir horizontaliai | < 600dp pločio – apatinė navigacija, ≥ 600dp (gulsčias telefonas, planšetė) – šoninė *NavigationRail*. Pradžios ekranas plačiame ekrane išsidėsto dviem stulpeliais; CV ir portfolio – `LazyVerticalGrid` su `GridCells.Adaptive` (1 stulpelis telefone, 2–4 planšetėje); turinys slenkamas, edge-to-edge, klaviatūra neuždengia laukų | `ui/CvApp.kt`, `ui/home/HomeScreen.kt` |
| *(+1)* Kamera – nusifotografuoti ir pakeisti nuotrauką | *Nusifotografuoti* → `ActivityResultContracts.TakePicture` (kameros app'sas) į failą per `FileProvider`; failas `filesDir/photos`, kelias – DataStore. Kadangi programėlėje yra ir fotostudija (deklaruotas `CAMERA`), prieš atidarant kameros app'są paprašoma leidimo – kitaip Android neleidžia jos paleisti. Kortelės nuotrauką galima pakeisti ir per Fotostudiją („Naudoti kortelės nuotraukai“) | `ui/home/HomeScreen.kt`, `res/xml/file_paths.xml` |
| *(+1)* Portfolio vaizdai iš interneto su Coil, placeholder, klaida ir „bandyti dar kartą“ | **Coil 3** `SubcomposeAsyncImage`: kol kraunasi – placeholder paveikslėlis + indikatorius; nepavyko (nėra ryšio, bloga nuoroda) – klaidos paveikslėlis, tekstas ir mygtukas *Bandyti dar kartą* | `ui/portfolio/PortfolioImage.kt`, `res/drawable/image_*.xml` |
| Papildomai: dalijimasis per QR ir NFC | Ekranas *Dalintis*: pasirinkus **Kontaktas** – vCard (kitas telefonas siūlo išsaugoti kontaktą), **Portfolio** – ArtStation nuoroda. QR kodas generuojamas su ZXing; NFC – telefonas emuliuoja NFC Forum Type 4 žymą (*Host Card Emulation*), todėl kitame telefone programėlės nereikia. Žyma aktyvi tik kol ekranas atidarytas | `ui/share/ShareScreen.kt`, `share/` |
| Publikavimas Google Play (iki uždaro testavimo) | Release build su R8, pasirašymas per `keystore.properties`, AAB; paketas `lt.vilniustech.gsk.mkdf_23_3.dovydas`. Žingsniai ir pasiruošimo sąrašas – [PUBLISHING.md](PUBLISHING.md). Privatumo politika – <https://cv-app.dovydasgencevicius.workers.dev/privacy.html> (`docs/privacy.html`, nuoroda ir programėlėje). Parduotuvės grafika – `store/` | `app/build.gradle.kts`, `docs/`, `store/` |

## Dizainas

Savas „space fox“ stilius vietoj standartinio Material: visada tamsi kosmoso tema su žvaigždėmis ir ūkais,
lapės oranžinė, ūko violetinė ir žvaigždžių žydra spalvos, nukirsti kampai, „cel-shaded“ kortelės su kietu
spalvotu šešėliu, monospace etiketės ir mygtukai, gradientinis nuotraukos rėmelis, geometrinės lapės ikona.
Viskas – modulyje `:designsystem` (`Theme.kt`, `Decor.kt`), kurį naudoja ir FoxCam.

## Architektūra

Projektas suskirstytas į Gradle modulius:

| Modulis | Tipas | Paskirtis |
|---|---|---|
| `:app` | programėlė | Vizitinė kortelė (`lt.vilniustech.gsk.mkdf_23_3.dovydas`) |
| `:foxcam` | programėlė | FoxCam – kamera ir nuotraukų redaktorius (`...mkdf_23_3.foxcam`) |
| `:photostudio` | biblioteka | Kamera, redaktorius, lapės veido filtras, nuotraukų istorija – naudoja abi programėlės |
| `:designsystem` | biblioteka | Bendra „space fox“ tema ir dekoracijos |

```
app/src/main/java/lt/vilniustech/gsk/mkdf_23_3/dovydas/   (vizitinė kortelė; tema – modulyje :designsystem)
├── CvApplication.kt       AppContainer: Room DB, DataStore, ViewModel factory
├── MainActivity.kt        AppCompatActivity (reikia kalbos perjungimui) + Compose
├── data/                  Room entities/DAO, DataStore (nuotrauka), numatytas turinys
├── share/                 vCard / nuoroda, QR generavimas, NFC žymos emuliacija (HostApduService)
└── ui/
    ├── CvApp.kt           Scaffold, navigacija (Navigation Compose), bottom bar / rail
    ├── home/              Vizitinė kortelė + kamera + mygtukas „Fotostudija“ (modulis :photostudio)
    ├── cv/                CV sąrašas, įrašo pridėjimas / trynimas
    ├── portfolio/         Portfolio tinklelis, Coil vaizdai su retry
    ├── contact/           Kontaktų forma → el. pašto Intent
    ├── share/             Dalijimosi ekranas (QR + NFC būsena)
    ├── common/            Kalbos meniu, Intent'ai, bendri komponentai
    └── (tema – modulyje :designsystem)
```

Įdiegtas turinys (pavyzdiniai CV įrašai ir portfolio darbai) imamas iš `strings.xml`, todėl keičiasi kartu su kalba;
duomenų bazėje saugomi tik vartotojo pridėti įrašai (jie pažymėti „Pridėjote jūs“ ir gali būti ištrinti).

## Kaip pritaikyti sau

- Vardas, el. paštas, ArtStation, GitHub: `res/values/strings.xml` (`profile_*`, nekeičiami vertimuose).
- Pareigos, aprašymas, CV įrašai: `profile_*`, `cv_*` abiejuose `strings.xml` failuose.
- Portfolio vaizdai: `data/DefaultContent.kt` – `imageUrl` (ArtStation paveikslėliai ir `docs/img/` failai Cloudflare Worker'yje).

## Paleidimas (Windows, Android Studio)

1. Android Studio → *File → Open* → projekto aplankas.
2. Palaukite Gradle sync, pasirinkite emuliatorių / telefoną → **Run**.

PowerShell, iš projekto aplanko:

```powershell
.\gradlew.bat assembleDebug
& "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe" install -r app\build\outputs\apk\debug\app-debug.apk
```

### Kaip patikrinti funkcijas

- **Saugojimas**: CV → *Pridėti* → išsaugokite → uždarykite app'są (*Recent apps* → nubraukite) → atidarykite: įrašas liko.
- **Kalba**: viršuje *EN/LT* → pasirinkite kalbą; visas UI persijungia.
- **Ekranai**: pasukite telefoną arba paleiskite planšetės emuliatorių (*Pixel Tablet*) – navigacija persikelia į šoną.
- **Kamera**: kortelėje *Nusifotografuoti* (emuliatoriuje veikia virtuali kamera).
- **QR**: *Dalintis* → kitu telefonu nuskenuokite kamera (kontaktas arba portfolio).
- **NFC**: abiejuose telefonuose įjunkite NFC, šiame atidarykite *Dalintis*, priglauskite telefonų nugarėles.
  Emuliatoriuje NFC neveikia – reikia tikrų telefonų.
  Kontakto režime pasirinkite **Kitas telefonas: Android / iPhone**. Android gauna vCard tiesiai (atsidaro
  „Pridėti kontaktą“), iPhone – nuorodą į `docs/dovydas.vcf` (iPhone per NFC reaguoja tik į nuorodas).

### Kontakto kortelė internete (iPhone NFC režimui)

`docs/` aplanke yra `dovydas.vcf` ir paprastas `index.html`. Juos publikuoja Cloudflare Worker
(`wrangler.jsonc` + `worker.js`, automatiškai po kiekvieno push į `main`):
`https://cv-app.dovydasgencevicius.workers.dev/dovydas.vcf`. `worker.js` nustato `Content-Type: text/vcard`,
todėl iPhone Safari rodo kontakto peržiūrą, o ne siūlo atsisiųsti failą. Pakeitus kontaktus, atnaujinkite ir `docs/dovydas.vcf`.

---

# FoxCam / Lapės kamera – fotografavimo ir nuotraukų apdorojimo programėlė

Atskira programėlė `lt.vilniustech.gsk.mkdf_23_3.foxcam` (modulis `:foxcam`). Visa kamera ir redaktorius yra
bibliotekoje `:photostudio`, kurią naudoja ir FoxCam, ir vizitinės kortelės programėlė („Fotostudija“).

| Reikalavimas | Kaip įgyvendinta | Failai (`photostudio/src/main/java/.../photostudio/`) |
|---|---|---|
| Kamera valdoma **iš savo programėlės**, mygtukas fotografuoti | CameraX: gyva peržiūra (`PreviewView`), užrakto mygtukas, priekinė/galinė kamera, laikmatis 3/10 s (asmenukei ištiesus ranką ar veidrodyje). Kitas kameros app'sas nekviečiamas; prašoma `CAMERA` leidimo | `camera/CameraScreen.kt` |
| Parodyti nuotrauką, fotografuoti iš naujo | Peržiūros ekranas: „Fotografuoti iš naujo“ / „Naudoti nuotrauką“ | `camera/ReviewScreen.kt` |
| Redagavimo režimas su įrankiais | Įrankių juosta: Perkelti, Piešti, Objektai, Tekstas, Rėmelis, Spalva, Filtras, Lapė; viršuje – Atšaukti/Pakartoti, Istorija, Išsaugoti, Siųsti | `editor/EditorScreen.kt` |
| Siųsti el. paštu, prieš tai uždėti vardą, pavardę, grupę | Prieš siunčiant ant nuotraukos automatiškai uždedama juosta „Dovydas Gencevičius · MKDF23/3“; `ACTION_SEND` su priedu per `FileProvider`, `mailto:` selektorius palieka tik el. pašto programas | `editor/Rendering.kt` (`drawStamp`), `io/PhotoStorage.kt` (`sendByEmail`) |
| Akiniai, triušio ausys ir kt. **iš paveikslėlio failo** | PNG failai `res/drawable-nodpi/sticker_*.png` (lapės ausys ir nosis, akiniai, kiškio ausys, karūna, žvaigždutė, širdelė); tempiami, didinami ir sukami dviem pirštais | `editor/EditorModel.kt` (`Sticker`), `editor/Rendering.kt` |
| Sveikinimo tekstas | Dialogas su paruoštais sveikinimais arba savo tekstu; tekstas tempiamas, didinamas | `EditorScreen.kt` (`TextDialog`) |
| Stilizuotas rėmelis, perkeliamas, keičiamas dydis | 3 stiliai (Klasikinis, Neoninis, Lapės kampai); tempiamas už krašto, dydis – slankikliu arba suspaudus pirštais | `Rendering.kt` (`drawFrameLayer`) |
| Piešimas pirštu | Įrankis „Piešti“: `pointerInput` + `awaitEachGesture`, kelias (`Path`) su apvaliais galais | `EditorScreen.kt` (`EditorCanvas`) |
| Spalva ir linijos storis | 8 spalvų paletė ir storio slankiklis; taikoma naujiems ir pažymėtam objektui (tekstui, rėmeliui, linijai) | `EditorScreen.kt` (`PanelContent`) |
| Filtrai (sepija, nespalvota, ryškinimas…) | Sepija, Nespalvota (`ColorMatrix`), Ryškinti (3×3 sąsūkos branduolys), Lapės švytėjimas, Naktinis dangus | `Rendering.kt` (`applyFilter`, `sharpen`) |
| Išsaugoti visus pakeitimus į failą | Visi sluoksniai ir filtras perpiešiami pilna raiška (`CanvasDrawScope`) ir įrašomi į galeriją (`MediaStore`, Pictures/FoxCam) | `Rendering.kt` (`renderDocument`), `io/PhotoStorage.kt` (`saveToGallery`) |
| *(+1)* Undo/redo | Kiekvienas redagavimas – nekintamas `EditorDoc`; `EditHistory` saugo iki 50 žingsnių; visas tempimas = vienas žingsnis. Padengta testais | `editor/EditorModel.kt`, `src/test/.../EditHistoryTest.kt` |
| *(+1)* Integruota į vizitinės kortelės app'są | Kortelės pradžios ekranas → „Fotostudija“; papildomas mygtukas „Naudoti kortelės nuotraukai“ | `app/.../ui/CvApp.kt`, `PhotoStudio.kt` (`StudioConfig`) |
| *(+1)* Nuotraukų istorija su žymėmis ir kategorijomis | Room DB saugo `MediaStore` nuorodas; filtrai Visos / ★ Patinkančios / Asmenukės / Veidrodyje / Linksmos / Kitos; nuotrauką galima atidaryti redagavimui, ištrinti | `history/PhotoHistory.kt`, `history/HistoryScreen.kt` |
| *(+1)* Veido atpažinimas (ML Kit) | Mygtukas 🐾 „Lapė“ (įrankių juostos gale): ML Kit randa veidus ir orientyrus (nosies apačią, galvos pasvirimą); uždedamos lapės ausys ir nosis su ūsais, pasuktos pagal galvą. Modelis įdiegtas programėlėje (`com.google.mlkit:face-detection`), todėl veikia iškart ir be interneto. Tai įprasti sluoksniai – galima koreguoti ir atšaukti | `face/FoxFace.kt`, `StudioViewModel.kt` (`foxify`) |

### Navigacija tarp ekranų

Kamera → Peržiūra → Redaktorius, plius Istorija (`PhotoStudio.kt`, Navigation Compose). Peržiūros ir redaktoriaus
ekranai įsimena nuotrauką, su kuria buvo atidaryti, o mygtukai veikia tik kai ekranas aktyvus (`dropUnlessResumed`) –
taip dvigubas paspaudimas ar ekrano perėjimo animacija neiššoka atgal du kartus.

### Kaip išbandyti

```powershell
.\gradlew.bat :foxcam:installDebug
```

Arba Android Studio viršuje pasirinkite konfigūraciją **foxcam** → Run. Emuliatoriuje kamera rodo virtualią sceną;
veido atpažinimui geriausia tikras telefonas.

1. Nusifotografuokite → **Naudoti nuotrauką**.
2. Įrankių juostą slinkite į galą → 🐾 **Lapė** – ant veido atsiranda ausys ir nosis.
3. Pridėkite objektą, tekstą, rėmelį, nupieškite ką nors, pakeiskite filtrą; išbandykite **Atšaukti / Pakartoti**.
4. **Išsaugoti** → nuotrauka galerijoje (Pictures/FoxCam) ir **Istorijoje**; **Siųsti** → el. laiškas su vardo juosta.

Mokymuisi ir programėlės pristatymui – [STUDY_GUIDE.md](STUDY_GUIDE.md).
