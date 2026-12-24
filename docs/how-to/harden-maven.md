# Use and audit the hardened Maven setup

`tools\mvnh.cmd` is the only way Maven is run on a developer machine for this repository; the GitHub workflows run `mvn` on GitHub's runners. It applies the usual JVM supply-chain precautions where a developer machine can.

## What it enforces

| Control | How |
|---|---|
| Verified Maven | `tools\install-maven.ps1` installs Maven only if the SHA-512 checksum and the GPG signature (Apache `KEYS`, temporary keyring) both verify |
| Fixed tool versions | The Maven version is in `tools\maven.version`, the JDK is `CARCASSONNE_JDK` or `JAVA_HOME`, nothing is taken from `PATH` |
| Isolated local repository | `tools\m2-repo`, so your own `~/.m2` is never read or written |
| One repository, HTTPS only | `tools\maven-settings.xml` mirrors every repository to Maven Central, so a `pom.xml` cannot add another one |
| Strict checksums | `--strict-checksums` and `checksumPolicy=fail`: a bad checksum fails the build |
| No snapshots, no release updates | Snapshots are off, release `updatePolicy` is `never` |

## Use it

```powershell
tools\mvnh.cmd test
```

For long builds `tools\run-mvn.ps1 -Name <log> -MavenArgs '<arguments>'` runs the launcher as a separate process and writes `tools\logs\<log>.out.txt`.

Upgrade Maven with `tools\install-maven.ps1 -Version <version>`; it also writes the new version to `tools\maven.version`, which `tools\mvnh.cmd` reads. The signing key is fetched from the same Apache host as the download, so compare its fingerprint with the release announcement when you upgrade. All scripts: [Scripts](../reference/scripts.md).

## Audit the dependencies

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File tools\audit-dependencies.ps1
```

Seven read-only steps with pinned plugin versions, written to `tools\logs\audit`: dependency tree and list, unused dependencies, newer dependency and plugin versions, and PGP signature checks of the test classpath and of the build plugins. Update the pinned plugin versions at the top of the script before you run it again.

What the audit covers:

- The game has no runtime dependencies. Its only dependency is JUnit Jupiter 6.1.3 with its libraries (test scope), declared in `pom.xml`.
- The PGP check covers the test classpath and the build plugins with their dependencies. A published artifact without a signature is reported by the check; `javax.inject:javax.inject:1`, which a build plugin pulls in, is one of them.
- No keys map is configured, so any valid signature is accepted: this detects tampering, not who signed.

## Running code from other people

Maven plugins and tests run with your user's privileges. Before building someone else's branch, read the diff of `pom.xml` and `.github`, or build it in a container or virtual machine.
