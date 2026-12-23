# Paw Shield

An original draw-to-protect physics puzzle for Android. Draw one line, let go, and it becomes a
solid object. Keep every puppy safe from the bees until the countdown ends.

## Build and test

Needs JDK 17+ and the Android SDK (platform 36).

```bash
./gradlew :app:assembleDebug
```

```bash
./gradlew test
```

The level tests play every shipped level with a known answer and with a useless line. Set
`SCREENSHOT_DIR` when running `:app:testDebugUnitTest` to save pictures of every screen.

## Structure

| Where | What |
| --- | --- |
| `core` | The whole game as plain Kotlin, without Android |
| `core/…/physics` | Wrapper around JBox2D, the only code that knows the engine |
| `core/…/game` | Rules (`GameSession`), line drawing, bee AI, tuning (`GameConfig`) |
| `core/…/level` | Level and world format, loading |
| `core/…/progress` | Unlocking and star totals |
| `app/…/map` | The world map |
| `app/…/progress` | Saved progress (DataStore) |
| `app/…/render` | Canvas painters and colours (`GameTheme`) |
| `app/src/main/assets/worlds.json` | Worlds, their colours and the order of their levels |
| `app/src/main/assets/levels` | One JSON file per level |

## Progress and stars

A level opens when the one before it is completed, and can be replayed at any time. Winning gives
one star, keeping every puppy unhurt a second and drawing a line no longer than `starInk` a third.
The best result is kept.

## Making a variant

- **Worlds:** `worlds.json` lists the worlds with their colours and weather, and the levels in
  playing order with their map icon. Any number of worlds and levels works; `LevelsTest` checks for
  the five times ten shipped here.
- **Levels:** a level's id is its path: `meadow/01` is `assets/levels/meadow/01.json`. Stars are
  saved under the id, so levels can be reordered but should not be renamed after release. Add an
  answer worth three stars to `core/src/test/resources/solutions.json`. The level is 10 x 16 metres with y pointing down, positions are
  centres and angles are clockwise degrees. `Level.kt` documents each field. Difficulty comes from
  the number of bees, `beeSpeed`, `surviveSeconds`, `ink` and `friction`.
- **Feel:** change values in `GameConfig`.
- **Look:** change `GameTheme`, or replace a painter in `render`.
- **Identity:** change `applicationId`, `app_name` and the launcher icon.
