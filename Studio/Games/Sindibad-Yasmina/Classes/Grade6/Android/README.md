# Android

Working on the code? Start with [CLAUDE.md](CLAUDE.md), a one-page map. Older version notes: [docs/HISTORY.md](docs/HISTORY.md).

The native rebuild uses the website as its reference.

## Native Android

Kotlin and Jetpack Compose, **Android 10 / API 29 minimum**, compile/target
API 37. No WebView, JavaScript runtime, HTML lesson rendering or transpiled
web game. Progress is tracked in [#3](https://github.com/shibl/sindibad/issues/3)
through real GitHub sub-issues assigned to `sam-a1a`.

This is an incremental native implementation. **Full website parity is not
claimed**: it waits for every feature issue to be finished and for the owner's
phone acceptance ([docs/PHONE-CHECKLIST.md](docs/PHONE-CHECKLIST.md)), which has
not happened yet. Nothing in this app has been run on a phone or emulator by
the developers.

### Web experience port

The native title, profiles, all-voyages chart, and guided sea route use the web
game's artwork and layout as their reference. A new child starts with a playable
opening that the web game does not have yet: Hudhud's letter, the fog, the hero, the
language, the grade (1 to 6), the name on the sail and the first star, then the ship sails to Arwad in 3D (`ui/opening/Onboarding.kt`).
The chosen grade is saved and shown at sea; every grade still opens the Grade 6 lessons.
After the opening the language is changed only in the settings.
On Letters Island, **Play** opens the original walkable 2D map, with
analog stick movement, villagers, golden letters, the word bridge, and saved rewards.
The star over the next villager marks who can talk. Claim their letter to
unlock the next conversation. The Arabic lesson list is available in the
quest log and when using TalkBack.
Lessons use the existing native activity UI for now. The other islands, full
English localization, and exact visual and timing comparisons are still open.

`node tools/import-opening.mjs` and `node tools/import-walk.mjs` refresh the data
from the web source. Add `--art` to either command to re-export its original
artwork with Inkscape. `node tools/make-voyage.mjs` builds the ship, Arwad and the
dolphins, and `tools/compile-materials.sh` compiles the water and the sky. Run
`node tools/make-walk-rigs.mjs` to refresh the articulated walking layers. The app uses the
bundled results offline. The original
island ground is rasterized ahead of time. Native walking and resting
animations run while the island is visible and the activity is resumed.

## Status by issue (0.12.0)

What each issue delivered natively, and what is still missing, gathered from the
«Not yet» notes below and the release audit
([docs/RELEASE-READINESS.md](docs/RELEASE-READINESS.md)).

| Issue | Delivered | Still missing |
| --- | --- | --- |
| 0.2 base | Profiles, Arabic (149 bank entries) and math (167) topics, review, guardians, shop, treasure and certificate | Unfinished lessons are not a durable resume after a force-stop; Arabic, math and treasure stickers |
| #9 farm | The seven quests in a native farm scene, harvests, orders, decorations, helpers | Farm levels beyond a number, farm stickers, helper voices, the ship's sailing animation after a sale, crops in 3D |
| #10 music | Ten quests: piano, staff, rhythm, drum, glasses, measure games; the synth | Music stickers, the web's room echo; black piano keys are about 32 dp wide |
| #11 science | Seventeen quests with native experiment pictures; the sticker album page | Experiment sounds; the lighthouse beam; large text inside pictures; the full album across islands |
| #12 atlas | Twenty-five quests with maps and timelines; the globe and its two games | The perspective three.js-style globe (native one is orthographic, unlit); large text inside maps; sounds beyond right/wrong/finish |
| #14 English | Twenty-four quests, ten language games, word cards, word book, offline speech | The parrot's flying and the web's sound effects |
| #13 art | Twenty-five quests, ten art games, the easel «مرسمي» with saved drawings, the gallery | The brush's animations and the web's sound effects |
| #8 3D | The 3D sea voyage and six walkable 3D islands (Filament) with a 2D fallback | A 3D hero, occlusion of the hero and labels, ship's wake/flag/lanterns, night and sunset, the web's walkers, sparkles and golden arrow |
| #15 release readiness | Parity report, importer-freshness and parity CI, save fixtures 0.2→0.11, process-death tests, accessibility fixes, credits screen, packaging docs and phone checklist (0.12.0) | Every runtime budget (start time, memory, frame rate) and every visual/TalkBack check needs the owner's phone; owner decisions in RELEASE-READINESS.md §10 |

The automated parity report (`node tools/parity-report.mjs`) finds every web
quest, step, place and review question of the six subject islands in the app;
its only gaps are the stickers of the farm, music, Arabic, math and treasure
regions.

## Grade 6 island travel

Sail opens the full-screen 3D sea directly. The floating HUD includes the guided
**Voyage route** and **All voyages**. Arwad Port introduces the controls
on the first visit. Pinch or use the zoom buttons to explore the sea
and the 3D islands. Dragging an island camera eases toward the touch
position and flicks coast to a stop. The walking camera follows with a gentle delay, then settles when the sailor stops. Tap open water to close an island's
selection card. The chosen hero stands on the dhow deck and follows its roll.
The camera follows the sailor through a full passage and holds at the berth
before opening the island. Play on the guided route shows the same departure
and arrival as a 2D sailing scene. On walkable 3D islands, tap a destination to
walk there or tap a landmark to visit it.
Island labels show earned and available stars. The home button opens
the main menu from the sea and island views. Visit the subject stops in any order.
The route shows one island at a time, the preceding stop’s score and the next
stop. Swipe or use Previous and Next to browse it, then select the island and
use **Play**. The route also serves as the TalkBack and 3D fallback view.
The six subject islands open as walkable 3D islands where available. Treasure
shows the exact review goal and how to collect the certificate.

The six subject ports cover 7 farm lessons, 10 music lessons, 17 science lessons, 25 Atlas lessons, 25 art lessons and 24 English units. The native app plays the farm's seven quests in a native scene with harvests and ship orders, the music island's ten quests with its piano, staff, rhythm, drum and glasses games, the science island's seventeen quests with their native experiment pictures, the atlas island's twenty-five quests with native maps and timelines, a native globe with country cards and its two games, the English island's twenty-four quests with its ten language games, word cards and word book, the art island's twenty-five quests with its ten art games, a free easel «مرسمي» with saved drawings and the gallery wall, subject practice, and offline English speech when a local voice is available. The [tracker](https://github.com/shibl/sindibad/issues/3) records outstanding specialized activities and owner phone acceptance.

## Grade 6 lessons

### Letters Island – resident activities

The resident opens a room before the first task. Move a tool to the example
area to reveal the worked example. Drag or tap twice to handle the props.

| Resident | What the player does |
| --- | --- |
| Huda | Distribute three shuffled words to the pupils' desks. The blackboard fills as they sit. Correctly placed cards stay after a mistake. |
| Bookseller | Empty the delivery tray into labelled crates and see the book collection grow. |
| Storyteller | Patch torn sentences into a book, then turn through the repaired pages. |
| Calligrapher | Fit both word discs, then turn the key to unlock the gate. |
| Poet | Restore both missing vowel marks in ink before the sheet flies away. |
| Postman | Load envelopes onto the three tense boats. |
| Scribe | Stamp the draft, melt the seal to revise it or deliver the envelope to the courier's bag. |
| Printer | Set the type and operate the printing handle. |
| Fisher and child | Net the larger fish and thread the vowel pearls in the two optional pier games. |

Arabic lessons use the same playable room when opened from a resident, the lesson
list, or a saved session. The Arabic guardian mixes rooms while retaining the
three-heart challenge. Each scored resident contributes a letter. Complete the
first three to unlock free visits, then finish the five remaining lessons in
any order and fit all eight letters at the monument. Saved rewards count toward
the new word.

An object may also be tapped and then its destination tapped. Each resident's
hint opens the relevant examples. Incorrect placements return the object to
play; a later repair keeps the original first-attempt score. Completed jobs
use the existing topic, save and reward rules. Scored visits resume at the
current item after recreation. The shore games are unscored and repeatable.
The interiors use the offline atlas in `art/png/walk/letters-rooms.jpg`.
The classroom uses `classroom.jpg` with board and desk targets aligned to the art.
The island renderer extends the sea beyond each edge when it loads the map and
fades the four margins together without changing tile or interaction coordinates.


Letters Island uses the analog stick with acceleration and braking, articulated
walking limbs, front/rear and mirrored side views, resting motion and speaking gestures for villagers. Hudhud
follows in flight and occasionally lands and hops before returning to the
sailor. Drag across Letters Island to explore the full map, pinch to zoom,
and use the joystick to return to smooth camera follow. The golden-letter
counter highlights each piece of the key as villagers award it, with a typed
explanation and a shortcut to the monument. The final key lights the slots
and raises a fluttering pennant; the fountain's water jets and ripples animate.
Lesson and activity screens use pinch magnification and two-finger panning.
Questions, lesson explanations and feedback reveal gradually in place.
The globe retains its own map zoom. Successful stage results show a brief
confetti celebration and larger earned stars.


Subject islands teach through explanations, interactive examples, practice and review. The
[lesson guide](docs/CURRICULUM.md) describes what learners can do on each island.

## Fullscreen and sound

The game is locked to portrait and draws edge to edge. Only the status bar is hidden, so one swipe up
leaves the game. It borrows audio focus while open: music from another app pauses and resumes afterwards.
The sea HUD floats over the scene with a soft dark fade at the top. Staggered clouds close and reopen when changing screens. Menus, dialogs and
speech panels grow in and shrink out. Calm mode uses smaller movement and
keeps the cloud and sailing transitions.
Game controls avoid display cutouts and the keyboard where needed.

The native app streams three bundled stereo recordings (about 67 kbps Opus) offline. Track plays in the
main menu, alt#1 accompanies sailing and island exploration, and alt#2 plays during
subject activities. Each recording loops and continues between scenes sharing it.
Correct and wrong answers use distinct recorded cues. Passing a stage plays a short victory fanfare with the background track paused until the fanfare finishes. Button and dialogue cues are generated locally. Music and English
listening exercises and free instruments have no background music. In «ضبط», «الصوت» mutes all audio and «الموسيقى» turns off only
the soundtrack. Separate sliders adjust effects and music levels. Stage settings open over the current game. Piano keys play their own notes and use the correct-answer cue only when the task is complete. The choices are saved per player. Media volume controls the app,
and music and effects stop when it leaves the foreground. Sea and island
scenes play a 40-second shoreline recording underneath the music. Letters Island
adds a softer recorded crowd conversation, with short voiced greetings at the
start of resident dialogues. The Sound switch controls both loops and effects
independently of the soundtrack setting. The Haptics switch controls
feedback on buttons, navigation and answers. Turning it on gives a preview.
Correct answers and island confirmation give two short pulses. Wrong answers
give one longer pulse. The app follows Android's touch vibration setting.
[Shoreline recording and license](app/src/main/assets/audio/shore-source.txt).
[Letters Island crowd recording and license](app/src/main/assets/audio/letters-crowd-source.txt).
[Answer and victory sound licenses](app/src/main/assets/audio/feedback-source.txt).

## Shared artwork

[`../Shared/Art/`](../Shared/Art/README.md) owns the exported asset catalog:
234 SVG/PNG illustrations and interaction states, 110 GLB models, four TTF fonts and attribution.
`tools/pack-pictures.py` packs its PNGs, and the Android-only ones in `art/png/`, as WebP into the app. Gradle generates
Android font/icon resources from the same files. Original art is reused through native controls and shared bitmap layers. Only the assets the app needs are bundled. The build compacts the 3D models
without a visible change (`buildSrc/`), and the maths instruments are drawn in Kotlin (`ui/MathTools.kt`).

The same art can be used from Swift. The shared folder includes a tested
GLB-to-USDZ conversion command for RealityKit.

## Build without launching

Open this directory as a Gradle project in Android Studio, or:

```sh
cd Android
# Set JAVA_HOME to a JDK supported by Gradle (JDK 17+; verified with JBR 25).
# Set ANDROID_HOME, or add sdk.dir to ignored local.properties.
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
```

The checked-in wrapper is Gradle **9.9.4**, with its official distribution
SHA-256. `assembleDebug` creates the installable, debug-signed APK at
`app/build/outputs/apk/debug/app-debug.apk`. It does not install or launch
anything. `:app:assembleRelease` creates an optimized **unsigned** release
APK, or a signed one when a release keystore is given outside the repository
([docs/PACKAGING.md](docs/PACKAGING.md)).

The owner reserved all phone/UI playtesting for later. No emulator,
instrumentation test, game launch, browser gameplay or device install was
performed for this handoff. See [verification](docs/VERIFICATION.md).

## Pinned stable versions

Verified on **2026-12-27** against Google Maven, Maven Central and Gradle's
release service; exact coordinates are in `gradle/libs.versions.toml`.

| Dependency | Version |
| --- | --- |
| Android Gradle plugin | 9.5.3 |
| Android SDK Build Tools | 37.0.0 |
| Gradle | 9.9.4 |
| Kotlin / Compose compiler / serialization plugin | 2.5.0 |
| Compose BOM | 2026.12.00 |
| Compose UI, foundation, runtime, animation | 1.13.1 through the BOM |
| Material 3 | 1.4.0 through the BOM |
| Activity Compose | 1.13.1 |
| Lifecycle | 2.11.1 |
| DataStore | 1.3.0 |
| Coroutines | 1.11.0 |
| Kotlin serialization JSON | 1.13.0 |
| JUnit Jupiter / platform | 6.1.3 |
| Filament / gltfio | 1.82.0 |

AGP's built-in Kotlin is enabled; the Compose and serialization plugins
resolve the Kotlin compiler at the catalog version. No legacy
`org.jetbrains.kotlin.android` plugin is applied.

Sources: [AGP compatibility](https://developer.android.com/build/releases/agp-9-5-0-release-notes),
[AndroidX stable releases](https://developer.android.com/jetpack/androidx/versions),
[Kotlin releases](https://kotlinlang.org/docs/releases.html),
[Gradle current release metadata](https://services.gradle.org/versions/current).

## Layout

- `app/.../domain/`: immutable game/session rules; no Android dependencies.
- `app/.../content/`: native typed curriculum definitions.
- `app/.../data/`: versioned, atomic DataStore persistence.
- `app/.../ui/`: Compose screens and a bounded bitmap cache for shared art.
- `GameViewModel`: navigation/session restoration and repository operations.
- `app/src/test/`: scoring/session and real DataStore persistence tests.

No internet permission, accounts, telemetry, advertising or purchases.
Cloud backup and OS device transfer are disabled for local profiles.
Content remains **draft, pending review by Syrian educators**. Question
wording, answers, hints and rules come from the existing web banks;
HTML teaching cards become native text, labeled word tiles and exported
illustrations. Geometry measurements also have native text for TalkBack.
`tools/import-math.ts` and `tools/import-review.ts` preserve curriculum data
at development time; no JavaScript or HTML is bundled or interpreted in the app.
Divisibility generation and all interaction/scoring rules are native Kotlin. The source
web curriculum files were not edited.
