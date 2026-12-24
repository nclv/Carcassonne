# The rule-based AI

`carcassonne.model.ai.RuleBasedAI`. It is a greedy, one-move AI: it does not look at what the opponent can do next.

## Move generation and value

`Grid.getPossibleMoves(tile, player, settings)` returns every legal move (tile spot, rotation, and either no meeple or one meeple of a kind at one position: standard, mayor, wagon or barn) as a `ZeroSumMove`, sorted by value. The abbey tile is among the tiles when the player has it. The value of a move is the change of the **zero-sum score** of the patterns it touches: for each affected pattern, my score minus the score of every other player who holds the majority. `gainedMeeples` counts meeples returned minus meeples placed, where a mayor, wagon or barn does not use up a standard meeple, and `fieldValue` is the same change for fields only.

## Decision rules

`calculateBestMoveFor(tiles, player, grid, stack)` applies these in order:

1. Only consider moves with value >= 0.
2. Moves with the abbey need a value of at least 5 (`abbeyThreshold()`), unless the player holds only abbeys or the stack has no more tiles than there are players. If nothing is left and the player holds only abbeys, the abbey is placed even for a loss.
3. If the player has exactly one free meeple and more tiles remain than there are players, drop all field moves.
4. Drop field moves whose field value is not greater than `unretrievable meeples + difficulty.requiredFieldValue * (clamp(stackSize, 25, 75) / 50 - 0.5)`.
5. Rank by combined value: move value plus an estimate of the points the touched patterns still score (`potentialFor(...)`, none by default) plus a meeple value that depends on free meeples, on whether the move spends or returns meeples, and on whether the end is near. Ties are broken by `RuleBasedComparator` (`tieBreaker(grid)`): more meeples gained, then no meeple, then castle over monastery over road over fields, then closeness to the grid centre. Pick randomly among the best `numberOfTopMoves` moves.
6. If the chosen move places a standard meeple, `useLargeMeeple(...)` decides whether it is the large meeple: by default yes on fields when the player still has it. Then `chooseCompanion(...)` decides whether the builder or the pig goes next to the meeple: by default always, when the player has it and it fits (the builder on a road or castle, the pig on a field).
7. If no move is left the tile is skipped, and `chooseTileToDrop` picks a random hand tile.

When a returned wagon may move, `chooseWagonTarget` (default in `ArtificialIntelligence`) picks the target whose pattern is worth the most points now.

## Difficulty levels

| Level | Required field value | Top moves to choose among |
|---|---:|---:|
| Easy | 12 | 2 |
| Moderate | 12 | 1 |
| Hard | 6 | 1 |

## What it does not model

- No opponent lookahead.
- No probability that a feature gets completed (the tile stack is not inspected).
- `chooseTileToDrop` is random (marked TODO in the source).
- The game over state prints the final patterns with `System.out.println` (marked TODO in the source); the benchmark silences stdout for that reason.
- Its `Random` is unseeded unless it is created with `RuleBasedAI(settings, random)`.

## Related settings

`GameSettings.getDifficulty(playerNumber)`, `getDistanceMeasure()` (the "AI aesthetic": Compass, Diamond, Round, Rounded Square; it only breaks ties by distance to the centre) and `getAIMoveDelay()`.
