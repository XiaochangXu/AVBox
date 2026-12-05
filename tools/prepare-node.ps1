[CmdletBinding()]
param(
    [string]$NodeVersion = '22.22.2',
    [string]$RuntimeDir,
    [switch]$Force
)

$ErrorActionPreference = 'Stop'
$ProgressPreference = 'SilentlyContinue'

$repoRoot = Split-Path -Parent $PSScriptRoot
if ([string]::IsNullOrWhiteSpace($RuntimeDir)) {
    $RuntimeDir = Join-Path $repoRoot 'desktop/runtime/node'
}
$RuntimeDir = [System.IO.Path]::GetFullPath($RuntimeDir)

$stampPath = Join-Path $RuntimeDir '.avbox-runtime'
$nodeExe = Join-Path $RuntimeDir 'node.exe'
$zipUrl = "https://nodejs.org/dist/v$NodeVersion/node-v$NodeVersion-win-x64.zip"
$stamp = @(
    "version=$NodeVersion"
    "platform=win-x64"
) -join "`n"

function Test-NodeProbe {
    param([string]$Exe)
    if (-not (Test-Path $Exe)) { return $false }
    & $Exe --version 2>&1 | Out-Null
    return ($LASTEXITCODE -eq 0)
}

if (-not $Force -and (Test-Path $nodeExe) -and (Test-Path $stampPath)) {
    $current = (Get-Content -Path $stampPath -Raw).Trim()
    if ($current -eq $stamp -and (Test-NodeProbe -Exe $nodeExe)) {
        Write-Host "node runtime already prepared: $RuntimeDir"
        & $nodeExe --version
        return
    }
}

$workDir = Join-Path ([System.IO.Path]::GetTempPath()) ("avbox-node-" + [guid]::NewGuid().ToString('N'))
New-Item -ItemType Directory -Force -Path $workDir | Out-Null

try {
    $zipPath = Join-Path $workDir 'node-win-x64.zip'
    Write-Host "download $zipUrl"
    Invoke-WebRequest -Uri $zipUrl -OutFile $zipPath -UseBasicParsing -TimeoutSec 600

    $extractDir = Join-Path $workDir 'extract'
    Expand-Archive -Path $zipPath -DestinationPath $extractDir -Force

    $inner = Get-ChildItem -Path $extractDir -Directory | Select-Object -First 1
    if (-not $inner) {
        throw "node archive layout unexpected: $extractDir"
    }

    if (Test-Path $RuntimeDir) {
        Remove-Item -Path $RuntimeDir -Recurse -Force
    }
    New-Item -ItemType Directory -Force -Path $RuntimeDir | Out-Null
    Get-ChildItem -Path $inner.FullName -Force | Move-Item -Destination $RuntimeDir -Force

    if (-not (Test-NodeProbe -Exe $nodeExe)) {
        throw "node probe failed: $nodeExe"
    }

    Set-Content -Path $stampPath -Value $stamp -Encoding utf8
    Write-Host "node runtime ready: $RuntimeDir"
    & $nodeExe --version
} finally {
    Remove-Item -Path $workDir -Recurse -Force -ErrorAction SilentlyContinue
}
