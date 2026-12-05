[CmdletBinding()]
param(
    [string]$RuntimeDir,
    [string]$WrapperUrl = 'https://codeload.github.com/HarlonWang/quickjs-wrapper/tar.gz/refs/heads/main',
    [string]$QuickJsUrl = 'https://codeload.github.com/HarlonWang/quickjs/tar.gz/refs/heads/master',
    [string]$ToolchainUrl = 'https://github.com/mstorsjo/llvm-mingw/releases/download/20261020/llvm-mingw-20261020-ucrt-x86_64.zip',
    [switch]$Force
)

$ErrorActionPreference = 'Stop'
$ProgressPreference = 'SilentlyContinue'

$repoRoot = Split-Path -Parent $PSScriptRoot
if ([string]::IsNullOrWhiteSpace($RuntimeDir)) {
    $RuntimeDir = Join-Path $repoRoot 'desktop/runtime/quickjs'
}
$RuntimeDir = [System.IO.Path]::GetFullPath($RuntimeDir)

$srcDir = Join-Path $RuntimeDir 'src'
$buildDir = Join-Path $RuntimeDir 'build'
$toolchainRoot = Join-Path $RuntimeDir 'toolchain'
$wrapperDir = Join-Path $srcDir 'wrapper'
$quickjsDir = Join-Path $srcDir 'quickjs'
$dllPath = Join-Path $RuntimeDir 'quickjs-android-wrapper.dll'
$stampPath = Join-Path $RuntimeDir '.avbox-runtime'

function Get-JdkHome {
    if ($env:JAVA_HOME -and (Test-Path (Join-Path $env:JAVA_HOME 'include/jni.h'))) {
        return $env:JAVA_HOME.TrimEnd('\', '/')
    }
    throw 'JAVA_HOME is required (must contain include/jni.h)'
}

function Get-Clang {
    if (-not (Test-Path $toolchainRoot)) { return $null }
    $exe = Get-ChildItem -Path $toolchainRoot -Filter 'clang.exe' -Recurse -File -ErrorAction SilentlyContinue |
        Where-Object { $_.DirectoryName -like '*\bin' } |
        Select-Object -First 1
    if ($exe) { return $exe.FullName }
    return $null
}

function Invoke-Download {
    param([string]$Url, [string]$OutFile)
    Write-Host "download $Url"
    & curl.exe -sSL --max-time 1800 -o $OutFile $Url
    if ($LASTEXITCODE -ne 0) { throw "download failed ($LASTEXITCODE): $Url" }
    if (-not (Test-Path $OutFile) -or (Get-Item $OutFile).Length -eq 0) { throw "download produced empty file: $Url" }
}

function Expand-Tarball {
    param([string]$Url, [string]$Dest, [string]$WorkDir, [string]$Name)
    $archive = Join-Path $WorkDir "$Name.tar.gz"
    Invoke-Download -Url $Url -OutFile $archive
    $stage = Join-Path $WorkDir "$Name.d"
    New-Item -ItemType Directory -Force -Path $stage | Out-Null
    & tar.exe -xzf $archive -C $stage
    if ($LASTEXITCODE -ne 0) { throw "tar failed ($LASTEXITCODE): $archive" }
    $top = Get-ChildItem -Path $stage -Directory | Select-Object -First 1
    if (-not $top) { throw "tarball has no top directory: $archive" }
    Move-Item -Path $top.FullName -Destination $Dest
}

$jdkHome = Get-JdkHome
$clang = Get-Clang

if (-not $Force -and (Test-Path $dllPath) -and (Test-Path $stampPath) -and $clang) {
    $current = (Get-Content -Path $stampPath -Raw).Trim()
    $expected = "wrapper=$WrapperUrl`nquickjs=$QuickJsUrl`ntoolchain=$ToolchainUrl`njdk=$jdkHome"
    if ($current -eq $expected) {
        Write-Host "quickjs native already prepared: $dllPath"
        Get-FileHash -Path $dllPath -Algorithm SHA256 | ForEach-Object { Write-Host "$($_.Hash)  $($_.Path)" }
        return
    }
}

New-Item -ItemType Directory -Force -Path $RuntimeDir, $srcDir | Out-Null

$workDir = Join-Path ([System.IO.Path]::GetTempPath()) ("avbox-qjs-" + [guid]::NewGuid().ToString('N'))
New-Item -ItemType Directory -Force -Path $workDir | Out-Null

try {
    if ($Force -or -not (Test-Path $toolchainRoot)) {
        if (Test-Path $toolchainRoot) { Remove-Item -Path $toolchainRoot -Recurse -Force }
        New-Item -ItemType Directory -Force -Path $toolchainRoot | Out-Null
        $zip = Join-Path $workDir 'llvm-mingw.zip'
        Invoke-Download -Url $ToolchainUrl -OutFile $zip
        Write-Host "extract $zip"
        & tar.exe -xf $zip -C $toolchainRoot
        if ($LASTEXITCODE -ne 0) { throw "tar failed ($LASTEXITCODE): $zip" }
    }

    $clang = Get-Clang
    if (-not $clang) { throw "clang.exe not found under $toolchainRoot" }
    $clangDir = Split-Path -Parent $clang

    if ($Force -or -not (Test-Path $wrapperDir)) {
        if (Test-Path $wrapperDir) { Remove-Item -Path $wrapperDir -Recurse -Force }
        Expand-Tarball -Url $WrapperUrl -Dest $wrapperDir -WorkDir $workDir -Name 'wrapper'
    }
    if ($Force -or -not (Test-Path $quickjsDir)) {
        if (Test-Path $quickjsDir) { Remove-Item -Path $quickjsDir -Recurse -Force }
        Expand-Tarball -Url $QuickJsUrl -Dest $quickjsDir -WorkDir $workDir -Name 'quickjs'
    }

    $cppDir = Join-Path $wrapperDir 'native/cpp'
    $version = (Get-Content -Path (Join-Path $quickjsDir 'VERSION') -Raw).Trim()
    if ([string]::IsNullOrWhiteSpace($version)) { throw "quickjs VERSION is empty under $quickjsDir" }

    $sources = @(
        (Join-Path $cppDir 'quickjs_context_jni.cpp'),
        (Join-Path $cppDir 'quickjs_wrapper.cpp'),
        (Join-Path $quickjsDir 'quickjs.c'),
        (Join-Path $quickjsDir 'libregexp.c'),
        (Join-Path $quickjsDir 'libunicode.c'),
        (Join-Path $quickjsDir 'cutils.c'),
        (Join-Path $quickjsDir 'libbf.c')
    )
    foreach ($s in $sources) {
        if (-not (Test-Path $s)) { throw "source missing: $s" }
    }

    New-Item -ItemType Directory -Force -Path $buildDir | Out-Null
    $objDir = Join-Path $buildDir 'obj'
    if (Test-Path $objDir) { Remove-Item -Path $objDir -Recurse -Force }
    New-Item -ItemType Directory -Force -Path $objDir | Out-Null

    $configHeader = Join-Path $buildDir 'config_version.h'
    Set-Content -Path $configHeader -Value "#define CONFIG_VERSION `"$version`"" -Encoding ascii

    $common = @(
        '--target=x86_64-w64-windows-gnu',
        '-O2',
        '-w',
        '-fwrapv',
        '-funsigned-char',
        '-fno-strict-aliasing',
        '-DCONFIG_BIGNUM',
        '-include', ($configHeader -replace '\\', '/'),
        "-I$($jdkHome -replace '\\', '/')/include",
        "-I$($jdkHome -replace '\\', '/')/include/win32",
        '-idirafter', ($quickjsDir -replace '\\', '/'),
        "-I$($cppDir -replace '\\', '/')"
    )

    $objects = @()
    foreach ($s in $sources) {
        $obj = Join-Path $objDir ((Split-Path -Leaf $s) + '.o')
        Write-Host "compile $(Split-Path -Leaf $s)"
        $extra = @()
        if ($s.EndsWith('.cpp')) { $extra = @('-include', 'new') }
        & $clang @common @extra -c $s -o $obj
        if ($LASTEXITCODE -ne 0) { throw "compile failed ($LASTEXITCODE): $s" }
        $objects += $obj
    }

    Write-Host "link $dllPath"
    & $clang @common -shared -static @objects -o $dllPath -lstdc++ -lm -lpthread
    if ($LASTEXITCODE -ne 0) { throw "link failed ($LASTEXITCODE)" }
    if (-not (Test-Path $dllPath)) { throw "link produced no output: $dllPath" }

    $stamp = "wrapper=$WrapperUrl`nquickjs=$QuickJsUrl`ntoolchain=$ToolchainUrl`njdk=$jdkHome"
    Set-Content -Path $stampPath -Value $stamp -Encoding utf8

    Write-Host "quickjs native ready: $dllPath"
    Get-FileHash -Path $dllPath -Algorithm SHA256 | ForEach-Object { Write-Host "$($_.Hash)  $($_.Path)" }
} finally {
    Remove-Item -Path $workDir -Recurse -Force -ErrorAction SilentlyContinue
}
