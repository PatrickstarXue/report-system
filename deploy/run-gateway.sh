#!/usr/bin/env bash
# 本地启动网关（开发调试用）。
# 用法：bash deploy/run-gateway.sh [端口]
# 说明：本机没有 Nacos 时走 dev profile，路由指向 REPORT_*_URI（各独立服务 8811~8815）。
set -u
cd "$(dirname "$0")/.."
PORT="${1:-8890}"
JAVA_HOME="${JAVA_HOME:-C:/Users/TAO/.workbuddy/tools/jdk8}"
JAR="report-gateway/target/report-gateway-1.0.0-SNAPSHOT.jar"

if [ ! -f "$JAR" ]; then
  echo "未找到 $JAR ，请先执行: mvn -DskipTests -pl report-gateway -am package"
  exit 1
fi

exec "$JAVA_HOME/bin/java" -jar "$JAR" \
  --spring.profiles.active=dev \
  --server.port="$PORT"
