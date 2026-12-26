# Release readiness audit — native Android 0.12.0 (#15)

Audit date: 2026-11-28, on branch `grade6/release-readiness` (all feature branches
#8–#14 stacked: farm, music, science, atlas, English, art, 3D islands). Paths are
relative to `Grade6/Android/app/src/main/kotlin/org/sindibad/android/` unless they
start with `Android/`, `Web/`, `Shared/` or `.github/`.

**What this audit is, and is not.** It is a source, build, JVM-test and package
inspection. No phone, emulator, UI test or game launch was used (owner's rule).
Everything that depends on a real screen, speaker, GPU or memory is listed as
*owner* and is in [PHONE-CHECKLIST.md](PHONE-CHECKLIST.md). **Full website parity is
not claimed**: it waits for all feature issues and the owner's acceptance.

Summary of fixes made in this issue: a content parity report and CI check; an
about-and-credits screen; seven accessibility fixes; a bounded, crash-proof saved
back history; art cache trimming; offline-only practice speech that stops in the
background; save fixtures for every version; process-recreation tests; CI for
importers, parity, permissions and both APKs; optional release signing; packaging
docs and the phone checklist. JVM tests: **170 → 192**.

---

## 1. Content parity and attribution

**Findings**

- `Android/tools/parity-report.mjs` (new) compares the web books (the source of
  truth) with the bundled JSON for every island. Result on this branch:

  | Island | Quests | Steps | Step kinds | Places | Review Qs | 3D reachable |
  | --- | --- | --- | --- | --- | --- | --- |
  | farm | 7 / 7 | 37 / 37 | — | 6 places in 3D | (farm.json) | 7 / 7 |
  | music | 10 / 10 | 93 / 93 | 14 / 14 | 8 / 8 | 71 / 71 | 10 / 10 |
  | science | 17 / 17 | 138 / 138 | 9 / 9 | 10 / 10 | 145 / 145 | 17 / 17 |
  | atlas (social) | 25 / 25 | 268 / 268 | 9 / 9 | 13 / 13 | 228 / 228 | 25 / 25 |
  | English | 24 / 24 | 197 / 197 | 19 / 19 | 12 / 12 | 164 / 164 | 24 / 24 |
  | art | 25 / 25 | 151 / 151 | 18 / 18 | 15 / 15 | 173 / 173 | 25 / 25 |

  (web / app). Farm tables: helpers 4/4, decorations 5/5, orders 9/9, products 7/7,
  tools 26/26. Every web quest id is present with the same number of steps.
- **Gaps (known, documented):** stickers. The web album (`Web/core/stickers.ts`) has
  6 stickers in each of 9 regions (54). The app imports science, atlas, art and
  English (24); **farm, music, Arabic, math and treasure stickers (30) are missing**
  (`Android/tools/import-quests.mjs:164` imports stickers only for lab, atlas,
  english, studio). The music quests even name their sticker (`scale` →
  `mendelssohn`) but the native music book drops it.
- Arabic and math are native Kotlin banks from the 0.2 slice (not quest books):
  149 Arabic and 167 math entries, asserted by `LearningTest` / `MathJourneyTest`.
  The parity script does not re-derive them from `Web/plugins/`.
- **Importer freshness:** every importer was rerun
  (`import-island.mjs` ×6, `import-quests.mjs` ×5, `import-places.mjs`,
  `import-math.ts`, `import-review.ts`); `git status` showed **no change** to any
  JSON, Kotlin or test resource. The importers need only Node 22.18+/24 and the
  committed web `.js` files (no `npm ci`).
- **Attribution.** The web game has no in-game credits screen; its licence lines are
  in `Web/about.html:545-547` and the footer `Web/about.html:706`
  («رحلات سندباد وياسمينة — الكود: MIT / GPL • المحتوى والرسوم: CC-BY-SA»).
  `Shared/Art/README.md` («Attribution») says art is the project's CC-BY-SA, the font
  is SIL OFL, Three.js is MIT, and that the native app "displays project attribution".
  The APK bundles `assets/licenses/Baloo-OFL.txt`. Before this issue, «عن الرحلة»
  (`ui/SindibadApp.kt`, old `About()`) showed a one-line credit **and a stale
  0.2 status** («الإصدار التجريبي 0.2 … تفتح جزيرة الكنز بعد الأطلس؛ الجزر الأخرى قيد
  الإعداد») that was false since 0.5. Sounds are synthesised (`audio/Synth.kt`), so
  there are no sound files to credit. 3D models are the project's own (generated
  from the web's code by `Shared/Art/tools/export.ts`).
- Draft marking: kept in the About screen («المحتوى التعليمي مسوّدة بانتظار مراجعة
  معلّمين سوريين»), `content/ReviewBank.kt:1` and the README.

**Fixed**

- New parity report; CI runs it and fails on a *new* gap (§7).
- `About()` in `ui/SindibadApp.kt` is now an about-and-credits screen: version from
  the package, the draft line, the web's three licence lines **verbatim** from
  `Web/about.html` (footer line, the CC-BY-SA line, «بلا إعلانات» line), the source
  project, the font's licence with a button that shows the bundled OFL text, and the
  open-source libraries compiled in (Filament/gltfio, Jetpack Compose/AndroidX,
  Kotlin/kotlinx — Apache-2.0).

**Owner**

- Import the remaining 30 stickers (needs a native album for farm/music/Arabic/math/
  treasure) — a feature issue, not done here.
- Whether the Apache-2.0 licence text (and any NOTICE) of the bundled libraries must
  be shipped in full in the APK, and whether the Three.js MIT notice should be shown
  (Three.js is not in the app; only its output geometry is).

## 2. Accessibility and 320 dp

**Findings** (static audit of `ui/**`; lint's accessibility category reported
**nothing**, because lint's checks target XML views, not Compose)

- Large text is applied once at the root: `ui/Theme.kt:46` multiplies the system
  `fontScale` by 1.18, so every `sp` value (including the 56 hard-coded
  `fontSize = N.sp`) scales. Calm is passed explicitly to each kit and renderer
  (e.g. `domain/isle/IsleBudget.kt:29`); it does not follow the system "remove
  animations" setting.
- `LocalMinimumInteractiveComponentSize` is never overridden, so Material buttons and
  switches keep 48 dp.
- Problems found:
  1. Globe card close `IconButton { Text("✕") }` had no label (TalkBack: "multiplication x") — `ui/atlas/GlobeScreen.kt:315`.
  2. HELLO sign: 5 × 48 dp + gaps = 264 dp in 248 dp available at 320 dp; the last letter was clipped — `ui/english/EnglishIsland.kt:128`.
  3. Piano white keys and key gaps: `padding` before `clickable` made targets 46 dp / ≈44 dp wide — `ui/quest/MusicKit.kt` (white keys, gap buttons).
  4. Farm plot buttons scale with the board: ≈ 49 × 45 dp at 320 dp — `ui/farm/FarmIsland.kt` (place buttons).
  5. Atlas map tap radius 22 dp (44 dp target) — `ui/atlas/AtlasPictures.kt:111`.
  6. Settings switches: label row + switch with its own description were two focus stops read twice — `ui/SindibadApp.kt` `Toggle()`.
  7. Practice keyboard buttons were read as raw note ids ("C4", "F#4") — `ui/PracticeKeyboard.kt`.
- Not fixed (need a design decision or a phone):
  - Piano **black keys** are `keyW * .66` ≈ 32 dp wide (`ui/quest/MusicKit.kt:709`);
    widening them would cover the white keys. Already noted in the README.
  - Words drawn **inside pictures** on a native canvas do not grow with large text or
    the system font size: `ui/science/Pen.kt:93,105` (science, machines, atlas maps),
    `ui/art/ArtPicture.kt:197`; the globe's labels honour large text but not the system
    font scale (`ui/atlas/GlobeScreen.kt:347`). Growing them would overlap the
    drawings; known in the README.
  - Small fixed boxes holding text can clip at the largest sizes: `ui/quest/MusicKit.kt`
    sequence dots (22 dp) and glass buttons (52 dp, `maxLines = 1`), a 40 dp word
    picture in `ui/english/EnglishIsland.kt`, a 32 dp box in `ui/english/EnglishKit.kt`.
  - Music staff / key-signature canvas regions are < 48 dp, but labelled ≥ 52 dp chips
    below them do the same thing.

**Fixed**: items 1–7 above (commit "accessibility fixes from the release audit").

**Owner**: TalkBack pass on every island, large text + largest system font at 320 dp,
black-key usability (PHONE-CHECKLIST §3–5).

## 3. Lifecycle and process recreation

**Findings**

- Navigation (`GameViewModel.kt`): screen, back history, lesson session, island
  quest and its reward, the island being walked and the ship's mooring are in the
  `SavedStateHandle` (keys `screen`, `history`, `session`, `quest`, `questReward`,
  `isle`, `shipAt`); damaged values decode to nothing (`GameViewModel.kt:44-55`), and
  screens whose state is gone return home after load. The farm scene's run is saved in
  the profile on every action (`domain/FarmPlay.kt:12`). The easel's unsaved strokes
  are `rememberSaveable` (`ui/art/Easel.kt:93`, ≤ 2,400 points ≈ 10 KB in the bundle).
  Only `farmFocus` (a one-shot "open this farm place" hint) is not saved — harmless.
- Problems: the back history grew without limit in the saved-state bundle (every
  `navigate` appended), and `back()` called `Screen.valueOf` on a restored name, which
  would crash if a name were unknown.
- Since 0.9.0-beta the app is portrait only. Activity recreation on other changes is the default (no `configChanges`,
  `Android/app/src/main/AndroidManifest.xml`), so every screen is rebuilt from the view
  model; the 3D screens build a new Filament engine.
- Release: Filament — each 3D screen destroys every entity, asset, material, buffer,
  swap chain, renderer, view, scene and the engine on dispose
  (`ui/sea/FilamentStage.kt:359-385`) and pauses frames on `ON_PAUSE`
  (`ui/sea/Sea3DMap.kt:125`, `ui/isle/Isle3D.kt:226`). AudioTrack — released on
  `ON_STOP` and on dispose, audio focus abandoned (`audio/MusicEngine.kt:137-166`).
  Answer tones — `ToneGenerator` released on `ON_STOP` (`ui/SindibadApp.kt`, `Feedback`).
  English TTS — shut down on `ON_STOP` (`ui/english/EnglishVoice.kt:74`). Easel bitmap
  recycled on dispose (`ui/art/Easel.kt:113`). Shared art: a 12 MB `LruCache`
  (`ui/SharedArt.kt:19`), never trimmed. **Practice-card speech**
  (`ui/SpokenPrompt.kt`) kept its `TextToSpeech` alive in the background and only
  checked `isNetworkConnectionRequired`, not whether the voice was installed.

**Fixed**

- History capped at `GameViewModel.MAX_HISTORY` (40); unknown names go home.
- `SindibadApplication.onTrimMemory` (UI hidden or worse) empties the shared-art cache.
- `SpokenPrompt` now uses the English island's voice (`rememberEnglishVoice`): only an
  installed, offline English voice (`VoicePick`), shut down on `ON_STOP`.
- New `ProcessRecreationTest` (4 tests): a view model rebuilt from a copy of the saved
  values restores the screen, history, island and the quest at the same step; a lesson
  session; damaged/stale saved values fall back home; the bounded history.

**Owner**: rotation, backgrounding and "Don't keep activities" on a phone
(PHONE-CHECKLIST §6–7); Filament release on repeated island visits on a 2 GB phone (§8).
Unfinished island quests and lessons do not survive a **force-stop** (only completed
progress and farm runs do) — documented since 0.2; making them durable is an owner
decision.

## 4. Saves

**Findings**

- One JSON document in Preferences DataStore, key `game.v1`
  (`data/GameRepository.kt:14-43`), `ignoreUnknownKeys`, `encodeDefaults`; every new
  `Profile` field since 0.2 has a default (`domain/Game.kt:17-48`).
- Shapes by version (from git history of `domain/Game.kt`, `Barn.kt`, `FarmPlay.kt`):
  0.2/0.3 no farm; 0.4 `barn` (4 fields), `wordBook` (en/ar/sentence), `gallery`;
  0.5 full `Barn` with `runs`; 0.6 `islandQuests`, `helpersMet`; 0.7 `stickers`;
  0.8 `atlasVisited`; 0.9 `englishSeen`, `wordCardsBest`, words with `pic`/`quest`;
  0.10/0.11 `artworks`.
- Corrupt handling: `decode` validates version, ids, active id, ranges and duplicates
  (`data/GameRepository.kt:29-40`); a failed read shows «تعذّر قراءة التقدّم المحفوظ.
  لم نحذف بياناتك.» with retry (`GameViewModel.kt:76`) and `update` decodes first, so a
  bad document is never overwritten. Consequence: **one damaged profile blocks every
  profile** on the device until repaired; there is no repair/export path.
- Size: `completedSessions` is capped at 128 ids, missed questions at 30 per topic,
  drawings at 12 × 2,400 points, the word book by the available words. Measured with
  everything at its limit at once (150 topics × 30 missed ids, 12 full drawings, 300
  words, 128 sessions): **265,546 bytes for one profile, 1,062,066 bytes for four**.
  A real child's save is a few KB to tens of KB. The whole document is re-encoded and
  written on each farm action. The number of profiles is not limited.
- Rewards are idempotent through `completedSessions` (lessons, quests, farm runs) and
  `islandQuests`/`stickers` sets, already covered per island by earlier tests.

**Fixed / added**

- `SaveFixturesTest` (18 tests) with `Android/app/src/test/resources/saves/game-v0.2.json`
  … `game-v0.11.json`: each decodes with its progress and today's defaults and
  round-trips; rewards stay idempotent on migrated saves (0.2, 0.4, 0.5, 0.9, 0.11);
  truncated, newer-version, negative-pearl, bad-star, dangling-active and duplicate-id
  documents are refused; a corrupt document stays on disk after a failed update; the
  size budget (≤ 384 KB per profile at every limit).

**Owner**: whether to cap profiles; whether a damaged profile should be quarantined
so others still open; whether to keep rewriting the whole document per farm tap.

## 5. Offline and permissions

**Findings**

- `aapt2 dump permissions` on both 0.12.0 APKs: only
  `org.sindibad.android.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` (AndroidX core's
  signature-level permission). **No INTERNET**, no storage, no microphone.
- Merged manifest: `allowBackup=false`, `dataExtractionRules` excluding every domain
  from cloud backup and device transfer (`Android/app/src/main/res/xml/data_extraction_rules.xml`);
  one `<queries>` for `TTS_SERVICE` (to find the phone's speech engine); androidx
  `InitializationProvider` (not exported) and `ProfileInstallReceiver` (exported, guarded
  by the `DUMP` permission — standard baseline-profile installer).
- No network code: no `java.net`, sockets, HTTP clients or `Intent`/`Uri` launches in
  the sources. Speech: `VoicePick` (`domain/english/WordBook.kt:118-125`) refuses network
  and not-installed voices; `SpokenPrompt` did not check "installed" (fixed, §3).
- Backups are suitable for children's data: nothing leaves the device. Consequence: a
  phone reset or a debug→release reinstall loses progress (PACKAGING.md).

**Fixed**: speech (§3). CI now fails if INTERNET appears (§7).

**Owner**: airplane-mode session (PHONE-CHECKLIST §0, §9). Whether an
opt-in export/import of a profile is wanted (it would need a document picker, no
network).

## 6. APK size and performance budget

**Measured (0.12.0)**

- `app-release-unsigned.apk`: **24,488,609 bytes (23.4 MiB)**; `app-debug.apk`:
  **60,154,253 bytes (57.4 MiB)**. Both are byte-for-byte the same length as 0.11.0:
  the code grew by about 1.8 KB of dex, absorbed by the APK's aligned zip layout (the
  SHA-256 differs and the package reads 0.12.0 / 12).
- Release APK by content (zip entries; "packed" is what the download carries):

  | Content | Files | Packed | Unpacked |
  | --- | --- | --- | --- |
  | 3D models (GLB, `assets/models`) | 97 | 7.41 MB | 70.38 MB |
  | PNG art (`assets/png`, launcher) | 235 | 6.10 MB | 6.10 MB (stored) |
  | Native libraries (`arm64-v8a`: Filament 2.96 MB, gltfio 3.09 MB, two AndroidX) | 4 | 6.08 MB | 6.08 MB (stored, page-aligned) |
  | Dex (R8) | 1 | 3.92 MB | 3.92 MB |
  | Curriculum JSON (`islands/`) | 16 | 0.58 MB | 3.60 MB |
  | Resources (`res/`, `resources.arsc`, fonts) | 7 | 0.26 MB | 0.33 MB |
  | Other (META-INF, baseline profile, licence) | 80 | 0.05 MB | 0.15 MB |

  The debug APK differs mainly by unshrunk dex (16 files, 37.3 MB) and less
  compressed models (9.2 MB). Models and JSON stay compressed inside the installed
  APK and are unpacked into memory only when an island or book loads; the phone's
  "App size" will also include the compiled code (owner to note it, checklist §0).

**Budgets** (set here; only size is measured)

| Budget | Target | Status |
| --- | --- | --- |
| Release APK | ≤ 30 MB (now 23.4 MiB); debug ≤ 70 MB | measured |
| Models in APK | only what `places.json` + the sea list name (`copySharedModels`) | measured: 97 GLB |
| Cold start to first screen | ≤ 2 s mid phone, ≤ 4 s 2 GB phone | **owner's phone** |
| Memory | ≤ 300 MB PSS on a 2 GB phone after visiting all six islands | **owner's phone** |
| Frame rate | ≥ 30 fps (≥ 20 fps on low-RAM, which the app caps at 20) on the 3D sea/islands; no jank in 2D games | **owner's phone** |
| Save document | ≤ 384 KB per profile at every limit | measured: 265,546 B |

**Size wins considered**

- Already on: R8 minify + `isShrinkResources` (release), `arm64-v8a` only, only the
  97 used GLB of 110 bundled.
- All ten PNG folders under `Shared/Art/runtime/png` are referenced from Kotlin;
  per-file pruning of the 234 PNGs (6.1 MB, stored uncompressed) was not attempted
  because ids are built at run time (ship layers, controls).
- GLBs are 70 MB raw but compress to 7.4 MB; Draco/meshopt compression or texture
  downsizing would change the shared art (owner/#16).
- Not done: no content was removed or degraded.

**Owner**: the three runtime budgets on a phone; an App Bundle for store delivery.

## 7. CI

`.github/workflows/grade6-android.yml` (same pinned actions as before:
`actions/checkout@v7`, `actions/setup-java@v6`, `actions/setup-node@v7`,
`actions/upload-artifact@v7`):

- **importers** job: Node 24, reruns every importer, `git diff --exit-code` on the
  islands JSON, the two generated Kotlin content files and test resources, then
  `node tools/parity-report.mjs`.
- **verify** job: `:app:testDebugUnitTest :app:lintDebug :app:assembleDebug
  :app:assembleRelease` (lint has `abortOnError = true`, so any lint error fails),
  an `aapt2` check that neither APK requests INTERNET, sizes, and artifacts: debug APK,
  unsigned release APK, lint and test reports.
- Triggers also on `Web/worlds/grade6/**`, `Web/core/**`, `Web/plugins/**` so a web
  content change that the app has not imported fails the PR.
- Validated locally with Python `yaml.safe_load` and by running the importer, diff
  and permission commands; **the workflow itself has not run** (no CI access here).

## 8. Packaging

[PACKAGING.md](PACKAGING.md): build debug/release, optional release signing from
Gradle properties or environment variables (`app/build.gradle.kts`, never
committed), versioning (0.12.0 / 12), adb install and its pitfalls.

## 9. Phone checklist

[PHONE-CHECKLIST.md](PHONE-CHECKLIST.md), pointing to the earlier steps in
[VERIFICATION.md](VERIFICATION.md) instead of repeating them.

## 10. Owner decisions

1. Accept or reject on the phone (PHONE-CHECKLIST.md); until then no parity claim.
2. The 30 missing stickers (farm, music, Arabic, math, treasure) and a full album.
3. Licence texts of bundled libraries (Apache-2.0) in the APK; Three.js notice.
4. Piano black keys below 48 dp; words inside pictures not following large text.
5. A damaged profile blocks all profiles; profile count unlimited; durable resume of
   unfinished quests after a force-stop.
6. Release key creation and custody; store packaging (AAB, Play signing, children's
   privacy listing).
7. Runtime budgets (start, memory, frame rate) as proposed in §6.
