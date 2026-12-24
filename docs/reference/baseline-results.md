# Baseline benchmark results

Measurements of the built-in AIs with the benchmark of this repository. They are the reference to compare any AI change against.

- Rules and options: defaults (84-tile distribution, grid 45 x 27, one tile in hand, split scoring off, fortifying off, enclaves allowed).
- Seed 1, seating rotates every game. The runs are seeded: `tools\run-baseline.ps1` gives exactly these numbers again (except the timings). The intervals are 95% intervals.
- Thinking time per move depends on the machine and on the games running in parallel (here 4 games); compare it only within a row.
- Reproduce one row: `tools\mvnh.cmd test -Dtest=AiBenchmark -Dbenchmark.table=hard,moderate -Dbenchmark.games=300 -Dbenchmark.threads=4`. `tools\run-baseline.ps1` runs all rows.

## Head to head (two players)

Margin is the first AI's average score minus the second's, per game. Win rate is for the first AI with its Wilson interval; ties count half. The report prints the contestants in alphabetical order, so a head-to-head margin in the report has the opposite sign when the first AI of a row is later in the alphabet.

| First AI | Second AI | Games | Margin (points) | Win rate of first | Wins (first / second / tied) |
|---|---|---:|---:|---:|---|
| hard | moderate | 300 | 4.7 ±3.2 | 62.0% [56.4, 67.3] | 185 / 113 / 2 |
| hard | easy | 200 | 21.9 ±3.4 | 79.0% [72.8, 84.1] | 158 / 42 / 0 |
| moderate | easy | 200 | 16.0 ±4.0 | 69.5% [62.8, 75.5] | 139 / 61 / 0 |
| hard | greedy | 200 | 40.7 ±4.0 | 92.5% [88.0, 95.4] | 184 / 14 / 2 |
| moderate | greedy | 200 | 41.6 ±4.2 | 91.8% [87.1, 94.8] | 183 / 16 / 1 |
| greedy | random | 100 | 86.2 ±4.6 | 100.0% [96.3, 100.0] | 100 / 0 / 0 |

## Where the points come from

Average points per source in the same runs (castle / road / monastery / fields):

| AI (opponent) | Castle | Road | Monastery | Fields |
|---|---:|---:|---:|---:|
| hard (vs moderate) | 55.2 | 25.8 | 19.3 | 40.6 |
| moderate (vs hard) | 58.3 | 30.2 | 22.8 | 24.9 |
| hard (vs easy) | 57.5 | 24.9 | 19.8 | 42.5 |
| moderate (vs easy) | 59.0 | 27.3 | 23.1 | 34.4 |
| easy (vs hard) | 51.9 | 29.5 | 20.4 | 21.0 |
| easy (vs moderate) | 50.1 | 27.4 | 19.3 | 31.0 |
| hard (vs greedy) | 62.6 | 31.4 | 23.6 | 16.8 |
| moderate (vs greedy) | 64.1 | 32.1 | 24.2 | 14.1 |
| greedy (vs hard) | 29.9 | 12.4 | 8.6 | 42.9 |
| greedy (vs moderate) | 28.6 | 11.1 | 8.9 | 44.5 |
| greedy (vs random) | 45.3 | 17.6 | 10.9 | 33.8 |
| random (vs greedy) | 6.5 | 5.1 | 2.0 | 7.8 |

## What the numbers say

- **Order of strength**: hard > moderate > easy, and every rule-based level beats both baselines clearly. The sanity baselines behave as they should: `greedy` beats `random` in every game, and the rule-based AIs beat `greedy` in 92% of games.
- **Hard against Moderate is a small gap**: a margin of 4.7 ±3.2 points and a 62% win rate whose interval excludes 50%. Hard earns about 16 more field points and about 3 fewer castle points, 4 fewer road points and 3.5 fewer monastery points.
- **Hard and Moderate against `greedy` are equal**: 92.5% and 91.8% wins with overlapping intervals.
- **Seat effect is small**: in the 300-game run seat 0 averaged 138.3 and seat 1 138.7 points, with win rates of 50.3% and 49.7%.
- **Scores**: in these two-player games Hard and Moderate average 134 to 145 points per game, Easy 123 to 128, `greedy` 93 to 108 and `random` 21.
- **Speed** depends on the machine and its load. In the runs of these tables 300 games took 79 seconds with 4 games in parallel (about 0.26 s of wall time per game), and the rule-based AIs needed 8 to 16 ms per move.

## Three players (hard, moderate, easy)

150 games, seating rotating through all three seats (each AI sat in each seat 50 times).

| AI | Avg score | Margin | Win rate | Castle | Road | Monastery | Fields |
|---|---:|---:|---:|---:|---:|---:|---:|
| hard | 104.8 ±2.5 | 14.2 ±2.9 | 59.3% [51.3, 66.9] | 37.7 | 17.4 | 14.2 | 35.5 |
| moderate | 94.2 ±2.5 | -1.8 ±2.9 | 28.7% [22.0, 36.4] | 39.3 | 20.1 | 16.6 | 18.2 |
| easy | 87.0 ±2.5 | -12.5 ±2.9 | 12.0% [7.7, 18.2] | 35.3 | 21.2 | 13.5 | 17.0 |

The ordering matches the two-player results. The turn order has no clear effect: the seat averages are 96.5, 95.7 and 93.8 points with intervals of about ±2.8.
