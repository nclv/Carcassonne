# AI experiments

Four ideas for the rule-based AI were tried as benchmark contestants. None is part of the game: three did not make the AI stronger, and the fourth (a lower required field value) beats Hard head to head but is weaker against the other contestants. They stay in the benchmark so the results can be reproduced and so a better variant can be compared with them.

All are subclasses of `RuleBasedAI` in `src/test/java/carcassonne/benchmark`. `RuleBasedAI` has hooks for such experiments ([rule-based AI](rule-based-ai.md)): `tieBreaker(grid)`, the comparator that ranks moves with an equal value (used by `hard-enclave`), `potentialFor(...)`, an estimate of the points that unfinished patterns still score (used by `hard-odds`), `requiredFieldValue(...)` (used by `hard-field-*`), `useLargeMeeple(...)` and `abbeyThreshold()` (used by the contestants `hard-large-*` and `hard-abbey-*`).

| Contestant | Class | Idea |
|---|---|---|
| `hard-enclave` | `EnclaveAwareAI` | Among moves of equal value, first prefer the move that closes off the fewest free regions of the grid (`Grid.isClosingFreeSpotsOff`, upstream issue 6), then apply the usual rules |
| `hard-drop` | `TileDropAI` | When a turn is skipped with several tiles in hand, put back the tile with the fewest legal placements instead of a random one |
| `hard-odds` | `OddsAI` | A move is also worth the change of the points that the unfinished castles and monasteries it touches are expected to score. A castle that is likely to be completed counts 80% of the points that completing it adds, a monastery counts the expected number of missing tiles around it. The chance comes from the tiles that are left on the stack (`CompletionOdds`): a free spot is filled with the chance $1 - (1 - 1/n)^m$ for $n$ players and $m$ remaining tiles that fit it |
| `hard-field-N` | `FieldValueAI` | The value a field move needs early in the game is `N` instead of 6 (`unretrievable meeples + N * (clamp(stackSize, 25, 75) / 50 - 0.5)`, see [rule-based AI](rule-based-ai.md)). Values from -6 to 12 were tried |

All use the Hard difficulty and are compared with `hard`. 300 games each, two players, seating rotating, 4 threads, default rules.

## Results

Margin is `hard` minus the challenger, in points per game, with its 95% interval. Win rate is for `hard`.

| Challenger | Hand | Seed | Margin | Win rate of `hard` | Wins (`hard` / challenger / tied) |
|---|---:|---:|---:|---:|---|
| `hard-enclave` | 1 | 1 | 0.1 ±3.3 | 53.7% [48.0, 59.2] | 160 / 138 / 2 |
| `hard-enclave` | 1 | 2 | 7.1 ±2.9 | 62.7% [57.1, 67.9] | 186 / 110 / 4 |
| `hard-drop` | 2 | 1 | -0.8 ±3.2 | 49.8% [44.2, 55.5] | 146 / 147 / 7 |
| `hard-drop` | 2 | 2 | 2.9 ±3.3 | 52.5% [46.9, 58.1] | 154 / 139 / 7 |
| `hard-odds` | 1 | 1 | 9.7 ±3.1 | 62.3% [56.7, 67.6] | 186 / 112 / 2 |
| `hard-odds` | 1 | 2 | 10.6 ±3.2 | 63.5% [57.9, 68.7] | 187 / 106 / 7 |

- **Enclave tie-break**: not better. With seed 1 the two are equal; with seed 2 plain `hard` wins clearly. Over both seeds `hard` won 346 games and `hard-enclave` 248. One reading is that avoiding closed-off regions costs the points that the tie-break rules (more meeples back, castle before road) would have given.
- **Tile drop**: no difference. It can only matter in turns where no move passes the AI's filters, and then only with more than one tile in hand.
- **Completion odds**: clearly worse in both seeds, and slower: about 100 ms per move against about 18 ms for `hard`. With seed 1 `hard-odds` scores about 7 more castle points (59.9 against 53.2) but about 7 fewer road points (22.1 against 29.2) and about 10 fewer field points (26.2 against 36.6). A possible reading is that the estimate attracts meeples to castles, while roads get no estimate because completing a road adds no points, and fields get none either.
- A different seed is a different sample, so a difference has to hold for more than one seed before it counts.

### Required field value

The challenger is `hard-field-N`, the reference is `hard` (value 6). Margin is the reference minus the challenger, so a negative margin means that the challenger is stronger. 300 games each, hand 1.

| N | Seed | Margin | Wins (`hard` / challenger / tied) |
|---:|---:|---:|---|
| 12 | 1 | 4.7 ±3.2 | 185 / 113 / 2 |
| 12 | 2 | 7.7 ±2.8 | 181 / 117 / 2 |
| 9 | 1 | 2.8 ±3.2 | 173 / 126 / 1 |
| 9 | 2 | 4.6 ±3.2 | 178 / 118 / 4 |
| 3 | 1 | -6.4 ±3.1 | 115 / 184 / 1 |
| 3 | 2 | -1.4 ±3.1 | 141 / 154 / 5 |
| 3 | 3 | -6.1 ±3.0 | 114 / 183 / 3 |
| 0 | 1 | -4.2 ±3.2 | 126 / 169 / 5 |
| 0 | 2 | -4.0 ±3.1 | 127 / 170 / 3 |
| 0 | 3 | -5.9 ±3.1 | 114 / 181 / 5 |
| -3 | 1 | -1.4 ±3.3 | 136 / 159 / 5 |
| -3 | 2 | -2.0 ±3.4 | 140 / 156 / 4 |
| -6 | 1 | -1.0 ±3.3 | 137 / 158 / 5 |

The lower the required value, the stronger the AI, down to 0 and 3 (57% to 62% wins against the value 6 in five of the six runs and 52% in the sixth, ahead in all six); below 0 the gain shrinks. Head to head, 0 beats 3 with seed 1: margin 5.0 ±3.1, 172 / 125 / 3.

Against the other contestants the lower value is not better. Value 0 and `hard` (value 6) against the same opponents, seed 1:

| Opponent | Games | Margin with value 6 | Win rate with value 6 | Margin with value 0 | Win rate with value 0 |
|---|---:|---:|---:|---:|---:|
| `moderate` | 300 | 4.7 ±3.2 | 62.0% [56.4, 67.3] | 4.8 ±3.0 | 58.0% [52.3, 63.4] |
| `easy` | 200 | 21.9 ±3.4 | 79.0% [72.8, 84.1] | 17.8 ±3.6 | 77.8% [71.5, 83.0] |
| `greedy` | 200 | 40.7 ±4.0 | 92.5% [88.0, 95.4] | 31.1 ±4.1 | 83.8% [78.0, 88.2] |

The lower value wins the games against the AI with value 6 but loses ground against `greedy` and does not gain against `moderate` or `easy`, so Hard keeps 6. A change that only beats its own predecessor can be tuned to that opponent: compare it against the whole panel ([About measuring AI strength](../explanation/measuring-ai-strength.md#pitfalls)).

## Traders and Builders

Two experiments with the preset `official_traders_builders` (100 games each, seed 1, two players). `hard` is the one in the game, which puts the builder and the pig next to every meeple where they fit and ignores the goods.

| Challenger | Class | Idea | Win rate of `hard` |
|---|---|---|---:|
| `hard-companion-none` | `CompanionAI` | Never uses the builder or the pig | 75.0% [65.7, 82.5] |
| `hard-companion-builder` | `CompanionAI` | Uses only the builder | 57.5% [47.7, 66.7] |
| `hard-companion-pig` | `CompanionAI` | Uses only the pig | 65.0% [55.3, 73.6] |
| `hard-goods-1`, `-2`, `-4` | `GoodsValueAI` | A move that completes a castle gains 1, 2 or 4 points per goods token (`GoodsPotential`) | 52.5%, 52.0%, 52.0%, no difference |

Using both pieces is better than using one or none, so `hard` keeps using them. Valuing the goods does not change the result at any of the three values, so the game does not value them.

## Reproduce

```powershell
tools\mvnh.cmd test -Dtest=AiBenchmark -Dbenchmark.table=hard,hard-enclave -Dbenchmark.games=300 -Dbenchmark.threads=4 -Dbenchmark.seed=2
tools\mvnh.cmd test -Dtest=AiBenchmark -Dbenchmark.table=hard,hard-drop -Dbenchmark.games=300 -Dbenchmark.hand=2 -Dbenchmark.threads=4 -Dbenchmark.seed=1
tools\mvnh.cmd test -Dtest=AiBenchmark -Dbenchmark.table=hard,hard-odds -Dbenchmark.games=300 -Dbenchmark.threads=4 -Dbenchmark.seed=1
tools\mvnh.cmd test -Dtest=AiBenchmark -Dbenchmark.table=hard,hard-field-0 -Dbenchmark.games=300 -Dbenchmark.threads=4 -Dbenchmark.seed=1
tools\mvnh.cmd test -Dtest=AiBenchmark -Dbenchmark.table=hard-field-0,greedy -Dbenchmark.games=200 -Dbenchmark.threads=4 -Dbenchmark.seed=1
```

Games with two tiles in hand take about three times as long as games with one (30 to 40 ms per AI move).
