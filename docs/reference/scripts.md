# Scripts

Everything in `tools/`. All commands are run from the repository root. The PowerShell scripts are started with `powershell -NoProfile -ExecutionPolicy Bypass -File tools\<name>.ps1`; the `.cmd` files run directly. They target Windows; on other systems use a normal Maven and JDK 25.

Local data the scripts create is ignored by Git: `tools/apache-maven-*`, `tools/m2-repo`, `tools/logs`, `tools/.verify-tmp` and `dist`.

| Script | Purpose |
|---|---|
| [`mvnh.cmd`](#mvnhcmd) | Run Maven with the hardened settings |
| [`install-maven.ps1`](#install-mavenps1) | Install Maven after verifying checksum and signature |
| [`run-mvn.ps1`](#run-mvnps1) | Run `mvnh.cmd` as a separate process with a log file |
| [`run-jar.cmd`](#run-jarcmd) | Start the game from its jar with the JDK |
| [`run-baseline.ps1`](#run-baselineps1) | Run the series of AI benchmarks |
| [`run-benchmark.ps1`](#run-benchmarkps1) | Run AI benchmarks with a tile preset on a copy of the sources |
| [`run-panel.ps1`](#run-panelps1) | Compare an AI with a reference AI against the same panel of opponents |
| [`audit-dependencies.ps1`](#audit-dependenciesps1) | Audit dependencies, plugins and their signatures |
| [`package-windows.ps1`](#package-windowsps1) | Build the portable Windows zip |
| [`check-docs.ps1`](#check-docsps1) | Check the links in `docs` |
| [`TileImport.java`](#tileimportjava) | Convert tile images of the jcz classic set into game tiles |
| [`TileJpeg.java`](#tilejpegjava) | Convert the PNG tile scans to JPEG |

Both ways to run the game are described in [Run the game](../how-to/run-the-game.md); releases in [Make a release](../how-to/make-a-release.md).

## Configuration

| Name | Where | Meaning |
|---|---|---|
| `JAVA_HOME` or `CARCASSONNE_JDK` | environment | The JDK 25 folder. `CARCASSONNE_JDK` wins if both are set |
| `tools/maven.version` | file | The Maven version `mvnh.cmd` uses and `install-maven.ps1` installs |
| `tools/maven-settings.xml` | file | Maven settings used by `mvnh.cmd` (Central over HTTPS only, strict checksums) |

## mvnh.cmd

```powershell
tools\mvnh.cmd test
tools\mvnh.cmd -Dtest=AiBenchmark test
```

Runs the Maven version in `tools\maven.version` on the JDK from `CARCASSONNE_JDK` or `JAVA_HOME`, always on this repository, whatever the current folder is. Maven arguments are passed through and its exit code is returned. It uses `tools\maven-settings.xml`, the isolated repository `tools\m2-repo`, `--strict-checksums`, batch mode and `-Djava.awt.headless=true`. Fails with a message if no JDK is set or Maven is not installed. Details: [Use and audit the hardened Maven setup](../how-to/harden-maven.md).

## install-maven.ps1

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File tools\install-maven.ps1
powershell -NoProfile -ExecutionPolicy Bypass -File tools\install-maven.ps1 -Version 3.10.3
```

Downloads the Maven binary zip, its `.sha512` and `.asc` and the Apache Maven `KEYS` file from `downloads.apache.org`, compares the checksum, imports the keys into a temporary GnuPG keyring (never your own) and verifies the signature. Only then it unpacks the zip to `tools\apache-maven-<version>` and writes the version to `tools\maven.version`. Needs `gpg` on the `PATH` (Gpg4win) and network access. It prints both checksums and the `gpg` status lines, and stops with an error if the checksum or the signature does not match. The zip is deleted after unpacking.

## run-mvn.ps1

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File tools\run-mvn.ps1 -Name full-test -MavenArgs 'clean package'
```

Runs `mvnh.cmd` as a separate process, waits for it, writes `tools\logs\<Name>.out.txt` and `.err.txt` and prints the exit code and the log path. Use it for long builds, because the editor terminal can drop or mangle long output; read the log file afterwards.

## run-jar.cmd

```powershell
tools\run-jar.cmd
```

Builds `target\carcassonne-<version>.jar` with `mvnh.cmd -q -DskipTests package`, so the jar always has the current source, then starts it with `java -jar` on the JDK from `CARCASSONNE_JDK` or `JAVA_HOME`. The command stays open until the game window is closed. This is the development way of running the game.

## run-baseline.ps1

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File tools\run-baseline.ps1
```

Runs the benchmark `AiBenchmark` for the tables in the `$runs` list at the top of the script (seven tables, 1350 games in total), one after the other, 4 games in parallel. Reports and CSV files go to `target\benchmark\baseline\<name>`; Maven logs to `tools\logs\baseline-<name>.out.txt`; `tools\logs\baseline.progress.txt` gets one line with the exit code per finished run and `tools\logs\baseline.done` appears at the end. Start it with `Start-Process ... -WindowStyle Hidden` to keep working meanwhile. See [Run an AI benchmark](../how-to/run-an-ai-benchmark.md).

## run-benchmark.ps1

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File tools\run-benchmark.ps1 -Preset official_abbey_mayor -Games 150 -Tables 'hard-abbey-0,hard;hard-abbey-8,hard'
```

Runs `AiBenchmark` for tables of contestants in a game with a tile distribution preset (`-Preset`, the name of a `TileDistributionPreset` such as `official_all`; default `official_all`), `-Games` games per table (default 100) and `-Threads` games in parallel (default 4). `-Tables` lists the tables separated by `;`, each table is a comma separated list of contestants from `Contestants.java`; the default is `hard,moderate;hard,greedy`. The script copies `src`, `pom.xml`, `formatter.xml` and `META-INF` to `tools\logs\benchmark-copy-<preset>` and runs Maven there, so the sources can be edited while it runs. Reports and CSV files are copied to `target\benchmark\<preset>\<table>`; Maven logs go to `tools\logs\benchmark-<preset>-<table>.out.txt`; `<table>` is the table with every `,` replaced by `-vs-`, for example `hard-abbey-0-vs-hard`; `tools\logs\benchmark-<preset>.progress.txt` gets one line with the exit code per finished table and `tools\logs\benchmark-<preset>.done` appears at the end. Start it with `Start-Process ... -WindowStyle Hidden` to keep working meanwhile.

## run-panel.ps1

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File tools\run-panel.ps1 -Candidate hard-field-0 -Games 200 -Seeds 1,2
```

Plays the contestant `-Candidate` and the contestant `-Reference` (default `hard`) against each opponent of `-Opponents` (default `moderate,easy,greedy`), and the candidate against the reference, so a change cannot look good only because it beats its own predecessor. `-Games` games per table (default 200), once per seed of `-Seeds` (comma separated, default `1`) and `-Threads` games in parallel (default 4). `-SourceRoot` names a folder with `src` and `pom.xml` to take the sources from instead of the repository, for example a snapshot of the sources. It prints and writes to `tools\logs\panel-<Candidate>.txt` a table with the margin and the win rate of the reference and of the candidate per opponent, averaged over the seeds, and a line for the direct comparison. Like `run-benchmark.ps1` it runs Maven on a copy of the sources (`tools\logs\panel-copy`); reports go to `target\benchmark\panel\<table>-s<seed>`, logs to `tools\logs\panel-<table>-s<seed>.out.txt`, and `tools\logs\panel-<Candidate>.done` appears at the end. See [About measuring AI strength](../explanation/measuring-ai-strength.md#pitfalls).

## audit-dependencies.ps1

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File tools\audit-dependencies.ps1
```

Seven read-only Maven steps with pinned plugin versions (set at the top of the script): dependency tree, list and analysis, newer dependency and plugin versions, PGP signatures of the dependencies and of the plugins. Output in `tools\logs\audit`: `<step>.log.txt` and `<step>.err.txt` per step, `dependency-tree.txt`, `dependency-list.txt`, `progress.txt` (one line with the exit code per step) and `done.txt`. Needs network access (Maven Central and the PGP key servers).

## package-windows.ps1

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File tools\package-windows.ps1
powershell -NoProfile -ExecutionPolicy Bypass -File tools\package-windows.ps1 -Jdk "<path to JDK 25>"
```

Builds `dist\Carcassonne-v<version>-windows-x64-portable.zip` and `dist\<zip>.sha256`. Needs a JDK 25 with `jdeps`, `jlink` and `jpackage`. Steps: delete older `dist\work*` folders, build the jar (`-DskipTests package`), copy it with the splash images to `dist\work-<time>`, find the Java modules with `jdeps`, build a minimal runtime with `jlink`, create the app image with `jpackage` and zip it. The script **never starts the packaged executable**. Details and limits: [Package the game](../how-to/package-the-game.md).

## check-docs.ps1

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File tools\check-docs.ps1
```

Checks that every relative link in `docs\**\*.md` points to an existing file and, if it has a `#anchor`, to an existing heading. Prints each problem and `problems: <n>`; exits with 1 if there is any. Run it after editing the docs.

## TileImport.java

```powershell
java tools\TileImport.java sheet <expansion folder> <sheet.png>
java tools\TileImport.java import <expansion folder> src\main\resources\tiles RoadInn=...
java tools\TileImport.java fit <jcz classic folder> <tiles folder> <report file>
java -cp target\classes tools\TileImport.java art <jcz plugin tiles folder> src\main\resources\tiles <output folder> <jcz definition xml> [<jcz folder>...]
```

A single-file Java program without dependencies except the compiled classes of the game (`-cp target\classes`, the compiler needs them for every mode), for developers who add tiles. The input is the tile folder of one expansion in the jcz classic set (300 px JPEG files named by the tile id, for example `IC\RFr.i.jpg`).

- `sheet` writes a contact sheet with the id under every picture.
- `import` takes entries of the form `<jcz id>=<TileType name>:<number of images>`. It scales each picture to 500 px, paints out the green meeple icon some pictures contain (found by its olive fill and light outline, covered with a grass patch of the same picture) and the dark bar at an edge of the pictures of The Gold Mines and of The Tower (found by its colour and its shape of about 30 x 85 px), changes the colours towards those of the existing tiles and writes `<TileType name><rotation>.jpg` (JPEG, quality 0.92) for the quarter turns 0 to the given number minus one.
- `fit` compares the plain base tiles of the jcz set (folder `BA`) with the tiles of the game and writes the best rotation of each picture and the colour gain and offset per channel to the report file. `import` uses these values as the constants `GAIN` and `OFFSET` in the source.
- `art` writes a tile art set for the menu View > Tile Art from the tile folder of a jcz plugin (`plugins\classic\tiles` or `plugins\newart\tiles`): one 300 px JPEG per tile type in the colours of the plugin, named `<TileType name>.jpg`, with `+` after the name for the picture with a printed pennant (`CastleEdge+.jpg`). The mapping of the jcz ids to the tile types is in the table `ART` of the source. It turns the base pictures like the game tile from the sides in the jcz definition file `tile-definitions\basic.xml`, leaves the pictures of the expansions as they are and paints out the meeple icon. It needs the compiled classes on the class path for the terrain of the tile types. The pictures go to `src\main\resources\tiles-classic` and `tiles-newart`. The new art draws the wedge tile of Inns and Cathedrals differently from the game tile, so its picture is skipped. Folder names after the definition file (for example `GO` with `tile-definitions\goldmines.xml`) limit the output to the pictures of these jcz folders; the new art set of jcz has no pictures of The Gold Mines or of The Tower, so only `tiles-classic` has them (`TO` with `tile-definitions\tower.xml`).

The tile types, their terrain and the art of the base set are not changed by the program.

## TileJpeg.java

```powershell
java tools\TileJpeg.java src\main\resources\tiles 0.92
java tools\TileJpeg.java src\main\resources\tiles 0.92 convert
```

Reports, or with `convert` performs, the conversion of the 500 px PNG scans in a folder to JPEG of the given quality (0 to 1). Without `convert` nothing is written; it prints the total sizes and the mean colour error of a sample. With `convert` each `<name>.png` is replaced by `<name>.jpg`. The scans in `src\main\resources\tiles` are JPEG files since version 1.10 (`GameSettings.TILE_FILE_TYPE`): at quality 0.92 they take 32 MB instead of 211 MB, so the jar and the release are about six times smaller. The rounded corners of the scans, which were transparent, are black.
