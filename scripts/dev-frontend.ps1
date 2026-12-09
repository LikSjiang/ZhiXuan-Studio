# 启动前端开发服务器（/api 代理到 127.0.0.1:8080，可用 VITE_BACKEND_URL 覆盖）
param([int]$Port = 5173)
$ErrorActionPreference = 'Stop'
$repo = Split-Path -Parent $PSScriptRoot
Push-Location (Join-Path $repo 'frontend')
try {
  npx vite --host 127.0.0.1 --port $Port
}
finally {
  Pop-Location
}