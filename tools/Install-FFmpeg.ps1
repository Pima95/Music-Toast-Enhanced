# SPDX-License-Identifier: Apache-2.0
# Run explicitly from PowerShell. Uses the user's WinGet installation; no auto-download by the mod.
param([string]$GameDirectory = (Join-Path $env:APPDATA '.minecraft'))
$ErrorActionPreference = 'Stop'
function Find-FFmpeg {
    $cmd = Get-Command ffmpeg.exe -CommandType Application -ErrorAction SilentlyContinue
    if ($cmd) { return $cmd.Source }
    $link = Join-Path $env:LOCALAPPDATA 'Microsoft\WinGet\Links\ffmpeg.exe'
    if (Test-Path -LiteralPath $link) { return $link }
    $packages = Join-Path $env:LOCALAPPDATA 'Microsoft\WinGet\Packages'
    if (Test-Path -LiteralPath $packages) {
        $exe = Get-ChildItem -LiteralPath $packages -Directory -Filter 'Gyan.FFmpeg*' |
            ForEach-Object { Get-ChildItem -LiteralPath $_.FullName -Recurse -File -Filter ffmpeg.exe -ErrorAction SilentlyContinue } |
            Select-Object -First 1
        if ($exe) { return $exe.FullName }
    }
    return $null
}
$exe = Find-FFmpeg
if (-not $exe) {
    if (-not (Get-Command winget.exe -ErrorAction SilentlyContinue)) {
        throw 'WinGet not available. Install a Windows build from https://ffmpeg.org/download.html'
    }
    & winget.exe install --id Gyan.FFmpeg --exact --source winget
    $exe = Find-FFmpeg
    if (-not $exe) { throw 'FFmpeg not found after WinGet. Open a new terminal or install manually.' }
}
$encoders = & $exe -hide_banner -encoders 2>&1 | Out-String
if ($LASTEXITCODE -ne 0 -or $encoders -notmatch '\blibvorbis\b') { throw 'FFmpeg lacks the libvorbis encoder.' }
$game = [IO.Path]::GetFullPath($GameDirectory)
$dest = Join-Path $game 'tools'
New-Item -ItemType Directory -Force -Path $dest | Out-Null
$target = Join-Path $dest 'ffmpeg.exe'
if ([IO.Path]::GetFullPath($exe) -ne $target) {
    Copy-Item -LiteralPath $exe -Destination $target -Force
}
& $target -version
if ($LASTEXITCODE -ne 0) { throw 'Portable FFmpeg failed. Use the original installed executable via the JVM override.' }
Write-Host "FFmpeg available to Music Toast Enhanced: $target"
Write-Host "Restart Minecraft or open Music Packs and press Done to retry failed tracks."
