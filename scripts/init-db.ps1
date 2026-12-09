# 初始化本地 PostgreSQL 库与开发账号（幂等，可重复执行）
# 用法: pwsh ./scripts/init-db.ps1 -AdminPassword <postgres 管理员口令>
param(
  [string]$PgBin = 'C:\Program Files\PostgreSQL\18\bin',
  [string]$HostName = '127.0.0.1',
  [int]$Port = 5432,
  [string]$AdminUser = 'postgres',
  [Parameter(Mandatory = $true)][string]$AdminPassword,
  [string[]]$Databases = @('zhixuan', 'zhixuan_test'),
  [string]$AppUser = 'zhixuan',
  [string]$AppPassword = 'zhixuan'
)

$ErrorActionPreference = 'Stop'
$env:PGPASSWORD = $AdminPassword
try {
  $psql = Join-Path $PgBin 'psql.exe'
  $createdb = Join-Path $PgBin 'createdb.exe'
  foreach ($db in $Databases) {
    $exists = & $psql -w -h $HostName -p $Port -U $AdminUser -tAc "select 1 from pg_database where datname = '$db'"
    if ($exists -ne '1') {
      & $createdb -w -h $HostName -p $Port -U $AdminUser $db
      Write-Host "已创建数据库 $db"
    } else {
      Write-Host "数据库 $db 已存在"
    }
  }
  $dollarDollar = [string][char]36 + [string][char]36
  $roleSql = "do ${dollarDollar} begin if not exists (select 1 from pg_roles where rolname = '$AppUser') then create role $AppUser login password '$AppPassword'; else alter role $AppUser with login password '$AppPassword'; end if; end ${dollarDollar};"
  & $psql -w -h $HostName -p $Port -U $AdminUser -v ON_ERROR_STOP=1 -c $roleSql
  foreach ($db in $Databases) {
    & $psql -w -h $HostName -p $Port -U $AdminUser -v ON_ERROR_STOP=1 -c "grant all on database $db to $AppUser"
    & $psql -w -h $HostName -p $Port -U $AdminUser -d $db -v ON_ERROR_STOP=1 -c "grant all on schema public to $AppUser; alter schema public owner to $AppUser"
  }
  Write-Host '数据库初始化完成。'
}
finally {
  Remove-Item Env:PGPASSWORD -ErrorAction SilentlyContinue
}