# Run an AI benchmark

- [Compare two AIs](#compare-two-ais)
- [Play a three-player table](#play-a-three-player-table)
- [Change grid or hand size](#change-grid-or-hand-size)
- [Choose the number of threads](#choose-the-number-of-threads)
- [Keep a result](#keep-a-result)
- [Run a series in the background](#run-a-series-in-the-background)

## Compare two AIs

```powershell
tools\mvnh.cmd test -Dtest=AiBenchmark -Dbenchmark.table=hard,moderate -Dbenchmark.games=300
```

Use an even number of games: the seating rotates, so with two contestants half the games are played with each starting first. Names are `easy`, `moderate`, `hard`, `greedy`, `random`.

A rule of thumb for the number of games: the half width of the win-rate interval is about $0.98 / \sqrt{n}$ at a 50% win rate, so 100 games give about plus or minus 10 points, 400 games about plus or minus 5, 1600 games about plus or minus 2.5.

## Play a three-player table

```powershell
tools\mvnh.cmd test -Dtest=AiBenchmark -Dbenchmark.table=hard,moderate,easy -Dbenchmark.games=150
```

Use a multiple of 3 games so each contestant sits in each seat equally often. The same AI can appear twice (for example `hard,hard,moderate`), results are then pooled per name.

## Change grid or hand size

```powershell
... -Dbenchmark.grid=15x15 -Dbenchmark.hand=3
```

A small grid ends games early because a full grid ends the round. Hands of up to 5 tiles are allowed.

## Choose the number of threads

`-Dbenchmark.threads=N` games run in parallel (default: half the CPU cores). Every game owns its settings, state machine and AIs. The measured `ms/move` rises with parallel load; compare it only within one run.

## Keep a result

Reports and CSV files go to `target\benchmark` and are overwritten by the next run. Give each run its own folder:

```powershell
... -Dbenchmark.out=target/benchmark/hard-vs-moderate
```

`target` is ignored by Git.

## Run a series in the background

`tools\run-baseline.ps1` runs a list of tables one after the other and writes a marker `tools\logs\baseline.done` at the end. Copy it and edit the `$runs` list for your own series; start it with `Start-Process` so it survives your terminal.

```powershell
Start-Process powershell -ArgumentList '-NoProfile','-ExecutionPolicy','Bypass','-File','tools\run-baseline.ps1' -WindowStyle Hidden
```

Progress lines go to `tools\logs\baseline.progress.txt`.
