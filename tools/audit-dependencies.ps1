# Read-only dependency and plugin audit of this repository with the hardened Maven launcher.
# Plugin versions are pinned on purpose (see docs/how-to/harden-maven.md). Output: tools\logs\audit\*.txt
$tools = Split-Path -Parent $MyInvocation.MyCommand.Path
$audit = Join-Path $tools 'logs\audit'
New-Item -ItemType Directory -Force $audit | Out-Null

$dependencyPlugin = 'org.apache.maven.plugins:maven-dependency-plugin:3.11.0'
$versionsPlugin = 'org.codehaus.mojo:versions-maven-plugin:2.26.0'
$pgpPlugin = 'org.simplify4u.plugins:pgpverify-maven-plugin:1.19.1'

$steps = @(
    @{ Name = 'dependency-tree'; Args = "$dependencyPlugin`:tree -DoutputFile=`"$audit\dependency-tree.txt`" -DoutputType=text" },
    @{ Name = 'dependency-list'; Args = "$dependencyPlugin`:list -DoutputFile=`"$audit\dependency-list.txt`" -Dsort=true" },
    @{ Name = 'dependency-analyze'; Args = "$dependencyPlugin`:analyze" },
    @{ Name = 'dependency-updates'; Args = "$versionsPlugin`:display-dependency-updates" },
    @{ Name = 'plugin-updates'; Args = "$versionsPlugin`:display-plugin-updates" },
    @{ Name = 'pgp-verify'; Args = "$pgpPlugin`:check" },
    @{ Name = 'pgp-verify-plugins'; Args = "$pgpPlugin`:check -Dpgpverify.verifyPlugins=true -Dpgpverify.verifyPluginDependencies=true" }
)

foreach ($step in $steps) {
    $out = Join-Path $audit "$($step.Name).log.txt"
    $err = Join-Path $audit "$($step.Name).err.txt"
    $process = Start-Process -FilePath (Join-Path $tools 'mvnh.cmd') -ArgumentList $step.Args `
        -RedirectStandardOutput $out -RedirectStandardError $err -Wait -PassThru -WindowStyle Hidden
    Add-Content (Join-Path $audit 'progress.txt') "$($step.Name) exit=$($process.ExitCode)"
}
Set-Content (Join-Path $audit 'done.txt') (Get-Date -Format s)
