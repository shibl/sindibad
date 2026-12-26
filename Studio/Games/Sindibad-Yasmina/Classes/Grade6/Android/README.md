# Android

The native rebuild uses the website as its reference. The [web edition](webapp/README.md)
still builds separately and runs the original website inside an Android WebView.

## Native Android

Kotlin and Jetpack Compose, **Android 9 / API 28 minimum**, compile/target
API 37. No WebView, JavaScript runtime, HTML lesson rendering or transpiled
web game. Progress is tracked in [#3](https://github.com/shibl/sindibad/issues/3)
through real GitHub sub-issues assigned to `sam-a1a`.

This is an incremental native implementation. **Full website parity is not
claimed**: it waits for every feature issue to be finished and for the owner's
phone acceptance ([docs/PHONE-CHECKLIST.md](docs/PHONE-CHECKLIST.md)), which has
not happened yet. Nothing in this app has been run on a phone or emulator by
the developers.

### Web experience port

The native title, profile and hero selection, opening story, all-voyages chart,
and guided sea route now use the web game's artwork and layout as their reference.
On Letters Island, **Play** opens the original walkable 2D map, with
analog stick movement, villagers, golden letters, the word bridge, and saved rewards.
The star over the next villager marks who can talk. Claim their letter to
unlock the next conversation. The Arabic lesson list is available in the
quest log and when using TalkBack.
Lessons use the existing native activity UI for now. The other islands, full
English localization, and exact visual and timing comparisons are still open.

`node tools/import-opening.mjs` and `node tools/import-walk.mjs` refresh the data
from the web source. Add `--art` to either command to re-export its original
artwork with Inkscape. Run `python3 tools/make-passengers.py` after changing
the walking hero artwork to refresh both deck models. Run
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

## Version 0.12: release readiness (#15)

- An audit of content parity and attribution, accessibility and 320 dp layouts,
  lifecycle and process recreation, saves, offline use and permissions, APK
  size and performance budgets: [docs/RELEASE-READINESS.md](docs/RELEASE-READINESS.md).
- «عن الرحلة» is now an about-and-credits screen: the version, the draft
  marking, the web's licence lines verbatim (Web/about.html), the bundled font's
  licence text and the open-source libraries.
- Fixes: 48 dp touch targets for piano keys, key gaps, farm plots and map taps;
  a TalkBack label on the globe card's ✕; the HELLO sign fits at 320 dp;
  settings switches read once; practice-card speech only uses an installed
  offline voice and stops with the screen; cached art is released on memory
  pressure; the saved back history is bounded and tolerates unknown screens.
- Tests: old saves of every version from 0.2 to 0.11 decode
  (`SaveFixturesTest`), corrupt saves are refused and kept, the save size
  budget, and the view model rebuilt from saved state (`ProcessRecreationTest`).
- CI (`.github/workflows/grade6-android.yml`) reruns every importer and fails on
  any diff, runs the parity report, tests, lint, both APKs, checks that no
  INTERNET permission is requested, and uploads both APKs.
- Packaging, signing, versioning and adb install: [docs/PACKAGING.md](docs/PACKAGING.md).
  An optional release signing config reads a keystore from Gradle properties or
  environment variables; none is committed.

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
The interiors use the offline atlas in `app/src/main/assets/png/walk/letters-rooms.png`.
The classroom uses `classroom.png` with board and desk targets aligned to the art.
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

The game draws edge to edge, behind Android's status and navigation areas.
Swipe from an edge to reveal the normally hidden system controls temporarily.
The sea HUD floats over the scene with a soft dark fade at the top. Staggered clouds close and reopen when changing screens. Menus, dialogs and
speech panels grow in and shrink out. Calm mode uses smaller movement and
keeps the cloud and sailing transitions.
Game controls avoid display cutouts and the keyboard where needed.

The native app streams three bundled stereo recordings offline. Track plays in the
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

## Version 0.11: sailing the 3D sea and walking the six islands (#8)

**Rendering stack, validated.** Filament 1.77.3 with gltfio, called from
Kotlin, stays the 3D engine (chosen in 0.3; kept after this issue):

- It is Google's native, physically based renderer for Android, maintained,
  Apache-2.0, ships as AARs from Maven Central, and loads the shared GLB
  models directly, the same files the web and iOS use. Its gltfio ubershaders
  cover the models' materials, so no hand-compiled material is bundled.
- No WebView, JavaScript or HTML; nothing is downloaded at run time.
- Alternatives weighed: SceneView/ARCore wraps Filament and adds size and
  AR features we do not need; a hand-written OpenGL ES renderer would need
  our own glTF loader and shaders; Unity/Godot would add an engine runtime
  of tens of MB and a second toolchain.
- Budget phones (Android's low-RAM flag, or an app memory class of 192 MB
  or less): the picture is drawn at 70% of the screen's pixels and scaled
  up, at most 20 frames a second (30 otherwise), no MSAA, only the web's
  `lite` props and no drifting mist. Every phone draws a frame only when
  something moved, and nothing while the screen is paused.
- Fallback: if Filament fails to start or load, the app returns to the
  flat sea list or the island's 2D place screen, which stay complete; the
  **2D** button and TalkBack use them too.

**The sea.** A tap on an island or its label sails the dhow there along a
curve (0.8 to 2.8 s, as the web), then opens it; the ship waits at that
island when you come back. Dragging tilts the view a little and it eases back.
Distance haze, the whale surfacing near the port every 16 s, gulls, and
clouds over locked islands (none are locked in grade 6).

**The islands.** The farm, music, science, atlas, art and English islands
are walkable 3D scenes built from the web's layouts (`islands/places.json`,
imported by `tools/import-places.mjs`): terraces, paths, every landmark and
prop at its place and turn, and the helper trotting after the hero. The
farm's ground (beach, grass plateau, cliff, six soil fields) is drawn natively.
Tap the ground to walk along the paths; the camera follows; drag to pan,
pinch to zoom, flick to glide. Each landmark has an Arabic label (a button
of at least 48 dp, with its progress; the next one to visit is golden). Tap
it to walk there; on arrival a card lists its quests with start and review
buttons. The farm's cards open the farm screen at that place. «📋 قائمة الأماكن»
opens the island's 2D screen, «⛵ البحر» goes back to sea.

- Lifecycle: each 3D screen creates its own Filament engine and destroys
  every entity, asset, material and buffer when it leaves; frames stop
  when the app is not resumed.
- Calm mode softens transitions and reduces idle movement. Ship passages and
  tap-to-walk still animate.
- TalkBack: the 3D views are skipped; the labelled flat lists are used.
- Walking, routing, the camera, voyages and the budget rules are pure
  Kotlin in `domain/isle/` and `ui/sea/SeaLayout.kt`, with JVM tests.
- APK: all 84 island models are bundled; the debug APK grew by about 6 MB.
- Not done: the hero is a 2D sprite over the 3D view (there is no hero
  model) and is not hidden behind buildings, nor are the labels; no ship's
  wake, flag or lanterns; no night or sunset looks; the web's walkers,
  sparkles and 3D golden arrow are not drawn (the next place's label is
  golden instead); the farm's crops are not drawn in 3D (they grow on the
  farm screen); nothing here has run on a phone or emulator yet.

## Version 0.10: the art island, its art games, easel and gallery (#13)

- «جزيرة الألوان» is a native island screen (`ui/art/ArtIsland.kt`) on the
  English and atlas pattern: the helper ريشة (a little paintbrush drawn on a
  Canvas; hello on the first visit, then «back» and the next quest), the
  fifteen places of the web island grouped under the book's five units, each
  with its quests, stars, the golden arrow and «🔁 راجع» (the old lessons
  `art-<quest>` stay as each quest's review), the web's two extra place lines,
  the gallery wall (a painting for each quest finished once, 25 in all; the
  web's studio.ts reward lines), «🖌️ مرسمي», «🖼️ رواق اللوحات», and the
  album's art page (six stickers). The map's art island opens it. The web's
  3D island is not drawn; its places are cards.
- The twenty-five quests come from `Web/worlds/grade6/studio.ts` through
  `node tools/import-quests.mjs art studio` into `islands/art-quests.json`
  (151 steps of 18 kinds) and `islands/art-pictures.json` (53 pictures, 37
  paintings, 29 pattern tiles, the collage pieces, the butterfly's fold
  stages, clay marks, tool icons and paints), written by
  `tools/import-art.mjs`. SVG markup becomes path data and shape fields, never
  HTML; the step icons that were inline SVG are named `svg:i0`… The art
  sticker `palmyra` collides with the atlas sticker of the same id, so the
  art one is stored as `art-palmyra` (same icon, name and fact). No lesson
  wording changed.
- **The ten art games, natively** (`domain/quest/ArtSteps.kt`,
  `ArtGames.kt`, `domain/art/ArtRules.kt`, `ui/art/ArtKit.kt`), with the web's
  rules and scores: mixing (pots into a bowl; a wrong pot makes mud), painting
  regions (pick a colour, tap a region; exact hit-testing on the path, small
  parts grown to 48 dp), perspective (find the vanishing point, the horizon,
  three trees by size, the far colour), folding (tap the right fold line; a
  short squash, none in calm mode), collage (pick a piece, glue it in its
  slot), pattern (the next tile), the mirror grid, the gallery (find the
  painting), the clay press (sunken or raised), and crafts (tools in order).
  Every picture is drawn by `ui/art/ArtPicture.kt` from path data (Android
  `Path`, cached), and each tapped picture also gives TalkBack one action per
  part («لوّن الجزء n», «ألصق في المكان n», «اطوِ على الخطّ n», nine areas of
  the street). The mirror grid keeps 48 dp cells and scrolls sideways on
  narrow phones, starting at the mirror line.
- **«مرسمي»** (`ui/art/Easel.kt`, `domain/art/Artwork.kt`): the web easel's
  ten colours, three brushes, eraser, undo and new sheet, with free, mirror 🦋
  and 8-fold mandala 🪷 modes and their guides. Finished strokes are kept in
  one bitmap, freed when the screen closes. Unlike the web, a drawing can be
  saved: «💾 احفظ في لوحاتي» keeps it in the profile (`Profile.artworks`) as
  compact text (4 characters per point, at most 2,400 points, about 10 KB),
  up to 12 drawings; old saves without drawings still open.
- **«رواق اللوحات»** (`ui/art/ArtGallery.kt`): the 25 frames of the book's
  paintings, lit as quests are finished, and «لوحاتي» with the child's own
  drawings and the old 8 × 8 paintings of earlier versions (still decoded and
  shown), each with «🗑️ احذف» that asks first. The old 8 × 8 painting card
  (`PaintingStudio`) is gone.
- Not yet: the web's 3D island, the brush's animations and the web's sound
  effects beyond the right/wrong/finish tones.

## Version 0.9: the English island, its language games and word book (#14)

- «جزيرة Hello» is a native island screen (`ui/english/EnglishIsland.kt`) on
  the same pattern: the parrot بولي (hello on the first visit, then «Welcome
  back!» and the next quest), the web's twelve places grouped under the
  book's four blocks of units (1–5, 6–10, 11–15, 16–20), each with its
  quests, stars, golden arrow and «🔁 راجع», the HELLO sign (a star for each
  quest finished once, 24 in all, and a letter of HELLO at 5, 10, 15, 20 and
  24, counted from the finished quests so it is never given twice), the
  album's English page (six stickers) and «📖 دفتر كلماتي». The web's 3D
  town is not drawn; its places are cards.
- The twenty-four quests come from `Web/worlds/grade6/english.ts` through
  `node tools/import-quests.mjs english english` into
  `islands/english-quests.json` (197 steps of 19 kinds, 212 word cards),
  wording verbatim. The web's `<bdi class="en">` spans become the Unicode
  isolates LRI … PDI, so English inside Arabic keeps its own direction; that
  is the only change to the text. `english.json` (the old lessons, now the
  quests' review topics `english-<quest>`) is kept. The importer still fails
  on an unhandled kind, and a test fails on a kind the app cannot play.
- **The ten games of games.ts, natively** (`domain/quest/EnglishSteps.kt`,
  `EnglishGames.kt`, `ui/english/EnglishKit.kt`), with the web's rules and
  `share` scoring (the share of rounds with no slip): listen (hear a word, tap
  its picture), picture (a word → its picture, or a picture → its word),
  build (word tiles in order), spell (letters, a doubled letter either way,
  two extra letters), verb (the right form in the gap, with its base),
  memory (flip two cards; a slip counts only when the partner card had been
  seen, the first slip says the hint, nothing glows), odd one out (with the
  reason), rank (the planets by distance; 1 − misses / items), adjective
  order (opinion › size › shape › age › colour, the key and each tile's
  category shown; never dealt in order) and chat (the book's conversation;
  the child picks each of their lines). The shared tracker applies: the
  first miss says the hint, from the second the answer glows, never the
  answer in words. No timers; a wrong tile or letter can be tried again.
- **Left to right inside Arabic**: tiles, slots, sentences, options, chat
  bubbles, the rule table and the planets' order are laid out LTR; in the
  shared steps (match, sort, twoway, tf, order, choice) the English island
  turns mostly-English text LTR with the web's `isEnglish` rule
  (`domain/english/Bidi.kt`, `QuestKit.ltrEnglish`, `dirStyle`). Other
  islands are unchanged.
- **Voice** (`ui/english/EnglishVoice.kt`): the phone's text-to-speech with
  an installed British or American voice that works offline (then any
  offline English voice; never a network voice). It is made only while the
  sound preference is on and the screen is started, and shut down when the
  screen stops. It reads each listening round, each right answer, the word
  cards and «🔊 اقرأ لي النص». **With no voice every lesson stays
  playable**: listening rounds show the word to read, with «🔇 لا يوجد صوت
  إنكليزي مثبّت على هذا الهاتف، فاقرأ الكلمة بدلاً من سماعها.», and no 🔊
  button is shown.
- **Word cards and the word book**: «أتعلّم» word steps are cards (picture and
  word); a tapped card opens the vocabulary card (the word LTR, its
  Arabic, the book's sentence with the word marked, 🔊 with a voice, and
  ⭐ add/remove). The grammar box shows the book's table and sentences; a
  reading shows its glossary words in colour. «📖 دفتر كلماتي»
  (`WordBookScreen`, web words.ts) lists every word met in quests opened or
  finished, once each, grouped by quest in the book's order, the child's ⭐
  words, and «🃏 لعبة البطاقات» (a picture and its Arabic, three English
  words, from four words up; a wrong word shows the right one; the best run
  is saved). The old flat word book migrates without loss: old entries keep
  their own sentence and are placed under their quest by looking them up
  (unknown words go under «كلمات أخرى»); `Profile.englishSeen` and
  `wordCardsBest` default when missing.
- **Native pictures** (`ui/english/EnglishArt.kt`, on the science Pen): the
  whale, plant and planets pictures with a TalkBack-labelled touch target of
  at least 48 dp per part (label steps read «جزء من الصورة n»), the `art:`
  pictures (seahorse, zip wire, shapes, curtains, stage, soil, coal, the sun
  and planets) and the drawn people of Unit 8 (`p:` specs: who, height,
  build, hair, eyes, glasses). `SciencePicture` takes another island's
  drawing for this.
- Not yet: the web's 3D town and its animated places, the parrot's flying
  and the web's sound effects beyond the right/wrong/finish tones.

## Version 0.8: the atlas island, its maps, globe and country games (#12)

- «جزيرة الأطلس» is a native island screen (`ui/atlas/AtlasIsland.kt`) on
  the music and science pattern: the helper سهيل (a little golden star; hello
  on the first visit, then «back» and the next quest), the thirteen places of
  the web island grouped under the book's five units, each with its quests,
  stars and the golden arrow, «افتح الأطلس 🌍», the travellers' compass (one
  ray per quest finished once, 25 in all; all of them light Suhail's star, as
  the web's atlas.ts reward), and the album's social studies page (six
  stickers). Treasure stays open from the first voyage (#35/#36); the atlas
  island locks nothing. The web's walkable 3D island is not drawn; its places
  are cards.
- The twenty-five quests come from `Web/worlds/grade6/atlas.ts` through
  `node tools/import-quests.mjs social atlas` into
  `islands/social-quests.json`, wording verbatim. They use only the shared
  kinds; the importer still fails on an unhandled kind. Each quest records
  its stars on the existing review topic `social-<quest>`. The same command
  writes `islands/atlas-map.json` (the places, frames and label tweaks of
  `Web/core/atlas/views.ts`, read from the built views.js itself, not copied
  by hand) and `islands/globe.json` (every country of
  `Web/worlds/atlas/countries.ts` with its outline from `shapes.ts` and its
  flag turned into plain vector shapes). `tools/import-island.mjs` no longer
  writes globe.json.
- **Native maps and timelines** (`domain/atlas/MapPicture.kt`,
  `ui/atlas/AtlasPictures.kt`): the web's `map` view (by `area`: countries,
  dot countries, seas, lakes, rivers, mountains, lands, lines and cities,
  projected and labelled as views.ts does) and `timeline` view (by `events`)
  are laid out in pure Kotlin and drawn on a Compose Canvas, no WebView or
  PNG. A JVM test checks all 45 pictures against the web's own SVG: the same
  size, the same places and each name within 0.15 units of the web's. Each
  place is a touch target of at least 48 dp with its name for TalkBack
  (label steps read «مكان على الخريطة n», since the names are the answers);
  a glow pulses, and stays still in calm mode.
- **Globe** (`ui/atlas/GlobeScreen.kt`, `domain/atlas/Globe.kt`,
  `GlobeGame.kt`): an orthographic Canvas Earth from the same outlines and
  the web's colours (continents, Arab countries in gold, the chosen one
  orange, a marked one yellow, Bahrain and Comoros as dots, graticule and
  dashed equator). Drag to turn with the web's inertia (none in calm mode),
  pinch between the web's distances 1.7–4.6, pitch held at ±1.3 rad, and a
  chosen country turns to face the viewer (at once in calm mode). A tap is
  read back to latitude and longitude and found with the web's rule,
  including the countries across the 180° meridian and the two dots. Cards
  carry the web's facts (flag drawn natively, official name, capital,
  continent, currency, language, meanings of name and flag, resources,
  «هل تعلم؟»); short cards show the name, continent, capital and the
  territory note. Arab names are pinned when zoomed in. Search by Arabic
  name, and the passport «🛂 n من 22» counts visited Arab countries (saved
  per profile; old saves decode empty, a doubled visit is refused). TalkBack
  gets actions to turn, zoom and choose the country in the middle.
- **The two games**, as globe.ts defines them, untimed: «📍 أين تقع؟» (find
  the named country; a wrong tap names what was tapped; from the second miss
  the answer glows and the globe turns to it) and «🚩 علم مَن هذا؟» (whose
  flag, out of three names; a wrong name is disabled; the globe is not an
  answer). A star only on the first try; switching games starts at 0; rounds
  come from the 22 Arab countries plus ten other full cards; «التالي ◀».
- Not yet: the web's 3D island, the perspective three.js globe (the native
  globe is orthographic, without lighting or stars), sounds beyond the
  right/wrong/finish tones, and large text inside the maps.

## Version 0.7: the science island's quests and experiments (#11)

- «جزيرة العلوم» is a native island screen (`ui/science/ScienceIsland.kt`) on
  the music island's pattern: the helper شرارة (a robot face; hello on the
  first visit, then «back» and the next quest), the ten places of the web
  island grouped under the book's four units (unit name and colour), each
  with its quests, stars, «ابدأ ▶» / «↻ العب مجدداً» / «🔁 راجع» and the
  golden arrow, the lighthouse (one crystal per quest finished once, 17 in
  all, saved per profile; the web's lab.ts lines), and the album's science
  page. The web's walkable 3D island, its lighthouse beam and its seesaw,
  crane and noria are not drawn; the places are cards.
- The seventeen quests (138 steps) come from `Web/worlds/grade6/lab.ts`
  through `node tools/import-quests.mjs science lab` into
  `islands/science-quests.json`, wording verbatim. They use only the shared
  kinds (explore, choice, sort, twoway, match, tf, number, label, order); the
  importer still fails on an unhandled kind. The importer also exports the
  units, the six science stickers (from `Web/core/stickers.ts`, facts
  verbatim) and, for each of the 38 pictures, its parts' touch boxes and
  name positions read from the web's own SVG markup. Each quest records its
  stars on the existing review topic `science-<quest>`. The importer now keeps
  `truth: false` on true/false items (it used to drop it; no music item was
  affected).
- **Native pictures and experiments** (`ui/science/ScienceViews.kt`,
  `MachineViews.kt`, `Pen.kt`): all 38 pictures (valley, food chain and web,
  pins and magnet, the spring scale, resultant force, friction, falling
  paper, work, the excretory organs, the filter, the kidney and skin
  sections, fingerprints, the ramp, wedge, screw, lever classes, pulleys,
  knob, steering wheels, the castle…) are hand-drawn in Compose Canvas in the
  web's 320 × 200 units; no PNG or WebView. A found part plays its
  experiment once, as the web's CSS does: the magnet pulls the pins, the
  scale reads 3N, w₁ + w₂ read 5N like w, the folded paper lands first, the
  work bars grow, the filter clears, the hammer drives the wedge, the lever
  lifts the book, the pulleys raise their weights, the wheels turn. Calm mode
  shows each end state at once; nothing is timed. Each part is a touch
  target of at least 48 dp with its spot name for TalkBack; guided steps let
  only the glowing part be tapped. Parts a picture does not draw become cards.
- `label` steps (paraglider, urinary system, truck ramp, claw hammer): only
  the asked parts can be tapped; a wrong one is a miss; each named part shows
  its name. TalkBack reads them as «جزء من الصورة n», since their names are
  the answers, so these four steps are hard to play by ear alone.
- The tracker now matches the web for every island: the first miss says the
  hint; the second and later misses light the answer; each new part starts
  unlit and its next miss lights it again. Before, a multi-part step (a piano
  melody, sorting, order, match, true/false) kept every later part lit after
  two misses; the gaps game still keeps its remaining gaps lit, as on the web.
- **Sticker album**: `Profile.stickers` (ordered, saved per profile, old
  saves decode empty, a doubled sticker is refused) is filled by
  `finishQuest` on a quest's first finish only; the result card shows
  «📒 ملصق جديد في ألبومك!» with the sticker's fact. `StickerBook` shows an
  island's page (owned in colour, tap for its fact; the rest «؟؟؟»); any
  island whose book lists `stickers` can use it.
- Not yet: the web's 3D island and lighthouse beam, the full album across
  islands, sounds for the experiments (only right/wrong/finish tones and a
  soft tap), and large text inside the pictures (their words scale with the
  picture, not with the large-text preference).

## Version 0.6: the music island's quests, synth and games (#10)

- «جزيرة الأنغام» is a native island screen (`ui/music/MusicIsland.kt`): the
  helper نغمة (hello on the first visit, then «back» and the next quest), the
  eight places of the web island (the giant piano, the theatre, the rhythm
  circle, the tempo tower, the notes cloud, the music library, the glasses
  wing, the harbour) as cards with their quests, stars, «ابدأ ▶» /
  «↻ العب مجدداً» and «🔁 راجع» (the quest's review lesson), the golden notes
  (one per quest finished once, saved per profile) and the sky song they
  make, and free play on the piano, the drum, the metronome and (once built)
  the glasses. The web's walkable 3D island is not drawn; its places are cards.
- The ten quests come from `Web/worlds/grade6/tunes.ts` through
  `tools/import-quests.mjs` into `islands/music-quests.json`, wording verbatim
  (`<b>` kept as bold). The review topics in `islands/music.json` are
  unchanged; a quest records its stars on the same topic.
- **A quest framework for every island** (`domain/quest`, pure Kotlin, and
  `ui/quest`): a sealed `Step` decoded by `kind` (strict: an unknown kind or
  field fails the import test), `StepMachine` with the web's tracker (first
  miss: the hint; second: the hint and the right answer glows), the web's
  scoring per kind (whole step, share of parts, or one per part), quest score
  Σok/Σtotal → `starsFor`, idempotent first-finish rewards, and a
  `QuestScreen` with «أتعلّم» discovery steps (guided spots, «✨ الخلاصة»,
  «فهمت! ◀»), «تابِع ◀» with the explanation after each step, step dots,
  the helper's line, exit with confirmation, and a result card. The run lives
  in `SavedStateHandle` (rotation and process death). Shared kinds are
  ready for the other islands: explore, learn, choice, twoway, sort (tap a
  bin), order, match, tf (with the fix line) and number (keypad). An island
  adds its own kinds and pictures through a `QuestKit`; the `label` step's
  pictures are an island's (`QuestKit.labelPicture`), so science, the atlas,
  English and art can be ported on the same player.
- All the music games are native Compose: the piano (keys, gaps, the
  whole/half step pattern), the grand staff drawn on a Canvas with both
  clefs (rain drops placed by tap or with ▲ ▼ «ضعها ✓» buttons; name the
  note), rhythm cards with notation, the drum, the measure, filling a glass
  and playing the glasses, and the «أتعلّم» pictures (keyboard, grand staff,
  notes, key signature, hymn of St John, tempo slider, measures, anacrusis,
  portraits, the five folk instruments and the singers redrawn from the web's
  SVG).
- **Synth** (`audio/Synth.kt`, pure, unit-tested; `audio/MusicEngine.kt`): the
  web's voices rebuilt in Kotlin and mixed live on one streaming AudioTrack:
  piano, water glasses, drums (dum, tak, riq, clap, metronome tick), the five
  folk instruments, the choir, a Longa run, a canon, rhythms and the
  metronome. Audio focus (ducks for others, stops on loss), a soft limiter
  (no clipping), released when the screen stops. With the sound off every
  sound still lights what it plays (keys, glasses, drum lights, beats), so
  every game stays playable. The lessons' practice keyboard uses it too.
- The drum keeps the web's tolerance (0.32 of a beat, 0.45 once the lights
  guide), measured from the child's own first tap, with no count-in and no
  time limit: «دوري!», then tap; it is judged at the last beat or at
  «✓ انتهيت».
- Accessibility: keys are ≥ 48 dp wide (the piano scrolls sideways on a narrow
  phone; black keys are about 32 dp wide), every key, glass, gap and spot is
  a labelled button, the staff has big buttons as well as taps, the helper's
  line is a polite live region, and haptics follow the profile.
- Not yet: the web's 3D island and its animations, music stickers (the
  album arrived in 0.7 for science), and the web's room echo on sounds.

## Version 0.5: the farm island played in a native scene (#9)

- «مزرعتي السعيدة» is now an illustrated 2D scene drawn with Jetpack Compose
  Canvas (`ui/farm/`): six fields, the barn and silo, the Shami cow's pen with
  its feeder, trough and milk bucket, the dairy with its pot and thermometer,
  three beehives, the orders board and the dock with the shared dhow PNG, and
  the decorations once bought. Crops at every growth stage, weeds, earthed-up
  mounds, stakes, the cow, bees, helpers and the choice pictures (potato
  pieces with buds, red/green tomatoes, queen/drone/worker bees) are native
  vector drawings. Places sit in `FarmLayout` (pure Kotlin, scene units), so a
  later 3D island (#8) can reuse the same place ids.
- The seven quests are played in the scene as on the web: tap the field or the
  place, then pick the job from the tool tray. A wrong tool is explained
  (later / already done / not part of this crop, or the book's own word); the
  second miss names the step's hint and makes the right tool glow. The small
  choices are all native: one answer, find the queen, pick only the red
  tomatoes, put the bee's life cycle in order, a balanced meal with one feed of
  each kind, and the 85 °C / 42 °C thermometer. Plants change stage after the
  right jobs; the book's weeks pass as captions (and a short dusk when motion
  is on), never as waiting. Cotton is picked in three rounds.
- The harvest goes to the barn (with the chosen helper's gift: bee +2 at
  flowering, kitty +1 at the potato and beet harvests, cow +1 milk, puppy +15
  experience), then the quest's quick review follows. Stars = share right first
  try over the jobs and the review questions (`starsFor`). The story's first
  finish gives +30 coins and opens the next quest; replaying a quest on
  another plot is practice: its products again, stars kept at the best, no
  second story reward (as on the web). Cheese uses two milks.
- Helper choice on the first visit (changeable from the quests list), with the
  helper's portrait, name and words beside the scene; tap it for the step's
  hint. Orders board with three orders in the book's order (only for products
  the farm can make), filled from the barn for coins; decorations bought with
  coins appear in the scene. Coins and decorations never change lessons,
  answers or access.
- A run in progress (step, tools done, misses, the open choice, review answers)
  is part of the saved profile and written after every action, so it survives
  rotation, process death and a cold restart. Older saves decode with defaults.
- Accessibility: every place is a real button over the canvas with a spoken
  description (what grows there, its stage, the step), tools and choice
  options are labelled buttons (≥ 48 dp), calm mode stops the idle motion and
  the action effects, the screen scrolls and wraps at 320 dp.
- Not yet: the 3D walkable farm (#8), farm levels beyond a number, stickers,
  helper voices (pitch), and the web's ship sailing animation after a sale.

## Version 0.3: the 3D sea (#8)

- The sea map is drawn in 3D with [Filament](https://github.com/google/filament)
  1.77.3 (Google's native 3D engine for Android, called from Kotlin; no
  WebView, no three.js): the port of Arwad and the
  nine islands from the shared GLB models, the ship rocking at the port,
  gulls circling, and clouds with dimmed colours over the islands still to
  discover. The water is a native grid coloured by distance to the beaches,
  as the web sea's shader does. Island positions follow `Web/worlds/grade6.ts`
  (a unit test keeps them in step); the layout and camera math is pure Kotlin
  in `ui/sea/SeaLayout.kt`, so it is unit-tested.
- Island names and stars are Compose text placed over the 3D view; a tap on an
  island or its name opens it, with the same unlock rules as before.
- A **2D** button switches to the flat island list; phones that cannot draw
  in 3D get it automatically. Calm mode reduces idle motion.
- Only the 13 models the sea needs are bundled (`copySharedModels` in
  `app/build.gradle.kts`), and native libraries ship for 64-bit ARM phones only
  (arm64-v8a). Debug APK: about 47 MB (was 38 MB).
- Not yet (in 0.3): islands to walk on in 3D, night and sunset looks, the whale. 0.11 adds the islands and the whale.

## Available in 0.2

- Sindbad/Yasmina selection and independent local profiles.
- The twelve voyages (only grade 6 has content), a map using the original
  island artwork, eight Arabic topics, and eleven mathematics topics.
- All **149 Arabic question-bank entries**, with the web's 7–9 questions
  per run: select a word, sort into categories, multiple choice, and build
  a sentence with the correct word endings.
- Teaching before assessment, returning to teaching during a question,
  hints, two-attempt feedback, first-attempt scoring, stars, fair pearl
  rewards and missed-question prioritization.
- Atomic DataStore saves; best scores and rewards survive replay. Sessions
  and navigation survive Android saved-state restoration. Completed
  progress survives a cold restart; unfinished sessions are not yet a
  durable resume feature after force-stop.
- Arabic RTL, the bundled Baloo font, larger text, reduced movement,
  native answer sounds and haptics, lifecycle cleanup and system back.

- Mathematics: 156 fixed bank entries plus 11 seeded divisibility/GCD/LCM
  questions per generated bank (167 entries total). Native number-line controls,
  a ship's angle dial, removable market payments, fraction filling at the
  waterwheel, and quizzes preserve the original worked examples.
- Targeted review prioritizes previously missed questions and weaker lessons.
  Arabic and math guardians unlock after earning a star in every subject lesson;
  their hearts, streaks and rewards survive saved-session restoration.
- All 15 pearl cosmetics can be previewed, bought once, equipped and reset.
  The ship combines original shared layers, including the hero outfit and
  Hudhud's hat. Purchases never change lesson access or scores.
- A ten-question treasure review samples Arabic, math, science, social studies,
  art and English (including 710 existing review questions from the latter four).
  The certificate is earned after passing. Treasure is available from the first voyage.

In 0.2 six specialized islands were marked as coming soon. Native 3D, those
subject games, stickers, scheduled review and the full family dashboard
remain in the tracker. Review in this slice has no timers or daily pressure.
Since 0.3 the map is a 3D sea; since 0.11 the six subject islands are walkable in 3D (above).

## Shared artwork

[`../Shared/Art/`](../Shared/Art/README.md) owns the exported asset catalog:
234 SVG/PNG illustrations and interaction states, 110 GLB models, four TTF fonts and attribution.
Gradle reads PNGs directly from its `runtime/` directory and generates
Android font/icon resources from the same files. Original art is reused through native controls and shared bitmap layers. Only the assets needed by this slice are bundled; the 3D catalog
is not copied wholesale into the APK.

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

The checked-in wrapper is Gradle **9.8.2**, with its official distribution
SHA-256. `assembleDebug` creates the installable, debug-signed APK at
`app/build/outputs/apk/debug/app-debug.apk`. It does not install or launch
anything. `:app:assembleRelease` creates an optimized **unsigned** release
APK, or a signed one when a release keystore is given outside the repository
([docs/PACKAGING.md](docs/PACKAGING.md)).

The owner reserved all phone/UI playtesting for later. No emulator,
instrumentation test, game launch, browser gameplay or device install was
performed for this handoff. See [verification](docs/VERIFICATION.md).

## Pinned stable versions

Verified on **2026-10-20** against Google Maven, Maven Central and Gradle's
release service; exact coordinates are in `gradle/libs.versions.toml`.

| Dependency | Version |
| --- | --- |
| Android Gradle plugin | 9.4.1 |
| Android SDK Build Tools | 37.0.0 |
| Gradle | 9.8.2 |
| Kotlin / Compose compiler / serialization plugin | 2.4.21 |
| Compose BOM | 2026.09.00 |
| Compose UI, foundation, runtime, animation | 1.12.1 through the BOM |
| Material 3 | 1.4.0 through the BOM |
| Activity Compose | 1.13.0 |
| Lifecycle | 2.11.0 |
| DataStore | 1.2.1 |
| Coroutines | 1.11.0 |
| Kotlin serialization JSON | 1.12.0 |
| JUnit Jupiter / platform | 6.1.3 |
| Filament / gltfio | 1.77.3 |

AGP's built-in Kotlin is enabled; the Compose and serialization plugins
resolve the Kotlin compiler at the catalog version. No legacy
`org.jetbrains.kotlin.android` plugin is applied.

Sources: [AGP compatibility](https://developer.android.com/build/releases/agp-9-4-0-release-notes),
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
