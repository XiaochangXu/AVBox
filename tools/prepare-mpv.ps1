[CmdletBinding()]
param(
    [string]$RuntimeDir,
    [string]$MpvUrl = 'https://downloads.sourceforge.net/project/mpv-player-windows/libmpv/mpv-dev-x86_64-20261018-git-01e2533f31.7z',
    [string]$SevenZipUrl = 'https://www.7-zip.org/a/7zr.exe',
    [string]$SevenZipExe,
    [switch]$Force
)

$ErrorActionPreference = 'Stop'
$ProgressPreference = 'SilentlyContinue'

$repoRoot = Split-Path -Parent $PSScriptRoot
if ([string]::IsNullOrWhiteSpace($RuntimeDir)) {
    $RuntimeDir = if ($env:AVBOX_MPV) { $env:AVBOX_MPV } else { Join-Path $repoRoot 'desktop/runtime/mpv' }
}
$RuntimeDir = [System.IO.Path]::GetFullPath($RuntimeDir)
$stampPath = Join-Path $RuntimeDir '.avbox-runtime'
$toolsDir = Join-Path $RuntimeDir 'tools'

$dllName = 'libmpv-2.dll'
$dllPath = Join-Path $RuntimeDir $dllName

$header = @(
    "mpv=$MpvUrl"
)

function Invoke-Download {
    param([string]$Url, [string]$OutFile)
    Write-Host "download $Url"
    & curl.exe -sSL --max-time 1800 -o $OutFile $Url
    if ($LASTEXITCODE -ne 0) { throw "download failed ($LASTEXITCODE): $Url" }
    if (-not (Test-Path $OutFile) -or (Get-Item $OutFile).Length -eq 0) { throw "download produced empty file: $Url" }
}

function Test-7zMagic {
    param([string]$Path)
    if (-not (Test-Path $Path)) { return $false }
    $file = Get-Item -LiteralPath $Path
    if ($file.Length -lt 8) { return $false }
    $stream = [System.IO.File]::OpenRead($file.FullName)
    try {
        $buffer = New-Object byte[] 6
        [void]$stream.Read($buffer, 0, 6)
        return ($buffer[0] -eq 0x37 -and $buffer[1] -eq 0x7A -and $buffer[2] -eq 0xBC -and
            $buffer[3] -eq 0xAF -and $buffer[4] -eq 0x27 -and $buffer[5] -eq 0x1C)
    } finally {
        $stream.Dispose()
    }
}

function Get-StampHashes {
    param([string]$Path)
    $map = @{}
    if (-not (Test-Path $Path)) { return $map }
    foreach ($line in (Get-Content -Path $Path)) {
        $text = $line.Trim()
        if ($text -match '^([0-9a-fA-F]{64})\s{2}(.+)$') {
            $map[$Matches[2]] = $Matches[1].ToLowerInvariant()
        }
    }
    return $map
}

function Test-RuntimeReady {
    param([hashtable]$Recorded)
    if (-not (Test-Path $stampPath)) { return $false }
    $lines = @(Get-Content -Path $stampPath)
    if ($lines.Count -lt $header.Count) { return $false }
    for ($i = 0; $i -lt $header.Count; $i++) {
        if ($lines[$i].Trim() -ne $header[$i]) { return $false }
    }
    if (-not $Recorded.ContainsKey($dllName)) { return $false }
    if (-not (Test-Path $dllPath)) { return $false }
    $hash = (Get-FileHash -Path $dllPath -Algorithm SHA256).Hash.ToLowerInvariant()
    return ($hash -eq $Recorded[$dllName])
}

function Resolve-SevenZip {
    if (-not [string]::IsNullOrWhiteSpace($SevenZipExe)) {
        if (-not (Test-Path $SevenZipExe)) { throw "SevenZipExe not found: $SevenZipExe" }
        return (Get-Item -LiteralPath $SevenZipExe).FullName
    }
    foreach ($name in @('7zr', '7za', '7z')) {
        $found = Get-Command $name -ErrorAction SilentlyContinue | Select-Object -First 1
        if ($found) { return $found.Source }
    }
    $bootstrapped = Join-Path $toolsDir '7zr.exe'
    if ($Force -or -not (Test-Path $bootstrapped)) {
        New-Item -ItemType Directory -Force -Path $toolsDir | Out-Null
        Invoke-Download -Url $SevenZipUrl -OutFile $bootstrapped
    }
    return $bootstrapped
}

function Test-VulkanLoader {
    $root = $env:SystemRoot
    if ([string]::IsNullOrWhiteSpace($root)) { return $null }
    $loader = Join-Path $root 'System32/vulkan-1.dll'
    return (Test-Path $loader)
}

$recorded = Get-StampHashes -Path $stampPath
if (-not $Force -and (Test-RuntimeReady -Recorded $recorded)) {
    Write-Host "mpv runtime already prepared: $dllPath"
    Write-Host "$($recorded[$dllName])  $dllPath"
    return
}

New-Item -ItemType Directory -Force -Path $RuntimeDir | Out-Null

$workDir = Join-Path ([System.IO.Path]::GetTempPath()) ("avbox-mpv-" + [guid]::NewGuid().ToString('N'))
New-Item -ItemType Directory -Force -Path $workDir | Out-Null

try {
    $sevenZip = Resolve-SevenZip
    $archive = Join-Path $workDir 'mpv-dev.7z'
    Invoke-Download -Url $MpvUrl -OutFile $archive
    if (-not (Test-7zMagic -Path $archive)) { throw "download is not a 7z archive: $MpvUrl" }

    Write-Host "extract $dllName"
    & $sevenZip x $archive $dllName "-o$RuntimeDir" -y | Out-Null
    if ($LASTEXITCODE -ne 0) { throw "7z extract failed ($LASTEXITCODE): $archive" }
    if (-not (Test-Path $dllPath)) { throw "archive has no $dllName" }

    $hash = (Get-FileHash -Path $dllPath -Algorithm SHA256).Hash.ToLowerInvariant()
    $stampLines = @($header) + @("$hash  $dllName")
    Set-Content -Path $stampPath -Value $stampLines -Encoding utf8

    $size = (Get-Item -LiteralPath $dllPath).Length
    Write-Host "mpv runtime ready: $dllPath ($size bytes)"
    Write-Host "$hash  $dllPath"

    $vulkan = Test-VulkanLoader
    if ($vulkan -eq $false) {
        Write-Warning "$dllName 静态依赖 vulkan-1.dll，本机 System32 未找到；缺该 DLL 时加载会失败（安装显卡驱动或 Vulkan Runtime 后重试）"
    }
} finally {
    Remove-Item -Path $workDir -Recurse -Force -ErrorAction SilentlyContinue
}
