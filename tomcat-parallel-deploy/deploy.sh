#!/usr/bin/env bash
# Tomcat을 한 대씩 병렬 배포한다. 새 버전이 running 이 아니면 그 자리에서 멈춘다.
# 사용: bash deploy.sh [버전] [WAR 이름]
#   bash deploy.sh                         지금 시각을 버전으로 정상 WAR 배포
#   bash deploy.sh 20261230120000 broken   기동에 실패하는 WAR 배포
set -euo pipefail
cd "$(dirname "$0")"
export MSYS_NO_PATHCONV=1   # Windows Git Bash가 /app 을 윈도우 경로로 바꾸지 않게 한다

# 자릿수가 고정된 시각을 쓰면 문자열 순서와 시간 순서가 같다. 배포하는 PC가 달라도 같게 UTC로 쓴다.
VERSION="${1:-$(date -u +%Y%m%d%H%M%S)}"
WAR="${2:-app}"

manager() {   # manager 서버 명령
  docker compose exec -T "$1" curl -sS --max-time 60 -u deploy:local-only "http://localhost:8080/manager/text/$2"
}

is_running() {
  manager "$1" list | tr -d '\r' | grep -q "^/app:running:[0-9]*:app##$VERSION\$"
}

wait_running() {   # 1초 간격으로 최대 10번
  for _ in {1..10}; do
    if is_running "$1"; then return 0; fi
    sleep 1
  done
  return 1
}

for server in tomcat1 tomcat2; do
  echo "[$server] $VERSION 배포"
  manager "$server" "deploy?path=/app&version=$VERSION&war=file:/wars/$WAR.war"
  if ! wait_running "$server"; then
    echo "[$server] 새 버전이 running 이 아닙니다. 배포를 멈추고 실패한 버전만 치웁니다."
    manager "$server" "undeploy?path=/app&version=$VERSION"
    exit 1
  fi
  echo "[$server] running 확인"
done
