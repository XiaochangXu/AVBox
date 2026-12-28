[CmdletBinding()]
param(
    [string]$PythonVersion = '3.10.11',
    [string]$RuntimeDir,
    [string]$IndexUrl = 'https://repo.huaweicloud.com/repository/pypi/simple/',
    [ValidateSet('huawei', 'official')]
    [string]$Source = 'huawei',
    [switch]$Force
)

$ErrorActionPreference = 'Stop'
$ProgressPreference = 'SilentlyContinue'

$repoRoot = Split-Path -Parent $PSScriptRoot
if ([string]::IsNullOrWhiteSpace($RuntimeDir)) {
    $RuntimeDir = Join-Path $repoRoot 'desktop/runtime/cpython'
}
$RuntimeDir = [System.IO.Path]::GetFullPath($RuntimeDir)

$packages = @(
    'lxml',
    'ujson',
    'pyquery==2.0.2',
    'requests',
    'cachetools',
    'pycryptodome',
    'beautifulsoup4'
)
$wheel = Join-Path $repoRoot 'pyramid/wheels/jsonpath-0.54-py3-none-any.whl'
$importProbe = 'import requests,lxml,ujson,pyquery,Crypto,jsonpath,cachetools,bs4'
$stampPath = Join-Path $RuntimeDir '.avbox-runtime'
$pythonExe = Join-Path $RuntimeDir 'python.exe'

$baseUrl = if ($Source -eq 'official') {
    "https://www.python.org/ftp/python/$PythonVersion"
} else {
    "https://mirrors.huaweicloud.com/python/$PythonVersion"
}
$zipUrl = "$baseUrl/python-$PythonVersion-embed-amd64.zip"
$stamp = @(
    "version=$PythonVersion"
    "source=$Source"
    "index=$IndexUrl"
    "packages=$($packages -join ',')"
    "wheel=jsonpath-0.54"
) -join "`n"

function Test-ImportProbe {
    param([string]$Exe, [string]$Probe)
    if (-not (Test-Path $Exe)) { return $false }
    & $Exe -c $Probe 2>&1 | Out-Null
    return ($LASTEXITCODE -eq 0)
}

if (-not (Test-Path $wheel)) {
    throw "wheel not found: $wheel"
}

if (-not $Force -and (Test-Path $pythonExe) -and (Test-Path $stampPath)) {
    $current = (Get-Content -Path $stampPath -Raw).Trim()
    if ($current -eq $stamp -and (Test-ImportProbe -Exe $pythonExe -Probe $importProbe)) {
        Write-Host "python runtime already prepared: $RuntimeDir"
        & $pythonExe --version
        return
    }
}

if (Test-Path $RuntimeDir) {
    Remove-Item -Path $RuntimeDir -Recurse -Force
}
New-Item -ItemType Directory -Force -Path $RuntimeDir | Out-Null

$workDir = Join-Path ([System.IO.Path]::GetTempPath()) ("avbox-py-" + [guid]::NewGuid().ToString('N'))
New-Item -ItemType Directory -Force -Path $workDir | Out-Null

try {
    $zipPath = Join-Path $workDir 'cpython-embed.zip'
    Write-Host "download $zipUrl"
    Invoke-WebRequest -Uri $zipUrl -OutFile $zipPath -UseBasicParsing -TimeoutSec 300
    Expand-Archive -Path $zipPath -DestinationPath $RuntimeDir -Force

    $pthFile = Get-ChildItem -Path $RuntimeDir -Filter 'python*._pth' | Select-Object -First 1
    if (-not $pthFile) {
        throw "python*._pth not found under $RuntimeDir"
    }
    $pthLines = @()
    foreach ($line in (Get-Content -Path $pthFile.FullName)) {
        if ($line -match '^\s*#\s*import\s+site\s*$') { continue }
        $pthLines += $line
    }
    if ($pthLines -notcontains 'Lib\site-packages') {
        $pthLines += 'Lib\site-packages'
    }
    if ($pthLines -notcontains 'import site') {
        $pthLines += 'import site'
    }
    Set-Content -Path $pthFile.FullName -Value $pthLines -Encoding ascii

    $pipVersion = '26.2.2'
    $pipMeta = Invoke-RestMethod "https://pypi.org/pypi/pip/$pipVersion/json"
    $pipWheel = $pipMeta.urls | Where-Object { $_.filename -like '*.whl' } | Select-Object -First 1
    if (-not $pipWheel) { throw "pip wheel not found for $pipVersion" }
    $pipWheelPath = Join-Path $workDir $pipWheel.filename
    Write-Host "download $($pipWheel.url)"
    Invoke-WebRequest -Uri $pipWheel.url -OutFile $pipWheelPath -UseBasicParsing -TimeoutSec 300
    $sitePackages = Join-Path $RuntimeDir 'Lib\site-packages'
    New-Item -ItemType Directory -Force $sitePackages | Out-Null
    Add-Type -AssemblyName System.IO.Compression.FileSystem
    [System.IO.Compression.ZipFile]::ExtractToDirectory($pipWheelPath, $sitePackages)
    & $pythonExe -m pip --version
    if ($LASTEXITCODE -ne 0) {
        throw "pip bootstrap failed with exit code $LASTEXITCODE"
    }

    Write-Host "install packages: $($packages -join ' ')"
    & $pythonExe -m pip install --no-warn-script-location --disable-pip-version-check -i $IndexUrl @packages
    if ($LASTEXITCODE -ne 0) {
        throw "pip install failed with exit code $LASTEXITCODE"
    }

    Write-Host "install local wheel: $wheel"
    & $pythonExe -m pip install --no-warn-script-location --disable-pip-version-check --no-index $wheel
    if ($LASTEXITCODE -ne 0) {
        throw "pip install wheel failed with exit code $LASTEXITCODE"
    }

    if (-not (Test-ImportProbe -Exe $pythonExe -Probe $importProbe)) {
        throw "import probe failed: $importProbe"
    }

    Set-Content -Path $stampPath -Value $stamp -Encoding utf8
    Write-Host "python runtime ready: $RuntimeDir"
    & $pythonExe --version
} finally {
    Remove-Item -Path $workDir -Recurse -Force -ErrorAction SilentlyContinue
}
