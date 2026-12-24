# Runs AI benchmarks in one go with a tile distribution preset, for checking the AI after a rule or an expansion changed.
# The benchmark runs on a copy of the sources, so the sources can be edited while it runs.
# -Tables lists the tables separated by ';', every table is a comma separated list of contestants.
# Reports go to target\benchmark\<preset>\<table>, logs and the marker tools\logs\benchmark-<preset>.done to tools\logs.
param(
    [string]$Preset = 'official_all',
    [int]$Games = 100,
    [string]$Tables = 'hard,moderate;hard,greedy',
    [int]$Threads = 4
)
$tools = Split-Path -Parent $MyInvocation.MyCommand.Path
$root = Split-Path -Parent $tools
$logs = Join-Path $tools 'logs'
New-Item -ItemType Directory -Force $logs | Out-Null
$marker = Join-Path $logs "benchmark-$Preset.done"
Remove-Item $marker -ErrorAction SilentlyContinue

$copy = Join-Path $logs "benchmark-copy-$Preset"
New-Item -ItemType Directory -Force $copy | Out-Null
robocopy (Join-Path $root 'src') (Join-Path $copy 'src') /MIR /NFL /NDL /NJH /NJS /NP | Out-Null
foreach ($file in 'pom.xml', 'formatter.xml') {
    if (Test-Path (Join-Path $root $file)) { Copy-Item (Join-Path $root $file) $copy -Force }
}
if (Test-Path (Join-Path $root 'META-INF')) { robocopy (Join-Path $root 'META-INF') (Join-Path $copy 'META-INF') /MIR /NFL /NDL /NJH /NJS /NP | Out-Null }

foreach ($table in $Tables.Split(';')) {
    $name = $table.Replace(',', '-vs-')
    $mavenArgs = "-f `"$copy\pom.xml`" test -Dtest=AiBenchmark -Dbenchmark.table=$table -Dbenchmark.games=$Games -Dbenchmark.threads=$Threads " +
        "-Dbenchmark.preset=$Preset -Dbenchmark.out=target/benchmark/$Preset/$name"
    $process = Start-Process -FilePath (Join-Path $tools 'mvnh.cmd') -ArgumentList $mavenArgs `
        -RedirectStandardOutput (Join-Path $logs "benchmark-$Preset-$name.out.txt") `
        -RedirectStandardError (Join-Path $logs "benchmark-$Preset-$name.err.txt") -Wait -PassThru -WindowStyle Hidden
    $report = Join-Path $copy "target\benchmark\$Preset\$name"
    if (Test-Path $report) {
        $target = Join-Path $root "target\benchmark\$Preset\$name"
        New-Item -ItemType Directory -Force $target | Out-Null
        Copy-Item (Join-Path $report '*') $target -Recurse -Force
    }
    Add-Content (Join-Path $logs "benchmark-$Preset.progress.txt") "$name exit=$($process.ExitCode) at $(Get-Date -Format s)"
}
Set-Content $marker (Get-Date -Format s)
