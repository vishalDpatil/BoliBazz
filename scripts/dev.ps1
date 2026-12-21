$ErrorActionPreference = "Stop"
& "$PSScriptRoot\..\mvnw.cmd" -pl app spring-boot:test-run
exit $LASTEXITCODE
