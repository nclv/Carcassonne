# Run the game

For someone who has never used Java. There are two ways: the **portable Windows folder** (and the official release) for players, and the **jar started with `java`** for development, tests and benchmarks.

- [Option 1: the portable Windows folder](#option-1-the-portable-windows-folder)
- [Option 2: the official release on GitHub](#option-2-the-official-release-on-github)
- [Option 3: from the source code with the jar](#option-3-from-the-source-code-with-the-jar)
- [Playing](#playing)

## Option 1: the portable Windows folder

Needs 64-bit Windows. Nothing to install, Java is included.

1. Get `Carcassonne-v1.9.0-windows-x64-portable.zip` from whoever built it ([Package the game](package-the-game.md)).
2. Right-click the zip, choose **Extract All** and pick a folder such as the Desktop.
3. Open the new `Carcassonne` folder and double-click **`Carcassonne.exe`**.

The first start can show "Windows protected your PC" because the program is not signed. Choose **More info**, then **Run anyway**.

To check that the zip was not damaged, compare its checksum with the `.sha256` file next to it:

```powershell
Get-FileHash .\Carcassonne-v1.9.0-windows-x64-portable.zip -Algorithm SHA256
```

## Option 2: the official release on GitHub

The project publishes releases at <https://github.com/tsaglam/Carcassonne/releases>. On 2026-12-23 the latest published release was **1.8.1** (February 2024). It needs Java 17 or newer to be installed, and is run with `java -jar <file>.jar`. The installers (`.msi` for Windows, `.dmg` for macOS, `.deb` for Linux) that the project README describes are built by the repository's release workflow when a new release is published; they were not part of release 1.8.1.

## Option 3: from the source code with the jar

For development, tests and benchmarks. Needs JDK 25 (`JAVA_HOME` or `CARCASSONNE_JDK`) and the one-time Maven setup of [Build, test and benchmark the game for the first time](../tutorials/getting-started.md).

```powershell
tools\run-jar.cmd
```

This builds `target\carcassonne-1.9.0.jar` with `tools\mvnh.cmd -DskipTests package` every time, so the jar has the current source (Maven only rebuilds what changed), and starts it with `java -jar` ([scripts reference](../reference/scripts.md#run-jarcmd)). The same by hand:

```powershell
tools\mvnh.cmd -DskipTests package
& "<path to JDK 25>\bin\java.exe" -jar target\carcassonne-1.9.0.jar
```

The jar is about 76 MB because it contains the tile and meeple images.

Development and test runs always use the jar, never the packaged `Carcassonne.exe`: an unknown executable can trigger endpoint detection software, and the jar is the same code. The packaged folder is for players and releases.

## Playing

- The **Game** menu starts and aborts a round, **Options** has the players (name, colour, human or computer, difficulty), grid size, hand of tiles and rule options, **View** has zoom, the text size and the language.
- **View > Text Size** offers Normal (100%), Large (125%), Larger (150%) and Largest (200%) for menus, dialogs and the scoreboard. The choice applies the next time the game starts. The tiles and meeples keep their size, use the zoom slider for those.
- **View > Language** offers the system language, English and French. It applies, like the text size, the next time the game starts. Without a choice, the game uses French if the system language is French and English otherwise. Both settings are stored in the user preferences of the Java runtime, not in a file of the game.
- Click a free spot next to a tile to place the tile you drew. The arrow keys rotate it. After placing it you may click a meeple spot on it, or press **Esc** to skip.
- Player 1 ("You") is human; the other players are computer-controlled by default.

The upstream wiki explains the rules and all options: <https://github.com/tsaglam/Carcassonne/wiki>.
