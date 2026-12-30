#!/usr/bin/env bash
# 요청을 25초 동안 계속 보내면서 배포 방식 세 가지를 비교한다(모두 약 2분 30초).
# PAUSE_SECONDS=12 bash measure.sh  한 대씩 재시작할 때 다음 서버로 넘어가기 전에 12초 기다린다
set -euo pipefail
cd "$(dirname "$0")"
PAUSE_SECONDS="${PAUSE_SECONDS:-0}"

is_up() {   # is_up 서버
  docker compose exec -T "$1" curl -sf --max-time 2 http://localhost:8080/app/ >/dev/null
}

wait_up() {
  for _ in {1..60}; do
    if is_up "$1"; then return 0; fi
    sleep 0.5
  done
  echo "[$1] 앱이 뜨지 않았습니다." >&2
  return 1
}

restart_all() {
  docker compose restart tomcat1 tomcat2
}

restart_one_by_one() {
  for server in tomcat1 tomcat2; do
    docker compose restart "$server"
    wait_up "$server"
    sleep "$PAUSE_SECONDS"
  done
}

parallel_deploy() {
  bash deploy.sh
}

measure() {   # measure 이름 배포함수
  local log
  log="$(mktemp)"
  docker compose run --rm probe "$((25 + PAUSE_SECONDS))" >"$log" 2>/dev/null &
  local probe=$!
  sleep 4
  "$2" >/dev/null 2>&1
  wait "$probe"
  echo "== $1"
  cat "$log"
  rm -f "$log"
  sleep 11   # nginx가 실패한 서버를 빼 두는 시간(10초)이 다음 측정에 남지 않게 한다
}

docker compose --profile load build >/dev/null 2>&1
docker compose up -d --force-recreate --wait >/dev/null 2>&1
bash deploy.sh >/dev/null
# 켠 직후의 느린 첫 요청이 섞이지 않게 잠깐 데운다
docker compose run --rm probe 3 >/dev/null 2>&1

measure "재시작: 2대를 한꺼번에" restart_all
measure "재시작: 한 대씩" restart_one_by_one
measure "병렬 배포: 한 대씩" parallel_deploy
