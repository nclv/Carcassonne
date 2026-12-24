# Benchmark reference

The benchmark plays complete games between computer players without a UI and reports score, win rate and thinking time per AI. Code: `src/test/java/carcassonne/benchmark` in the game repository.

- [Running](#running)
- [Properties](#properties)
- [Built-in contestants](#built-in-contestants)
- [Output files](#output-files)
- [Statistics](#statistics)
- [Classes](#classes)
- [Limits](#limits)

## Running

```powershell
tools\mvnh.cmd test -Dtest=AiBenchmark -Dbenchmark.table=hard,moderate -Dbenchmark.games=100
```

`AiBenchmark` does not match Surefire's default test name patterns, so `mvn test` never runs it; `-Dtest=AiBenchmark` selects it explicitly. See the [how-to](../how-to/run-an-ai-benchmark.md).

## Properties

| Property | Default | Meaning |
|---|---|---|
| `benchmark.table` | `hard,moderate` | Contestants at the table, 2 to 5, comma separated. Seat `i` of game `g` is played by table entry `(i + g) mod size`, so every contestant sits in every seat equally often when `games` is a multiple of the table size |
| `benchmark.games` | 100 | Number of games |
| `benchmark.grid` | `45x27` | Grid width x height |
| `benchmark.hand` | 1 | Tiles in each player's hand |
| `benchmark.threads` | half the CPU cores | Games simulated in parallel (each game owns its objects) |
| `benchmark.seed` | 1 | Seeds the tile stack of every game and the random source of every AI; see [Limits](#limits) |
| `benchmark.out` | `target/benchmark` | Output directory |
| `benchmark.preset` | none (the default distribution) | Name of a `TileDistributionPreset`, case-insensitive, for example `official` or `official_all`; `tools\run-benchmark.ps1` sets it |

## Built-in contestants

| Name | Strategy |
|---|---|
| `easy`, `moderate`, `hard` | `RuleBasedAI` at that difficulty ([details](rule-based-ai.md)) |
| `greedy` | Plays the move with the highest immediate zero-sum value and ignores meeple heuristics; ties at random |
| `random` | Random legal tile placement, then a random meeple option (including none) |
| `hard-enclave`, `hard-drop`, `hard-odds` | Experiments based on `RuleBasedAI` at Hard difficulty, see [AI experiments](ai-experiments.md) |
| `hard-field-neg6`, `hard-field-neg3`, `hard-field-0`, `hard-field-3`, `hard-field-9`, `hard-field-12` | `FieldValueAI`: Hard, but a field move needs that required field value early in the game (`hard` uses 6). The names with `neg` are negative values, see [AI experiments](ai-experiments.md) |
| `hard-large-never`, `hard-large-features`, `hard-large-valuable` | `LargeMeepleAI`: Hard, but the large meeple of Inns and Cathedrals is placed by a policy: never; on every feature but fields; on features and fields when the move scores at least 4. They differ from `hard` only in games with that expansion |
| `hard-abbey-0`, `hard-abbey-3`, `hard-abbey-8`, `hard-abbey-12` | `AbbeyThresholdAI`: Hard, but a move with the abbey of Abbey and Mayor needs that value (`hard` uses 5). They differ from `hard` only in games with that expansion |

Names are case-insensitive. An unknown name fails with the list of valid names.

## Output files

| File | Content |
|---|---|
| `report.md` | Configuration line, per-contestant table, per-seat table, head to head (exactly two distinct contestants), failed games |
| `results.csv` | One line per game and seat: `game,seat,contestant,score,castle,road,monastery,fields,win_share,think_ms,moves` |

The report is also printed to the console. `win_share` is 1 for a sole winner, 1/n for an n-way tie, 0 otherwise.

## Statistics

| Column | Definition |
|---|---|
| Seats | Number of seats the contestant played |
| Avg score | Mean final score with a 95% interval (normal approximation, `1.96 * sd / sqrt(n)`) |
| Avg margin | Mean of (own score minus the average score of the other seats of the same game) with a 95% interval |
| Win rate | Mean `win_share` with the 95% Wilson score interval; ties count fractionally |
| Castle, Road, Monastery, Fields | Mean points per source |
| ms/move | Mean calculation time of one AI move on the machine that ran it |
| Head to head | Per game, mean score of contestant A minus mean score of B, with a 95% interval, plus won, lost and tied games |

Seat 0 moves first; the seat table shows how much the turn order matters.

## Classes

| Class | Role |
|---|---|
| `AiBenchmark` | JUnit entry point, reads the properties, writes the files |
| `BenchmarkConfig` | Configuration record and seating rotation |
| `BenchmarkRunner` | Runs games on a thread pool with large stacks (turns recurse through the state machine) |
| `SimulatedGame` | Plays one game with `StateExposingStateMachine` and `TestUserInterface` (no UI, no delay) |
| `SeatDispatchingAI` | The state machine accepts one AI for all computer players; this adapter forwards each call to the AI of the moving seat and measures thinking time |
| `Contestants`, `Contestant` | Registry and factory type |
| `GreedyAI`, `RandomMoveAI` | Baselines |
| `EnclaveAwareAI`, `TileDropAI`, `LargeMeepleAI`, `AbbeyThresholdAI`, `OddsAI`, `FieldValueAI` | The experiments of the contestants above |
| `BenchmarkReport`, `GameResult` | Statistics and rendering |
| `BenchmarkReportTest`, `AiBenchmarkSmokeTest`, `SeededGameTest` | Unit tests of the statistics, a smoke test that plays games on a 9 x 9 grid with every registered contestant, five at a table, and a test that a seed reproduces games (also with parallel threads) |
| `OfficialGameTest`, `ExpansionGameTest` | Play complete games of `hard` against `moderate` with the `official` preset (72 tiles) and with the presets `official_river`, `official_abbey_mayor` and `official_all` |

The benchmark reuses the test class `StateExposingStateMachine`, which has a constructor that accepts an AI, and the seed support described in the [Architecture map](architecture-map.md#randomness).

## Limits

- The tile stack of game `n` depends only on the seed and `n`, so two tables run with the same seed play the same tile orders. The same seed, table and number of games reproduce the results exactly, except for the timings ([Architecture map](architecture-map.md#randomness)). A seed is one sample: use enough games and compare the intervals.
- Without `benchmark.preset` games are played on the default tile distribution (84 tiles) and the default rules; options such as split scoring are not exposed as properties.
- Thinking time depends on the machine and on parallel load; compare contestants within one run only.
- A game that throws is recorded as failed and excluded from the statistics; the report lists it.
