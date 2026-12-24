$ErrorActionPreference = 'Stop'
$toolsDir   = "$(Split-Path -parent $MyInvocation.MyCommand.Definition)"
$url        = 'https://github.com/Gukkey/good-commit-cli/releases/download/vmain/good-commit-cli.exe'
$packageArgs = @{
  packageName   = $env:ChocolateyPackageName
  url           = $url
  file          = Join-Path $toolsDir 'good-commit.exe'
  checksum      = 'c8d75005aa38e87c1ab63dc4b1bb929a301f148ff25d7171e6094bd02682cb95'
  checksumType  = 'sha256'
}

Get-ChocolateyWebFile @packageArgs
