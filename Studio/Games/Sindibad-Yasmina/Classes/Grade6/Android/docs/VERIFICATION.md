# Native Android verification

## Version 0.12.0 release readiness audit (#15)

Run from `Grade6/Android` with `ANDROID_HOME=/home/mx/Android/Sdk`:

```sh
for p in "farm farm" "music tunes" "science lab" "social atlas" "art studio" "english english"; do node tools/import-island.mjs $p; done
for p in "music tunes" "science lab" "social atlas" "english english" "art studio"; do node tools/import-quests.mjs $p; done
node tools/import-places.mjs; node tools/import-math.ts; node tools/import-review.ts
git status --short                     # nothing changed
node tools/parity-report.mjs           # exit 0: 5 known gaps (stickers), no new ones
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug :app:assembleRelease
$ANDROID_HOME/build-tools/37.0.0/aapt2 dump permissions app/build/outputs/apk/release/app-release-unsigned.apk
python3 -c "import yaml; yaml.safe_load(open('../../../../../../.github/workflows/grade6-android.yml'))"
./gradlew --stop
```

- Every importer rerun left every JSON, generated Kotlin file and test resource byte-for-byte unchanged. The parity report matched all quests, steps, step kinds, places, review questions, farm tables and 3D reachability of the six subject islands; its only gaps are the farm, music, Arabic, math and treasure stickers (30 of 54), which are documented. No lesson content changed.
- The local JVM suite passed **192 tests** with zero failures and zero skipped (170 before). `SaveFixturesTest` (18): saves in the shape of 0.2, 0.3, 0.4, 0.5, 0.6, 0.7, 0.8, 0.9, 0.10 and 0.11 decode with their progress and round-trip; rewards stay idempotent on five migrated saves; eight corrupt or foreign documents are refused; a corrupt document is left on disk after a failed update; a profile at every limit is 265,546 bytes (four: 1,062,066), under the 384 KB budget. `ProcessRecreationTest` (4): a view model rebuilt from a copy of its saved state restores the screen, back history, island and the quest at the same step, and a lesson session; damaged or stale saved values go home without crashing; the saved history is bounded at 40.
- Debug lint completed with **zero errors** and 11 warnings, all of kinds already there (dependency and plugin versions, the ChromeOS ABI note). Lint's accessibility category reported nothing (its checks target XML views); the accessibility findings come from a static source audit (RELEASE-READINESS.md §2).
- The debug and unsigned release builds passed (version 0.12.0, code 12). `app-debug.apk` is 60,154,253 bytes (57.4 MiB) and `app-release-unsigned.apk` 24,488,609 bytes (23.4 MiB), the same lengths as 0.11.0 because of the aligned zip layout (the dex grew by about 1.8 KB; new SHA-256). Breakdown in RELEASE-READINESS.md §6.
- `aapt2 dump permissions` on both APKs: only AndroidX's own `DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`; no INTERNET.
- The CI workflow was checked with `yaml.safe_load` and by running its importer, diff and permission commands locally; it has not run on GitHub.
- No device, emulator or UI run happened. The credits screen, the accessibility fixes (48 dp targets, HELLO sign at 320 dp, switch reading, globe ✕ label), the speech change, cache trimming, rotation and process death on a phone, every runtime budget (cold start, memory, frame rate) and full parity are **not** verified. The owner's step-by-step list is [PHONE-CHECKLIST.md](PHONE-CHECKLIST.md).

## Version 0.11.0 3D sea voyage and walkable islands (#8)

Run from `Grade6/Android` with `ANDROID_HOME=/home/mx/Android/Sdk`:

```sh
node tools/import-places.mjs
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
./gradlew :app:assembleRelease
```

- The importer wrote only `islands/places.json` (the six islands' terraces, paths, places, props and cameras from the web); rerunning it leaves the file byte-for-byte unchanged. No lesson content changed.
- The local JVM suite passed 170 tests with zero failures and zero skipped (148 before). `PlacesTest` (5): the six layouts load once each; every model is a shared GLB; every place maps to real quests of its island and every quest to one place; places stand on their terrace; terrace heights step as the web's do. `IsleWorldTest` (17): each island's path graph is connected and reaches every place; T-junctions, gaps and crossings join; walking arrives and the camera follows; calm arrives at once; taps on a landmark and on the ground; the camera's pan, zoom limits, easing and glide; screen/ground projection round trip; low-RAM thresholds and lite props; the island → place → quest map; the sea berth, voyage timing, view tilt limits and the whale's cycle.
- Debug lint completed with zero errors and 11 warnings, all of kinds already there (dependency and plugin versions, the ChromeOS ABI note); the old `AutoboxingStateCreation` hints in `Sea3DMap.kt` are gone with its rewrite.
- The debug and unsigned release builds passed. `app-debug.apk` is 60,154,253 bytes (57.4 MiB; +6,452,054 bytes over 0.10.0). `app-release-unsigned.apk` is 24,488,609 bytes (23.4 MiB; +5,864,565 bytes). The growth is the 84 island GLB models (56.9 MB raw, about 6 MB compressed).
- No device, emulator or UI run happened. Filament rendering, the models' look, frame rate and memory on a budget phone, lifecycle release (leaving and re-entering islands, rotation, backgrounding), touch gestures, label placement, RTL labels, calm mode and the TalkBack fallback are verified only by source, JVM tests and build. They need the owner's phone check: sail to each island, walk to three landmarks and start a quest from each card, rotate and background the app on an island, turn on calm mode and TalkBack, and if possible try a 2-3 GB phone.

## Version 0.10.0 art island build (#13)

Run from `Grade6/Android` with `ANDROID_HOME=/home/mx/Android/Sdk`:

```sh
node tools/import-quests.mjs art studio
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
./gradlew :app:assembleRelease
```

- The importer wrote only `islands/art-quests.json` (25 quests, 151 steps of 18 kinds, 15 places, 5 units, 6 stickers) and `islands/art-pictures.json` (53 pictures, 37 paintings, 29 tiles, collage pieces, fold stages, clay marks, 12 icons, paints). Rerunning `import-quests.mjs` for music (tunes), science (lab), social (atlas) and english, and `import-island.mjs` for farm, music (tunes), science (lab), social (atlas), art (studio) and english, left every other island JSON byte-for-byte unchanged in `git status`. No lesson wording changed: quest text, hints and sticker facts are the web's verbatim and a test fails if any HTML is left. One sticker id changed, not its text: the art `palmyra` sticker is stored as `art-palmyra` because the atlas already has a `palmyra` sticker. `art.json` (the old lessons, now the quests' review topics `art-<quest>`) is unchanged.
- The local JVM suite passed 148 tests with zero failures and zero skipped (127 before). `ArtQuestTest` (15): the book decodes and all 25 quests reach 3 stars on three seeds; kinds, hints, no HTML; every picture, painting, tile, piece, mark and `svg:` icon a step names exists; stickers unique across islands; stars, the gallery's painting and a sticker once per quest; mixing (mud on a wrong pot), painting (picking first is not a miss, slips), the mirror grid, folding, patterns, perspective, collage, gallery/press/craft scoring, seeded orders. `EaselTest` (6): the drawing codec round-trips within 1/4095, a full drawing is under 10 KB of plain ASCII, damaged saves decode to nothing, close points are skipped and a full drawing stops growing, mirror and mandala copies, drawings kept per profile by id (empty or damaged refused, at most 12), saved and decoded through the repository, and an old save without drawings opens.
- Debug lint completed with zero errors, 11 warnings and 2 hints, all of kinds that were already there (dependency and plugin versions, the ChromeOS ABI note, `AutoboxingStateCreation` in `Sea3DMap.kt`); the new code adds none.
- The debug and unsigned release builds passed. `app-debug.apk` is 53,702,199 bytes (51.2 MiB). `app-release-unsigned.apk` is 18,624,044 bytes (17.8 MiB).
- No device, emulator or UI run happened. The island screen, the ten art games' pictures and touch targets at 320/360 dp, the mirror grid's sideways scroll, the easel's drawing, guides, bitmap release and saving, the gallery and its delete dialog, TalkBack (part actions, the easel's «ارسم دائرة»/«ارسم خطّاً»), calm mode, sound, haptics and large text are verified only by source, JVM tests and build. They need the owner's phone check: play one quest of each art game, draw in each mode, save, reopen the app and delete a drawing, and repeat one painting quest with TalkBack.

## Version 0.9.0 English island build (#14)

Run from `Grade6/Android` with `ANDROID_HOME=/home/mx/Android/Sdk`:

```sh
node tools/import-quests.mjs english english
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
./gradlew :app:assembleRelease
```

- The importer wrote only `islands/english-quests.json` (24 quests, 197 steps of 19 kinds, 12 places, 4 blocks, 20 units, 6 stickers, 3 pictures with their parts, 212 word cards). Rerunning `import-quests.mjs` for music (tunes), science (lab) and social (atlas), and `import-island.mjs` for music, science, social, art (studio), english and farm, left every other island JSON byte-for-byte unchanged in `git status`. No lesson wording changed: quest text and sticker facts are the web's verbatim; the web's `<bdi class="en">` spans became invisible Unicode isolates (U+2066 … U+2069) in the English island's file only, and a test fails if any HTML tag is left or an isolate is unbalanced. `english.json` is unchanged.
- The local JVM suite passed 127 tests with zero failures and zero skipped (103 before). `EnglishQuestTest` (24 new): all 24 quests and 12 places decode and a perfect run gives 3 stars on each for three seeds; their review topics exist; teaching before every graded step with a hint; only playable kinds, every games.ts kind present, no HTML, balanced isolates, none in the other islands' files; stickers unique across books; partial score for a slipped listening round (n − 1)/n; the reveal rule (hint, then glow, next round unlit, a tried option disabled); seeded rounds and options; build (a wrong tile is a miss and stays available), adjective order (book order, never dealt in order over 40 seeds), spelling with a doubled letter, verb/odd/chat (shown lines grow as the child answers), rank (1 − misses/items), memory (slips only on seen cards, hint on the first, no glow); the step machine delegates English steps; the no-voice path (every listening round shows its word and the Arabic note, and finishes); voice choice (offline GB/US first, never a network or uninstalled voice); the bidi helper; HELLO sign and stickers once per quest, letters at 5/10/15/20/24; met words once each in book order; ⭐ add/remove case-insensitive; an old flat word book decodes and keeps every entry and sentence, unknown words grouped last, doubled `englishSeen` or a negative streak refused; flash cards; every `view`, spot and `pic` drawn natively with touch boxes; person specs and word marking; the English read aloud for each answer. The previous 103 tests still pass unchanged.
- Debug lint completed with zero errors, 11 warnings and 2 hints, all of kinds that were already there (dependency and plugin versions, the ChromeOS ABI note); the new code adds none.
- The debug and unsigned release builds passed. `app-debug.apk` is 51,766,743 bytes (49.4 MiB). `app-release-unsigned.apk` is 18,346,916 bytes (17.5 MiB).
- No device, emulator or UI run happened. The island screen, the ten games' layouts at 320/360 dp, left-to-right English inside the Arabic screens, the pictures and people, the text-to-speech voice (with and without an installed English voice, sound on and off, released when the app goes to the background), TalkBack, calm mode, haptics and large text are verified only by source, JVM tests and build. They need the owner's phone check: play one quest of each block with a British or American offline voice installed, once with no English voice (or sound off), open the word book and play ten flash cards, and repeat one quest with TalkBack.

## Version 0.8.0 atlas island build (#12)

Run from `Grade6/Android` with `ANDROID_HOME=/home/mx/Android/Sdk`:

```sh
cd tools && node import-quests.mjs social atlas && cd ..
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
./gradlew :app:assembleRelease
```

- The importer wrote `islands/social-quests.json` (25 quests of shared kinds, 13 places, 5 units, 6 stickers), `islands/atlas-map.json`, `islands/globe.json` (173 countries, 22 Arab, 71 full cards with flags; it replaces the old outline-only file) and the test resource `atlas-web-pictures.json` (45 pictures). Rerunning `import-quests.mjs` for music and science and `import-island.mjs` for music, science, social, art, english and farm left every other island JSON byte-for-byte unchanged. No lesson wording changed: quest text, country facts and sticker facts are the web's verbatim, and a test fails if any HTML tag is left.
- The local JVM suite passed 103 tests with zero failures and zero skipped (83 before). `AtlasQuestTest` (10): all 25 quests and 13 places decode and a perfect run gives 3 stars on each; teaching before every graded step with a hint; partial scores; the reveal rule on a map label; compass rays and stickers once per quest (25 rays, 6 stickers); visits once, old saves without visits, a doubled visit refused; every map, timeline and question map drawn natively; the 45 native pictures match the web's SVG (size, places, each name within 0.15 units, marks); each place's anchor hits it. `GlobeTest` (4): the world's counts and map decisions, projection round-trips, `countryAt` on Syria, Lebanon, Palestine, Djibouti, Qatar, Cyprus, Morocco, Somalia, South Sudan, the Bahrain and Comoros dots, Russia and Fiji on both sides of 180°, the sea. `GlobeGameTest` (6): exploring, the round draw, both games' rules, mode switches and saving. The music `QuestTest` (11) and `ScienceQuestTest` (9) still pass unchanged.
- Debug lint completed with zero errors, 11 warnings and 2 hints, all of kinds that were already there (dependency and plugin versions, the ChromeOS ABI note, `AutoboxingStateCreation` in `Sea3DMap.kt`); the new code adds none.
- The debug and unsigned release builds passed. `app-debug.apk` is 51,007,830 bytes (48.6 MiB). `app-release-unsigned.apk` is 18,112,351 bytes (17.3 MiB).
- No device, emulator or UI run happened. The island screen, the maps and timelines, the globe's drawing, drag, inertia, pinch and frame rate on a 2 GB phone, the flags, TalkBack (places, globe actions), calm mode, sound, haptics and large text are verified only by source, JVM tests and build. They need the owner's phone check: play a map quest and a timeline quest, turn and pinch the globe, open a few cards (Palestine, Fiji, Bahrain), play five rounds of each game, and repeat once in calm mode and once with TalkBack.

## Version 0.7.0 science island build (#11)

Run from `Grade6/Android` with `ANDROID_HOME=/home/mx/Android/Sdk`:

```sh
node tools/import-quests.mjs science lab
node tools/import-quests.mjs music tunes
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
./gradlew :app:assembleRelease
```

- The importer wrote only `islands/science-quests.json` (17 quests, 138 steps of 9 shared kinds, 10 places, 4 units, 6 stickers, 38 pictures with their parts). Rerunning the music import left `islands/music-quests.json` byte-for-byte unchanged, and no other island JSON changed in `git status`. No lesson wording changed: quest text and sticker facts are the web's verbatim, and a test fails if any HTML tag is left. The importer fix that keeps `truth: false` on true/false items changed no existing file (music has no true/false items).
- The local JVM suite passed 83 tests with zero failures and zero skipped (74 before). `ScienceQuestTest` (9 new): all 17 quests and 10 places decode and a scripted perfect run gives 3 stars on each; teaching before every graded step, each with a hint; partial scores (a missed choice, a label part missed once = 1/n lost); the reveal rule (hint on the first miss, glow from the second, each new part unlit); crystals and stickers given once per quest across double saves and replays, 17 crystals and 6 stickers at the end; old saves decode without stickers and a doubled sticker is refused; every `view`/`pic` a step names has a native painter and every spot it asks for has a touch box or pill inside the picture; only shared kinds and no HTML; the picture stage helpers. The music `QuestTest` (11) still passes unchanged.
- Debug lint completed with zero errors and 11 warnings, all of kinds that were already there (dependency and plugin versions, the ChromeOS ABI note); the new code adds none.
- The debug and unsigned release builds passed. `app-debug.apk` is 50,412,278 bytes (48.1 MiB). `app-release-unsigned.apk` is 17,910,131 bytes (17.1 MiB).
- No device, emulator or UI run happened. The island screen, the 38 pictures and their experiments, touch-target placement over the pictures, TalkBack labels, calm mode, sound, haptics and large text are verified only by source, JVM tests and build. They need the owner's phone check: play each science quest once, once more in calm mode, and once with TalkBack on a picture step.

## Version 0.6.0 music island build (#10)

Run from `Grade6/Android` with `ANDROID_HOME=/home/mx/Android/Sdk`:

```sh
node tools/import-quests.mjs music tunes
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
./gradlew :app:assembleRelease
```

- The new importer wrote only `islands/music-quests.json` (10 quests, 93 steps of 14 kinds). Rerunning it gives the same bytes. Rerunning `tools/import-island.mjs` for music, science, social, art, english and farm left every existing JSON byte-for-byte unchanged in `git status`; the music review topics are unchanged. No lesson wording changed: the quests' text is the web's verbatim (`<b>` kept as `**bold**`), and a test fails if any HTML tag is left.
- The local JVM suite passed 74 tests with zero failures and zero skipped. `QuestTest` (11 new) covers: all ten quests and eight places decode, and a scripted run with the right answer at every step (the drum with exact tap times) finishes each with 3 stars; teaching before every graded step, each with a hint and an explanation; the web's partial scores (a missed melody, one missed rain drop, a quest of misses → 0 stars); the hint on the first miss and the glow on the second, disabled wrong options, the drum's tap-count notes and guide mode; the drum tolerance from the first tap (late start accepted, 0.32 vs 0.45 of a beat); the measure game and its undo; the shared kinds' scoring (twoway, sort, order, match, tf, label, choice, number), the tf fix line and guided «أتعلّم»; golden notes once per quest, saving a run twice changes nothing, pearls and best stars; a run round-trips through JSON and an old save decodes with the new fields' defaults; the importer's invariants (no unknown kind, no `label` without an island picture, every note, glass, rhythm, picture and sound named exists); the synth (no NaN, every sample within ±1, A4 = 440 Hz, C4 ≈ 261.63 Hz, sharps equal flats, the piano's strongest frequency is the note's own, a rhythm's cues are on its beats).
- Debug lint completed with zero errors and 13 warnings, all of kinds that were already there (dependency versions, the ChromeOS ABI note, `AutoboxingStateCreation` in `Sea3DMap.kt`); the new code adds none.
- The debug and unsigned release builds passed. `app-debug.apk` is 49,968,151 bytes (47.7 MiB). `app-release-unsigned.apk` is 17,760,978 bytes (16.9 MiB).
- No device, emulator or UI run happened. The island screen, the quest player, every game's layout at 320/360 dp, TalkBack labels, the sound (synth timbres, audio focus, ducking, release on stop), haptics, calm and large text are verified only by source, JVM tests and build. They need the owner's phone check: play each quest once with sound on and once with sound off, tap the drum game on a real touch screen, and rotate during a quest.

## Version 0.5.0 farm island build (#9)

Run from `Grade6/Android` with `ANDROID_HOME=/home/mx/Android/Sdk`:

```sh
node tools/import-island.mjs farm farm
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
./gradlew :app:assembleRelease
```

- The importer regenerated only `islands/farm.json` and `islands/barn.json`. Rerunning the other regions (music, science, social, art, english) left their JSON byte-for-byte unchanged in `git status`. The farm review questions are unchanged.
- The local JVM suite passed 63 tests with zero failures and zero skipped. There are 14 new tests: `FarmPlayTest` (12) and `FarmLayoutTest` (2). They cover all seven quests in story order, the wrong-tool hint and second-miss reveal, the pick and dial tasks, action-driven stages including the three cotton rounds, helper bonuses, scoring with idempotent rewards and replay, quest unlocks, ship orders, decorations, old-save defaults, round-tripping a saved run, and the scene's touch targets at 320 dp.
- Debug lint completed with zero errors. The 11 warnings and 2 hints were already there: dependency versions, the ChromeOS ABI note and `AutoboxingStateCreation` in `Sea3DMap.kt`.
- The debug and unsigned release builds passed. `app-debug.apk` is 49,261,007 bytes (47.0 MiB). `app-release-unsigned.apk` is 17,366,083 bytes (16.6 MiB).
- No device, emulator or UI run happened. The farm scene, animations, TalkBack labels, calm mode, sound and haptics, and 320 dp layout are verified only by source, JVM tests and build. They still need the owner's phone check below.

## Version 0.4.0 PR build

The local JVM suite passed 49 tests. Debug lint completed with zero errors. Debug and unsigned release builds passed. Package inspection confirmed that both APKs contain the six offline curricula, farm inventory catalog and Atlas outlines. The packages are app-debug.apk (46.0 MiB) and app-release-unsigned.apk (16.4 MiB). The Grade 6 Android workflow produces a debug APK for the owner from each qualifying pull request.

## Owner acceptance for the island PRs

Use an ARM64 Android 10+ phone. On a fresh offline profile, visit Treasure first, leave before the review ends, and move between the eight other islands out of curriculum order. Repeat on an upgraded profile and compare earlier scores and rewards. Check the flat map and 3D landing, touch movement, system back, RTL, larger type, reduced motion and audio preferences.

Play a farm tool sequence, a musical scale, a science activity and a geography lesson. Rotate the globe and find a country. Save and reopen a painting and bookmark an English word. Switch profiles, rotate the device and restart offline. Verify profile isolation and progress persistence. Record the device, OS, PR commit and observations in [#15](https://github.com/shibl/sindibad/issues/15).

## Historical verification — 2026-10-20

This record distinguishes build/JVM/static evidence from runtime evidence.
The owner explicitly reserved playing the game on a phone for later.
Nothing below claims Android UI, phone performance or full website parity.

## Automated checks

- `:app:testDebugUnitTest`: 42 tests, zero failures.
  Covers all eight Arabic topic sessions and 149 bank entries, mandatory
  teaching, retries, scoring thresholds, sentence order/endings, restoration,
  adaptive question selection, best-score preservation, idempotent rewards,
  prerequisite unlocks, corrupt/future saves, concurrent DataStore writes
  and closing/reopening persistent storage. The expanded suite covers all 11
  math topics (167 bank entries), 201 seeds of division/GCD/LCM questions,
  numeric range acceptance, negative/improper values, payment restoration,
  all referenced control/diagram assets, guardian wins/losses/idempotent rewards,
  all 15 cosmetics, concurrent duplicate purchases, six-subject treasure review,
  certificate gating and migration from the original profile format.
- `:app:lintDebug`: zero errors and zero warnings, including explicit
  Android 12+ backup exclusions. All final Gradle tasks also passed through
  the checked-in `./gradlew` with the verified distribution checksum.
- `:app:assembleDebug`: installable debug APK, 37.92 MiB (includes debug tooling).
  APK inspection confirms min SDK 33, target SDK 37, 234 shared PNGs, four
  TTF fonts, no internet permission, no HTML/JS/TS runtime assets and no
  unused GLB catalog bundled into the initial app. `apksigner verify`
  also passed for the debug APK.
- `:app:assembleRelease`: optimized unsigned APK (8.82 MiB); production signing is
  intentionally not configured.
- Shared-art validator: 344 entries, SHA-256/size checks, standalone SVG
  gradient references, no executable SVG content, embedded GLB textures,
  valid moving-node references. Khronos glTF validator: zero errors/warnings.
- USDZ conversion: `sea/letters` and `farm/shamiCow` exported with Blender
  5.2.1 LTS; both USDZ ZIP archives passed integrity checks. Swift/RealityKit loading remains unverified.
- Static inspection of exported Yasmina artwork found a Skia gradient
  opacity problem. Rasterization moved to resvg; the corrected PNG was
  inspected. No Android screen was opened.
- Shared learning extraction: every math lesson SVG is accounted for. All
  1,000 ship cosmetic combinations reconstruct the original SVG geometry from
  26 shared layers. Exported helm, waterwheel, geometry and composite ship
  artwork were inspected as static files. This is not app/UI verification.
- All 234 PNGs in the debug APK match the final shared files byte-for-byte.
  Package version is 0.2.0 (2), minSdk 33 / targetSdk 37; debug signing verifies.

The website's full `npm test` suite includes browser gameplay, so it was
not run under the owner's no-launch instruction. No web runtime, content
or generated `.js` files were edited.

## Owner's later phone checklist

1. Install the debug APK on Android 10 or newer.
2. Pick each hero; create/switch two local profiles and check isolation.
3. Enter voyage 6 and the Arabic island. Verify RTL, diacritics and art at
   normal and large system font sizes.
4. Complete teaching cards before answering. Review teaching during a
   question, try wrong answers twice, and try every activity type.
5. Finish/replay a lesson: best stars remain, new stars award pearls only
   once. Restart the app and check persisted progress.
6. Rotate/background during teaching and a sentence-building question;
   verify restored state. Check system back and save-failure behavior.
7. Test mute, vibration and reduced movement, TalkBack, large text,
   navigation bars and small-screen scrolling.
8. Earn two Arabic stars, enter math and test the line, dial, coin tray and
   waterwheel using touch, slider accessibility actions and the step buttons.
   Check negative numbers, improper fractions and accepted angle ranges.
9. Use review, complete a guardian challenge, buy/equip/reset cosmetics, switch
   profiles and reopen. Verify purchases and rewards are isolated and durable.
10. Treasure is open from the first voyage (#35/#36); the atlas island
    (#12) adds no lock. Full journey acceptance needs the remaining native
    islands; do not bypass their locks.
11. Enable airplane mode. All current content should remain available.

Do not interpret the coming-soon islands as completed ports. Native 3D,
all remaining subjects and complete phone acceptance remain tracked in
[#3](https://github.com/shibl/sindibad/issues/3).

## 0.3: the 3D sea — 2026-10-29

- `:app:testDebugUnitTest`: 47 tests, zero failures, including five for the
  sea layout (`SeaLayoutTest`): every island and landmark on screen at
  three phone sizes and a landscape tablet, islands kept apart, taps finding
  the right island, every island placed, and positions equal to
  `Web/worlds/grade6.ts`.
- `:app:lintDebug`: passed (lint aborts on error). `:app:assembleDebug`:
  about 47 MB, with the 13 sea models and Filament's 64-bit ARM libraries.
- Not verified here: no emulator could run in the build container (no
  hardware virtualisation), so the 3D drawing itself was first seen on the
  owner's phone. Nothing above claims how it looks or performs on a device.

## 0.12.1: minimum Android lowered to 9 (API 28)

The owner asked for wider compatibility. `minSdk` went from 33 to 28. Lint's `NewApi` check found only the two Android 12 splash-screen theme attributes. These moved to `res/values-v31/themes.xml`, so Android 9–11 show the plain blue window background at start.

Run locally (no device, emulator or UI run):

```
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug :app:assembleRelease
```

- Passed: 192 JVM tests with 0 failures; lint has 0 errors and 0 `NewApi`/`InlinedApi` issues.
- `aapt2 dump badging` reports `minSdkVersion:'28'`, version 0.12.1 (13), `arm64-v8a` only.
- The debug signature verifies.
- APK sizes:
  - debug: 60,383,945 B
  - release, unsigned: 24,619,881 B
- Still ARM64 only, so 32-bit-only phones cannot install the app.

Phone check needed on Android 9–12: start screen, TTS, the 3D sea (Filament), audio, the system back button, and the dark status bar.

## 0.12.1: fix the 3D sea crashing on the first touch

**Found on a phone.** On a Galaxy A50 with Android 11, the first drag on the 3D sea crashed the app: a SIGSEGV in Filament's `Camera.nLookAt`, from `SeaRenderer.nudge`. A second crash, in `libhwui`'s RenderThread, came from the same dead surface.

**Cause.** `Sea3DMap` and `Isle3D` used `DisposableEffect(lifecycle, renderer) { val r = renderer; … onDispose { r?.destroy() } }`. The AndroidView factory sets `renderer` before effects run, so the first effect already held the new renderer. When the key changed from `null`, Compose disposed that first effect, and its `onDispose` destroyed the live renderer under a second after it was made. The last frame and the labels stayed on screen, so the sea looked alive; the next drag used the destroyed camera.

**Fix.**
- The renderer is destroyed only in `AndroidView(onRelease = …)`.
- The lifecycle effect is keyed on the renderer captured during composition, and only pauses or resumes it.
- `FilamentStage.lookAt` and `SeaRenderer.sail`/`nudge` do nothing once the stage is destroyed.

**Checked.** 192 JVM tests pass and lint has 0 errors. The owner installed the debug build (`v1-debug.apk`) on the Galaxy A50 and confirmed the crash is gone.
