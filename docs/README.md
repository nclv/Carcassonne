# Documentation map

Notes for working on [tsaglam/Carcassonne](https://github.com/tsaglam/Carcassonne) (Java 25, Swing). Only things that exist and were checked are documented here. Facts about the game come from its source at upstream `main` (2026-12-19); the pages say when something was not re-read by hand.

## Tutorials

- [Build, test and benchmark the game for the first time](tutorials/getting-started.md)

## How-to guides

- [Run the game](how-to/run-the-game.md): for someone who knows nothing about Java
- [Play with friends over the internet](how-to/play-online.md): host or join a game with a short code
- [Deploy the relay](how-to/deploy-the-relay.md): run your own relay on Cloudflare or on your computer
- [Package the game as a portable Windows folder](how-to/package-the-game.md)
- [Make a release](how-to/make-a-release.md)
- [Run an AI benchmark](how-to/run-an-ai-benchmark.md)
- [Add an AI to the benchmark](how-to/add-an-ai-to-the-benchmark.md)
- [Use and audit the hardened Maven setup](how-to/harden-maven.md)
- [Troubleshooting](how-to/troubleshooting.md)

## Reference

- [Scripts](reference/scripts.md): what every file in `tools` does and how to use it
- [Benchmark: properties, output, statistics](reference/benchmark.md)
- [Baseline benchmark results](reference/baseline-results.md)
- [Game replay](reference/game-replay.md)
- [AI experiments](reference/ai-experiments.md)
- [The rule-based AI](reference/rule-based-ai.md)
- [Rules: this game versus the official game](reference/rules-vs-official-game.md)
- [Architecture map](reference/architecture-map.md)
- [The relay](reference/relay.md): the Cloudflare Worker, its routes, secrets and configuration
- [Multiplayer protocol](reference/multiplayer-protocol.md): the formats of every layer
- [Cryptography inventory](reference/cryptography-inventory.md): every primitive that remote play uses

## Explanation

- [About measuring AI strength](explanation/measuring-ai-strength.md)
- [How remote play works and how it is secured](explanation/multiplayer-security.md)
