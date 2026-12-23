# Checks the relative links and heading anchors of all Markdown files under docs.
$root = Split-Path -Parent (Split-Path -Parent $MyInvocation.MyCommand.Path)
$docs = Join-Path $root 'docs'

function Get-Slug([string]$heading) {
    $text = $heading.Trim().ToLowerInvariant()
    $text = [regex]::Replace($text, '[^\p{L}\p{N}\s_-]', '')
    return ($text -replace '\s', '-')
}

$anchors = @{}
foreach ($file in Get-ChildItem $docs -Recurse -Filter *.md) {
    $slugs = New-Object System.Collections.Generic.HashSet[string]
    $inFence = $false
    foreach ($line in Get-Content $file.FullName) {
        if ($line.StartsWith('```')) { $inFence = -not $inFence; continue }
        if (-not $inFence -and $line -match '^#{1,6}\s+(.*)$') { [void]$slugs.Add((Get-Slug $Matches[1])) }
    }
    $anchors[$file.FullName] = $slugs
}

$problems = 0
foreach ($file in Get-ChildItem $docs -Recurse -Filter *.md) {
    $text = Get-Content $file.FullName -Raw
    foreach ($match in [regex]::Matches($text, '\]\(([^)\s]+)\)')) {
        $target = $match.Groups[1].Value
        if ($target -match '^(https?:|mailto:)') { continue }
        $path, $anchor = $target -split '#', 2
        $resolved = if ($path) { [IO.Path]::GetFullPath((Join-Path $file.DirectoryName $path)) } else { $file.FullName }
        if (-not (Test-Path $resolved)) { "MISSING FILE  $($file.Name): $target"; $problems++; continue }
        if ($anchor -and $anchors.ContainsKey($resolved) -and -not $anchors[$resolved].Contains($anchor)) {
            "MISSING ANCHOR $($file.Name): $target"; $problems++
        }
    }
}
"problems: $problems"
if ($problems -gt 0) { exit 1 }
