# 用途：把 tp_dev 全库导出到 .data/dump/tp_dev-<时间戳>.sql
# 产物含 DROP DATABASE，可直接用于 db-restore.ps1 覆盖恢复
# 注意：dump 内含 llm_config 的明文 api_key，.data/ 已在 .gitignore 中，不要提交
param(
    [string]$Container = "tp-mysql",
    [string]$Database  = "tp_dev",
    [string]$User      = "root",
    [string]$Password  = "123456",
    [string]$OutDir    = (Join-Path $PSScriptRoot "..\.data\dump")
)

$ErrorActionPreference = "Stop"

if (-not (docker ps --filter "name=$Container" --format "{{.Names}}")) {
    throw "container '$Container' is not running. Start it with: docker compose up -d mysql"
}

New-Item -ItemType Directory -Force $OutDir | Out-Null
$stamp = Get-Date -Format "yyyyMMdd-HHmmss"
$name = "$Database-$stamp.sql"
$remote = "/tmp/$name"

Write-Host "dumping $Database from $Container ..."
docker exec $Container sh -c "mysqldump -u$User -p$Password --databases $Database --single-transaction --routines --events --add-drop-database --add-drop-table --default-character-set=utf8mb4 > $remote"
if ($LASTEXITCODE -ne 0) { throw "mysqldump failed (exit=$LASTEXITCODE)" }

docker cp "${Container}:$remote" (Join-Path $OutDir $name) | Out-Null
docker exec $Container rm -f $remote | Out-Null

$file = Get-Item (Join-Path $OutDir $name)
Write-Host ("backup ok: {0} ({1:N1} MB)" -f $file.FullName, ($file.Length / 1MB))
