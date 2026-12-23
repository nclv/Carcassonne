# Architecture map

Source: upstream `main` of 2026-12-19. Package prefix `carcassonne`.

## Packages

| Package | Role |
|---|---|
| (root) | `Carcassonne`: Swing entry point |
| `control` | `MainController` wires views, settings, AI and state machine; `ControllerFacade` is the API the views call; `ControllerAdapter` queues requests on a single-thread executor |
| `control.state` | `StateMachine` plus the states `StateIdle`, `StatePlacing`, `StateManning`, `StateGameOver` (and `AbstractGameState`) |
| `model` | `Round`, `Player`, `Meeple` |
| `model.grid` | `Grid`, `GridSpot`, `GridDirection` and the scoring patterns `GridPattern`, `CastleAndRoadPattern`, `FieldsPattern`, `MonasteryPattern` |
| `model.terrain` | `TerrainType`, `TileTerrain` (connections and meeple spots), `RotationDirection` |
| `model.tile` | `Tile`, `TileType`, `TileStack`, `TileDistribution`, `TileDistributionPreset`, `TileRotation` |
| `model.ai` | `ArtificialIntelligence`, `RuleBasedAI`, `Difficulty`, moves (`AbstractCarcassonneMove`, `ZeroSumMove`), `RuleBasedComparator`, `TemporaryTile`, `TemporaryMeeple` |
| `settings` | `GameSettings`, `PlayerColor` |
| `util` | LRU map, distance measure, image loading, scaling and caching, `ErrorReportingRunnable` |
| `view` and `view.*` | Swing: `ViewFacade`, `PaintShop`, `main` (board), `secondary` (tile and meeple pickers), `menubar`, `tertiary` (dialogs), `util` |

Mutable model objects are passed around directly; there is no immutable snapshot of the game.

## Game flow

```mermaid
stateDiagram-v2
    [*] --> Idle
    Idle --> Placing: new round
    Placing --> Manning: tile placed
    Placing --> Placing: tile skipped
    Manning --> Placing: meeple placed or skipped, next player
    Placing --> GameOver: round over
    Manning --> GameOver: round over
    GameOver --> Idle: statistics closed
```

States call each other recursively: with only computer players a whole game runs inside one `newRound()` call on the calling thread, which is what the benchmark relies on.

## Where logic depends on the UI

| Class | Dependency | Reason |
|---|---|---|
| `Tile` | `ImageIcon`, image scaler | `getScaledIcon()` |
| `TileTerrain` | `java.awt.Point` | arithmetic for the meeple spot centre |
| `GameSettings` | `Color`, `EventQueue`, `NotifiableView`, `PaintShop` | colours, listeners notified on the EDT, cache reset |
| `PlayerColor` | `java.awt.Color` | extends `Color` |
| `ControllerFacade`, `ControllerAdapter` | `GlobalKeyBindingManager` | key bindings in the API |
| `MainController` | `EventQueue` and the Swing views | builds the UI |
| `AbstractGameState` and all four states | `ViewFacade`, `MainView`, `GameMessage` | state code updates and queries the UI |
| `ErrorReportingRunnable`, `ImageLoadingUtil` | `GameMessage` | errors shown as dialogs |
| `CachedImage`, scalers, caches | AWT images | image handling lives in `util` |

These dependencies are why game logic cannot run without Swing classes on the class path.

## Threads and blocking

| Mechanism | Behaviour |
|---|---|
| EDT | UI built with `invokeAndWait`; updates scheduled with `ViewFacade.schedule()` |
| `ControllerAdapter` | One single-thread executor runs every UI request and all AI play. An abort is set outside the queue because a queued abort would starve during AI-only play |
| `ViewFacade.getSelectedTile()` | `invokeAndWait` into the Swing tile view: the game logic asks the UI for state |
| `ViewFacade.waitUntilIdle()` | Monitor wait until scheduled EDT jobs finish; called before an AI move is applied |
| AI delay | `Thread.sleep` for `GameSettings.getAIMoveDelay()` (default 400 ms) on the game thread |
| Dialogs | `JOptionPane` through `GameMessage` |

## How the tests avoid the UI

`TestViewFacade` extends `ViewFacade` with Mockito mocks for the views and no-op overrides; `TestGame` builds a `StateExposingStateMachine` directly and sets the AI delay to zero, so states run synchronously on the test thread. `GameRuleChecker` verifies meeple and tile conservation on every state change. The benchmark reuses exactly this setup (see [Benchmark reference](benchmark.md)).

## Randomness

- `TileStack(distribution, multiplier, seed)` uses one `Random` for the tile rotations and the shuffle, so the same seed gives the same stack. Without a seed (`null`) the stack is random.
- `AbstractGameState.startNewRound()` passes `GameSettings.getTileStackSeed()` to the stack. The seed is empty by default, so the game itself stays random; the benchmark sets one seed per game.
- `RuleBasedAI(settings, random)` takes the random source for its choices among equal moves; `RuleBasedAI(settings)` uses an unseeded `Random`.

A seeded game is reproducible as long as every AI has a seeded source (`SeededGameTest`). `TileDistribution.shuffle()`, which randomizes the tile amounts on request, is unseeded; the benchmark does not call it.
