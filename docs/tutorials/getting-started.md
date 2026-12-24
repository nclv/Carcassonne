# Build, test and benchmark the game for the first time

This walks through a clean setup on Windows: install a verified Maven, build the game, run its tests and play your first AI-vs-AI benchmark. It takes the `tools` folder of this repository as given; [Use and audit the hardened Maven setup](../how-to/harden-maven.md) explains what the launcher does. Run every command from the repository root.

- [1. Prerequisites](#1-prerequisites)
- [2. Install Maven](#2-install-maven)
- [3. Run the tests](#3-run-the-tests)
- [4. Play your first benchmark](#4-play-your-first-benchmark)
- [5. Read the report](#5-read-the-report)
- [6. Where to go next](#6-where-to-go-next)

## 1. Prerequisites

- JDK 25. Set the environment variable `JAVA_HOME` (or `CARCASSONNE_JDK`) to its folder.
- Git and GnuPG (Gpg4win) on the `PATH`, for the signature check of the Maven download.
- A clone of this repository.

## 2. Install Maven

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File tools\install-maven.ps1
```

The script installs the version in `tools\maven.version`. It downloads Maven from `downloads.apache.org`, compares the SHA-512 checksum, imports the Apache Maven `KEYS` file into a **temporary** keyring and verifies the detached signature. It installs only if both pass and prints the `gpg` status lines with the signing key. Check it:

```powershell
tools\mvnh.cmd -v
```

Expected: `Apache Maven 3.10.3`, `Java version: 25`.

## 3. Run the tests

```powershell
tools\mvnh.cmd test
```

The first run downloads plugins and test libraries into `tools\m2-repo` (this takes a few minutes). A run ends with `Tests run: ... Failures: 0, Errors: 0` and `BUILD SUCCESS`. The summary also counts skipped tests: the tests that need a relay (`RelayEndToEndTest`, `RelaySecurityTest`) and the window test `LiveWindowsTest` only run when `CARCASSONNE_RELAY_HOST` is set, see [The relay](../reference/relay.md). `AiBenchmark` does not run with `test`; it runs when it is named, as below.

## 4. Play your first benchmark

```powershell
tools\mvnh.cmd test -Dtest=AiBenchmark -Dbenchmark.table=hard,moderate -Dbenchmark.games=20 -Dbenchmark.threads=4
```

20 complete games between the Hard and the Moderate AI run in parallel in roughly 15 seconds with 4 threads on a laptop. Progress lines `Finished 2 of 20 games` appear, then the report.

## 5. Read the report

The report is also in `target\benchmark\report.md`:

```
| AI       | Seats | Avg score  | Avg margin | Win rate             | ...
| hard     | 20    | 148.1 ±7.8 | 6.0 ±12.2  | 60.0% [38.7, 78.1]   | ...
| moderate | 20    | 142.2 ±9.7 | -6.0 ±12.2 | 40.0% [21.9, 61.3]   | ...
```

Numbers after `±` are 95% confidence intervals. Here they overlap strongly, so 20 games cannot tell the two AIs apart; run 200 or more games to see whether Hard really wins more. [About measuring AI strength](../explanation/measuring-ai-strength.md) explains how to read these numbers.

## 6. Where to go next

- [Run an AI benchmark](../how-to/run-an-ai-benchmark.md): tables of three or more AIs, grid size, threads.
- [Add an AI to the benchmark](../how-to/add-an-ai-to-the-benchmark.md).
- [Baseline benchmark results](../reference/baseline-results.md): numbers for all built-in AIs.
