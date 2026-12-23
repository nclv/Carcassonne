param(
    [Parameter(Mandatory = $true)][string]$Name,
    [Parameter(Mandatory = $true)][string]$MavenArgs
)

# Runs the hardened Maven launcher as a separate process, writes stdout/stderr to tools\logs\<Name>.out.txt/.err.txt
# and prints the exit code, so long builds do not depend on the interactive terminal.
$tools = Split-Path -Parent $MyInvocation.MyCommand.Path
$logs = Join-Path $tools 'logs'
New-Item -ItemType Directory -Force $logs | Out-Null
$out = Join-Path $logs "$Name.out.txt"
$err = Join-Path $logs "$Name.err.txt"
$process = Start-Process -FilePath (Join-Path $tools 'mvnh.cmd') -ArgumentList $MavenArgs -RedirectStandardOutput $out -RedirectStandardError $err -Wait -PassThru -WindowStyle Hidden
"exit code: $($process.ExitCode)"
"log: $out"
