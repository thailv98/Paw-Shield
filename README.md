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
| `core/…/level` | Level format and loading |
| `app/…/render` | Canvas painters and colours (`GameTheme`) |
| `app/src/main/assets/levels` | One JSON file per level |

## Making a variant

- **Levels:** add or edit a file in `assets/levels`; they are played in file name order. Add its
  answer to `LevelsTest` as well. The world is 10 x 16 metres with y pointing down, positions are
  centres and angles are clockwise degrees. `Level.kt` documents each field.
- **Feel:** change values in `GameConfig`.
- **Look:** change `GameTheme`, or replace a painter in `render`.
- **Identity:** change `applicationId`, `app_name` and the launcher icon.
