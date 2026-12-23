# Troubleshooting

- [Every file shows as modified after spotless:apply](#every-file-shows-as-modified-after-spotlessapply)
- [A command fails with a network error in the editor terminal](#a-command-fails-with-a-network-error-in-the-editor-terminal)
- [PowerShell reports an error although the tool worked](#powershell-reports-an-error-although-the-tool-worked)
- [The Maven install script stops with "process cannot access the file"](#the-maven-install-script-stops-with-process-cannot-access-the-file)
- [The benchmark is not run by mvn test](#the-benchmark-is-not-run-by-mvn-test)
- [Games fail with StackOverflowError](#games-fail-with-stackoverflowerror)
- [Packaging fails with "process cannot access the file"](#packaging-fails-with-process-cannot-access-the-file)

## Every file shows as modified after spotless:apply

**Symptom.** `git status` lists over 100 files and `git diff --stat` shows the same number of insertions and deletions.

**Cause.** The upstream files are stored with LF. On Windows without a `.gitattributes`, Spotless writes the platform line ending (CRLF).

**Fix.**

1. The repository commits a `.gitattributes` that pins LF. If your clone does not have it yet, pull it, or pin LF locally: `[IO.File]::WriteAllText(".git\info\attributes", "* text=auto eol=lf`n")`.
2. Restore the working tree: `git checkout -- .` (this also discards your uncommitted edits to tracked files, so commit or stash them first).
3. Re-run `spotless:apply`. `git status` should now list only your files.

New files you created before pinning can still have CRLF: convert them with `$t.Replace("`r`n","`n")` and write them as UTF-8 without BOM.

## A command fails with a network error in the editor terminal

**Symptom.** `getaddrinfo() thread failed to start`, or downloads fail inside the editor's sandboxed terminal.

**Cause.** The sandbox blocks network access and writes outside the repository.

**Fix.** Run Git clones and Maven downloads in an unsandboxed terminal. The Maven launcher writes only to `tools\m2-repo` and the project's `target` folder.

## PowerShell reports an error although the tool worked

**Symptom.** `NativeCommandError` or a red stack trace after `git` or `gpg` printed a normal message.

**Cause.** Windows PowerShell 5.1 turns text written to stderr by native programs into errors (git prints "Switched to a new branch" on stderr).

**Fix.** Ignore it when the output is informational, or use `$ErrorActionPreference = 'Continue'` around the call as `tools\install-maven.ps1` does.

## The Maven install script stops with "process cannot access the file"

**Cause.** A previous run was still open (a gpg agent or the earlier download held a file in `tools\.verify-tmp`).

**Fix.** Delete `tools\.verify-tmp` and the half-downloaded `apache-maven-*-bin.zip`, then run the script again. Run it through `Start-Process ... -Wait` with output redirected to a file to see its full output.

## The benchmark is not run by mvn test

**By design.** `AiBenchmark` does not match the default Surefire name patterns (`*Test`, `Test*`, `*Tests`, `*TestCase`). Select it with `-Dtest=AiBenchmark`.

## Games fail with StackOverflowError

**Cause.** With only computer players a game recurses through state transitions. The benchmark runs games on threads with 64 MB stacks; a different runner that uses default threads may overflow on very large grids or stack multipliers.

**Fix.** Run the game on a thread with a large stack (see `BenchmarkRunner`) or reduce the grid size.

## Packaging fails with "process cannot access the file"

**Cause.** After `jlink` and `jpackage` write hundreds of new files, a virus scanner can hold some of them for a while, which breaks `Compress-Archive` and deleting the previous work folder.

**Fix.** `tools\package-windows.ps1` already works around it: every run uses a new `dist\work-<time>` folder, old ones are removed when possible, and the zip is written with shared file access. If a `dist\work-*` folder stays behind, delete it later.
