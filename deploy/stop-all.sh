#!/usr/bin/env bash
# 停止由 start-all.sh 启动的 Java 服务与 8080 前端
powershell -NoProfile -Command "
Get-CimInstance Win32_Process | Where-Object { \$_.CommandLine -match 'report-[a-z]+-1\.0\.0-SNAPSHOT\.jar' } | ForEach-Object { Stop-Process -Id \$_.ProcessId -Force -ErrorAction SilentlyContinue }
\$conn = Get-NetTCPConnection -LocalPort 8080 -State Listen -ErrorAction SilentlyContinue | Select-Object -First 1
if (\$conn) { Stop-Process -Id \$conn.OwningProcess -Force -ErrorAction SilentlyContinue }
"
echo "stopped"
