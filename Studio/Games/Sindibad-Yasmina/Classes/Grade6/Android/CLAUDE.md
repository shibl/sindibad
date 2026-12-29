# Android app: one-page map

Kotlin and Jetpack Compose, no WebView. Portrait only, Android 10+. Arabic, right to left. All paths below start at
`app/src/main/kotlin/org/sindibad/android/`. Read this page, then only the files you need; the README is for details.

## Where things are

| Need | File |
| --- | --- |
| Which screen shows, app bar, back | `ui/SindibadApp.kt` |
| A new child's playable opening (letter, fog, hero, language, grade, name, first star) | `ui/opening/Onboarding.kt` and the two files beside it, rules in `domain/Onboarding.kt`, sounds in `audio/OpeningSound.kt` |
| The first voyage to Arwad, after the opening | course, camera and rising islands: `SeaLayout.Arrival` in `ui/sea/SeaLayout.kt`; ship, child, Hudhud, dolphins: `ui/sea/SeaCast.kt`; drawn by `SeaRenderer.kt` |
| The look of the ship, Arwad, dolphins | built in code: `tools/make-voyage.mjs` → `assets/models/sea/` (no Blender) |
| The child and Hudhud aboard: waving, blinking | `ui/sea/Crew.kt`, parts cut by `tools/make-crew.mjs`; the water they sail through is heard from `audio/ShipWash.kt` |
| The look of the water and the sky | `art/materials/*.mat`, then `tools/compile-materials.sh` → `assets/materials/` |
| Bar, joystick and quest list of every walkable island | `ui/walk/IslandHud.kt` |
| The child's name on a ship | pictures: `ui/opening/SailName.kt`; the 3D sail: `ui/sea/SailLettering.kt` |
| Sea map around the 3D view, an island's lesson list | `ui/SeaScreen.kt` |
| Navigation, saving, every action | `GameViewModel.kt` |
| Arabic and maths lessons | `ui/LessonScreen.kt`, `ui/MathControls.kt`, rules in `domain/Game.kt` |
| Settings and About | `ui/SettingsScreen.kt`, `ui/About.kt` |
| A subject island's home (places, quests, stickers) | `ui/quest/IslandHome.kt`; each island adds only its own cards |
| Playing a quest | `ui/quest/QuestScreen.kt`, shared step kinds in `ui/quest/QuestSteps.kt`, model in `domain/quest/` |
| An island's own games | `ui/art/ArtGames.kt`, `ui/quest/MusicKit.kt`, `ui/science/`, `ui/english/`, `ui/atlas/`, `ui/farm/` |
| Letters Island (walkable 2D map) | `ui/walk/`, rules in `domain/walk/` |
| 3D sea and islands (Filament) | `ui/sea/`, `ui/isle/` |
| Sound and music | `audio/` |
| Lesson data | `content/` and `app/src/main/resources/islands/*.json` |

## Reuse before you write

- Colours, theme: `ui/Theme.kt`. `hex()`, canvas font, SVG paths, `Ltr`, `enStyle`: `ui/Drawing.kt`.
- Drawing a picture: `Pen` (`ui/science/Pen.kt`), in the picture's own units.
- Number line, angle helm, fraction tank: `ui/MathTools.kt`.
- Buttons and motion: `ui/GameControls.kt`, `ui/GameMotion.kt`, `ui/GamePanels.kt`. Pictures from the APK: `ui/SharedArt.kt`.
- Quest cards: `QuestCard`, `QuestActionsRow`. 3D view on and off with the activity: `RunWhileResumed`.

## Rules

- Never edit generated data by hand: `content/ReviewBank.kt`, `MathTopics.kt`, `resources/**/*.json`, `assets/pictures/`
  come from the web source through `tools/import-*`. CI fails on any difference.
- Every animation has a calm version (`LocalCalmMotion`). Touch targets are 48 dp or more.
- A new save field needs a default, or old saves break (`SaveFixturesTest`).
- No INTERNET permission. The APK is about 18 MB, keep it small.
- A new or changed picture goes in `art/png/` (or the shared catalog), then `uv run tools/pack-pictures.py`. Show it with
  `SharedArt(id)`, which reads it no larger than it is shown.

## Check

```sh
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleRelease
```

Versions are in `gradle/libs.versions.toml`; signing and releases in `docs/PACKAGING.md`.
