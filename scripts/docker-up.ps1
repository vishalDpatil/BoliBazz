$ErrorActionPreference = "Stop"
docker compose up --build -d @args
exit $LASTEXITCODE
