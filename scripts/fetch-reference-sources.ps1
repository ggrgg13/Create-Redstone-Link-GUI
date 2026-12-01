<#
.SYNOPSIS
    Clones the upstream sources this mod integrates with into ../_references.

.DESCRIPTION
    Shallow single-branch clones. Repositories already present are skipped.
    See ../docs/REFERENCE-SOURCES.md for what each one is for.

.PARAMETER PinExact
    Check out the exact commits recorded in docs/REFERENCE-SOURCES.md instead of
    the branch tip.

.PARAMETER TargetDir
    Where to clone. Defaults to <workspace>/_references, i.e. the parent of the
    repository directory.

.EXAMPLE
    pwsh ./scripts/fetch-reference-sources.ps1
    pwsh ./scripts/fetch-reference-sources.ps1 -PinExact
#>
[CmdletBinding()]
param(
    [switch]$PinExact,
    [string]$TargetDir
)

$ErrorActionPreference = 'Stop'
$env:GIT_TERMINAL_PROMPT = '0'

# Ordinary git invocation. In a restricted sandbox the Windows TLS backend can fail
# with "AcquireCredentialsHandle failed: SEC_E_NO_CREDENTIALS"; if that happens, retry
# with the OpenSSL backend instead: set $GitArgs = @('-c', 'http.sslBackend=openssl').
$GitArgs = @()

if (-not $TargetDir) {
    $repoRoot = Split-Path $PSScriptRoot -Parent
    $TargetDir = Join-Path (Split-Path $repoRoot -Parent) '_references'
}

# name | url | branch | pinned commit
$Sources = @(
    @{ n = 'Create';                       u = 'https://github.com/Creators-of-Create/Create';                       b = 'mc1.21.1/dev';  c = '37ea4afcfe5bf85875d4b0749798a45330070a1f' }
    @{ n = 'Ponder';                       u = 'https://github.com/Creators-of-Create/Ponder';                       b = 'mc1.21.1/dev';  c = '43a97d70d04de90896d42939a4306aab88c3a185' }
    @{ n = 'Flywheel';                     u = 'https://github.com/Engine-Room/Flywheel';                            b = '1.21.1/dev';    c = 'b6181168d8669210eb22ab094b000dae244da704' }
    @{ n = 'Registrate';                   u = 'https://github.com/tterrag1098/Registrate';                          b = '1.21.1/dev';    c = '80807a93c679acb5e99cc34e0950e6f1976ac984' }
    @{ n = 'create_connected';             u = 'https://github.com/hlysine/create_connected';                        b = 'main';          c = '741c951e7207db902ea18c83af9aa75870a2d833' }
    @{ n = 'Create-Utilities-NeoForge';    u = 'https://github.com/SmartStreamLabs/Create-Utilities-Unofficial-Port-'; b = 'main';        c = 'bfb684509f9d7504471580c56491a12dfdb1fa58' }
    @{ n = 'create-utilities-original';    u = 'https://github.com/Duqueeee/create-utilities';                       b = 'forge-1.20.1';  c = '71a619866634347c370a093a0dfb33f3c023c072' }
    @{ n = 'TinyCreate';                   u = 'https://github.com/DFined/TinyCreate';                               b = 'release-1.21.1'; c = 'aa84a64a15efaee677e58c7bb55ed15667615d65' }
    @{ n = 'Tiny-Redstone';                u = 'https://github.com/dannydjdk/Tiny-Redstone';                         b = '1.21.1';        c = '8dfdef6d5ee92abf1d2d5e48262c8939501665a4' }
    @{ n = 'create-propulsion-simulated';  u = 'https://github.com/Propulsion-Team/create-propulsion-simulated';     b = 'main';          c = '7fb1a226e09618ce96bb138ff3e5a87c3a9dae18' }
    @{ n = 'Simulated-Project';            u = 'https://github.com/Creators-of-Aeronautics/Simulated-Project';       b = 'main';          c = '1080f2a98658bd4444586c5b8fd2d7776eadb4ab' }
    @{ n = 'sable';                        u = 'https://github.com/ryanhcode/sable';                                 b = 'main';          c = '9b1a3d1555d35db9fb7b1103701e7490f0a968b9' }
    @{ n = 'sable-companion';              u = 'https://github.com/ryanhcode/sable-companion';                       b = 'main';          c = '652ecf0e051846f3a433dd20126dd4d64ec3793a' }
    @{ n = 'frequency-create';             u = 'https://github.com/MaliceZed/frequency-create';                      b = 'NeoForge-1.21.1'; c = '78fc8fc4ecdca3882d058df4327bf81e1ed15a6b' }
    @{ n = 'JustEnoughItems';              u = 'https://github.com/mezz/JustEnoughItems';                            b = '1.21.1';        c = 'ad3a87fe797cffc502fd3cb7ee97734f45adbc37' }
    @{ n = 'emi';                          u = 'https://github.com/emilyploszaj/emi';                                b = '1.21';          c = 'bb8caa4c6fc113df70a53717fd520c09786d2234' }
)

New-Item -ItemType Directory -Force -Path $TargetDir | Out-Null
Write-Host "Target: $TargetDir"
Write-Host ""

$failed = @()
foreach ($s in $Sources) {
    $dest = Join-Path $TargetDir $s.n
    if (Test-Path $dest) {
        Write-Host ("SKIP  {0,-30} (already present)" -f $s.n)
        continue
    }

    Write-Host ("CLONE {0,-30} {1} @ {2}" -f $s.n, $s.b, $s.u)
    & git @GitArgs clone --depth 1 --single-branch -b $s.b $s.u $dest 2>&1 | Out-Null

    if ($LASTEXITCODE -ne 0) {
        Write-Warning "  failed: $($s.n)"
        $failed += $s.n
        continue
    }

    if ($PinExact) {
        # Fetching an arbitrary SHA is rejected by many servers ("not our ref"), so
        # fall back to deepening the branch and checking the commit out from history.
        & git -C $dest fetch --depth 1 origin $s.c 2>&1 | Out-Null
        if ($LASTEXITCODE -ne 0) {
            & git -C $dest fetch --depth 500 origin $s.b 2>&1 | Out-Null
        }
        & git -C $dest checkout --detach $s.c 2>&1 | Out-Null
        if ($LASTEXITCODE -eq 0) {
            Write-Host ("  pinned to {0}" -f $s.c.Substring(0, 7))
        } else {
            Write-Warning "  could not pin to $($s.c); left at branch tip"
        }
    }
}

Write-Host ""
if ($failed.Count -eq 0) {
    Write-Host "All sources ready."
} else {
    Write-Warning "Some clones failed: $($failed -join ', ')"
    exit 1
}