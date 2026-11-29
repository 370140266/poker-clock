param(
    [string]$OutputPath = "$PSScriptRoot\pokerclock.ico"
)

Add-Type -AssemblyName System.Drawing

$sizes = @(16, 24, 32, 48, 64, 128, 256)
$frames = New-Object System.Collections.ArrayList

foreach ($size in $sizes) {
    $bmp = New-Object System.Drawing.Bitmap($size, $size, [System.Drawing.Imaging.PixelFormat]::Format32bppArgb)
    $g = [System.Drawing.Graphics]::FromImage($bmp)
    $g.SmoothingMode = [System.Drawing.Drawing2D.SmoothingMode]::AntiAlias
    $g.TextRenderingHint = [System.Drawing.Text.TextRenderingHint]::AntiAliasGridFit
    $g.Clear([System.Drawing.Color]::Transparent)

    $m = [double]$size * 0.035
    $d = [double]$size - 2.0 * $m
    $bg = New-Object System.Drawing.SolidBrush([System.Drawing.Color]::FromArgb(255, 11, 61, 46))
    $g.FillEllipse($bg, [float]$m, [float]$m, [float]$d, [float]$d)

    $gold = [System.Drawing.Color]::FromArgb(255, 212, 175, 55)
    $ringWidth = [float]([double]$size * 0.055)
    if ($ringWidth -lt 1.0) { $ringWidth = 1.0 }
    $ring = New-Object System.Drawing.Pen($gold, $ringWidth)
    $g.DrawEllipse($ring, [float]([double]$size * 0.095), [float]([double]$size * 0.095),
        [float]([double]$size * 0.81), [float]([double]$size * 0.81))

    if ($size -ge 48) {
        $inner = New-Object System.Drawing.Pen([System.Drawing.Color]::FromArgb(150, 245, 236, 210), [float]([double]$size * 0.016))
        $g.DrawEllipse($inner, [float]([double]$size * 0.19), [float]([double]$size * 0.19),
            [float]([double]$size * 0.62), [float]([double]$size * 0.62))
        $inner.Dispose()
    }

    $fontSize = [float]([double]$size * 0.46)
    $font = New-Object System.Drawing.Font("Segoe UI Symbol", $fontSize, [System.Drawing.FontStyle]::Bold, [System.Drawing.GraphicsUnit]::Pixel)
    $fmt = New-Object System.Drawing.StringFormat
    $fmt.Alignment = [System.Drawing.StringAlignment]::Center
    $fmt.LineAlignment = [System.Drawing.StringAlignment]::Center
    $rect = New-Object System.Drawing.RectangleF(0, [float](-[double]$size * 0.03), [float]$size, [float]$size)
    $cream = New-Object System.Drawing.SolidBrush([System.Drawing.Color]::FromArgb(255, 245, 236, 210))
    $g.DrawString([string][char]0x2660, $font, $cream, $rect, $fmt)

    $ms = New-Object System.IO.MemoryStream
    $bmp.Save($ms, [System.Drawing.Imaging.ImageFormat]::Png)
    [void]$frames.Add($ms.ToArray())

    $ms.Dispose()
    $cream.Dispose()
    $fmt.Dispose()
    $font.Dispose()
    $ring.Dispose()
    $bg.Dispose()
    $g.Dispose()
    $bmp.Dispose()
}

$outputDir = Split-Path -Parent $OutputPath
if (-not (Test-Path $outputDir)) {
    New-Item -ItemType Directory -Path $outputDir | Out-Null
}

$stream = [System.IO.File]::Create($OutputPath)
$writer = New-Object System.IO.BinaryWriter($stream)
try {
    $writer.Write([UInt16]0)
    $writer.Write([UInt16]1)
    $writer.Write([UInt16]$sizes.Count)

    $offset = 6 + 16 * $sizes.Count
    for ($i = 0; $i -lt $sizes.Count; $i++) {
        $size = $sizes[$i]
        $dim = if ($size -ge 256) { 0 } else { $size }
        $writer.Write([Byte]$dim)
        $writer.Write([Byte]$dim)
        $writer.Write([Byte]0)
        $writer.Write([Byte]0)
        $writer.Write([UInt16]1)
        $writer.Write([UInt16]32)
        $writer.Write([UInt32]$frames[$i].Length)
        $writer.Write([UInt32]$offset)
        $offset += $frames[$i].Length
    }
    for ($i = 0; $i -lt $sizes.Count; $i++) {
        $writer.Write([Byte[]]$frames[$i])
    }
}
finally {
    $writer.Close()
    $stream.Close()
}

Write-Host "已生成图标: $OutputPath"
