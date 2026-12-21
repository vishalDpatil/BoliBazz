$ErrorActionPreference = "Stop"
& "$PSScriptRoot\..\mvnw.cmd" -B verify @args
exit $LASTEXITCODE
