# 端到端测试：启动独立 e2e 后端（zhixuan_test 库 + 种子数据），再跑 Playwright（含真实浏览器）
param(
  [int]$Port = 8080,
  [string]$DbUrl = 'jdbc:postgresql://127.0.0.1:5432/zhixuan_test',
  [string]$DbUser = 'zhixuan',
  [string]$DbPassword = 'zhixuan',
  [string]$AuthorPassword = 'e2e-passphrase',
  [string]$TestPath = '',
  [switch]$ResetDatabase
)
$ErrorActionPreference = 'Stop'
$repo = Split-Path -Parent $PSScriptRoot
$backend = Join-Path $repo 'backend'

if ($ResetDatabase) {
  if (-not $env:PGPASSWORD_ADMIN) {
    throw '重置数据库需要管理员口令：先设置 $env:PGPASSWORD_ADMIN 再重跑。'
  }
  $psql = (Get-Command psql).Source
  $env:PGPASSWORD = $env:PGPASSWORD_ADMIN
  try {
    & $psql -w -h 127.0.0.1 -U postgres -c "drop database if exists zhixuan_test with (force)"
    & $psql -w -h 127.0.0.1 -U postgres -c "create database zhixuan_test owner $DbUser"
  }
  finally {
    Remove-Item Env:PGPASSWORD -ErrorAction SilentlyContinue
  }
}

Push-Location $backend
try {
  & .\mvnw.cmd -q -DskipTests package
}
finally {
  Pop-Location
}

$env:ZX_PORT = "$Port"
$env:ZX_DB_URL = $DbUrl
$env:ZX_DB_USER = $DbUser
$env:ZX_DB_PASSWORD = $DbPassword
$env:ZX_AUTHOR_PASSWORD = $AuthorPassword
$env:ZX_SECURE_COOKIES = 'false'
$env:ZX_BACKUP_ENABLED = 'true'
$env:ZX_BACKUP_DIR = './target/e2e-backups'

$stdout = Join-Path $repo 'logs/e2e-backend.log'
$stderr = Join-Path $repo 'logs/e2e-backend.err.log'
$jar = Join-Path $backend 'studio-runtime/target/studio-0.0.1-SNAPSHOT.jar'
$backendProcess = Start-Process -FilePath 'java' -PassThru -WindowStyle Hidden -WorkingDirectory $backend `
  -ArgumentList @('-jar', $jar, '--spring.profiles.active=e2e') `
  -RedirectStandardOutput $stdout -RedirectStandardError $stderr

$alive = $false
for ($i = 0; $i -lt 60; $i++) {
  Start-Sleep -Seconds 1
  try {
    $probe = Invoke-WebRequest -Uri "http://127.0.0.1:$Port/api/v1/health" -UseBasicParsing -TimeoutSec 2
    if ($probe.StatusCode -eq 200) { $alive = $true; break }
  } catch { }
}
if (-not $alive) {
  Stop-Process -Id $backendProcess.Id -Force -ErrorAction SilentlyContinue
  throw "后端启动失败，查看 $stdout 与 $stderr"
}

$env:E2E_API_URL = "http://127.0.0.1:$Port/api/v1"
$env:ZX_AUTHOR_USERNAME = 'author'
$env:ZX_AUTHOR_PASSWORD = $AuthorPassword
Push-Location (Join-Path $repo 'frontend')
try {
  $playwrightArgs = @('playwright', 'test', '--project=chromium', '--reporter=list')
  if ($TestPath) { $playwrightArgs += $TestPath }
  & npx @playwrightArgs
}
finally {
  Pop-Location
  Stop-Process -Id $backendProcess.Id -Force -ErrorAction SilentlyContinue
}
