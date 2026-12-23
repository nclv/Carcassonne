# Make a release

Two things are called a release here: the **official release** that the upstream workflow builds on GitHub, and the **portable Windows zip** that `tools\package-windows.ps1` builds locally.

- [Official release (GitHub)](#official-release-github)
- [Portable Windows zip (local)](#portable-windows-zip-local)
- [What is signed](#what-is-signed)

## Official release (GitHub)

[`.github/workflows/release.yml`](../../.github/workflows/release.yml) runs when a GitHub release is published, or when started by hand with `workflow_dispatch`.

1. Set the version in `pom.xml`, merge to `main`.
2. Check locally: `tools\mvnh.cmd spotless:check test` (see [Scripts](../reference/scripts.md)).
3. Create the tag `v<version>` and publish a GitHub release for it.
4. The `jar` job builds the jar with `mvn -B clean package` (this runs the tests) on JDK 25 and **fails if the release tag is not `v<pom version>`**.
5. Four `installers` jobs build `.msi` (Windows), `.dmg` (macOS), and `.deb` for amd64 and arm64 (Linux) from that jar with `jdeps`, `jlink` and `jpackage`.
6. The `publish` job downloads the jar and the installers, attests their build provenance and attaches them to the release.

A manual start builds the files and uploads them as workflow artifacts only; `publish` does not run.

### How the workflow limits what a compromised step can do

These properties are in the workflow of the branch `feature/ai-benchmark-harness`. The workflow has **not run yet**; this page is updated after the first release that ran it.

- No default permissions. The `jar` and `installers` jobs, which run Maven and third-party code, only have `contents: read`, no OIDC token and no build cache (a poisoned Actions cache can replace files in a release build).
- Only `publish` has `contents: write`, `id-token: write` and `attestations: write`. It builds nothing and runs only GitHub's own actions (`download-artifact`, `attest`) and the `gh` CLI.
- Every action is pinned to a full commit SHA with the version in a comment; Dependabot updates both. The checkout does not keep the token (`persist-credentials: false`).
- The Linux x64 build jobs run [Harden-Runner](https://github.com/step-security/harden-runner) with `egress-policy: audit`: it records outbound connections per step and shows them in the job summary, but blocks nothing. Switching to `block` needs an allow list taken from real runs.

An attestation proves which workflow run produced a file, not that the build was free of malicious code. Verify a downloaded file with the GitHub CLI:

```powershell
gh attestation verify Carcassonne-v<version>.jar -R tsaglam/Carcassonne
```
## Portable Windows zip (local)

For handing the game to someone without Java, or for trying a release candidate.

```powershell
tools\mvnh.cmd spotless:check test
powershell -NoProfile -ExecutionPolicy Bypass -File tools\package-windows.ps1
```

This writes `dist\Carcassonne-v<version>-windows-x64-portable.zip` and `<zip>.sha256` ([details](package-the-game.md)). The checksum file has the form `<hash>  <file name>`.

Verify a received zip (replace the names):

```powershell
(Get-FileHash .\Carcassonne-v<version>-windows-x64-portable.zip -Algorithm SHA256).Hash.ToLower()
Get-Content .\Carcassonne-v<version>-windows-x64-portable.zip.sha256
```

The two hashes must be equal.

The packaged executable is not started while preparing a release. Check the code with the jar: `tools\run-jar.cmd` ([Run the game](run-the-game.md#option-3-from-the-source-code-with-the-jar)).

## What is signed

| File | Signature |
|---|---|
| `Carcassonne-v<version>.jar`, `.msi`, `.deb` of the upstream workflow | no certificate signature; a build provenance attestation is added by this branch's `publish` job (not run yet) |
| `.dmg` of the upstream workflow | ad-hoc code signature of the app (needed so that Apple Silicon starts it), no developer certificate, not notarized |
| Local portable zip | none; only the SHA-256 checksum |

A checksum detects a damaged download. It does not prove who made the file unless the checksum itself comes from a trusted place other than the download. Because there is no Authenticode signature, Windows SmartScreen warns on the first start ([Run the game](run-the-game.md#option-1-the-portable-windows-folder)).
