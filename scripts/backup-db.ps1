param(
    [string]$BackupDir = "./backups"
)

$ErrorActionPreference = "Stop"

if (-not (Test-Path $BackupDir)) {
    New-Item -ItemType Directory -Path $BackupDir -Force | Out-Null
}

$stamp = (Get-Date).ToUniversalTime().ToString("yyyyMMddTHHmmssZ")
$outFile = Join-Path $BackupDir "bolibazz-$stamp.sql.gz"
$dbUser = if ($env:BOLIBAZZ_DB_USER) { $env:BOLIBAZZ_DB_USER } else { "bolibazz" }

$rawSql = & docker compose exec -T db pg_dump -U $dbUser -d bolibazz --clean --if-exists
if ($LASTEXITCODE -ne 0) {
    throw "pg_dump failed with exit code $LASTEXITCODE"
}

$sqlText = ($rawSql -join "`n") + "`n"
$bytes = [System.Text.Encoding]::UTF8.GetBytes($sqlText)
$fs = [System.IO.File]::Create($outFile)
try {
    $gz = New-Object System.IO.Compression.GZipStream($fs, [System.IO.Compression.CompressionLevel]::Optimal)
    try {
        $gz.Write($bytes, 0, $bytes.Length)
    } finally {
        $gz.Dispose()
    }
} finally {
    $fs.Dispose()
}

Write-Output "Backup written to $outFile"
