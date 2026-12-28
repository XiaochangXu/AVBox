param(
    [string]$Source,
    [string]$Target
)

Add-Type -AssemblyName System.Drawing

if (-not $Source) {
    $Source = [IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..\..\shared\ui\src\commonMain\composeResources\drawable\app_icon.png'))
}
if (-not $Target) {
    $Target = Join-Path $PSScriptRoot 'AVBox.ico'
}
if (-not [IO.File]::Exists($Source)) {
    throw "source image not found: $Source"
}

$sizes = @(16, 32, 48, 64, 128, 256)
$image = [System.Drawing.Image]::FromFile($Source)
$blobs = New-Object 'System.Collections.Generic.List[byte[]]'
foreach ($size in $sizes) {
    $bitmap = New-Object System.Drawing.Bitmap $size, $size
    $graphics = [System.Drawing.Graphics]::FromImage($bitmap)
    $graphics.InterpolationMode = [System.Drawing.Drawing2D.InterpolationMode]::HighQualityBicubic
    $graphics.PixelOffsetMode = [System.Drawing.Drawing2D.PixelOffsetMode]::HighQuality
    $graphics.SmoothingMode = [System.Drawing.Drawing2D.SmoothingMode]::HighQuality
    $graphics.DrawImage($image, 0, 0, $size, $size)
    $graphics.Dispose()
    $stream = New-Object System.IO.MemoryStream
    $bitmap.Save($stream, [System.Drawing.Imaging.ImageFormat]::Png)
    $bitmap.Dispose()
    $blobs.Add($stream.ToArray())
    $stream.Dispose()
}
$image.Dispose()

$output = New-Object System.IO.MemoryStream
$writer = New-Object System.IO.BinaryWriter $output
$writer.Write([UInt16]0)
$writer.Write([UInt16]1)
$writer.Write([UInt16]$sizes.Count)
$offset = 6 + 16 * $sizes.Count
for ($i = 0; $i -lt $sizes.Count; $i++) {
    $size = $sizes[$i]
    $dim = if ($size -ge 256) { 0 } else { $size }
    $writer.Write([byte]$dim)
    $writer.Write([byte]$dim)
    $writer.Write([byte]0)
    $writer.Write([byte]0)
    $writer.Write([UInt16]1)
    $writer.Write([UInt16]32)
    $writer.Write([UInt32]$blobs[$i].Length)
    $writer.Write([UInt32]$offset)
    $offset += $blobs[$i].Length
}
foreach ($blob in $blobs) { $writer.Write($blob) }
$writer.Flush()
[System.IO.File]::WriteAllBytes($Target, $output.ToArray())
$writer.Dispose()
$output.Dispose()

"ico=$Target bytes=$((Get-Item $Target).Length) entries=$($sizes.Count)"
