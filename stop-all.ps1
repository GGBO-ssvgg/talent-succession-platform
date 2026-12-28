# 一键停止：三端进程（按端口）→ Docker 依赖服务（保留数据卷）
# 用法：.\stop-all.ps1        只停三端
#       .\stop-all.ps1 -WithDb  连 MySQL/Redis 一起停

param([switch]$WithDb)

$ErrorActionPreference = 'Continue'
$Repo = Split-Path -Parent $MyInvocation.MyCommand.Path

Write-Host "`n=== 停止三端进程 ===" -ForegroundColor Cyan
$targets = @(
    @{ Port = 5173; Name = '前端' },
    @{ Port = 8000; Name = 'Agent' },
    @{ Port = 8080; Name = '后端' }
)

foreach ($t in $targets) {
    $conns = Get-NetTCPConnection -LocalPort $t.Port -State Listen -ErrorAction SilentlyContinue
    if (-not $conns) {
        Write-Host ("  [SKIP] {0,-8} {1} 未在运行" -f $t.Name, $t.Port) -ForegroundColor DarkGray
        continue
    }
    $pids = $conns | Select-Object -ExpandProperty OwningProcess -Unique
    foreach ($procId in $pids) {
        try {
            Stop-Process -Id $procId -Force -ErrorAction Stop
            Write-Host ("  [OK]   {0,-8} 端口 {1} 已停止（PID {2}）" -f $t.Name, $t.Port, $procId) -ForegroundColor Green
        } catch {
            Write-Host ("  [FAIL] {0,-8} 端口 {1} 停止失败：{2}" -f $t.Name, $t.Port, $_.Exception.Message) -ForegroundColor Red
        }
    }
}

if ($WithDb) {
    Write-Host "`n=== 停止 MySQL / Redis（保留数据）===" -ForegroundColor Cyan
    Push-Location $Repo
    docker compose stop
    Pop-Location
} else {
    Write-Host "`nMySQL / Redis 仍在运行。如需一并停止：.\stop-all.ps1 -WithDb" -ForegroundColor Gray
}

Write-Host ""
