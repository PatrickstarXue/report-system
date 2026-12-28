#!/usr/bin/env bash
# 启动依赖容器 + 7 个后端服务 + 前端(Vite 8080)
# 密钥从仓库外的 secrets 文件加载，仓库内配置仅保留 ${VAR} 占位符
set -u
cd "$(dirname "$0")/.."
ROOT="$(pwd)"
ENV_FILE="${REPORT_SECRET_ENV:-/c/Users/TAO/.workbuddy/secrets/report-system.env}"
if [ ! -f "$ENV_FILE" ]; then
  echo "缺少密钥文件: $ENV_FILE（参考 deploy/.env.example 生成）"
  exit 1
fi
set -a
. "$ENV_FILE"
set +a
# Nacos 客户端在 config import 阶段先于占位符解析取凭据，这里映射为 Spring 标准环境变量
export SPRING_CLOUD_NACOS_USERNAME="${NACOS_USER:-nacos}"
export SPRING_CLOUD_NACOS_PASSWORD="$NACOS_PASSWORD"
export SPRING_CLOUD_NACOS_CONFIG_USERNAME="${NACOS_USER:-nacos}"
export SPRING_CLOUD_NACOS_CONFIG_PASSWORD="$NACOS_PASSWORD"
export SPRING_CLOUD_NACOS_DISCOVERY_USERNAME="${NACOS_USER:-nacos}"
export SPRING_CLOUD_NACOS_DISCOVERY_PASSWORD="$NACOS_PASSWORD"

JAVA_HOME="${JAVA_HOME:-/c/Users/TAO/.workbuddy/tools/jdk8}"
JAVA="$JAVA_HOME/bin/java"
JVM_OPTS="-Xms128m -Xmx384m -XX:MaxMetaspaceSize=256m -XX:+UseSerialGC"
mkdir -p logs

# 依赖容器（Docker Desktop 已启动的前提下）
for c in report-redis nacos-standalone; do
  docker start "$c" >/dev/null 2>&1 || true
done
# 等 Nacos 就绪
curl -s --noproxy '*' --retry 40 --retry-delay 2 --retry-connrefused --retry-all-errors \
  -o /dev/null "http://127.0.0.1:8848/nacos/v1/console/health/readiness" || true

PIDS=()
SERVICES=("report-sys 8811" "report-data 8812" "report-wf 8813" "report-portal 8814" "report-meta 8815" "report-ai 8816" "report-gateway 8890")
for item in "${SERVICES[@]}"; do
  set -- $item
  svc="$1"; port="$2"
  jar="$svc/target/$svc-1.0.0-SNAPSHOT.jar"
  if [ ! -f "$jar" ]; then
    echo "缺少 $jar，请先构建"
    exit 1
  fi
  "$JAVA" $JVM_OPTS -jar "$jar" --server.port="$port" --NACOS_FAIL_FAST=false > "logs/$svc.log" 2>&1 &
  PIDS+=("$!")
done

# 前端开发服务
( cd report-web && npm run dev > "$ROOT/logs/web.log" 2>&1 ) &
PIDS+=("$!")

trap 'kill "${PIDS[@]}" 2>/dev/null' INT TERM
wait
