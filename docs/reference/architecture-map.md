# Architecture map

Package prefix `carcassonne`.

## Packages

| Package | Role |
|---|---|
| (root) | `Carcassonne`: Swing entry point |
| `control` | `MainController` runs the game; `ControllerFacade` is the API a user interface calls; `ControllerAdapter` queues requests on a single-thread executor; `GameUserInterface` (and `MessageType`) is everything the game logic tells a user interface; `SeatRoutingUserInterface` sends the private events of a seat to the user interface of that seat |
| `control.state` | `StateMachine` plus the states `StateIdle`, `StatePlacing`, `StateGold` (the second gold ingot), `StateManning` (the meeple, or the tower actions and the choice of the meeple that a floor captures), `StateWagon` (moving returned wagons), `StateGameOver` (and `AbstractGameState`); `TileSelection` holds the tile a human chose and its rotation |
| `control.replay` | `GameRecorder` (filled by the states), `GameRecord` (data and text format), `ReplayAI`, `GameReplay` and `GameAutoSave`: see [Game replay](game-replay.md) |
| `model` | `Round`, `Player`, `Meeple`, `MeepleKind`, `KingAndRobber`, `WagonJump`, `Tower` (the rules of The Tower: floors, reach, capture, exchange, ransom), `Prisoner` |
| `model.grid` | `Grid`, `GridSpot`, `GridDirection`, `WagonTarget` and the scoring patterns `GridPattern`, `CastleAndRoadPattern`, `FieldsPattern`, `MonasteryPattern` |
| `model.terrain` | `TerrainType`, `TileTerrain` (connections and meeple spots; takes the groups of `TileLinks` into account), `RotationDirection` |
| `model.tile` | `Tile`, `TileType`, `TileLinks`, `TileStack`, `TileDistribution`, `TileDistributionPreset`, `TileRotation`, `Expansion`, `TileMark`, `TowerFoundation` (where the foundation is printed on a tile), `TileUtil` |
| `model.ai` | `ArtificialIntelligence`, `RuleBasedAI`, `Difficulty`, moves (`AbstractCarcassonneMove`, `ZeroSumMove`), `PatternPotential` and `CompletionOdds` (estimate of the points that unfinished patterns still score), `RuleBasedComparator`, `TemporaryTile`, `TemporaryMeeple`, `SwitchingAI` |
| `settings` | `GameSettings`, `PlayerColor` (plain RGB values), `RuleOption`, `SettingsListener` |
| `util` | `Messages`, LRU map, distance measure, `ErrorReportingRunnable` |
| `multiplayer` | The text protocol and the sessions of remote play: `Wire`, `Commands`, `RequestEncoder` and `RequestDecoder`, `EventEncoder` and `EventDecoder`, `HostGame`, `HostSession`, `ClientSession`, `Admission`, `Chat`, `Plain`, `RoomId`, `Limits`, `RateLimiter`. See [Multiplayer protocol](multiplayer-protocol.md) |
| `multiplayer.crypto` | The Noise handshake and transport: `NoiseHandshake`, `NoiseSymmetric`, `NoiseCipher`, `NoiseTransport`, `X25519`. See [Cryptography inventory](cryptography-inventory.md) |
| `multiplayer.relay` | Hosting and joining through the relay: `HostedGame`, `JoinedGame`, `RelayApi`, `WebSocketLink`, `SecureLink`, `InviteCode`, `JoinCode`, `Verification`, `Visit`, `WordList`, `DefaultRelay` |
| `view` and `view.*` | Swing: `SwingApplication` (starts the game), `SwingUserInterface` (implements `GameUserInterface`), `SwingMultiplayer`, `RemoteControls`, `RemoteWindowActions`, `PaintShop`, `GlobalKeyBindingManager`, `NotifiableView`, `image` (loading, scaling and caching), `main` (board), `secondary` (tile and meeple pickers), `menubar`, `tertiary` (dialogs), `util` |

Mutable model objects are passed around directly; there is no immutable snapshot of the game.

## Game flow

```mermaid
stateDiagram-v2
    [*] --> Idle
    Idle --> Placing: new round
    Placing --> Manning: tile placed
    Placing --> Gold: gold tile placed
    Gold --> Manning: second ingot placed
    Placing --> Placing: tile skipped
    Manning --> Placing: meeple placed or skipped, next player
    Manning --> Wagon: a wagon was returned
    Wagon --> Placing: all wagons moved, next player
    Wagon --> GameOver: round over
    Placing --> GameOver: round over
    Manning --> GameOver: round over
    Gold --> GameOver: round aborted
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

`TestUserInterface.create(false)` is a `GameUserInterface` that ignores every call; `TestGame` builds a `StateExposingStateMachine` directly and sets the AI delay to zero, so states run synchronously on the test thread. `GameRuleChecker` verifies meeple and tile conservation on every state change once `TestGame.checkRulesOnEveryStateChange()` is called (`AiPlayerTest` does). The benchmark uses the same state machine, the same test user interface and a zero AI delay, without `TestGame` and the rule checker (see [Benchmark reference](benchmark.md)).

## Randomness

- `TileStack(distribution, multiplier, seed)` uses one `Random` for the tile rotations and the shuffle, so the same seed gives the same stack. Without a seed (`null`) the stack is random.
- `AbstractGameState.startNewRound()` uses `GameSettings.getTileStackSeed()` if it is set and otherwise a random seed, which it records for the replay ([Game replay](game-replay.md)). The seed is empty by default, so the game itself stays random; the benchmark sets one seed per game.
- `RuleBasedAI(settings, random)` takes the random source for its choices among equal moves; `RuleBasedAI(settings)` uses an unseeded `Random`.

A seeded game is reproducible as long as every AI has a seeded source (`SeededGameTest`). `TileDistribution.shuffle()`, which randomizes the tile amounts on request, is unseeded; the benchmark does not call it.
