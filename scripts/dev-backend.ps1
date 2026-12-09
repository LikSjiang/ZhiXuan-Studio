# 启动后端开发实例（dev profile，读取 backend/config/local.yaml）
param(
  [int]$Port = 8080,
  [string]$AuthorPassword = ''
)
$ErrorActionPreference = 'Stop'
$repo = Split-Path -Parent $PSScriptRoot
$backend = Join-Path $repo 'backend'
$local = Join-Path $backend 'config/local.yaml'
$example = Join-Path $backend 'config/local.example.yaml'
if (-not (Test-Path $local)) {
  Copy-Item $example $local
  Write-Host "已生成 $local，请填写数据库口令后重试。"
  exit 1
}
$env:ZX_PORT = "$Port"
if ($AuthorPassword) { $env:ZX_AUTHOR_PASSWORD = $AuthorPassword }
Push-Location $backend
try {
  & .\mvnw.cmd -pl studio-runtime -am spring-boot:run '-Dspring-boot.run.profiles=dev'
}
finally {
  Pop-Location
}
