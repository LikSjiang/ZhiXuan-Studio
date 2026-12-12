# 从 zhixuan-deployment-backup 归档恢复 PostgreSQL 与 assets。
# 破坏性操作必须显式确认：
#   pwsh ./scripts/restore-postgres.ps1 -BackupFile ./deploy/backups/zhixuan-backup-....tar.gz -ConfirmRestore
param(
  [Parameter(Mandatory = $true)][string]$BackupFile,
  [switch]$ConfirmRestore,
  [switch]$SkipPreRestoreBackup,
  [string]$ComposeFile = '',
  [string]$EnvFile = '',
  [string]$BackupDir = '',
  [string]$AssetsDir = '',
  [int]$PreRestoreRetentionDays = 30
)

$ErrorActionPreference = 'Stop'
if (-not $ConfirmRestore) {
  throw '恢复会覆盖当前 PostgreSQL 和 assets。确认后请追加 -ConfirmRestore。'
}

$repoRoot = Split-Path -Parent $PSScriptRoot
if ([string]::IsNullOrWhiteSpace($ComposeFile)) { $ComposeFile = Join-Path $repoRoot 'deploy/docker-compose.prod.yml' }
if ([string]::IsNullOrWhiteSpace($EnvFile)) { $EnvFile = Join-Path $repoRoot 'deploy/.env' }
if ([string]::IsNullOrWhiteSpace($BackupDir)) { $BackupDir = Join-Path $repoRoot 'deploy/backups' }
if ([string]::IsNullOrWhiteSpace($AssetsDir)) { $AssetsDir = Join-Path $repoRoot 'deploy/data/assets' }

$composeFile = (Resolve-Path -LiteralPath $ComposeFile).Path
$envFile = (Resolve-Path -LiteralPath $EnvFile).Path
$backupPath = (Resolve-Path -LiteralPath $BackupFile).Path
$backupFull = [System.IO.Path]::GetFullPath($BackupDir)
$assetsTarget = [System.IO.Path]::GetFullPath($AssetsDir)
$expectedAssets = [System.IO.Path]::GetFullPath((Join-Path $repoRoot 'deploy/data/assets'))
if (-not $assetsTarget.Equals($expectedAssets, [System.StringComparison]::OrdinalIgnoreCase)) {
  throw "assets 目标必须是 $expectedAssets，实际为 $assetsTarget。"
}
New-Item -ItemType Directory -Force -Path $backupFull, $assetsTarget | Out-Null

function Assert-NativeSuccess([string]$Description) {
  if ($LASTEXITCODE -ne 0) { throw "$Description 失败，退出码 $LASTEXITCODE" }
}

function Invoke-Compose([string[]]$Arguments, [string]$Description) {
  & docker compose --env-file $envFile -f $composeFile @Arguments
  Assert-NativeSuccess $Description
}

$timestamp = Get-Date -Format 'yyyyMMdd-HHmmss'
$workDir = Join-Path $backupFull "restore-$timestamp"
$workFull = [System.IO.Path]::GetFullPath($workDir)
$backupPrefix = $backupFull.TrimEnd([System.IO.Path]::DirectorySeparatorChar, [System.IO.Path]::AltDirectorySeparatorChar) + [System.IO.Path]::DirectorySeparatorChar
if (-not $workFull.StartsWith($backupPrefix, [System.StringComparison]::OrdinalIgnoreCase)) {
  throw '恢复临时目录超出备份目录，已停止。'
}
New-Item -ItemType Directory -Force -Path $workFull | Out-Null

try {
  & tar -xzf $backupPath -C $workFull
  Assert-NativeSuccess '解压恢复归档'
  $manifestFile = Join-Path $workFull 'manifest.json'
  if (-not (Test-Path -LiteralPath $manifestFile)) { throw '备份缺少 manifest.json。' }
  $manifest = Get-Content -Raw -LiteralPath $manifestFile | ConvertFrom-Json
  if ($manifest.format -ne 'zhixuan-deployment-backup' -or $manifest.formatVersion -ne 1) {
    throw '不支持的恢复包格式。'
  }

  $dbFile = Join-Path $workFull $manifest.database.file
  if (-not (Test-Path -LiteralPath $dbFile)) { throw '备份缺少 database.dump。' }
  $actualDbHash = (Get-FileHash -LiteralPath $dbFile -Algorithm SHA256).Hash.ToLowerInvariant()
  if ($actualDbHash -ne $manifest.database.sha256) { throw 'database.dump 摘要校验失败。' }

  $assetsFile = $null
  if ($manifest.assets) {
    $assetsFile = Join-Path $workFull $manifest.assets.file
    if (-not (Test-Path -LiteralPath $assetsFile)) { throw '备份缺少 assets 归档。' }
    $actualAssetsHash = (Get-FileHash -LiteralPath $assetsFile -Algorithm SHA256).Hash.ToLowerInvariant()
    if ($actualAssetsHash -ne $manifest.assets.sha256) { throw 'assets 归档摘要校验失败。' }
  }

  Write-Host '停止 backend，避免恢复期间继续写入…'
  Invoke-Compose -Arguments @('stop', 'backend') -Description '停止 backend'

  if (-not $SkipPreRestoreBackup) {
    Write-Host '恢复前创建当前状态快照备份…'
    $preRestoreOutput = @(& (Join-Path $PSScriptRoot 'backup-postgres.ps1') `
      -ComposeFile $composeFile `
      -EnvFile $envFile `
      -OutputDir $backupFull `
      -AssetsDir $assetsTarget `
      -RetentionDays $PreRestoreRetentionDays)
    $preRestorePath = $preRestoreOutput | Select-Object -Last 1
    if ([string]::IsNullOrWhiteSpace($preRestorePath) -or -not (Test-Path -LiteralPath $preRestorePath)) {
      throw '恢复前备份未生成有效归档。'
    }
    Write-Host "恢复前备份：$preRestorePath"
  }

  $containerId = (& docker compose --env-file $envFile -f $composeFile ps -q postgres).Trim()
  Assert-NativeSuccess '读取 postgres 容器 ID'
  if ([string]::IsNullOrWhiteSpace($containerId)) { throw '找不到 postgres 容器。' }
  $dbUser = (& docker compose --env-file $envFile -f $composeFile exec -T postgres sh -lc 'printf %s "$POSTGRES_USER"').Trim()
  Assert-NativeSuccess '读取数据库用户'
  $dbName = (& docker compose --env-file $envFile -f $composeFile exec -T postgres sh -lc 'printf %s "$POSTGRES_DB"').Trim()
  Assert-NativeSuccess '读取数据库名称'
  $remoteDump = "/tmp/zhixuan-restore-$timestamp.dump"
  & docker cp $dbFile "${containerId}:$remoteDump"
  Assert-NativeSuccess '复制数据库恢复文件'

  Write-Host '恢复 PostgreSQL（pg_restore）…'
  Invoke-Compose -Arguments @('exec', '-T', 'postgres', 'pg_restore', '-U', $dbUser, '-d', $dbName, '--clean', '--if-exists', '--no-owner', '--no-privileges', '--exit-on-error', $remoteDump) 'pg_restore'
  Invoke-Compose -Arguments @('exec', '-T', 'postgres', 'rm', '-f', $remoteDump) '清理数据库临时文件'

  if ($assetsFile) {
    Write-Host '恢复 assets 目录…'
    Get-ChildItem -LiteralPath $assetsTarget -Force |
      Where-Object { $_.Name -ne '.gitkeep' } |
      ForEach-Object { Remove-Item -LiteralPath $_.FullName -Recurse -Force }
    & tar -xzf $assetsFile -C $assetsTarget
    Assert-NativeSuccess '恢复 assets'
  }

  Write-Host '启动 backend…'
  Invoke-Compose -Arguments @('up', '-d', 'backend') -Description '启动 backend'
  $healthy = $false
  for ($attempt = 0; $attempt -lt 60; $attempt++) {
    Start-Sleep -Seconds 1
    & docker compose --env-file $envFile -f $composeFile exec -T backend curl -fsS http://127.0.0.1:8080/api/v2/health *> $null
    if ($LASTEXITCODE -eq 0) { $healthy = $true; break }
  }
  if (-not $healthy) { throw 'backend 未在 60 秒内恢复健康，请查看 docker compose logs backend。' }
  Write-Host '恢复完成，backend 已通过健康检查。'
}
finally {
  if (Test-Path -LiteralPath $workFull) {
    $verified = [System.IO.Path]::GetFullPath($workFull)
    if ($verified.StartsWith($backupPrefix, [System.StringComparison]::OrdinalIgnoreCase)) {
      Remove-Item -LiteralPath $verified -Recurse -Force
    }
  }
}
