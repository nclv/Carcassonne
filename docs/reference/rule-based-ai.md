# The rule-based AI

`carcassonne.model.ai.RuleBasedAI`, read in full on upstream `main` of 2026-12-19. It is a greedy, one-move AI: it does not look at what the opponent can do next.

## Move generation and value

`Grid.getPossibleMoves(tile, player, settings)` returns every legal move (tile spot, rotation, and either no meeple or one meeple position) as a `ZeroSumMove`, sorted by value. The value of a move is the change of the **zero-sum score** of the patterns it touches: for each affected pattern, my score minus the score of every other player who holds the majority. `gainedMeeples` counts meeples returned minus meeples placed, and `fieldValue` is the same change for fields only.

## Decision rules

`calculateBestMoveFor(tiles, player, grid, stack)` applies these in order:

1. Only consider moves with value >= 0.
2. If the player has exactly one free meeple and more tiles remain than there are players, drop all field moves.
3. Drop field moves whose field value is below `unretrievable meeples + difficulty.requiredFieldValue * (clamp(stackSize, 25, 75) / 50 - 0.5)`.
4. Rank by combined value: move value plus a meeple value that depends on free meeples, on whether the move spends or returns meeples, and on whether the end is near. Ties are broken by `RuleBasedComparator`: more meeples gained, then no meeple, then castle over monastery over road over fields, then closeness to the grid centre. Pick randomly among the best `numberOfTopMoves` moves.
5. If no move is left the tile is skipped, and `chooseTileToDrop` picks a random hand tile.

## Difficulty levels

| Level | Required field value | Top moves to choose among |
|---|---:|---:|
| Easy | 12 | 2 |
| Moderate | 12 | 1 |
| Hard | 6 | 1 |

## What it does not model

- No opponent lookahead.
- No probability that a feature gets completed (the tile stack is not inspected).
- `chooseTileToDrop` is random (marked TODO upstream).
- The game over state prints the final patterns with `System.out.println` (marked TODO upstream); the benchmark silences stdout for that reason.
- Its `Random` is unseeded unless it is created with `RuleBasedAI(settings, random)`.

## Related settings

`GameSettings.getDifficulty(playerNumber)`, `getDistanceMeasure()` (the "AI aesthetic": Compass, Diamond, Round, Rounded Square; it only breaks ties by distance to the centre) and `getAIMoveDelay()`.
