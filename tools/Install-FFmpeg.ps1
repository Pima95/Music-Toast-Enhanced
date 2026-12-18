# SPDX-License-Identifier: Apache-2.0
# Explicit Windows setup; does not run from the mod or automatically during a build.
param(
    [string]$GameDirectory = (Join-Path $env:APPDATA '.minecraft'),
    [string]$FfmpegPath
)
$ErrorActionPreference = 'Stop'
$game = [IO.Path]::GetFullPath($GameDirectory)
$dest = Join-Path $game 'tools'
$target = Join-Path $dest 'ffmpeg.exe'

function Find-FFmpeg {
    if ($FfmpegPath) {
        if (-not (Test-Path -LiteralPath $FfmpegPath -PathType Leaf)) {
            throw "Specified FFmpeg executable not found: $FfmpegPath"
        }
        return (Get-Item -LiteralPath $FfmpegPath).FullName
    }
    if (Test-Path -LiteralPath $target -PathType Leaf) { return $target }
    $cmd = Get-Command ffmpeg.exe -CommandType Application -ErrorAction SilentlyContinue
    if ($cmd) { return $cmd.Source }
    if ($env:LOCALAPPDATA) {
        $link = Join-Path $env:LOCALAPPDATA 'Microsoft\WinGet\Links\ffmpeg.exe'
        if (Test-Path -LiteralPath $link -PathType Leaf) { return $link }
        $packages = Join-Path $env:LOCALAPPDATA 'Microsoft\WinGet\Packages'
        if (Test-Path -LiteralPath $packages -PathType Container) {
            $exe = Get-ChildItem -LiteralPath $packages -Directory -Filter 'Gyan.FFmpeg*' |
                ForEach-Object { Get-ChildItem -LiteralPath $_.FullName -Recurse -File -Filter ffmpeg.exe -ErrorAction SilentlyContinue } |
                Select-Object -First 1
            if ($exe) { return $exe.FullName }
        }
    }
    return $null
}

function Invoke-CodecCheck([string]$Executable) {
    $temp = Join-Path ([IO.Path]::GetTempPath()) ('mte-codecs-' + [Guid]::NewGuid().ToString('N'))
    New-Item -ItemType Directory -Path $temp | Out-Null
    try {
        foreach ($ext in @('mp3', 'mp4', 'mov')) {
            $inputFile = Join-Path $temp ("test source." + $ext)
            $outputFile = Join-Path $temp ("test result " + $ext + ".wav")
            $codec = if ($ext -eq 'mp3') { 'libmp3lame' } else { 'aac' }
            & $Executable -nostdin -hide_banner -loglevel error -y -f lavfi -i 'sine=frequency=440:duration=1.5' -c:a $codec $inputFile
            if ($LASTEXITCODE -ne 0) { throw "FFmpeg cannot generate $ext test media." }
            & $Executable -nostdin -loglevel error -y -hwaccel none -threads 1 -protocol_whitelist 'file,pipe' -i $inputFile -map '0:a:0' -vn -sn -dn -ac 2 -ar 44100 -c:a pcm_s16le -threads 1 -fflags +bitexact -f wav $outputFile
            if ($LASTEXITCODE -ne 0 -or -not (Test-Path -LiteralPath $outputFile -PathType Leaf)) {
                throw "FFmpeg cannot convert $ext to PCM WAV."
            }
            if ((Get-Item -LiteralPath $outputFile).Length -le 44) { throw "Empty PCM WAV output for $ext." }
            & $Executable -nostdin -loglevel error -xerror -i $outputFile -map '0:a:0' -f null -
            if ($LASTEXITCODE -ne 0) { throw "FFmpeg cannot decode the resulting WAV for $ext." }
            Write-Host "PASS: $ext -> PCM WAV"
        }
    } finally {
        Remove-Item -LiteralPath $temp -Recurse -Force -ErrorAction SilentlyContinue
    }
}

Write-Host "Minecraft instance: $game"
Write-Host "Required decoder path: $target"
$exe = Find-FFmpeg
if (-not $exe) {
    if (-not (Get-Command winget.exe -ErrorAction SilentlyContinue)) {
        throw 'WinGet not available. Install a Windows build from https://ffmpeg.org/download.html and run again with -FfmpegPath.'
    }
    & winget.exe install --id Gyan.FFmpeg --exact --source winget
    $installCode = $LASTEXITCODE
    $exe = Find-FFmpeg
    if (-not $exe) {
        throw "FFmpeg not found after WinGet (exit $installCode). Check installation or supply -FfmpegPath with the full executable path."
    }
}
Write-Host "Found FFmpeg: $exe"
& $exe -version
if ($LASTEXITCODE -ne 0) { throw 'FFmpeg executable cannot run.' }
Invoke-CodecCheck $exe
New-Item -ItemType Directory -Force -Path $dest | Out-Null
if (-not [string]::Equals([IO.Path]::GetFullPath($exe), $target, [StringComparison]::OrdinalIgnoreCase)) {
    Copy-Item -LiteralPath $exe -Destination $target -Force
    # The copied executable itself must work, including any external DLL requirements.
    Invoke-CodecCheck $target
}
Write-Host "FFmpeg available to Music Toast Enhanced: $target"
Write-Host 'All three codec checks passed. Restart Minecraft or press Done in Music Packs to retry selected tracks.'
