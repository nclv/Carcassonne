# Architecture map

Source: upstream `main` of 2026-12-19 with pull request #86 (decouple the game logic from Swing) applied. Package prefix `carcassonne`.

## Packages

| Package | Role |
|---|---|
| (root) | `Carcassonne`: Swing entry point |
| `control` | `MainController` runs the game; `ControllerFacade` is the API a user interface calls; `ControllerAdapter` queues requests on a single-thread executor; `GameUserInterface` (and `MessageType`) is everything the game logic tells a user interface |
| `control.state` | `StateMachine` plus the states `StateIdle`, `StatePlacing`, `StateManning`, `StateGameOver` (and `AbstractGameState`); `TileSelection` holds the tile a human chose and its rotation |
| `control.replay` | `GameRecorder` (filled by the states), `GameRecord` (data and text format), `ReplayAI` and `GameReplay`: see [Game replay](game-replay.md) |
| `model` | `Round`, `Player`, `Meeple` |
| `model.grid` | `Grid`, `GridSpot`, `GridDirection` and the scoring patterns `GridPattern`, `CastleAndRoadPattern`, `FieldsPattern`, `MonasteryPattern` |
| `model.terrain` | `TerrainType`, `TileTerrain` (connections and meeple spots), `RotationDirection` |
| `model.tile` | `Tile`, `TileType`, `TileStack`, `TileDistribution`, `TileDistributionPreset`, `TileRotation` |
| `model.ai` | `ArtificialIntelligence`, `RuleBasedAI`, `Difficulty`, moves (`AbstractCarcassonneMove`, `ZeroSumMove`), `RuleBasedComparator`, `TemporaryTile`, `TemporaryMeeple`, `SwitchingAI` |
| `settings` | `GameSettings`, `PlayerColor` (plain RGB values) |
| `util` | LRU map, distance measure, `ErrorReportingRunnable` |
| `view` and `view.*` | Swing: `SwingApplication` (starts the game), `SwingUserInterface` (implements `GameUserInterface`), `PaintShop`, `image` (loading, scaling and caching), `main` (board), `secondary` (tile and meeple pickers), `menubar`, `tertiary` (dialogs), `util` |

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

## Separation of the user interface

- `MainController` does not create views. `SwingApplication` creates the controller, builds the Swing views around `getFacade()` and then calls `connect(GameUserInterface)`.
- The states only talk to the user interface through `GameUserInterface`: events such as `showTile`, `showMeeple`, `updateScore` and `showTileSelection`, plus `awaitPresentation()` and `showMessage`. All methods are called from the game logic thread.
- A human's tile choice is owned by `TileSelection`. The user interface displays it and changes it through `ControllerFacade.requestTileSelection` and `requestTileRotation`.
- `ArchitectureTest` fails if `control`, `model`, `settings` or `util` import AWT, Swing, `javax.imageio` or the `view` package.

## Threads and blocking

| Mechanism | Behaviour |
|---|---|
| `SwingUserInterface` | Moves every call to the event dispatch thread and counts the scheduled calls |
| `GameUserInterface.awaitPresentation()` | The Swing implementation waits until the scheduled calls are done; called before an AI move is applied. The default does not wait |
| `ControllerAdapter` | One single-thread executor runs every UI request and all AI play. An abort is set outside the queue because a queued abort would starve during AI-only play |
| AI delay | `Thread.sleep` for `GameSettings.getAIMoveDelay()` (default 400 ms) on the game thread |
| Dialogs | `showMessage` of the user interface (`JOptionPane` through `GameMessage` in Swing) |

## How the tests avoid the UI

`TestUserInterface.create(false)` is a `GameUserInterface` that ignores every call; `TestGame` builds a `StateExposingStateMachine` directly and sets the AI delay to zero, so states run synchronously on the test thread. `GameRuleChecker` verifies meeple and tile conservation on every state change. The benchmark reuses exactly this setup (see [Benchmark reference](benchmark.md)).

## Randomness

- `TileStack(distribution, multiplier, seed)` uses one `Random` for the tile rotations and the shuffle, so the same seed gives the same stack. Without a seed (`null`) the stack is random.
- `AbstractGameState.startNewRound()` passes `GameSettings.getTileStackSeed()` to the stack. The seed is empty by default, so the game itself stays random; the benchmark sets one seed per game.
- `RuleBasedAI(settings, random)` takes the random source for its choices among equal moves; `RuleBasedAI(settings)` uses an unseeded `Random`.

A seeded game is reproducible as long as every AI has a seeded source (`SeededGameTest`). `TileDistribution.shuffle()`, which randomizes the tile amounts on request, is unseeded; the benchmark does not call it.
