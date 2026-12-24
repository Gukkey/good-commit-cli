param(
    [Parameter(Mandatory = $true)]
    [string]$Version
)

$ErrorActionPreference = 'Stop'

# Bumps the project version in pom.xml, then builds the shaded jar and the .exe (launch4j).
mvn versions:set "-DnewVersion=$Version" clean package