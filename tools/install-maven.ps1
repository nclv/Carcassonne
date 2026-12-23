param([string]$Version = '')

# Downloads Apache Maven from the Apache primary host and installs it next to this script
# only if both the SHA-512 checksum and the GPG signature (Apache Maven KEYS) verify.
# Without -Version it installs the version in tools\maven.version; with -Version it also records it there.
$ErrorActionPreference = 'Stop'
$tools = Split-Path -Parent $MyInvocation.MyCommand.Path
if (-not $Version) { $Version = (Get-Content (Join-Path $tools 'maven.version') -TotalCount 1).Trim() }
$base = "https://downloads.apache.org/maven/maven-3/$Version/binaries"
$zipName = "apache-maven-$Version-bin.zip"
$zip = Join-Path $tools $zipName
$work = Join-Path $tools '.verify-tmp'

New-Item -ItemType Directory -Force $work | Out-Null
Invoke-WebRequest "$base/$zipName" -OutFile $zip -UseBasicParsing
Invoke-WebRequest "$base/$zipName.sha512" -OutFile "$work\zip.sha512" -UseBasicParsing
Invoke-WebRequest "$base/$zipName.asc" -OutFile "$work\zip.asc" -UseBasicParsing
Invoke-WebRequest 'https://downloads.apache.org/maven/KEYS' -OutFile "$work\KEYS" -UseBasicParsing

$expected = ((Get-Content "$work\zip.sha512" -Raw).Trim() -split '\s+')[0].ToLower()
$actual = (Get-FileHash $zip -Algorithm SHA512).Hash.ToLower()
"sha512 expected: $expected"
"sha512 actual  : $actual"
if ($expected -ne $actual) { throw 'SHA-512 mismatch, aborting' }

# Isolated keyring so the user's own GnuPG keys are never touched.
$gpg = (Get-Command gpg -ErrorAction Stop).Source
$env:GNUPGHOME = Join-Path $work 'gnupg'
New-Item -ItemType Directory -Force $env:GNUPGHOME | Out-Null
$ErrorActionPreference = 'Continue' # gpg writes notices to stderr, PowerShell 5.1 treats them as errors
& $gpg --batch --quiet --import "$work\KEYS" 2>&1 | Out-Null
$status = & $gpg --batch --status-fd 1 --verify "$work\zip.asc" $zip 2>&1 | Out-String
$ErrorActionPreference = 'Stop'
$status
if ($status -notmatch 'GOODSIG' -or $status -notmatch 'VALIDSIG') { throw 'GPG signature not valid, aborting' }

Expand-Archive $zip $tools -Force
Remove-Item $zip
$ErrorActionPreference = 'Continue'
& (Join-Path (Split-Path $gpg) 'gpgconf.exe') --kill gpg-agent 2>&1 | Out-Null
$ErrorActionPreference = 'Stop'
Remove-Item $work -Recurse -Force
[IO.File]::WriteAllText((Join-Path $tools 'maven.version'), "$Version`n")
"installed: $tools\apache-maven-$Version"
