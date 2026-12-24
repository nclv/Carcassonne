# About measuring AI strength

How to decide that one AI is better than another, and how not to fool yourself. The benchmark ([reference](../reference/benchmark.md)) implements the points below; this page gives the reasons.

## One game says almost nothing

Carcassonne has luck in the tile order. In a 20-game run (seed 1), Hard beat Moderate 12 to 8 with a win rate of 60%, but the 95% interval was 39% to 78%: that is compatible with the AIs being equal. The benchmark therefore reports intervals next to every number, and a result is only worth acting on when the intervals separate.

| Games | Win-rate interval half width (at 50%) |
|---:|---:|
| 20 | about plus or minus 20 (22 with the simple formula $0.98 / \sqrt{n}$) |
| 100 | about plus or minus 10 |
| 400 | about plus or minus 5 |
| 1600 | about plus or minus 2.5 |

To resolve a 5-point difference you need several hundred games; for 1 point, tens of thousands, which is only practical with a fast AI and the parallel runner.

## Seat rotation

The first player has an advantage or a disadvantage. The benchmark rotates the seating each game, so every contestant sits in every seat equally often when the number of games is a multiple of the table size. The seat table in the report shows the size of the effect; a large gap means the rotation matters.

## Score margin is more sensitive than win rate

A win is one bit per game; the score difference carries more information. The report shows the **margin** (own score minus the average of the other seats) and, for a two-contestant table, the paired difference per game with its interval. Prefer these when judging small changes, and use the win rate to see what a player would feel.

Because the AI's value function is zero-sum, the margin is the natural measure of strength. Check a change against a second opponent before believing it.

## Reproducibility

Games are seeded: the tile stack of game `n` depends only on `benchmark.seed` and `n`, and every AI gets a random source seeded from the seed, the game index and the seat. A rerun with the same seed, table and number of games gives the same results (except timings), and a failing game can be replayed. Seeding makes runs repeatable, not representative: a different seed is a different sample, so check that a difference holds for more than one seed and read the intervals.

## Pitfalls

- **Overfitting to one opponent.** An AI tuned only against Moderate can lose to Easy or to `greedy`. Keep a fixed panel of opponents (`easy`, `moderate`, `hard`, `greedy`, `random`) and report against all. `tools\run-panel.ps1` runs a candidate and a reference against the same panel ([Scripts](../reference/scripts.md#run-panelps1)). A lower required field value, for example, beats the Hard that it was tuned against but loses ground against `greedy` ([AI experiments](../reference/ai-experiments.md#required-field-value)).
- **Sanity baselines.** `random` must lose to everything and `greedy` should beat `random`; if not, the harness or the rules are broken. Check this first on any new setup.
- **Many comparisons.** With ten comparisons at 95%, about one looks significant by chance. Decide the comparison before the run, or require a larger margin.
- **Time.** An AI that is 5 points better but 50 times slower may be unusable at the default 400 ms move delay; the report lists `ms/move`.
- **Rules drift.** Results are tied to the rule set: tile distribution, grid size, hand size and options. Record them with the result (the report header does).

## What counts as a better AI here

A change is an improvement when, over a few hundred games against each opponent of the panel, the margin interval excludes zero, the weaker opponents are not beaten less often than before, and the thinking time stays reasonable.
