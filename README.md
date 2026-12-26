# Lock Bench

An Android lockpicking bench: 3D cutaway pin-tumbler padlocks you pick with two thumbs. Hold tension on the plug with one, feel for the pins with the other and lift them to the shear line, and watch the mechanism move inside the housing. There are four locks on the bench, from four plain pins to five that all fight back.

Built with Jetpack Compose and [SceneView](https://github.com/SceneView/sceneview) (Filament).

New to locks? [A locksport primer](docs/LOCKSPORT.md) names the parts you are looking at and explains why picking works. The same primer, shorter, is behind the **GUIDE** button in the app.

<p align="center">
  <img src="docs/screenshots/cutaway.png" width="49%" alt="Isometric cutaway view of the padlock, with the tension zone on the left and the pick pad on the right" />
  <img src="docs/screenshots/shear.png" width="49%" alt="Side-on shear line view with tension held and pin 1 binding" />
</p>
<p align="center">
  <img src="docs/screenshots/ghost.png" width="49%" alt="Ghost mode with a translucent housing" />
  <img src="docs/screenshots/exploded.png" width="49%" alt="Exploded view of every part" />
</p>

<p align="center"><sub>Cutaway (ISO) · Shear line under tension<br>Ghost · Exploded</sub></p>

## The locks

Pick one from the row of locks in the **BENCH** drawer. Each is its own model with its own pins, and keeps its own best times.

<p align="center">
  <img src="docs/screenshots/laminated.png" width="49%" alt="The laminated steel padlock, with four plain pin stacks showing in its cutaway" />
  <img src="docs/screenshots/brass.png" width="49%" alt="The solid brass padlock, with two plain and two mushroom drivers on the pick pad" />
  <img src="docs/screenshots/alloy_5pin.png" width="49%" alt="The red anodized aluminium padlock, with five stacks of serrated and spool drivers" />
</p>

| Lock | Pins | What it is |
| --- | --- | --- |
| **LAMINATED** | 4, all standard | Riveted laminated steel plates and a short shackle. Nothing in it fights back: lift the binding pin, hear it set, move on. The one to learn on. |
| **TRAINER** | 4: two standard, two spools | The anodized cutaway training block. |
| **BRASS** | 4: two standard, two mushrooms | A solid brass block. Nothing in it drops: the plug creeps round as you lift, and kicks back. |
| **ALLOY 5-PIN** | 5: three serrated, two spools | A solid block of red anodized aluminium with the stacks packed closer together. Every driver in it lies to you. |

The cutaways are bench models, not replicas: the keyway is on the front face of all four, so the stacks stand upright in the window.

## First lesson

New to locks? **LEARN**, first on the start screen, picks the Laminated lock with you one step at a time: pull the wrench, run the pick under the pins, find the stiff one, set it, and set the rest. A card along the top says what to do next, and the zone it is about is outlined in brass.

<p align="center">
  <img src="docs/screenshots/lesson.png" width="70%" alt="The first lesson on the Laminated lock: the coach card says to slide across the PICK pad, and the pick pad is outlined in brass" />
</p>

Each step is done by what the lock does, not by a button: the wrench taking up, the pick going under three pins, touching the binding pin, the click of a set, and the shackle springing. Go wrong and the card says how to put it right: an overset pin slips back when you ease the wrench, a seize lets go when you pull less, and pins dropped by letting go need the wrench again. A step that goes about 15 seconds with nothing happening gets a second line.

The lesson is hook only, with no taps to lift a pin for you, and the binding pin is only marked once you have found it by feel. It keeps no times or stars, and leaves the sandbox as it was. Once it is done the card on the start screen gives way to a **LEARN AGAIN** key by the title.

## How to pick it

Hold the phone in landscape, in two hands, the way you would hold a lock and a pick: one thumb keeps tension on the plug, the other works the pick.

1. **Left thumb, tension.** Hold anywhere in the **WRENCH** zone and pull down. How far you pull is how hard you tension; let go and every pin drops.
2. **Right thumb, pick.** The **PICK** pad works like a trackpad. Slide across it to move the pick in and out along the keyway, and slide up to lift the tip. Take your thumb off and the tip drops, but the pick stays where it was. A tap on a pin's column nudges that pin to the shear line for you.
3. The pick only lifts the pin its tip is under. Between pins it is under a land, the plug's metal between two chambers, and lifting there just knocks on it.
4. The pin that stops the plug binds. Set it and the plug creeps round, moving the bind to the next one. A binding pin drags more the harder you pull, and seizes if you pull too hard.
5. Some drivers are spools: pins 2 and 3 on the trainer, 2 and 4 on the Alloy 5-Pin. Once the other pins are set the plug drops into a **false set**: it turns much further than a set is worth and hangs on a spool's waist. Keep the pick on that spool and ease the wrench until the plug turns back (counter-rotation) and the pin sets.
6. Others are mushrooms: pins 2 and 4 on the Brass lock. A mushroom tapers, so the plug does not drop into it. It creeps further round as you lift, as if you were getting somewhere, and what it has gained it keeps. Then the cap at its foot reaches the shear line and has to turn the plug back, over a shorter stretch and against a lighter wrench than a spool's.
7. Lift a pin too far past its set and it oversets and jams. Ease the wrench and it slips back without losing the others.
8. A serrated driver has a ladder of fine grooves, and each one clicks on the shear line on its way up, like a set that is not one. Pull the wrench too hard and a groove catches and holds the pin there. Ease off to a light, steady pull and keep lifting through the clicks until the pin really sets and the bind moves on.
9. Set every pin and the shackle releases. Tap the shackle to relock it, or open the **BENCH** drawer and tap **RESET**.

### Picking by feel

The lock is meant to be read through the vibration as much as the screen:

| What the pick is doing | What you feel |
| --- | --- |
| Tip slides under a pin | A soft bump. Firm if that pin is binding, faint if it is already set. |
| Lifting a pin that is free on its spring | Faint, even ticks that firm up as the spring compresses. |
| Lifting the binding pin | A coarse scrape, and the pin drags behind your thumb. |
| Pin sets | A crisp click, sharper the harder you are tensioning. |
| Lifting a mushroom the plug is resting on | Faint ticks as the plug creeps further round, then quick firm ones as the cap turns it back. |
| A serration reaches the shear line | The same click, a little softer. The pin is still the one binding. |
| Pushing a serrated pin that has caught | Two dull knocks, like a spool that will not turn the plug back. |
| Pushing a set pin, or any pin to the top of its chamber | Dead travel, then one hard knock. |
| Lifting into a land | An immediate hard knock; a dry scrape if you drag along it. |
| Running into the back of the keyway | A dull thud. |
| Wrench takes up, or is pulled hard enough to seize a pin | A tick, then a thud. |

Sliding the pick down the keyway and noting which bump pushes back is how you find the binding pin with **HINTS** off.

### Raking

The **HOOK | RAKE** switch at the top of the pick pad swaps the pick in your hand. Swapping takes the pick out of the lock but leaves the wrench alone, so your tension and your sets stay.

<p align="center">
  <img src="docs/screenshots/rake.png" width="70%" alt="The rake in the trainer's keyway, its three humps under the first three pins, drawn the same on the pick pad" />
</p>

A rake is a wavy blade that goes under every pin at once. Hold a light wrench, slide your thumb back and forth across the pad in full strokes, and let the lift wander as you go.

| What is in the lock | What the rake does |
| --- | --- |
| **Plain pins** | Each sets as a hump carries it up through the shear line. The Laminated lock opens in a few strokes. |
| **Spools** | Knocked about by a passing hump, a spool never squares up to the plug, so it does not set. When the plain pins have gone the plug drops into a false set and the spool holds the blade down. A rake never sets a spool, however slowly you work it. |
| **Mushrooms** | The same as a spool: knocked about, and never set. |
| **Serrated drivers** | The first groove clicks on every pass and the pin falls back. Nothing sets. |
| **Firm tension** | The peak that sets a pin throws it past the line and it jams until you ease off. Raking only works in the wrench's light band. |

To get through a serrated pin, stop scrubbing: hold one hump nearly still under the pin and rock it gently up and down, the way you would work it with the hook. Rocking does nothing for a spool or a mushroom: for that, swap to the hook. The trainer always ends in a false set this way, and the Alloy 5-Pin gives the rake nothing but clicks.

A tap on the pad does nothing while the rake is in: it is not aimed at a pin.

The **WRENCH** zone shows the torque against the marks where a spool or a mushroom can pass, where it is stuck and where pins seize, and a needle for how far the plug has turned. The **PICK** pad shows each stack against the shear line, with the pick underneath.

## Blind game

**GAME** on the start screen opens a board of every lock at every tier, with its par, your best time and the most stars you have earned there. Tap an open one to start a blind round on it. The camera holds on the keyway from the lock's solid side, the pick pad shows only the keyway and the chamber mouths, and none of the sandbox's aids are there: no guide, hints, ghost, exploded view or stats. Each lock binds in a freshly shuffled order, so you can't learn the answer, only how to feel for it.

<p align="center">
  <img src="docs/screenshots/game_board.png" width="49%" alt="The game board: the daily lock, and four locks with three tiers each, the next tier to play lit and the tiers still locked dimmed" />
  <img src="docs/screenshots/blind.png" width="49%" alt="A blind Apprentice round on the trainer, seen from the solid side, with only the keyway and chamber mouths on the pick pad" />
</p>

The clock starts on your first pull of the wrench and stops when the shackle releases. Then the camera swings round to the cutaway so you can see what you felt. Mistakes are drops (letting go with pins set), oversets and seizes. Three stars means a clean pick under par, and two means at most two mistakes; best times and stars are kept per lock and tier.

You can rake in a blind round. Once the rake has lifted in a lock, that round is timed against your other raked rounds on that lock and tier, so a raked Laminated lock cannot wipe out a single-pin record. The results card says when a round was raked.

Each lock climbs on its own. **APPRENTICE** is always open, and two stars on a tier, hooked or raked, open the next one up on that lock. The board edges the next tier to play in brass and says what opens a locked one, and the results card tells you when a round has opened a tier. A tier that already holds a record stays open.

**DAILY LOCK**, at the top of the board, is one lock, tier and binding order for the day, the same on every phone that shares the date. You get one try that counts, and it starts when the wrench first takes up on the plug. Open it and that is your time and stars for the day. Give it up, or close the app before it opens, and the day is marked as given up. Because the order does not change, anything after that is practice and leaves the day alone. Any lock or tier can come up, even one you have not opened on the board, and nothing done on it counts towards the board's times, stars or tiers. It changes at midnight; a round dealt before then counts for the day it was dealt.

Opening the daily lock on consecutive days builds a streak, shown on its key. Today's counts as soon as it is opened, and a streak lasts until a whole day is missed. A lock you gave up does not count. **HISTORY** lists every daily lock you have tried, with its time and stars, and your longest streak. **SHARE**, on the results card of the try that counts and on the history once today's lock is open, sends a few lines through Android's share sheet: which daily it was, numbered from the first on 2 December 2026, the lock and tier, the time and stars, whether it was raked, and the streak. Practice and given-up days have nothing to share.

| Tier | What you still get |
| --- | --- |
| **APPRENTICE** | Set count, and the wrench's marked zones and band. Par 45 s. |
| **JOURNEYMAN** | The wrench's zones, but no set count. Par 60 s. |
| **MASTER** | A bare wrench slot, no set count, and pins that seize at a lighter pull. Par 75 s. |

Those pars are the trainer's. The Laminated lock gets three quarters of them, the Brass lock one and a quarter and the Alloy 5-Pin one and three quarters. The lock and tier are chosen on the board, and stay the same until you go back to it.

The plug dial's needle stays on every tier, because a real picker feels the plug creep. Its per-set ticks go with the set count. Tap the shackle (or **NEXT LOCK**) to deal the next lock, or **DONE** to go back to the board. **GIVE UP**, or the back gesture, asks before it throws a round away. The sandbox is left exactly as it was: a game never touches its lock, hints, ghost, exploded view or camera.

## Views

The app opens on a start screen with three ways in: **LEARN**, the first lesson above, **SANDBOX**, the open bench with everything on show, and **GAME**, the blind game. Back from any of them returns to it.

<p align="center">
  <img src="docs/screenshots/home.png" width="70%" alt="The start screen, with a LEARN card, a SANDBOX card and a GAME card" />
</p>

In the sandbox, the **BENCH** button in the top corner opens a drawer, so nothing sits under your thumbs while you pick. The **GUIDE** button beside it opens a short primer on the parts of the lock and why picking works; the long version is [docs/LOCKSPORT.md](docs/LOCKSPORT.md).

<p align="center">
  <img src="docs/screenshots/guide.png" width="70%" alt="The GUIDE panel open over the bench, explaining the rules, the parts of the lock and the shear line" />
</p>

| Control | What it does |
| --- | --- |
| **ISO / KEYWAY / SHEAR** | Camera presets. Tap the current one again to snap an orbited camera back. |
| **The locks** | Puts another padlock on the bench. |
| **HINTS** | Names the binding pin and says what the lock is doing. Off leaves you with feel, the gauge and the motion. |
| **GHOST** | Makes the housing translucent. |
| **EXPLODED** / **EXPLODE** slider | Pulls the parts apart. |
| **SWAP HANDS** | Puts tension under the right thumb and the pick under the left. |
| **RESET** | Relocks the padlock. |
| **HOME** | Back to the start screen. |

Drag anywhere between the two zones to orbit the camera, and pinch to zoom. The camera holds still while either zone is held.

## Project layout

```
app/src/main/kotlin/com/lockpicking/bench/
  domain/                 pure Kotlin, no Android, unit tested
    lock/                 LockMechanics: the pin-tumbler state machine
    bench/                BenchSimulation: frame-stepped lock, keyway, hook and rake, plug and shackle
    lesson/               Lesson: the first lesson's steps, fed the lock's events
    model/, motion/       LockModel, LockGeometry, springs, easing, RigPose, FrameClock
  data/                   LockAssetRepository, the .glb summary parser, saved best times and stars
  di/AppModule.kt         Koin module
  ui/
    LockBenchApp.kt       the start screen, and the lesson, the sandbox and the game behind it
    home/                 the start screen
    bench/                LockBenchViewModel, the bench both modes share, the sandbox's HUD,
                          touch routing, haptics and sound
    game/                 GameSession, the game's setup screen and its HUD
    lesson/               the first lesson's coach card, end card and zone outline
    bench/scene/          SceneView scene: LockRig poses the glTF nodes, BenchLights moves the
                          light, BenchLook sets the post-processing
    components/           pick pad, tension zone, control drawer, status block, stats pill
    theme/                colours, type and BenchTheme
app/src/main/assets/
  models/                 laminated_padlock.glb, cutaway_padlock.glb (the trainer),
                          brass_padlock.glb, alloy_5pin_padlock.glb, and stage.glb, the bench
                          they stand on and the room behind it
  environments/studio.hdr
docs/
  LOCKSPORT.md            what the parts are and why picking works
tools/
  build_padlock.py        Blender script that generates the padlock models and the stage
  make_studio_hdr.py      paints the studio lighting HDR
  inspect_glb.py          checks a .glb against the node contract
scripts/
  render_home_art.py      Blender script that renders the start screen's card art
  render_lock_thumbnails.py  Blender script that renders the lock thumbnails
```

## Building

Requires JDK 17 and an Android SDK with API 37. Min SDK is 28.

```bash
./gradlew installDebug
```

Run the unit tests:

```bash
./gradlew test
```

Run every check (ktlint via Spotless, detekt, Android Lint and the unit tests):

```bash
./gradlew check
```

Fix formatting in place:

```bash
./gradlew spotlessApply
```

A pre-commit hook in `.githooks/` runs `spotlessCheck` whenever a commit touches Kotlin. Turn it on once per clone:

```bash
git config core.hooksPath .githooks
```

ktlint rules live in the root `build.gradle.kts` (mirrored in `.editorconfig` for the IDE) and detekt's in `config/detekt/detekt.yml`. detekt runs clean, with an empty `app/detekt-baseline.xml`, and Android Lint runs with no baseline. Where lint is wrong about something deliberate, it is suppressed in place with a comment saying why.

### Regenerating the assets

The models and the lighting are generated from scripts, so you can change them in code. This builds every lock and the stage; name one after `--` (`laminated`, `trainer`, `brass`, `alloy5` or `stage`) to build just that one:

```bash
/Applications/Blender.app/Contents/MacOS/Blender --background --python tools/build_padlock.py
```

```bash
/Applications/Blender.app/Contents/MacOS/Blender --background --python tools/build_padlock.py -- laminated
```

To look at a lock while you work on it, build it into a running Blender instead, from its Python console or over the Blender MCP. It gets a scene of its own, lit like the app, and still writes its .glb:

```python
import runpy
lockbench = runpy.run_path("/path/to/tools/build_padlock.py")
lockbench["build"]("alloy5", live=True)
```

A lock is a set of dimensions in `LOCKS` at the top of the script and, if it needs one, a housing in `BODY_BUILDERS`. The app reads the pin count and each stack's travel from the model, so a new lock needs a .glb, an entry in `LockModel` and a path in `AssetPaths`.

The light is a dark room with panels in it, listed in `LIGHTS`:

```bash
python3 tools/make_studio_hdr.py
```

The start screen's card art and the lock thumbnails are renders of the same models under the same light. Render them again after changing either. They need `cwebp` on the PATH:

```bash
/Applications/Blender.app/Contents/MacOS/Blender --background --python scripts/render_home_art.py
```

```bash
/Applications/Blender.app/Contents/MacOS/Blender --background --python scripts/render_lock_thumbnails.py
```

Check a lock model before you ship it:


```bash
python3 tools/inspect_glb.py app/src/main/assets/models/alloy_5pin_padlock.glb
```
