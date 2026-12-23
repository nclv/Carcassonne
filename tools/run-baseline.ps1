# Runs the baseline AI benchmarks one after the other with the hardened Maven launcher.
# Each run writes report.md and results.csv to target\benchmark\baseline\<name>.
# A marker file tools\logs\baseline.done is written at the end.
$tools = Split-Path -Parent $MyInvocation.MyCommand.Path
$logs = Join-Path $tools 'logs'
New-Item -ItemType Directory -Force $logs | Out-Null
Remove-Item (Join-Path $logs 'baseline.done') -ErrorAction SilentlyContinue

$runs = @(
    @{ Name = 'hard-vs-moderate'; Table = 'hard,moderate'; Games = 300 },
    @{ Name = 'moderate-vs-easy'; Table = 'moderate,easy'; Games = 200 },
    @{ Name = 'hard-vs-easy'; Table = 'hard,easy'; Games = 200 },
    @{ Name = 'hard-vs-greedy'; Table = 'hard,greedy'; Games = 200 },
    @{ Name = 'moderate-vs-greedy'; Table = 'moderate,greedy'; Games = 200 },
    @{ Name = 'greedy-vs-random'; Table = 'greedy,random'; Games = 100 },
    @{ Name = 'three-player-rule-based'; Table = 'hard,moderate,easy'; Games = 150 }
)

foreach ($run in $runs) {
    $out = "target/benchmark/baseline/$($run.Name)"
    $mavenArgs = "test -Dtest=AiBenchmark -Dbenchmark.table=$($run.Table) -Dbenchmark.games=$($run.Games) -Dbenchmark.threads=4 -Dbenchmark.out=$out"
    $process = Start-Process -FilePath (Join-Path $tools 'mvnh.cmd') -ArgumentList $mavenArgs `
        -RedirectStandardOutput (Join-Path $logs "baseline-$($run.Name).out.txt") `
        -RedirectStandardError (Join-Path $logs "baseline-$($run.Name).err.txt") -Wait -PassThru -WindowStyle Hidden
    Add-Content (Join-Path $logs 'baseline.progress.txt') "$($run.Name) exit=$($process.ExitCode) at $(Get-Date -Format s)"
}
Set-Content (Join-Path $logs 'baseline.done') (Get-Date -Format s)
