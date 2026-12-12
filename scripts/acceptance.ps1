# v2 全量验收：对当前已启动的本地前后端执行构建、测试、契约和浏览器验收。
# 用法：
#   $env:ZX_AUTHOR_PASSWORD = '<本地作者口令>'
#   pwsh ./scripts/acceptance.ps1
param(
  [string]$BaseUrl = 'http://127.0.0.1:5173',
  [string]$ApiBaseUrl = 'http://127.0.0.1:8080/api/v2',
  [string]$Username = 'author',
  [string]$Password = '',
  [switch]$SkipBackendTests,
  [switch]$SkipFrontendBuild,
  [switch]$SkipDockerChecks
)

$ErrorActionPreference = 'Stop'
$repo = Split-Path -Parent $PSScriptRoot
$BaseUrl = $BaseUrl.TrimEnd('/')
$ApiBaseUrl = $ApiBaseUrl.TrimEnd('/')
if ([string]::IsNullOrWhiteSpace($Password)) { $Password = $env:ZX_AUTHOR_PASSWORD }
if ([string]::IsNullOrWhiteSpace($Password)) {
  throw '请通过 -Password 或 ZX_AUTHOR_PASSWORD 提供本地作者口令，用于真实浏览器验收。'
}

function Assert-NativeSuccess([string]$Description) {
  if ($LASTEXITCODE -ne 0) { throw "$Description 失败，退出码 $LASTEXITCODE" }
}

$summary = [ordered]@{
  startedAt = (Get-Date).ToUniversalTime().ToString('o')
  baseUrl = $BaseUrl
  apiBaseUrl = $ApiBaseUrl
  backendTests = 'skipped'
  frontendBuild = 'skipped'
  playwright = 'pending'
  artifacts = 'logs/acceptance-artifacts'
  openapi = 'pending'
  deploymentConfig = 'skipped'
}

try {
  Write-Host '检查当前运行中的前后端…'
  $frontendResponse = Invoke-WebRequest -Uri $BaseUrl -UseBasicParsing -TimeoutSec 10
  if ($frontendResponse.StatusCode -ne 200) { throw "前端返回 $($frontendResponse.StatusCode)" }
  $health = Invoke-RestMethod -Uri "$ApiBaseUrl/health" -TimeoutSec 10
  if ($health.status -ne 'ok') { throw '后端健康检查未返回 ok' }
  Write-Host '运行中的前后端健康。'

  if (-not $SkipBackendTests) {
    Write-Host '运行后端全量测试…'
    Push-Location (Join-Path $repo 'backend')
    try {
      $env:ZX_DB_PASSWORD = if ($env:ZX_DB_PASSWORD) { $env:ZX_DB_PASSWORD } else { 'zhixuan' }
      & .\mvnw.cmd test
      Assert-NativeSuccess '后端测试'
    }
    finally { Pop-Location }
    $summary.backendTests = 'passed'
  }

  Push-Location (Join-Path $repo 'frontend')
  try {
    if (-not $SkipFrontendBuild) {
      Write-Host '运行前端类型检查、生产构建与单元测试…'
      & npm run build
      Assert-NativeSuccess '前端构建'
      & npm run test:unit -- --run
      Assert-NativeSuccess '前端单元测试'
      $summary.frontendBuild = 'passed'
    }

    Write-Host '校验当前 OpenAPI 契约…'
    & npx --yes @redocly/cli lint (Join-Path $repo 'docs/api/openapi.yaml')
    Assert-NativeSuccess 'OpenAPI 校验'
    $summary.openapi = 'passed'

    Write-Host '使用当前运行服务执行 Playwright v2 全量验收…'
    $env:E2E_BASE_URL = $BaseUrl
    $env:E2E_API_URL = $ApiBaseUrl
    $env:ZX_AUTHOR_USERNAME = $Username
    $env:ZX_AUTHOR_PASSWORD = $Password
    $artifactDir = Join-Path $repo 'logs/acceptance-artifacts'
    New-Item -ItemType Directory -Force -Path $artifactDir | Out-Null
    $env:ACCEPTANCE_ARTIFACTS_DIR = $artifactDir
    & npx playwright test --project=chromium --reporter=list
    Assert-NativeSuccess 'Playwright 全量验收'
    $summary.playwright = 'passed'
  }
  finally { Pop-Location }

  if (-not $SkipDockerChecks) {
    Write-Host '校验生产 Compose 与 Caddy 配置…'
    & docker compose --env-file (Join-Path $repo 'deploy/.env.example') -f (Join-Path $repo 'deploy/docker-compose.prod.yml') config --quiet
    Assert-NativeSuccess '生产 Compose 配置'
    $caddyfile = Join-Path $repo 'deploy/Caddyfile'
    & docker run --rm -e SITE_ADDRESS=http://localhost -v "${caddyfile}:/etc/caddy/Caddyfile:ro" caddy:2.10-alpine caddy validate --config /etc/caddy/Caddyfile
    Assert-NativeSuccess 'Caddy 配置'
    $summary.deploymentConfig = 'passed'
  }

  if (-not (Test-Path -LiteralPath (Join-Path $repo 'docs/api/openapi.yaml'))) {
    throw '当前 OpenAPI 契约不存在。'
  }
  if (Test-Path -LiteralPath (Join-Path $repo 'docs/api/workbench-v2.openapi.yaml')) {
    throw 'v2 契约迁移后仍残留 workbench-v2.openapi.yaml。'
  }

  $summary.completedAt = (Get-Date).ToUniversalTime().ToString('o')
  $summary.result = 'passed'
  $summaryPath = Join-Path $repo 'logs/acceptance-summary.json'
  New-Item -ItemType Directory -Force -Path (Split-Path -Parent $summaryPath) | Out-Null
  $summary | ConvertTo-Json -Depth 4 | Set-Content -LiteralPath $summaryPath -Encoding utf8NoBOM
  Write-Host "v2 全量验收通过。摘要：$summaryPath"
}
catch {
  $summary.completedAt = (Get-Date).ToUniversalTime().ToString('o')
  $summary.result = 'failed'
  $summary.error = $_.Exception.Message
  $summaryPath = Join-Path $repo 'logs/acceptance-summary.json'
  New-Item -ItemType Directory -Force -Path (Split-Path -Parent $summaryPath) | Out-Null
  $summary | ConvertTo-Json -Depth 4 | Set-Content -LiteralPath $summaryPath -Encoding utf8NoBOM
  throw
}
