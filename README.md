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
| `core/…/economy` | Coins, hints, daily treats, star chests, trophies and the save format (`Economy`, `SaveCodec`) |
| `app/…/MainActivity` | Navigation between the screens |
| `app/…/home` | Main menu |
| `app/…/map` | The world map |
| `app/…/play` | Playing a level: frame loop and touch, HUD, hint, sounds, pause and result panel |
| `app/…/settings` | Settings panel and where they are saved (DataStore) |
| `app/…/audio` | Music, effects, vibration |
| `app/…/ui` | Shared views: transition, stars, puppy, messages, fonts |
| `app/…/save` | The save on the device (`SaveStore`, DataStore) |
| `app/…/rewards` | Daily treats and trophy panels |
| `app/…/render` | Canvas painters, particles and colours (`GameTheme` per world, `Palette` shared) |
| `app/src/main/assets/worlds.json` | Worlds, their colours and the order of their levels |
| `app/src/main/assets/levels` | One JSON file per level |
| `app/src/main/assets/economy.json` | Every coin value, hint cost, daily treat and trophy |

## Progress and stars

A level opens when the one before it is completed, and can be replayed at any time. Winning gives
one star, keeping every puppy unhurt a second and drawing a line no longer than `starInk` a third.
The best result is kept.

## Coins and rewards

Everything is earned by playing; there are no ads, purchases or online services. `economy.json`
holds every number, and `Economy` holds every rule as pure functions from one save to the next:

- **Wins** pay once for the first win of a level, once for each new star and once for a perfect
  win. Completing a world pays a bonus and a free hint. Winning an already completed level again
  pays a small replay bonus, a limited number of times a day.
- **Hints** show the level's solution as a line to trace. One costs coins (free hints are used
  first) and is only paid for when it is shown; once bought, it is shown on every attempt of that
  level. After a few lost attempts in a row, the hint of that level is free.
- **Daily treats** follow seven days in a row; a missed day starts the week again. Days are local
  calendar days, and turning the clock back gives nothing extra.
- **Star chests** open for every ten stars collected.
- **Trophies** are milestones for levels, stars, worlds, replays, hints, treats and coins, collected
  on the trophy screen.

Each change is one atomic DataStore edit, so a reward is saved together with what it pays for.
Every win carries the id of its attempt, so the same win is never paid twice. Saves from before
coins existed keep their stars and are paid for them once.

## Graphics and sound

Everything is original. All pictures are drawn by the code in `render` or are vector drawables, so
there are no image files. What does not move in a level is painted into one bitmap (`Backdrop`), and
only characters, water and effects are drawn each frame.

`GameSession` reports what happens as `GameEvent`s. `Effects` turns them into particles and shaking,
`PlayFeedback` into sound and vibration; the rules know about neither.

Music and effects are synthesised by a script, which needs Python with numpy and ffmpeg:

```bash
python3 tools/audio/generate.py app/src/main/res/raw
```

The launcher icon and the store pictures (`store/icon-512.png`, `store/feature-graphic-1024x500.jpg`)
are drawn by `StoreArtTest` with the same painters as the game. To draw them again after a change:

```bash
ART_DIR=/tmp/art ./gradlew :app:testDebugUnitTest --tests '*StoreArtTest*'
```

Then copy `drawable-*/ic_launcher_*.png` into `app/src/main/res` and the other two into `store`.

The font is Baloo 2 under the SIL Open Font License, which is in `app/src/main/assets/licenses`.

## Making a variant

- **Worlds:** `worlds.json` lists the worlds with their colours, weather and scenery, and the levels in
  playing order with their map icon. Any number of worlds and levels works; `LevelsTest` checks for
  the five times ten shipped here.
- **Levels:** a level's id is its path: `meadow/01` is `assets/levels/meadow/01.json`. Stars are
  saved under the id, so levels can be reordered but should not be renamed after release. Its
  `solution` is a line worth three stars: hints show it, and `LevelsTest` plays every level with it,
  also with a shaky hand. `showSolution` shows it from the start, to teach. The level is 10 x 16 metres with y pointing down, positions are
  centres and angles are clockwise degrees. `Level.kt` documents each field. Difficulty comes from
  the number of bees, `beeSpeed`, `surviveSeconds`, `ink` and `friction`.
- **Feel:** change values in `GameConfig`.
- **Economy:** change `economy.json`; trophies are listed there too.
- **Look:** change `Palette` and `colors.xml`, or replace a painter in `render`. `PuppyPose` and
  `PuppyAnimator` do not depend on how the hero is drawn.
- **Sound:** change the script or replace the files in `res/raw`.
- **Identity:** change `applicationId`, `app_name`, and redraw the icon and store pictures with `StoreArtTest`.
