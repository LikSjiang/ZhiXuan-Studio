# 创建生产数据库与 assets 的一致性备份归档。
# 用法:
#   pwsh ./scripts/backup-postgres.ps1
#   pwsh ./scripts/backup-postgres.ps1 -RetentionDays 14
param(
  [string]$ComposeFile = '',
  [string]$EnvFile = '',
  [string]$OutputDir = '',
  [string]$AssetsDir = '',
  [int]$RetentionDays = 30,
  [switch]$SkipAssets,
  [switch]$SkipRetention
)

$ErrorActionPreference = 'Stop'
$repoRoot = Split-Path -Parent $PSScriptRoot
if ([string]::IsNullOrWhiteSpace($ComposeFile)) { $ComposeFile = Join-Path $repoRoot 'deploy/docker-compose.prod.yml' }
if ([string]::IsNullOrWhiteSpace($EnvFile)) { $EnvFile = Join-Path $repoRoot 'deploy/.env' }
if ([string]::IsNullOrWhiteSpace($OutputDir)) { $OutputDir = Join-Path $repoRoot 'deploy/backups' }
if ([string]::IsNullOrWhiteSpace($AssetsDir)) { $AssetsDir = Join-Path $repoRoot 'deploy/data/assets' }

$composeFile = (Resolve-Path -LiteralPath $ComposeFile).Path
$envFile = (Resolve-Path -LiteralPath $EnvFile).Path
$outputFull = [System.IO.Path]::GetFullPath($OutputDir)
$assetsFull = [System.IO.Path]::GetFullPath($AssetsDir)
New-Item -ItemType Directory -Force -Path $outputFull, $assetsFull | Out-Null

function Assert-NativeSuccess([string]$Description) {
  if ($LASTEXITCODE -ne 0) { throw "$Description 失败，退出码 $LASTEXITCODE" }
}

function Invoke-Compose([string[]]$Arguments, [string]$Description) {
  & docker compose --env-file $envFile -f $composeFile @Arguments
  Assert-NativeSuccess $Description
}

$timestamp = Get-Date -Format 'yyyyMMdd-HHmmss'
$staging = Join-Path $outputFull "zhixuan-backup-$timestamp"
$stagingFull = [System.IO.Path]::GetFullPath($staging)
$outputPrefix = $outputFull.TrimEnd([System.IO.Path]::DirectorySeparatorChar, [System.IO.Path]::AltDirectorySeparatorChar) + [System.IO.Path]::DirectorySeparatorChar
if (-not $stagingFull.StartsWith($outputPrefix, [System.StringComparison]::OrdinalIgnoreCase)) {
  throw '备份临时目录超出输出目录，已停止。'
}
New-Item -ItemType Directory -Force -Path $stagingFull | Out-Null

try {
  Write-Host '检查生产 Compose 状态…'
  $runningServices = @(docker compose --env-file $envFile -f $composeFile ps --status running --services)
  Assert-NativeSuccess '读取 Compose 状态'
  if ($runningServices -notcontains 'postgres') {
    throw 'postgres 服务未运行。请先执行 docker compose up -d。'
  }

  $containerId = (& docker compose --env-file $envFile -f $composeFile ps -q postgres).Trim()
  Assert-NativeSuccess '读取 postgres 容器 ID'
  if ([string]::IsNullOrWhiteSpace($containerId)) { throw '找不到 postgres 容器。' }

  $dbUser = (& docker compose --env-file $envFile -f $composeFile exec -T postgres sh -lc 'printf %s "$POSTGRES_USER"').Trim()
  Assert-NativeSuccess '读取数据库用户'
  $dbName = (& docker compose --env-file $envFile -f $composeFile exec -T postgres sh -lc 'printf %s "$POSTGRES_DB"').Trim()
  Assert-NativeSuccess '读取数据库名称'
  if ([string]::IsNullOrWhiteSpace($dbUser) -or [string]::IsNullOrWhiteSpace($dbName)) {
    throw '数据库用户或库名为空。'
  }

  $remoteDump = "/tmp/zhixuan-$timestamp.dump"
  $dbFile = Join-Path $stagingFull 'database.dump'
  Write-Host '导出 PostgreSQL 16（pg_dump custom format）…'
  Invoke-Compose -Arguments @('exec', '-T', 'postgres', 'pg_dump', '-U', $dbUser, '-d', $dbName, '--format=custom', '--no-owner', '--no-privileges', '--file', $remoteDump) -Description 'pg_dump'
  & docker cp "${containerId}:$remoteDump" $dbFile
  Assert-NativeSuccess '复制数据库备份'
  Invoke-Compose -Arguments @('exec', '-T', 'postgres', 'rm', '-f', $remoteDump) -Description '清理数据库临时文件'

  $manifest = [ordered]@{
    format = 'zhixuan-deployment-backup'
    formatVersion = 1
    createdAt = (Get-Date).ToUniversalTime().ToString('o')
    database = [ordered]@{
      file = 'database.dump'
      format = 'pg_dump-custom'
      sha256 = (Get-FileHash -LiteralPath $dbFile -Algorithm SHA256).Hash.ToLowerInvariant()
      bytes = (Get-Item -LiteralPath $dbFile).Length
    }
    assets = $null
  }

  if (-not $SkipAssets) {
    $assetItems = @(Get-ChildItem -LiteralPath $assetsFull -Force -ErrorAction SilentlyContinue | Where-Object { $_.Name -ne '.gitkeep' })
    if ($assetItems.Count -gt 0) {
      $assetsFile = Join-Path $stagingFull 'assets.tar.gz'
      Write-Host '归档 assets 目录…'
      & tar -czf $assetsFile -C $assetsFull .
      Assert-NativeSuccess '归档 assets'
      $manifest.assets = [ordered]@{
        file = 'assets.tar.gz'
        format = 'tar-gzip'
        sha256 = (Get-FileHash -LiteralPath $assetsFile -Algorithm SHA256).Hash.ToLowerInvariant()
        bytes = (Get-Item -LiteralPath $assetsFile).Length
      }
    } else {
      Write-Host 'assets 目录为空，跳过资源归档。'
    }
  }

  $manifest | ConvertTo-Json -Depth 6 | Set-Content -LiteralPath (Join-Path $stagingFull 'manifest.json') -Encoding utf8NoBOM
  $archive = Join-Path $outputFull "zhixuan-backup-$timestamp.tar.gz"
  & tar -czf $archive -C $stagingFull .
  Assert-NativeSuccess '创建备份归档'
  & tar -tzf $archive | Out-Null
  Assert-NativeSuccess '校验备份归档'

  if (-not $SkipRetention -and $RetentionDays -gt 0) {
    $cutoff = (Get-Date).AddDays(-$RetentionDays)
    Get-ChildItem -LiteralPath $outputFull -File -Filter 'zhixuan-backup-*.tar.gz' |
      Where-Object { $_.LastWriteTime -lt $cutoff } |
      ForEach-Object {
        $candidate = [System.IO.Path]::GetFullPath($_.FullName)
        if (-not $candidate.StartsWith($outputPrefix, [System.StringComparison]::OrdinalIgnoreCase)) {
          throw "拒绝删除输出目录之外的备份：$candidate"
        }
        Remove-Item -LiteralPath $candidate -Force
      }
  }

  Write-Host "备份完成：$archive"
  Write-Output $archive
}
finally {
  if (Test-Path -LiteralPath $stagingFull) {
    $verified = [System.IO.Path]::GetFullPath($stagingFull)
    if ($verified.StartsWith($outputPrefix, [System.StringComparison]::OrdinalIgnoreCase)) {
      Remove-Item -LiteralPath $verified -Recurse -Force
    }
  }
}
