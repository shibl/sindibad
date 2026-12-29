# Owner's phone acceptance checklist (0.12.0)

Playtesting on a phone is reserved for the owner (issue #15). **Nothing in this list
has been run by the developers or agents**: the app has only been compiled, linted,
unit-tested on the JVM and packaged. Tick each box on a real phone and record the
results (device, Android version, APK commit, what failed) in
[#15](https://github.com/shibl/sindibad/issues/15). Full parity with the website
must not be declared from this list alone: see the open gaps in
[RELEASE-READINESS.md](RELEASE-READINESS.md) and the README.

This list extends, and does not repeat, the earlier per-slice checks in
[VERIFICATION.md](VERIFICATION.md): «Owner's later phone checklist» (Arabic, math,
review, guardians, shop, profiles, steps 1–11) and «Owner acceptance for the island
PRs». Run those too; where a step below says *(V-n)* it points to step n there.

## 0. Set up

- [ ] Phone: ARM64, Android 10 or newer (test on Android 10–12 too: no system splash screen there, plain blue start). If possible also a **2 GB / low-RAM** phone
      (or one whose app memory class is 192 MB or less).
- [ ] Install `app-debug.apk` (or a signed release) with `adb install -r` — see
      [PACKAGING.md](PACKAGING.md#install-with-adb-owner). Note the size shown in
      Settings › Apps.
- [ ] **Airplane mode on** for the whole session (sections 1–9). Nothing may ask for
      the network; no screen may be blank for lack of it.
- [ ] Settings › Apps › رحلات سندباد وياسمينة › Permissions: **no permission is listed**.
- [ ] Cold start: from the launcher to the first usable screen, time it (target
      ≤ 2 s on a mid phone, ≤ 4 s on a 2 GB phone). Write the numbers down.

## 1. Profiles, settings, credits

- [ ] Create a Sindbad profile and a Yasmina profile; switch between them; progress
      stays separate *(V-2, V-9)*.
- [ ] «عن الرحلة» shows the app version and the curriculum draft notice.
- [ ] Settings: each switch (sound, haptics, calm, large text) toggles by tapping the
      row or the switch.

## 2. The 3D sea and the walkable islands (#8)

- [ ] On a new profile, close Arwad Port's introduction and reopen it by
      tapping the port. Verify the farm and Religious Studies are absent from both sea views.
- [ ] Pinch, drag and use the zoom buttons in the sea and on a subject island.
      Check that the zoom signs stay centered and the press animation is circular.
      Pan while the gulls are visible and watch them stay on their flight paths.
      Follow a complete sail and walk for each hero. The sprite stays above
      scenery and labels, then the camera frees up at the destination.
- [ ] Select an island, tap open water to dismiss its card, and select another
      island. Try the close and Android Back controls too.
- [ ] Check the white-edged labels and surf line.
      Check the cloud transition in each direction and with Calm mode on.
- [ ] Turn Music off while Sound stays on. Listen for surf and gulls at sea and
      on an island. The recording should sit quietly below music and effects.
      Turn Sound off and check that the ambience stops.

- [ ] New child: break the seal, wipe the fog, change the hero once before
      sailing, change the grade once, type a name with the keyboard open, drop a wrong letter and then
      the right one, and check the star and five pearls at sea. Try both
      languages, and a second child (hero, grade and name only). Then watch the ship
      sail to Arwad and all the islands come up out of the sea, also on a phone with 4 GB: it must
      stay smooth. The child on deck is the chosen one, never hidden by the sail. Look for the
      name on the sail at sea, sailing left and right, and on the title screen.
- [ ] From the map at the end of the opening, **Start playing** opens the 3D sea without an extra
      chart screen. On returning, **Continue voyage** opens the sea too.
- [ ] The sea continues behind the HUD and through
      the screen edges. Temporarily reveal the status bar by
      swiping down. Check both navigation modes and a display cutout. The drawing
      stays in place and the HUD buttons remain clear of the cutout.
- [ ] Open **Voyage route**, **All voyages**, Settings and My journey from the
      floating HUD. The chart's Sail button returns to the map. The topmost
      islands stay visible below the HUD and tappable.

- [ ] In the route, swipe over an island. It changes the preview without selecting
      or entering it. Tap the preview, then the gold Play button. Check the
      previous score and the muted next stop.
- [ ] In the sea overview, drag starting over an island or its label and release
      over another. The view moves, but no island opens. Tap an island, then Play:
      feel the confirmation immediately, then watch the hero stay on deck through
      turns and bobbing. On return the ship is docked there. Play the same
      island again and watch the short harbor turn. Repeat from the guided
      route, where the boat crosses the sea in a 2D scene.
- [ ] Tap ground to walk there, then tap a landmark to walk up and interact.
      Tap a different destination mid-walk. Pan slowly and flick into the
      camera boundary. Check for smooth motion and no rebound.
- [ ] Watch frame rate while panning (target: smooth, ≥ 30 fps on a mid phone, ≥ 20
      fps on a 2 GB phone; no stutter longer than a moment). Note the phone's warmth
      after 10 minutes.
- [ ] The **Voyage route** button switches back and every island is reachable.

### Native web-experience port

- [ ] Compare the web and native title, hero picker, story, chart, and selected
      Letters Island at the same portrait size. Check both languages and 320 dp.
- [ ] In **Letters Island**, use the analog stick to walk from the dock. Release
      it to stop, and talk to the highlighted villager when nearby. Check that other villagers stay locked during the
      story. Claim the letter and verify the next villager unlocks. Check the
      walking gait, including slowing to a stop and the gentle delayed camera.
      Watch Hudhud take off, follow, land and hop while the sailor rests.
      Watch residents' resting movement, mouth shapes and hand gestures during
      speech. Verify both heroes face the actual movement direction, including
      the back view when walking north. Pinch to zoom, drag all the way to the
      monument, then move the joystick to restore camera follow. Verify the
      resident tap works at the new scale. Claim each golden letter; watch it
      fly to the highlighted key counter and read the typed tooltip. Complete
      the monument; watch the eight slots light and the flag rise and flutter.
      Watch the fountain's moving water. Relaunch and verify the saved rewards.
- [ ] Step on a wrong word on the bridge, then cross in the correct order and
      open the chest. Relaunch and confirm the bridge and chest stay completed.
- [ ] Compare input response and frame pacing while walking and crossing the
      bridge. Check the retained Arabic lesson-list route with TalkBack enabled.

### Letters Island resident scenes

- [ ] From the map, lesson list, and a resumed session, enter Huda's classroom.
      Reveal the example with the chalk. Match all three cards to the pupils.
      Leave one card correct, swap the others, then retry. Check that the board
      and desk labels are legible.
- [ ] Pan over every corner and the flag at minimum zoom. Check the sea gradient,
      the end of the pier, the shoreline and the positions of tappable residents.
- [ ] Place both ink marks, turn the key by dragging, change a stamp before
      dispatching, and load the boats. Complete a guardian fight with mixed scenes
      and check that one wrong delivery costs exactly one heart.

- [ ] Check that each new lesson opens on the rule with a printed reference.
      Reveal each example, leave the app and return midway. Confirm that the exercise opens
      only after the final card, and that an interrupted exercise resumes.
- [ ] Watch the first two pages and the gate's first two locks for matching
      pictures. Try swapping, removing, misplacing and replacing words, with
      reduced motion on and off. Later sentences should have no picture.
- [ ] Leave one book on the desk. Verify its width and all crate positions
      stay constant. Check correct feedback, long hints and large font sizes.
- [ ] Try the flag after three jobs and after seven. Pan to centre the pennant
      at both zoom limits. Load an old three-letter save and check its credits.

- [ ] Meet the storyteller, return the two torn pieces in either order and
      read through the restored book. Sort the third book before the first at
      the bookstore. Drop a book into the wrong crate, read the hint and retry.
      Check the two gate disks, their unlock action and the gate on the map.
- [ ] Arrange the sentence at the pupils’ desks and read it on the board.
      Restore a poet's ink mark, sort the postman's mail, stamp the scribe's
      manuscript, and rearrange type on the press. Pull the press down to print.
- [ ] Visit the fisher and Rami. Catch large fish and leave small fish in the
      water. Open shells, string both groups of pearl words, and leave with Back.
- [ ] Repeat with large text and reduced motion. Tap an object and
      then its destination. Check TalkBack labels, missed-item retry,
      result saving, and returning to the same resident. Complete all eight
      gold-letter jobs, fit أبجديتنا into the monument, and confirm the flag
      remains raised on a second visit.

## 3. Every island's games

- [ ] Pinch zoom a lesson or activity, pan with two fingers, then pinch back to 100%.
      Verify single-finger scrolling, taps, instrument keys and answer controls.
- [ ] Submit correct and wrong answers in a quiz and a subject quest. Finish a
      passed lesson, subject quest and farm task. Hear the distinct cues and
      victory fanfare, see the stars and confetti, then listen for the music
      resuming. Complete a piano exercise and check the success sound only
      plays on completing the step. Open Settings while a lesson is active,
      adjust both volume sliders independently, resume, and restart the app
      to check both values persisted. Repeat with Music off, and again with
      Sound off.


Play at least one quest of each game; for each, try one wrong answer (a hint, never
the answer) and a second wrong answer (the reveal), then finish and check the stars
and pearls. Replaying a finished quest must not pay its reward twice.

- [ ] **Farm** (7 quests): plough/plant/water tools in order, a wrong tool hint, the
      pick and thermometer choices, harvest, a ship order, a decoration, the helper.
      Every plot opens with one tap at 320/360 dp *(V-8 for math controls)*.
- [ ] **Music** (10 quests): piano (white and black keys — black keys are narrower
      than 48 dp, report if hard to hit), gaps between keys, staff, rhythm, **drum on
      the real touch screen**, measure with undo, glasses, pattern; sound on and off.
- [ ] **Science** (17 quests): «أتعلّم» picture spots, label steps over the pictures,
      choice/true-false/sort/order; the sticker album page.
- [ ] **Atlas** (25 quests): a map quest and a timeline quest; the **globe**: drag,
      fling, pinch, open Palestine, Fiji and Bahrain cards, close a card with «✕», play
      five rounds of each globe game.
- [ ] **English** (24 quests): each of listen, picture, build, spell, verb, memory, odd,
      rank, adjective order and chat, once **with** an offline British/American voice
      installed and once **without** (or sound off: the words must be shown); the
      HELLO sign shows all five letters at 320 dp; the word book, ⭐ a word, ten flash
      cards.
- [ ] **Art** (25 quests): mix, paint, vanish, fold, collage, pattern, mirror (sideways
      scroll), gallery, press, craft.
- [ ] **Easel «مرسمي»**: draw in free, mirror 🦋 and mandala 🪷 modes, undo, eraser,
      new sheet; save; reopen the app; the drawing is in «لوحاتي»; delete it (asks
      first). Try to save a 13th drawing: it asks to delete one first.
- [ ] **Arabic, math, treasure, review, guardians, shop**: *(V-3 to V-10)*.

## 4. TalkBack

- [ ] Turn TalkBack on. The sea and islands use the flat lists (no 3D).
- [ ] On one quest of each island, every answer, picture part and key is reachable by
      swiping and announced in Arabic; the globe's actions menu works; the easel's
      «ارسم دائرة» / «ارسم خطّاً» actions draw.
- [ ] Settings switches are read once each, with their state.

## 5. Calm mode, large text, sound, haptics

- [ ] **Calm** on: check that cloud transitions, menu growth, walking and
      voyages all animate with gentler movement.
- [ ] **Large text** on, and also the system font size at its largest: main questions
      and buttons stay readable and nothing important is cut off at 320/360 dp
      (Settings › Display › Display size at its largest gives about 320 dp). Known:
      words drawn *inside* science/atlas/art pictures do not grow with large text.
- [ ] In a lesson, check that the answer feedback and correct answer stay
      readable above **السؤال التالي** or **نتيجة الرحلة**. Repeat after a
      mistake, on the final question, and with large text. On advancing, the
      old feedback must disappear before the new question's answer is shown.
- [ ] **Sound** off: no sound anywhere (including English speech). **Haptics** off: no
      vibration. Turn Haptics on and feel the preview, a zoom button tap, a
      tap to walk, the confirmation on Play, and different pulses for a correct
      and wrong answer. Try an ordinary lesson, a quest and its review cards.
- [ ] On a fresh profile in airplane mode, hear Track in the title menu, alt#1
      on the sea map and while walking islands, and alt#2 in subject stages.
      Sailing and walking continue the island recording without restarting it.
      Hear a button cue, a right and
      wrong answer, then close a successful lesson and an unfinished or
      zero-star one to hear the separate outcome cues. Music does not compete with the piano
      or a listening exercise.
- [ ] With **Music** off and **Sound** on, hear effects and instruments, but no
      soundtrack. Relaunch and switch profiles to verify that the choices persist
      independently. Hear the waves alongside the island soundtrack, and hear
      quiet conversation only on Letters Island. Turn Music off to check that
      the ambience and effects continue. The hardware volume buttons adjust
      game media volume.

- [ ] On Letters Island, walk and stop with the stick. Check the hero’s steps,
      idle breathing, and the bird taking off, flapping, then settling on the
      shoulder. Look for swaying palms and gulls landing in the crowns. Talk to
      a character and check the hum, progressively revealed text, and **أظهر النص**.
- [ ] On the sea map, rotate around the dhow with both characters selected in
      turn. Look for the lit model from the front, side and back.
- [ ] In a subject quest, open a hint and revisit an interactive teaching card
      during practice. Return to the same answer state. Finish, then try the
      review, retry, and next-lesson actions.

- [ ] Open and close the port introduction, a landmark panel, the Letters
      Island quest log and dialogue, a lesson hint, and the quit confirmation.
      Check the grow and shrink animations. Repeat with Calm mode on.

## 6. Portrait lock, leaving and coming back

- [ ] Turn the phone on its side: the game stays in portrait.
- [ ] Play music in another app, open the game, then leave it: the music resumes by itself.
- [ ] With "Don't keep activities" on, leave and return in the middle of: a lesson's teaching card, a quest step with a partial
      answer, a farm job, the easel with an unsaved drawing, the globe. The same step
      and drawing come back.
- [ ] Press Home in each of those, open another heavy app, come back: same state; no
      sound continues while the app is in the background (music, English voice).
- [ ] System back walks back through the screens you came from, then exits.
- [ ] The status bar stays hidden during play and one swipe up leaves the game.
      Confirm it hides again after returning from the system UI and that controls
      remain usable with a display cutout and while entering a profile name.

## 7. Process death ("Don't keep activities")

- [ ] Developer options › **Don't keep activities** on.
- [ ] Repeat section 6 (Home, then return): the screen, the quest step, the lesson
      card, the island and the easel drawing come back; finished rewards are not paid
      twice.
- [ ] Also: `adb shell am kill studio.sindibad.sindiyasmina` while the app is in the background,
      then reopen from recents.
- [ ] Force-stop during an unfinished island quest: completed progress is kept
      (unfinished quests restart; that is expected).
- [ ] Turn the option off again afterwards.

## 8. Low RAM (2 GB phone if available)

- [ ] Sail to all six islands one after another and back to the sea three times: no
      crash, no growing slowness. Note Settings › Developer options › Memory (or
      `adb shell dumpsys meminfo studio.sindibad.sindiyasmina`) after that: target ≤ 300 MB
      PSS on a 2 GB phone.
- [ ] The picture is slightly softer on a low-RAM phone (70% resolution) — expected.

## 9. Offline and data

- [ ] Whole session in airplane mode (section 0) — confirm nothing failed.
- [ ] Update over the previous version (`adb install -r` of 0.11 then 0.12): every
      profile, star, sticker, word and drawing is still there.
- [ ] Settings › Apps › Storage: data size after the session (expected well under 1 MB).

## Record

Device, Android version, RAM, APK file and commit, start time, frame-rate and memory
notes, every failed box with a screenshot or screen recording: post in #15.
