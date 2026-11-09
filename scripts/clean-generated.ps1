param([switch]$Apply)
$ErrorActionPreference = 'Stop'
$workspaceRoot = [System.IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..'))
$releaseDirectory = Join-Path $workspaceRoot 'production'
$manifestPath = Join-Path $releaseDirectory 'SHA256SUMS'
if (-not (Test-Path -LiteralPath $manifestPath)) { throw 'Generate and verify the production package first.' }
foreach ($line in Get-Content -LiteralPath $manifestPath) {
    if ($line -notmatch '^([a-f0-9]{64})  (.+)$') { throw 'Invalid release manifest.' }
    $expectedHash = $Matches[1]
    $manifestTarget = [System.IO.Path]::GetFullPath((Join-Path $releaseDirectory $Matches[2]))
    if (-not $manifestTarget.StartsWith($releaseDirectory + [System.IO.Path]::DirectorySeparatorChar, [System.StringComparison]::OrdinalIgnoreCase)) { throw 'Unsafe manifest path.' }
    if ((Get-FileHash -LiteralPath $manifestTarget -Algorithm SHA256).Hash -ne $expectedHash) { throw "Release checksum mismatch: $manifestTarget" }
}
$cleanupTargets = @()
foreach ($relativeTarget in @('artifacts', 'frontend/node_modules', 'frontend/dist', 'backend/target')) {
    $absoluteTarget = [System.IO.Path]::GetFullPath((Join-Path $workspaceRoot $relativeTarget))
    if (-not $absoluteTarget.StartsWith($workspaceRoot + [System.IO.Path]::DirectorySeparatorChar, [System.StringComparison]::OrdinalIgnoreCase)) { throw 'Unsafe cleanup path.' }
    # Check each parent as well: a linked frontend/backend must not redirect deletion.
    $checkedPath = $absoluteTarget
    while ($checkedPath -ne $workspaceRoot) {
        if (Test-Path -LiteralPath $checkedPath) {
            $entry = Get-Item -LiteralPath $checkedPath -Force
            if ($entry.Attributes -band [System.IO.FileAttributes]::ReparsePoint) { throw "Refusing linked cleanup path: $checkedPath" }
        }
        $checkedPath = Split-Path -Parent $checkedPath
    }
    if (Test-Path -LiteralPath $absoluteTarget) { $cleanupTargets += $absoluteTarget }
}
Write-Output 'Verified production checksums. Cleanup scope:'
$cleanupTargets | ForEach-Object { Write-Output $_ }
if (-not $Apply) {
    Write-Output 'Preview only. Run again with -Apply to remove these generated directories.'
    return
}
foreach ($absoluteTarget in $cleanupTargets) { Remove-Item -LiteralPath $absoluteTarget -Recurse -Force }
Write-Output 'Generated directories removed. Source, config, database and media are preserved.'
