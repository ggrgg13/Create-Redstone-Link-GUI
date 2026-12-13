<#
.SYNOPSIS
    Downloads the optional mods the audit gametests need into run/mods.

.DESCRIPTION
    run/mods is gitignored, so a fresh checkout has none of these jars and both audit gametests
    (TinyCreateAuditGameTests, SableAuditGameTests) no-op. That is deliberate — it keeps CI green —
    but it also means the rules they guard are only checked when someone installs the mods. This
    script is that step, made repeatable and checksum-verified.

    Versions are pinned, and Sable is pinned to 1.2.2 on purpose: the 2.x line declares
    `neoforge [21.1.228,)` and FML refuses to load it against this project's `neo_version`
    (21.1.219). 1.2.2 is the newest 1.21.1 build that accepts 21.1.219, and it bundles the same
    sable-companion 1.6.0, so the API SableHelper reflects on is identical. Revisit when
    `neo_version` moves (ROADMAP REL-01 tracks the pin).

.PARAMETER TargetDir
    Where to download. Defaults to <repository>/run/mods, which is the gametest game dir.

.EXAMPLE
    pwsh ./scripts/fetch-test-mods.ps1

.EXAMPLE
    pwsh ./scripts/fetch-test-mods.ps1 -TargetDir D:\scratch\mods
#>
[CmdletBinding()]
param(
    [string]$TargetDir
)

$ErrorActionPreference = 'Stop'

$repoRoot = Split-Path $PSScriptRoot -Parent
if (-not $TargetDir) {
    $TargetDir = Join-Path $repoRoot 'run/mods'
}
New-Item -ItemType Directory -Force -Path $TargetDir | Out-Null

# name | file | url | sha1 (from the Modrinth version API at the time of pinning)
$Mods = @(
    @{ n = 'Sable 1.2.2';          f = 'sable-neoforge-1.21.1-1.2.2.jar';  u = 'https://cdn.modrinth.com/data/T9PomCSv/versions/3FMsUjO4/sable-neoforge-1.21.1-1.2.2.jar'; s = 'c5ecd3fcf60a31d84112c708abe29e341b2d1b73' }
    @{ n = 'TinyCreate 1.3.1';     f = 'tinycreate_mc_1.21.1-1.3.1.jar';   u = 'https://cdn.modrinth.com/data/3YYD9Onk/versions/8NCkQJN5/tinycreate_mc_1.21.1-1.3.1.jar'; s = 'a1186ea64c075548ed10b7166d26481d48489c9c' }
    @{ n = 'Tiny Redstone 6.1.6';  f = 'tinyredstone-1.21.1-6.1.6.jar';    u = 'https://cdn.modrinth.com/data/ThvCqQMh/versions/WMiFY8q7/tinyredstone-1.21.1-6.1.6.jar'; s = 'c78ec4ce697f97eccee41643030a239410965a3f' }
    @{ n = 'Frequency Create 0.2.1'; f = 'frequency-1.21.1-neoforge-0.2.1.jar'; u = 'https://cdn.modrinth.com/data/RgoFrYci/versions/EliWlXoD/frequency-1.21.1-neoforge-0.2.1.jar'; s = 'c236b577b709546afc53bdbea313aca6bae1ae5c' }
)

Write-Host "Target: $TargetDir"

$failed = 0
foreach ($mod in $Mods) {
    $out = Join-Path $TargetDir $mod.f
    if (Test-Path $out) {
        Write-Host "SKIP  $($mod.n) — already present"
        continue
    }
    Write-Host "GET   $($mod.n)"
    Invoke-WebRequest -Uri $mod.u -OutFile $out
    $sha1 = (Get-FileHash $out -Algorithm SHA1).Hash.ToLower()
    if ($sha1 -ne $mod.s) {
        Remove-Item $out -Force
        Write-Host "FAIL  $($mod.n) — checksum mismatch (expected $($mod.s), got $sha1); file removed"
        $failed++
    } else {
        Write-Host "OK    $($mod.n)"
    }
}

if ($failed -gt 0) {
    throw "$failed download(s) failed"
}

Write-Host ''
Write-Host 'Audit gametests will now execute instead of no-oping. Run:'
Write-Host '  ./gradlew runGameTestServer'
Write-Host 'Look for "[AUD-01]" and "[TST-06]" lines; both name what they found.'
