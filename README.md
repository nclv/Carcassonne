<p align="center"> 
	<img alt="carcassonne logo" src="src/main/resources/splash@200pct.png?raw=true" width="500">
</p>

[![CI status](https://github.com/nclv/Carcassonne/actions/workflows/build.yml/badge.svg)](https://github.com/nclv/Carcassonne/actions)
[![Latest Release](https://img.shields.io/github/release/nclv/Carcassonne.svg)](https://github.com/nclv/Carcassonne/releases/latest)
[![GitHub commit activity](https://img.shields.io/github/commit-activity/y/nclv/Carcassonne)](https://github.com/nclv/Carcassonne/pulse)
[![License](https://img.shields.io/github/license/nclv/Carcassonne?color=informational)](https://github.com/nclv/Carcassonne/blob/main/LICENSE)

This is a slightly adapted, digital version of the board game Carcassonne. <br>
Carcassonne is a tile-based board game in a medieval setting created by [Klaus-Jürgen Wrede](https://www.kjwrede.de/) and published by [Hans im Glück](https://www.hans-im-glueck.de/).
This project implements Carcassonne as an open-source, platform-independent computer game that supports up to five players simultaneously, on one shared screen or from separate computers over the internet through a relay (see [Play with friends over the internet](docs/how-to/play-online.md)). It stays true to Carcassonne's original look and gameplay while making some changes, such as new tiles and minor tweaks to the emblems. It currently includes the complete main game, some features from extensions, and some entirely new functionality.
The official rules can be found here: [Part 1](https://images.zmangames.com/filer_public/d5/20/d5208d61-8583-478b-a06d-b49fc9cd7aaa/zm7810_carcassonne_rules.pdf), [Part 2](https://images.zmangames.com/filer_public/14/af/14af825c-9879-42b8-851d-35ce41df7767/carcassonne-supplement.pdf).
This project was started in 2016 by [Timur Saglam](https://github.com/tsaglam) as a personal project. This repository is a fork of [tsaglam/Carcassonne](https://github.com/tsaglam/Carcassonne) with additional features, see [About this fork](#about-this-fork).

<p align="center">
	<img alt="a screenshot of the game" src="preview.jpg?raw=true" width="850">
</p>

### About this fork
The fork adds to the game of the upstream project:
 - online play through an end-to-end encrypted relay, with chat ([how to play](docs/how-to/play-online.md), [how it is secured](docs/explanation/multiplayer-security.md));
 - recording, saving and replaying games ([game replay](docs/reference/game-replay.md));
 - the official 72-tile set as a preset and the expansions Inns & Cathedrals, The River, King & Robber, Abbey & Mayor with its wagon, Traders & Builders, The Gold Mines and The Tower ([rules compared with the official game](docs/reference/rules-vs-official-game.md));
 - a French translation and a text size setting;
 - a benchmark for the computer players ([benchmark](docs/reference/benchmark.md));
 - scripts for a hardened Maven build and for packaging ([scripts](docs/reference/scripts.md)), and a release workflow with provenance attestations ([make a release](docs/how-to/make-a-release.md)).

The notes for developers are in the [documentation](docs/README.md).

### More Information
For more information about the board game, this computer game implementation, or the technical details behind the original project, check out the [wiki of the upstream project](https://github.com/tsaglam/Carcassonne/wiki).

### Latest Release
The latest release can be found [here](https://github.com/nclv/Carcassonne/releases/latest), and all releases can be found [here](https://github.com/nclv/Carcassonne/releases).

### Download & Run
Download the file for your system from the [latest release](https://github.com/nclv/Carcassonne/releases/latest). The portable zip and the installers bring their own Java runtime:
 - **Windows**, portable: unzip `Carcassonne-v<version>-windows-x64-portable.zip` and start `Carcassonne.exe`. Nothing is installed.[^windows]
 - **Windows**, installer: run the `.msi`.[^msi]
 - **Linux** (Debian, Ubuntu): install the `.deb` for your processor.
 - **Any system** with [Java 25](https://www.oracle.com/de/java/technologies/javase-downloads.html) or newer: run the `.jar`. This is the way to play on macOS.

[^windows]: The zip is not signed, so if SmartScreen warns, choose *More info → Run anyway*. The `.sha256` file next to it has the checksum.
[^msi]: It installs Carcassonne for your user only, with a Start menu entry and a desktop shortcut. The installer is not signed, so if SmartScreen warns, choose *More info → Run anyway*.
