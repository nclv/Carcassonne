# AI experiments

Two ideas for the rule-based AI were tried as benchmark contestants. Neither made the AI stronger, so neither is part of the game. They stay in the benchmark so the result can be reproduced and so a better variant can be compared with them.

Both are subclasses of `RuleBasedAI` in `src/test/java/carcassonne/benchmark`. `RuleBasedAI` has one hook for this, `tieBreaker(grid)`, the comparator that ranks moves with an equal value ([rule-based AI](rule-based-ai.md)).

| Contestant | Class | Idea |
|---|---|---|
| `hard-enclave` | `EnclaveAwareAI` | Among moves of equal value, first prefer the move that closes off the fewest free regions of the grid (`Grid.isClosingFreeSpotsOff`, upstream issue 6), then apply the usual rules |
| `hard-drop` | `TileDropAI` | When a turn is skipped with several tiles in hand, put back the tile with the fewest legal placements instead of a random one |

Both use the Hard difficulty and are compared with `hard`. 300 games each, two players, seating rotating, 4 threads, default rules.

## Results

Margin is `hard` minus the challenger, in points per game, with its 95% interval. Win rate is for `hard`.

| Challenger | Hand | Seed | Margin | Win rate of `hard` | Wins (`hard` / challenger / tied) |
|---|---:|---:|---:|---:|---|
| `hard-enclave` | 1 | 1 | 0.1 ±3.3 | 53.7% [48.0, 59.2] | 160 / 138 / 2 |
| `hard-enclave` | 1 | 2 | 7.1 ±2.9 | 62.7% [57.1, 67.9] | 186 / 110 / 4 |
| `hard-drop` | 2 | 1 | -0.8 ±3.2 | 49.8% [44.2, 55.5] | 146 / 147 / 7 |
| `hard-drop` | 2 | 2 | 2.9 ±3.3 | 52.5% [46.9, 58.1] | 154 / 139 / 7 |

- **Enclave tie-break**: not better. With seed 1 the two are equal; with seed 2 plain `hard` wins clearly. Over both seeds `hard` won 346 games and `hard-enclave` 248. One reading is that avoiding closed-off regions costs the points that the tie-break rules (more meeples back, castle before road) would have given; this was not tested.
- **Tile drop**: no difference. It can only matter in turns where no move passes the AI's filters, and then only with more than one tile in hand.
- A different seed is a different sample, so a difference has to hold for both seeds before it counts.

## Reproduce

```powershell
tools\mvnh.cmd test -Dtest=AiBenchmark -Dbenchmark.table=hard,hard-enclave -Dbenchmark.games=300 -Dbenchmark.threads=4 -Dbenchmark.seed=2
tools\mvnh.cmd test -Dtest=AiBenchmark -Dbenchmark.table=hard,hard-drop -Dbenchmark.games=300 -Dbenchmark.hand=2 -Dbenchmark.threads=4 -Dbenchmark.seed=1
```

Games with two tiles in hand take about three times as long as games with one (30 to 40 ms per AI move).
