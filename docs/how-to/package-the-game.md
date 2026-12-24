# Package the game as a portable Windows folder

Builds `dist\Carcassonne-v<version>-windows-x64-portable.zip`: a folder with `Carcassonne.exe` and its own Java runtime that a player can unzip and start ([Run the game](run-the-game.md)).

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File tools\package-windows.ps1
```

It needs JDK 25 (with `jlink` and `jpackage`) and the hardened Maven launcher. The JDK is the `-Jdk` parameter, default `CARCASSONNE_JDK` or `JAVA_HOME`. The run takes a few minutes and ends with the zip path, its size (about 101 MB) and its SHA-256, which is also written to `<zip>.sha256`. The script never starts the packaged executable.

## What the script does

1. Reads the version from `pom.xml` and builds `target\carcassonne-<version>.jar` with `-DskipTests package`, so the package has the current source. Run the tests separately.
2. Copies the jar and the two splash images into a fresh `dist\work-<time>` folder. The splash images are copied because the launcher starts the main class and ignores the manifest's splash entry.
3. `jdeps` finds the Java modules the jar needs (`java.base`, `java.desktop`) and `jlink` builds a minimal runtime from them.
4. `jpackage --type app-image` creates the folder with `Carcassonne.exe`, the icon, the runtime and the options `-splash:$APPDIR/splash.png` and `-XX:MaxRAMPercentage=50`.
5. The folder is zipped and the checksum written.

These are the steps of the repository's release workflow, except that the workflow builds a `.msi` (that needs the WiX Toolset) and this script stops at the app image.

## How upstream packages the game

- `mvn package` produces `target/carcassonne-<version>.jar`; its manifest names the main class `carcassonne.Carcassonne`, so `java -jar` works on JDK 25.
- `.github/workflows/release.yml` runs when a GitHub release is published: it builds the jar, attaches it as `Carcassonne-v<version>.jar`, then builds installers with the same `jdeps`, `jlink` and `jpackage` steps: `.msi` (Windows, per-user, Start menu and desktop shortcut), `.dmg` (macOS, Apple Silicon, ad-hoc signed) and `.deb` (Linux amd64 and arm64). None of them is signed with a certificate.

## Limits

- Windows x64 only. macOS and Linux packages are built by the upstream workflow on the matching operating systems.
- The zip is not signed, so Windows SmartScreen warns on the first start.
- The packaged executable is not launched during development or in tests (an unknown executable can trigger endpoint detection software). Test the code with the jar: [Run the game](run-the-game.md#option-3-from-the-source-code-with-the-jar).
