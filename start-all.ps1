# 一键启动：Docker 依赖服务 → 后端 8080 → Agent 8000 → 前端 5173
# 用法：右键「使用 PowerShell 运行」，或在 PowerShell 里执行  .\start-all.ps1
# 说明：三端各开一个独立窗口，日志可直接看到；脚本只负责拉起与探活，不阻塞终端。

$ErrorActionPreference = 'Continue'
$Repo = Split-Path -Parent $MyInvocation.MyCommand.Path
$JavaHome = 'D:\develop'          # 本机 JDK 17；换机器时改这一行即可

# 端口是否已有服务在听：脚本要可重复执行，已在跑的服务一律跳过，避免重复拉起撞端口
# 用 Get-NetTCPConnection 而不是 TcpClient 连接：vite 只监听 IPv6 的 ::1，
# 而 PowerShell 里 new TcpClient() 默认只走 IPv4，会误判前端没起来
function Test-Listening {
    param([int]$Port)
    $conns = Get-NetTCPConnection -LocalPort $Port -State Listen -ErrorAction SilentlyContinue
    return [bool]$conns
}

function Wait-Port {
    param([int]$Port, [string]$Name, [int]$TimeoutSec = 120)
    $deadline = (Get-Date).AddSeconds($TimeoutSec)
    while ((Get-Date) -lt $deadline) {
        if (Test-Listening -Port $Port) {
            Write-Host ("  [OK]   {0,-10} {1}" -f $Name, $Port) -ForegroundColor Green
            return $true
        }
        Start-Sleep -Seconds 2
    }
    Write-Host ("  [FAIL] {0,-10} {1} 超时" -f $Name, $Port) -ForegroundColor Red
    return $false
}

Write-Host "`n=== 1/4 检查 Docker 引擎 ===" -ForegroundColor Cyan
docker ps *> $null
if ($LASTEXITCODE -ne 0) {
    Write-Host "  Docker 未就绪，尝试启动 Docker Desktop…" -ForegroundColor Yellow
    $exe = 'C:\Program Files\Docker\Docker\Docker Desktop.exe'
    if (Test-Path $exe) { Start-Process $exe }
    $ready = $false
    for ($i = 0; $i -lt 36; $i++) {
        Start-Sleep -Seconds 5
        docker ps *> $null
        if ($LASTEXITCODE -eq 0) { $ready = $true; break }
    }
    if (-not $ready) {
        Write-Host "  Docker 引擎 3 分钟内未就绪。" -ForegroundColor Red
        Write-Host "  请在托盘图标里点 Restart，或手动打开 Docker Desktop 后重跑本脚本。" -ForegroundColor Red
        exit 1
    }
}
Write-Host "  Docker 引擎正常" -ForegroundColor Green

Write-Host "`n=== 2/4 启动 MySQL / Redis ===" -ForegroundColor Cyan
Push-Location $Repo
docker compose up -d
Pop-Location
if (-not (Wait-Port -Port 3307 -Name 'MySQL')) { exit 1 }
# 宿主机 6379 常被别的 Redis 占用，容器映射到 6380（见 docker-compose.yml）
[void](Wait-Port -Port 6380 -Name 'Redis' -TimeoutSec 30)

Write-Host "`n=== 3/4 启动三端（各开一个窗口）===" -ForegroundColor Cyan
Write-Host "  已在监听的服务会跳过；要重启请先执行 .\stop-all.ps1" -ForegroundColor DarkGray

# 后端 8080
if (Test-Listening -Port 8080) {
    Write-Host "  [SKIP] 后端     8080 已在运行" -ForegroundColor DarkGray
} else {
    if (-not (Test-Path (Join-Path $JavaHome 'bin\java.exe'))) {
        Write-Host "  警告：$JavaHome 下没找到 JDK，后端窗口可能启动失败" -ForegroundColor Yellow
    }
    Start-Process powershell -ArgumentList '-NoExit', '-Command',
        "`$env:JAVA_HOME='$JavaHome'; Set-Location '$Repo\backend'; .\mvnw.cmd spring-boot:run"
}

# Agent 8000
if (Test-Listening -Port 8000) {
    Write-Host "  [SKIP] Agent    8000 已在运行" -ForegroundColor DarkGray
} else {
    Start-Process powershell -ArgumentList '-NoExit', '-Command',
        "Set-Location '$Repo\agent-service'; & .\.venv\Scripts\python.exe -m uvicorn app.main:app --host 127.0.0.1 --port 8000"
}

# 前端：vite 端口被占会自动顺延，所以先在 5173~5175 里找已在听的那个
$frontPort = $null
foreach ($p in 5173, 5174, 5175) {
    if (Test-Listening -Port $p) { $frontPort = $p; break }
}
if ($frontPort) {
    Write-Host ("  [SKIP] 前端     {0} 已在运行" -f $frontPort) -ForegroundColor DarkGray
} else {
    # 前端直接用 node 跑 vite：不依赖 npm.ps1 的执行策略，也不会被 cmd 调用限制影响
    # 优先用标准安装路径：受限终端里 Get-Command node 可能解析到别的同名程序
    $nodeExe = 'C:\Program Files\nodejs\node.exe'
    if (-not (Test-Path $nodeExe)) {
        $nodeExe = (Get-Command node -ErrorAction SilentlyContinue).Source
    }
    if (Test-Path $nodeExe) {
        Write-Host "  node: $nodeExe"
        # 直接起 node 进程（不再套一层 powershell），日志落到 frontend\dev.log
        Start-Process -FilePath $nodeExe `
            -ArgumentList 'node_modules\vite\bin\vite.js' `
            -WorkingDirectory "$Repo\frontend" `
            -RedirectStandardOutput "$Repo\frontend\dev.log" `
            -RedirectStandardError "$Repo\frontend\dev.err.log" `
            -WindowStyle Hidden
    } else {
        Write-Host "  未找到 node，前端未启动（请先安装 Node 18+）" -ForegroundColor Red
    }
}

Write-Host "`n=== 4/4 等待服务就绪 ===" -ForegroundColor Cyan
$ok = $true
if (-not (Wait-Port -Port 8080 -Name 'Backend' -TimeoutSec 240)) { $ok = $false }
if (-not (Wait-Port -Port 8000 -Name 'Agent' -TimeoutSec 120)) { $ok = $false }

# vite 遇到 5173 被占用会自动顺延，所以 5173~5175 任一听懂就算就绪
if ($frontPort) {
    [void](Wait-Port -Port $frontPort -Name 'Frontend' -TimeoutSec 10)
} else {
    foreach ($port in 5173, 5174, 5175) {
        if (Wait-Port -Port $port -Name 'Frontend' -TimeoutSec 60) { $frontPort = $port; break }
    }
}
if (-not $frontPort) { $ok = $false } else { $frontUrl = "http://localhost:$frontPort" }

if (-not $ok) {
    Write-Host "`n有服务未就绪，请看对应窗口的日志。" -ForegroundColor Red
    exit 1
}

try {
    $health = Invoke-RestMethod -Uri 'http://127.0.0.1:8080/api/v1/system/health' -TimeoutSec 10
    $agent = Invoke-RestMethod -Uri 'http://127.0.0.1:8000/health' -TimeoutSec 10
    Write-Host ("`n后端 {0} · Agent {1}（{2} 个工具）" -f $health.data.status, $agent.status, $agent.tools) -ForegroundColor Gray
} catch {
    Write-Host "`n探活接口暂时读不到，但端口已在监听，可忽略。" -ForegroundColor Yellow
}

Write-Host "`n=== 就绪 ===" -ForegroundColor Cyan
Write-Host "  前端    $frontUrl        （admin / 123456）"
Write-Host "  后端    http://localhost:8080/api/v1/system/health"
Write-Host "  Agent   http://localhost:8000/health"
Write-Host "  知识库  http://localhost:5173/system/kb"
Write-Host "`n停止：.\stop-all.ps1`n" -ForegroundColor Gray
