# SPDX-License-Identifier: Apache-2.0
# Read-only comparison against Maven Central's HTTPS checksum sidecars.
# A matching sidecar is not an independently trusted publisher signature.
[CmdletBinding()]
param([string]$ReportPath = (Join-Path $PWD 'decoder-publisher-check.tsv'))
$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
$manifest = Join-Path $root 'common/src/main/resources/mte-decoder/archive-sha256.properties'
$base = 'https://repo.maven.apache.org/maven2/org/bytedeco/ffmpeg/8.1.2-1.5.14/'
$expectedNames = @('windows-x86_64','linux-x86_64','linux-arm64','macosx-x86_64','macosx-arm64') |
    ForEach-Object { "ffmpeg-8.1.2-1.5.14-$_.jar" }
$baseline = @{}
foreach ($line in (Get-Content -LiteralPath $manifest)) {
    if ($line -match '^\s*(#.*)?$') { continue }
    if ($line -notmatch '^(ffmpeg-8\.1\.2-1\.5\.14-[a-z0-9_\-]+\.jar)=([a-f0-9]{64})$') {
        throw 'Invalid checksum baseline entry'
    }
    $name = $Matches[1]; $hash = $Matches[2]
    if ($baseline.ContainsKey($name) -or $name -notin $expectedNames) { throw 'Unexpected checksum baseline entry' }
    $baseline[$name] = $hash
}
if ($baseline.Count -ne 5) { throw 'Incomplete checksum baseline' }
$rows = foreach ($name in $expectedNames) {
    $observed = $baseline[$name]
    $published = ''
    $status = 'UNAVAILABLE'
    try {
        $response = Invoke-WebRequest -UseBasicParsing -Uri ($base + $name + '.sha256') -TimeoutSec 20 -MaximumRedirection 0
        $body = ([string]$response.Content).Trim()
        if ($body -match '^([a-fA-F0-9]{64})(?:[ \t]+[^\r\n]+)?$') {
            $published = $Matches[1].ToLowerInvariant()
            $status = if ($published -eq $observed) { 'MATCH' } else { 'MISMATCH' }
        } else { $status = 'INVALID_RESPONSE' }
    } catch { $status = 'UNAVAILABLE' }
    [pscustomobject]@{ archive = $name; baseline_sha256 = $observed; maven_https_sha256 = $published; status = $status }
}
$rows | Export-Csv -LiteralPath $ReportPath -Delimiter "`t" -NoTypeInformation -Encoding UTF8
$rows | Format-Table archive,status -AutoSize
Write-Host "Report: $ReportPath"
if (@($rows | Where-Object { $_.status -eq 'MISMATCH' }).Count -gt 0) {
    throw 'Checksum mismatch: do not update the baseline or use the affected decoder until reviewed.'
}
if (@($rows | Where-Object { $_.status -ne 'MATCH' }).Count -gt 0) {
    Write-Warning 'Comparison incomplete. Missing/invalid sidecars are not a successful verification.'
} else {
    Write-Host 'All five sidecars match the recorded baseline. Publisher signatures and exact native advisories still require review.'
}
