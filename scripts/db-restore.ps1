# 用途：用 .data/dump 下的 dump 覆盖恢复 tp_dev（会先 DROP 库，属破坏性操作）
# 用法：.\scripts\db-restore.ps1            # 自动选最新的 dump，交互确认
#       .\scripts\db-restore.ps1 -Force    # 跳过确认
#       .\scripts\db-restore.ps1 -DumpFile .data\dump\tp_dev-20261029-095325.sql
param(
    [string]$DumpFile  = "",
    [string]$Container = "tp-mysql",
    [string]$User      = "root",
    [string]$Password  = "123456",
    [switch]$Force
)

$ErrorActionPreference = "Stop"

if (-not $DumpFile) {
    $dumpDir = Join-Path $PSScriptRoot "..\.data\dump"
    $latest = Get-ChildItem $dumpDir -Filter "tp_dev-*.sql" -ErrorAction SilentlyContinue |
        Sort-Object LastWriteTime -Descending | Select-Object -First 1
    if (-not $latest) { throw "no dump found under $dumpDir. Run scripts\db-dump.ps1 first." }
    $DumpFile = $latest.FullName
}
if (-not (Test-Path $DumpFile)) { throw "dump file not found: $DumpFile" }

if (-not $Force) {
    Write-Host "WARNING: this will DROP database tp_dev and re-import:"
    Write-Host "  $DumpFile"
    $answer = Read-Host "Type YES to continue"
    if ($answer -ne "YES") { Write-Host "aborted"; exit 1 }
}

if (-not (docker ps --filter "name=$Container" --format "{{.Names}}")) {
    throw "container '$Container' is not running. Start it with: docker compose up -d mysql"
}

$remote = "/tmp/restore-" + (Get-Date -Format "yyyyMMdd-HHmmss") + ".sql"
Write-Host "copying dump into container ..."
docker cp $DumpFile "${Container}:$remote" | Out-Null

Write-Host "importing (DROP DATABASE + recreate) ..."
docker exec $Container sh -c "mysql -u$User -p$Password --default-character-set=utf8mb4 < $remote"
if ($LASTEXITCODE -ne 0) { throw "import failed (exit=$LASTEXITCODE), remote file kept at $remote" }

docker exec $Container rm -f $remote | Out-Null
Write-Host "restore ok: tp_dev"
Write-Host "note: backend keeps its connection pool; restart it if the UI shows stale data."
