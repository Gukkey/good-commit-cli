$ErrorActionPreference = 'Stop'
$toolsDir   = "$(Split-Path -parent $MyInvocation.MyCommand.Definition)"
$url        = 'https://github.com/Gukkey/good-commit-cli/releases/download/v1.1.1/good-commit-cli.exe'
$packageArgs = @{
  packageName   = $env:ChocolateyPackageName
  url           = $url
  file          = Join-Path $toolsDir 'good-commit-cli.exe'
  checksum      = '997b21c5229df1b6330122a6d32aa6087e35af0833ee873dadab1b97ba6dc6d1'
  checksumType  = 'sha256'
}

Get-ChocolateyWebFile @packageArgs
