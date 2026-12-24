# Run the game

For someone who has never used Java. There are three ways: the **portable Windows folder** and a **release** from GitHub for players, and the **jar started with `java`** for development, tests and benchmarks.

- [Option 1: the portable Windows folder](#option-1-the-portable-windows-folder)
- [Option 2: a release from GitHub](#option-2-a-release-from-github)
- [Option 3: from the source code with the jar](#option-3-from-the-source-code-with-the-jar)
- [Playing](#playing)

## Option 1: the portable Windows folder

Needs 64-bit Windows. Nothing to install, Java is included.

1. Get `Carcassonne-v<version>-windows-x64-portable.zip` from the [releases](https://github.com/nclv/Carcassonne/releases) or from whoever built it ([Package the game](package-the-game.md)).
2. Right-click the zip, choose **Extract All** and pick a folder such as the Desktop.
3. Open the new `Carcassonne` folder and double-click **`Carcassonne.exe`**.

The first start can show "Windows protected your PC" because the program is not signed. Choose **More info**, then **Run anyway**.

To check that the zip was not damaged, compare its checksum with the `.sha256` file next to it:

```powershell
Get-FileHash .\Carcassonne-v1.10.0-windows-x64-portable.zip -Algorithm SHA256
```

## Option 2: a release from GitHub

The releases of this repository are at <https://github.com/nclv/Carcassonne/releases>. The release workflow attaches the files to each release ([Make a release](make-a-release.md)): the installers `.msi` (Windows) and `.deb` (Linux) bring their own Java runtime, like the portable Windows zip of option 1, and the `.jar` needs Java 25 or newer and is run with `java -jar <file>.jar`, which is also the way to play on macOS.

The releases of the upstream project (<https://github.com/tsaglam/Carcassonne/releases>) do not contain the features of this fork, such as online play, the game records and the expansions.

## Option 3: from the source code with the jar

For development, tests and benchmarks. Needs JDK 25 (`JAVA_HOME` or `CARCASSONNE_JDK`) and the one-time Maven setup of [Build, test and benchmark the game for the first time](../tutorials/getting-started.md).

```powershell
tools\run-jar.cmd
```

This builds `target\carcassonne-1.10.0.jar` with `tools\mvnh.cmd -q -DskipTests package` every time, so the jar has the current source (Maven only rebuilds what changed), and starts it with `java -jar` ([scripts reference](../reference/scripts.md#run-jarcmd)). The same by hand:

```powershell
tools\mvnh.cmd -DskipTests package
& "<path to JDK 25>\bin\java.exe" -jar target\carcassonne-1.10.0.jar
```

The jar is large because it contains the tile and meeple images.

Development and test runs always use the jar, never the packaged `Carcassonne.exe`: an unknown executable can trigger endpoint detection software, and the jar is the same code. The packaged folder is for players and releases.

## Playing

- The **Game** menu starts and aborts a round and saves and replays game records ([Game replay](../reference/game-replay.md)). **Options** has Player Settings (human or computer, difficulty, hand of tiles and rule options), Change Grid Size and Change Tile Distribution. **Multiplayer** hosts or joins a game over the internet ([Play with friends over the internet](play-online.md)). **View** has zoom, the text size and the language.
- **View > Text Size** offers Normal (100%), Large (125%), Larger (150%) and Largest (200%) for menus, dialogs and the scoreboard. The choice applies the next time the game starts. The tiles and meeples keep their size, use the zoom slider for those.
- **View > Tile Art** switches the pictures of the tiles at once, also in a running game: Original scans (the scans of the real tiles), Classic (the default) and New art. Classic and New art are the two tile sets of the jcz client; they cover the base game, the river and the expansions of the game, and a tile type without a picture in the chosen set is shown with the scan. The choice is stored in the user preferences.
- **View > Language** offers the system language, English and French. It applies, like the text size, the next time the game starts. Without a choice, the game uses French if the system language is French and English otherwise. Both settings are stored in the user preferences of the Java runtime, not in a file of the game.
- Click a free spot next to a tile to place the tile you drew. The arrow keys rotate it. After placing it you may click a meeple spot on it, or press **Esc** to skip.
- Player 1 ("You") is human; the other players are computer-controlled by default.

The upstream wiki explains the rules and all options: <https://github.com/tsaglam/Carcassonne/wiki>.
