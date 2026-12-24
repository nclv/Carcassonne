# Add an AI to the benchmark

- [1. Implement the interface](#1-implement-the-interface)
- [2. Register it](#2-register-it)
- [3. Check it plays full games](#3-check-it-plays-full-games)
- [4. Compare it](#4-compare-it)
- [Rules your AI must follow](#rules-your-ai-must-follow)

## 1. Implement the interface

Create a class in `src/test/java/carcassonne/benchmark` (or in `src/main/java/carcassonne/model/ai` if it is meant for the game) that implements `ArtificialIntelligence`:

```java
Optional<AbstractCarcassonneMove> calculateBestMoveFor(Collection<Tile> tiles, Player player, Grid grid, TileStack stack);
Optional<AbstractCarcassonneMove> getCurrentMove();
Tile chooseTileToDrop(Collection<Tile> tiles);
```

`grid.getPossibleMoves(tile, player, settings)` returns every legal move with its zero-sum value; `GreedyAI` and `RandomMoveAI` are the shortest examples (about 40 lines each). Return `Optional.empty()` when no move is possible: the state machine then skips the tile and calls `chooseTileToDrop`. The interface also has `chooseWagonTarget(player, grid, targets)` with a default that moves a returned wagon to the target worth the most points; override it to choose differently.

## 2. Register it

Add one line to the static block of `Contestants`:

```java
register(new Contestant("mine", (settings, seat, random) -> new MyAI(settings, random)));
```

The factory is called once per game and seat, so the instance may keep state. `random` is seeded from the benchmark seed, the game index and the seat. Use it instead of `new Random()` to keep your AI reproducible.

## 3. Check it plays full games

`AiBenchmarkSmokeTest` plays games on a 9 x 9 grid with every registered contestant, five at a table, and fails if a game throws or no winner exists. Run it:

```powershell
tools\mvnh.cmd test -Dtest=AiBenchmarkSmokeTest
```

## 4. Compare it

```powershell
tools\mvnh.cmd test -Dtest=AiBenchmark -Dbenchmark.table=mine,hard -Dbenchmark.games=300
```

Read the **margin** and the head-to-head interval, not only the win rate; see [About measuring AI strength](../explanation/measuring-ai-strength.md).

## Rules your AI must follow

- Use only `grid.getPossibleMoves` results: they are legal. `GameRuleChecker` is not run in the benchmark, but `AiPlayerTest` runs it for the built-in AI.
- A move holds a reference to the real hand tile (`getOriginalTile()`). The state machine rotates that tile to `getRequiredTileRotation()` and places it.
- `getPossibleMoves` rotates the tile you pass in. Do not rely on its rotation afterwards.
- Do not print per move; the runner silences stdout, but a normal game would show the output.
- Keep `getCurrentMove()` consistent with the last `calculateBestMoveFor`: the state machine reads it for the meeple placement after the tile.
