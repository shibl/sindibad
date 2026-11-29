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

- [ ] Phone: ARM64, Android 9 or newer (test on Android 9–12 too: no system splash screen there, plain blue start). If possible also a **2 GB / low-RAM** phone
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
- [ ] «عن الرحلة»: the version reads **0.12.0**; the draft line «المحتوى التعليمي مسوّدة
      بانتظار مراجعة معلّمين سوريين» is there; the licence lines, «اعرض نصّ رخصة الخط»
      (the font's licence text opens and scrolls) and the libraries line are readable.
- [ ] Settings: each switch (sound, haptics, calm, large text) toggles by tapping the
      row or the switch.

## 2. The 3D sea and the walkable islands (#8)

- [ ] The sea draws; tap each island (and each label): the ship sails, the island
      opens; come back: the ship waits there.
- [ ] Each of the six subject islands: walk by tapping the ground, drag to pan, pinch
      to zoom; tap three landmarks; each card's start and review buttons open the
      right quest. «📋 قائمة الأماكن» and «⛵ البحر» work.
- [ ] Watch frame rate while panning (target: smooth, ≥ 30 fps on a mid phone, ≥ 20
      fps on a 2 GB phone; no stutter longer than a moment). Note the phone's warmth
      after 10 minutes.
- [ ] The **2D** button and the flat list reach every island.

## 3. Every island's games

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

- [ ] **Calm** on: no ship sailing animation (instant), no bobbing, gulls, whale or
      mist; island games still complete.
- [ ] **Large text** on, and also the system font size at its largest: main questions
      and buttons stay readable and nothing important is cut off at 320/360 dp
      (Settings › Display › Display size at its largest gives about 320 dp). Known:
      words drawn *inside* science/atlas/art pictures do not grow with large text.
- [ ] **Sound** off: no sound anywhere (including English speech). **Haptics** off: no
      vibration.

## 6. Rotation and backgrounding

- [ ] Rotate in the middle of: a lesson's teaching card, a quest step with a partial
      answer, a farm job, the easel with an unsaved drawing, the globe. The same step
      and drawing come back.
- [ ] Press Home in each of those, open another heavy app, come back: same state; no
      sound continues while the app is in the background (music, English voice).
- [ ] System back walks back through the screens you came from, then exits.

## 7. Process death ("Don't keep activities")

- [ ] Developer options › **Don't keep activities** on.
- [ ] Repeat section 6 (Home, then return): the screen, the quest step, the lesson
      card, the island and the easel drawing come back; finished rewards are not paid
      twice.
- [ ] Also: `adb shell am kill org.sindibad.android` while the app is in the background,
      then reopen from recents.
- [ ] Force-stop during an unfinished island quest: completed progress is kept
      (unfinished quests restart; that is expected).
- [ ] Turn the option off again afterwards.

## 8. Low RAM (2 GB phone if available)

- [ ] Sail to all six islands one after another and back to the sea three times: no
      crash, no growing slowness. Note Settings › Developer options › Memory (or
      `adb shell dumpsys meminfo org.sindibad.android`) after that: target ≤ 300 MB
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
