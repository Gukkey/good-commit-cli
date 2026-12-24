param(
    [Parameter(Mandatory = $true)]
    [string]$Version
)

$ErrorActionPreference = 'Stop'

$root = Split-Path -Parent $PSScriptRoot

# Compute checksum of the freshly built exe.
$exe = Join-Path $root "target\good-commit-cli.exe"
if (-not (Test-Path $exe)) {
    throw "Built exe not found at $exe. Run 'mvn clean package' (or scripts\build.ps1) first."
}
$hash = (Get-FileHash -Path $exe -Algorithm SHA256).Hash.ToLower()

# 1. nuspec version
$nuspec = Join-Path $root "good-commit\good-commit.nuspec"
(Set-Content $nuspec) -replace '(?<=<version>)[^<]+(?=</version>)', $Version | Set-Content $nuspec -Encoding UTF8

# 2. Chocolatey install script: versioned URL + checksum
$install = Join-Path $root "good-commit\tools\chocolateyinstall.ps1"
$content = Get-Content $install -Raw
$content = $content -replace "releases/download/v[\d.]+/good-commit-cli\.exe", "releases/download/v$Version/good-commit-cli.exe"
$content = $content -replace "checksum\s*=\s*'[0-9a-fA-F]+'", "checksum      = '$hash'"
Set-Content $install $content -NoNewline -Encoding UTF8

# 3. Scoop manifest
$manifest = Join-Path $root "releases\good-commit-cli.json"
if (Test-Path $manifest) {
    $json = Get-Content $manifest -Raw | ConvertFrom-Json
    $json.version = $Version
    $json.url = "https://github.com/Gukkey/good-commit-cli/releases/download/v$Version/good-commit-cli.exe"
    $json.hash = $hash
    ($json | ConvertTo-Json -Depth 10) | Set-Content $manifest -Encoding UTF8
}

Write-Host "Bumped to $Version (sha256: $hash)"