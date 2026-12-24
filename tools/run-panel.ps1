# Compares one AI with a reference AI against the same panel of opponents, so that a change cannot look good only because
# it beats its own predecessor. Every opponent plays the candidate and the reference with the same seeds and games.
# The benchmark runs on a copy of the sources, so the sources can be edited while it runs.
# Reports go to target\benchmark\panel\<run>, the summary to tools\logs\panel-<Candidate>.txt and the console.
param(
    [Parameter(Mandatory = $true)][string]$Candidate,
    [string]$Reference = 'hard',
    [string]$Opponents = 'moderate,easy,greedy',
    [int]$Games = 200,
    [string]$Seeds = '1',
    [int]$Threads = 4,
    [string]$SourceRoot = ''
)
$tools = Split-Path -Parent $MyInvocation.MyCommand.Path
$root = Split-Path -Parent $tools
if ($SourceRoot) { $root = $SourceRoot } # a folder with src and pom.xml, for example a snapshot of the sources
$logs = Join-Path $tools 'logs'
New-Item -ItemType Directory -Force $logs | Out-Null
$marker = Join-Path $logs "panel-$Candidate.done"
Remove-Item $marker -ErrorAction SilentlyContinue
Remove-Item (Join-Path $logs "panel-$Candidate.progress.txt") -ErrorAction SilentlyContinue

$copy = Join-Path $logs 'panel-copy'
New-Item -ItemType Directory -Force $copy | Out-Null
robocopy (Join-Path $root 'src') (Join-Path $copy 'src') /MIR /NFL /NDL /NJH /NJS /NP | Out-Null
foreach ($file in 'pom.xml', 'formatter.xml') {
    if (Test-Path (Join-Path $root $file)) { Copy-Item (Join-Path $root $file) $copy -Force }
}
if (Test-Path (Join-Path $root 'META-INF')) { robocopy (Join-Path $root 'META-INF') (Join-Path $copy 'META-INF') /MIR /NFL /NDL /NJH /NJS /NP | Out-Null }

# Plays a table and returns the margin and the win rate of one contestant, or $null if the report is missing.
function Measure-Table([string]$name, [string]$table, [int]$seed, [string]$contestant) {
    $mavenArgs = "-f `"$copy\pom.xml`" test -Dtest=AiBenchmark -Dbenchmark.table=$table -Dbenchmark.games=$Games -Dbenchmark.threads=$Threads " +
        "-Dbenchmark.seed=$seed -Dbenchmark.out=target/benchmark/panel/$name"
    $process = Start-Process -FilePath (Join-Path $tools 'mvnh.cmd') -ArgumentList $mavenArgs `
        -RedirectStandardOutput (Join-Path $logs "panel-$name.out.txt") `
        -RedirectStandardError (Join-Path $logs "panel-$name.err.txt") -Wait -PassThru -WindowStyle Hidden
    Add-Content (Join-Path $logs "panel-$Candidate.progress.txt") "$name exit=$($process.ExitCode) at $(Get-Date -Format s)"
    $report = Join-Path $copy "target\benchmark\panel\$name\report.md"
    if (-not (Test-Path $report)) { return $null }
    $pattern = '^\|\s*' + [regex]::Escape($contestant) + '\s*\|\s*\d+\s*\|\s*[\d.]+[^|]*\|\s*(-?[\d.]+)[^|]*\|\s*([\d.]+)%'
    foreach ($line in (Get-Content $report -Encoding UTF8)) {
        if ($line -match $pattern) {
            return [pscustomobject]@{ Margin = [double]$Matches[1]; WinRate = [double]$Matches[2] }
        }
    }
    return $null
}

function Get-Mean($values) {
    $known = @($values | Where-Object { $null -ne $_ })
    if ($known.Count -eq 0) { return $null }
    return ($known | Measure-Object -Average).Average
}

function Format-Number($value, [string]$suffix) {
    if ($null -eq $value) { return 'n/a' }
    return ([math]::Round($value, 1)).ToString([Globalization.CultureInfo]::InvariantCulture) + $suffix
}

$seedList = $Seeds.Split(',') | ForEach-Object { [int]$_ }
$rows = @()
foreach ($opponent in $Opponents.Split(',')) {
    if ($opponent -eq $Candidate -or $opponent -eq $Reference) { continue }
    $referenceResults = @()
    $candidateResults = @()
    foreach ($seed in $seedList) {
        $referenceResults += Measure-Table "$Reference-vs-$opponent-s$seed" "$Reference,$opponent" $seed $Reference
        $candidateResults += Measure-Table "$Candidate-vs-$opponent-s$seed" "$Candidate,$opponent" $seed $Candidate
    }
    $rows += [pscustomobject]@{
        Opponent = $opponent
        ReferenceMargin = Get-Mean ($referenceResults | ForEach-Object { if ($_) { $_.Margin } })
        ReferenceWins = Get-Mean ($referenceResults | ForEach-Object { if ($_) { $_.WinRate } })
        CandidateMargin = Get-Mean ($candidateResults | ForEach-Object { if ($_) { $_.Margin } })
        CandidateWins = Get-Mean ($candidateResults | ForEach-Object { if ($_) { $_.WinRate } })
    }
}
$direct = @()
foreach ($seed in $seedList) { $direct += Measure-Table "$Candidate-vs-$Reference-s$seed" "$Reference,$Candidate" $seed $Candidate }

$summary = New-Object System.Collections.Generic.List[string]
$summary.Add("Panel of $Candidate against the reference ${Reference}: $Games games per table, seeds $Seeds, mean over the seeds.")
$summary.Add('')
$summary.Add("| Opponent | $Reference margin | $Reference win rate | $Candidate margin | $Candidate win rate |")
$summary.Add('|---|---:|---:|---:|---:|')
foreach ($row in $rows) {
    $summary.Add("| $($row.Opponent) | $(Format-Number $row.ReferenceMargin '') | $(Format-Number $row.ReferenceWins '%') | $(Format-Number $row.CandidateMargin '') | $(Format-Number $row.CandidateWins '%') |")
}
$summary.Add('')
$summary.Add("$Candidate against $Reference directly: margin $(Format-Number (Get-Mean ($direct | ForEach-Object { if ($_) { $_.Margin } })) ''), win rate $(Format-Number (Get-Mean ($direct | ForEach-Object { if ($_) { $_.WinRate } })) '%') for $Candidate.")
[IO.File]::WriteAllText((Join-Path $logs "panel-$Candidate.txt"), ($summary -join "`n"))
$summary
Set-Content $marker (Get-Date -Format s)
