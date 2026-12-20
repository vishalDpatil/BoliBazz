param(
    [Parameter(Mandatory = $true, Position = 0)]
    [string]$BackupFile
)

$ErrorActionPreference = "Stop"

if (-not (Test-Path $BackupFile)) {
    throw "Backup file not found: $BackupFile"
}

$dbUser = if ($env:BOLIBAZZ_DB_USER) { $env:BOLIBAZZ_DB_USER } else { "bolibazz" }

$fs = [System.IO.File]::OpenRead((Resolve-Path $BackupFile))
try {
    $gz = New-Object System.IO.Compression.GZipStream($fs, [System.IO.Compression.CompressionMode]::Decompress)
    $sr = New-Object System.IO.StreamReader($gz, [System.Text.Encoding]::UTF8)
    try {
        $sqlText = $sr.ReadToEnd()
    } finally {
        $sr.Dispose()
        $gz.Dispose()
    }
} finally {
    $fs.Dispose()
}

$sqlText | & docker compose exec -T db psql -U $dbUser -d bolibazz -v ON_ERROR_STOP=1
if ($LASTEXITCODE -ne 0) {
    throw "psql restore failed with exit code $LASTEXITCODE"
}

Write-Output "Restored database from $BackupFile"
