$ErrorActionPreference = 'Stop'
$toolsDir   = "$(Split-Path -parent $MyInvocation.MyCommand.Definition)"
$url        = 'https://github.com/Gukkey/good-commit-cli/releases/download/v2.0.0/good-commit-cli.exe'
$packageArgs = @{
  packageName   = $env:ChocolateyPackageName
  url           = $url
  file          = Join-Path $toolsDir 'good-commit-cli.exe'
  checksum      = 'de0a388055b3f90b69544dd497550ce336e660445c5eacfea6badb6f4ada7e8a'
  checksumType  = 'sha256'
}

Get-ChocolateyWebFile @packageArgs
