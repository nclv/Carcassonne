# Builds a portable Windows copy of the game: a folder with Carcassonne.exe and its own Java runtime,
# zipped to dist\Carcassonne-v<version>-windows-x64-portable.zip. Nobody needs to install Java to run it.
# Same steps as the release workflow of the repository (jdeps, jlink, jpackage), but as an
# "app-image" because the .msi installer would need the WiX Toolset.
# The result is never started by this script: packaged executables are not launched during development.
param(
    [string]$Jdk = $(if ($env:CARCASSONNE_JDK) { $env:CARCASSONNE_JDK } else { $env:JAVA_HOME })
)

$ErrorActionPreference = 'Stop'
if (-not $Jdk) { throw 'Set JAVA_HOME or CARCASSONNE_JDK to a JDK 25 folder, or pass -Jdk.' }
$tools = Split-Path -Parent $MyInvocation.MyCommand.Path
$repo = Split-Path -Parent $tools
$dist = Join-Path $repo 'dist'
$work = Join-Path $dist ('work-' + (Get-Date -Format 'yyyyMMddHHmmss'))

$pomText = Get-Content (Join-Path $repo 'pom.xml') -Raw
$version = [regex]::Match($pomText, '<artifactId>carcassonne</artifactId>\s*<version>([^<]+)</version>').Groups[1].Value
if (-not $version) { throw 'Could not read the version from pom.xml' }

$jarSource = Join-Path $repo "target\carcassonne-$version.jar"
if (-not (Test-Path $jarSource)) {
    Write-Host "Building the jar first (tests skipped, run the tests separately)"
    $process = Start-Process -FilePath (Join-Path $tools 'mvnh.cmd') -ArgumentList '-DskipTests package' -Wait -PassThru -NoNewWindow
    if ($process.ExitCode -ne 0) { throw 'Maven build failed' }
}

# Old work folders can still be locked by a virus scanner: remove what can be removed, ignore the rest.
Get-ChildItem $dist -Directory -Filter 'work*' -ErrorAction SilentlyContinue | Remove-Item -Recurse -Force -ErrorAction SilentlyContinue
New-Item -ItemType Directory -Force (Join-Path $work 'input') | Out-Null
$jarName = "Carcassonne-v$version.jar"
Copy-Item $jarSource (Join-Path $work "input\$jarName")
# The launcher starts the main class, not the jar, so the splash image of the manifest is not used.
Copy-Item (Join-Path $repo 'src\main\resources\splash.png') (Join-Path $work 'input')
Copy-Item (Join-Path $repo 'src\main\resources\splash@200pct.png') (Join-Path $work 'input')

$modules = (& "$Jdk\bin\jdeps.exe" --print-module-deps --ignore-missing-deps (Join-Path $work "input\$jarName")).Trim()
Write-Host "Java modules needed: $modules"
& "$Jdk\bin\jlink.exe" --add-modules $modules --strip-debug --no-header-files --no-man-pages --output (Join-Path $work 'runtime')
if ($LASTEXITCODE -ne 0) { throw 'jlink failed' }

& "$Jdk\bin\jpackage.exe" --type app-image --name Carcassonne --app-version $version `
    --input (Join-Path $work 'input') --main-jar $jarName --main-class carcassonne.Carcassonne `
    --runtime-image (Join-Path $work 'runtime') --icon (Join-Path $repo 'src\packaging\Carcassonne.ico') `
    --java-options '-splash:$APPDIR/splash.png' --java-options '-XX:MaxRAMPercentage=50' `
    --vendor tsaglam --copyright 'Licensed under the Eclipse Public License 2.0.' `
    --description 'A digital version of the board game Carcassonne.' --dest (Join-Path $work 'out')
if ($LASTEXITCODE -ne 0) { throw 'jpackage failed' }

$zip = Join-Path $dist "Carcassonne-v$version-windows-x64-portable.zip"
# Compress-Archive fails while a virus scanner still holds freshly written files, so files are opened with shared access.
Add-Type -AssemblyName System.IO.Compression, System.IO.Compression.FileSystem
function New-ZipFromFolder([string]$Folder, [string]$Destination) {
    if (Test-Path $Destination) { Remove-Item $Destination }
    $parent = Split-Path -Parent $Folder
    $archive = [IO.Compression.ZipFile]::Open($Destination, 'Create')
    try {
        foreach ($file in Get-ChildItem $Folder -Recurse -File) {
            $entryName = $file.FullName.Substring($parent.Length + 1).Replace('\', '/')
            $entry = $archive.CreateEntry($entryName, 'Optimal')
            $target = $entry.Open()
            try {
                for ($attempt = 1; ; $attempt++) {
                    try { $source = [IO.File]::Open($file.FullName, 'Open', 'Read', 'ReadWrite,Delete'); break }
                    catch { if ($attempt -ge 10) { throw }; Start-Sleep -Seconds 2 }
                }
                try { $source.CopyTo($target) } finally { $source.Dispose() }
            } finally { $target.Dispose() }
        }
    } finally { $archive.Dispose() }
}
New-ZipFromFolder (Join-Path $work 'out\Carcassonne') $zip
$hash = (Get-FileHash $zip -Algorithm SHA256).Hash.ToLower()
Set-Content "$zip.sha256" "$hash  $(Split-Path -Leaf $zip)"
Write-Host ("Created {0} ({1} MB), SHA-256 {2}" -f $zip, [math]::Round((Get-Item $zip).Length / 1MB, 1), $hash)
