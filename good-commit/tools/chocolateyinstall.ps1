$ErrorActionPreference = 'Stop'
$toolsDir   = "$(Split-Path -parent $MyInvocation.MyCommand.Definition)"
$url        = 'https://github.com/Gukkey/good-commit-cli/releases/download/v2.1.0/good-commit-cli.exe'
$packageArgs = @{
  packageName   = $env:ChocolateyPackageName
  url           = $url
  file          = Join-Path $toolsDir 'good-commit.exe'
  checksum      = '34902147267864334a270517bcc8defa4eed1d56c722b5b88be09379a6897093'
  checksumType  = 'sha256'
}

Get-ChocolateyWebFile @packageArgs