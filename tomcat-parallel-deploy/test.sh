#!/usr/bin/env bash
# 실제 Tomcat 2대와 nginx를 따로 띄워 확인하고, 끝나면 지운다.
# 사용 중인 예제와 섞이지 않게 프로젝트 이름과 포트를 다르게 쓴다.
set -euo pipefail
cd "$(dirname "$0")"
export COMPOSE_PROJECT_NAME=backend-lab-tomcat-test
export NGINX_PORT="${TEST_NGINX_PORT:-18091}"
export STARTUP_DELAY_MS=2000
export MSYS_NO_PATHCONV=1
PASSED=0

cleanup() { docker compose --profile load down -v >/dev/null 2>&1 || true; }
trap cleanup EXIT

check() {   # check 설명 기대값 실제값
  if [[ "$2" != "$3" ]]; then
    echo "FAIL $1 (기대: $2, 실제: $3)"
    exit 1
  fi
  PASSED=$((PASSED + 1))
  echo "PASS $1"
}

inside() {   # inside 서버 curl인자... : 컨테이너 안에서 호출
  local server="$1"; shift
  docker compose exec -T "$server" curl -s "$@" | tr -d '\r'
}
version_of() { inside "$1" http://localhost:8080/app/ | cut -d' ' -f2; }
manager() { inside "$1" -u deploy:local-only "http://localhost:8080/manager/text/$2"; }
outside_status() { curl -s -o /dev/null -w '%{http_code}' "http://localhost:$NGINX_PORT$1"; }
wait_removed() {   # 옛 버전 정리는 10초 주기로 돈다
  local apps
  for _ in {1..30}; do
    apps="$(manager "$1" list)"
    if [[ "$apps" == OK* && "$apps" != *"##$2"* ]]; then echo 사라짐; return; fi
    sleep 1
  done
  echo 남음
}

docker compose --profile load build >/dev/null 2>&1
docker compose up -d --wait >/dev/null 2>&1

echo "# 버전을 9, 10으로 하면"
bash deploy.sh 9 >/dev/null
check "9를 배포하면 9가 답한다" 9 "$(version_of tomcat1)"
bash deploy.sh 10 >/dev/null
check "10을 배포해도 여전히 9가 답한다" 9 "$(version_of tomcat1)"
check "Tomcat이 10을 옛 버전으로 보고 치운다" 사라짐 "$(wait_removed tomcat1 10)"
check "그 뒤에도 9가 답한다" 9 "$(version_of tomcat1)"
for server in tomcat1 tomcat2; do
  manager "$server" "undeploy?path=/app&version=9" >/dev/null
  manager "$server" "undeploy?path=/app&version=10" >/dev/null
done

echo "# 버전을 yyyyMMddHHmmss로 하면"
OLD=20260909090909
NEW=20261010101010
bash deploy.sh $OLD >/dev/null
check "먼저 배포한 버전이 답한다" $OLD "$(version_of tomcat1)"

# 옛 버전에서 오래 걸리는 요청과 세션을 하나씩 만들어 둔 채 새 버전을 올린다
inside tomcat1 "http://localhost:8080/app/?delayMs=6000" >slow.log &
SLOW=$!
SESSION="$(inside tomcat1 -D - -o /dev/null "http://localhost:8080/app/?login" | sed -n 's/^Set-Cookie: \(JSESSIONID=[^;]*\).*/\1/p')"
docker compose run --rm probe 15 >probe.log 2>/dev/null &
PROBE=$!
sleep 2
bash deploy.sh $NEW >/dev/null
check "나중에 배포한 버전이 답한다" $NEW "$(version_of tomcat1)"
wait $SLOW
check "배포 전에 시작한 요청은 옛 버전에서 끝난다" "tomcat1 $OLD" "$(cat slow.log)"
check "세션이 있던 사용자는 옛 버전에 남는다" "tomcat1 $OLD" "$(inside tomcat1 -b "$SESSION" http://localhost:8080/app/)"
wait $PROBE
check "배포하는 동안 실패한 요청이 없다" 0 "$(sed -n 's/^RESULT.* failed=\([0-9]*\).*/\1/p' probe.log)"
check "세션이 없는 서버의 옛 버전은 치워진다" 사라짐 "$(wait_removed tomcat2 $OLD)"
rm -f slow.log probe.log

echo "# 기동에 실패하는 버전을 올리면"
BROKEN=20261111111111
STATUS=0
OUTPUT="$(bash deploy.sh $BROKEN broken 2>&1)" || STATUS=$?
check "스크립트가 실패로 끝난다" 1 "$STATUS"
check "두 번째 서버는 건드리지 않는다" 0 "$(grep -c 'tomcat2' <<<"$OUTPUT" || true)"
check "첫 번째 서버는 옛 버전이 계속 답한다" $NEW "$(version_of tomcat1)"
check "두 번째 서버도 옛 버전이 답한다" $NEW "$(version_of tomcat2)"

echo "# Manager는 밖에서 부를 수 없다"
check "앱은 nginx로 열린다" 200 "$(outside_status /app/)"
check "nginx로 Manager를 부르면 404" 404 "$(outside_status /manager/text/list)"
check "다른 컨테이너에서 계정을 넣고 불러도 403" 403 \
  "$(inside tomcat2 -o /dev/null -w '%{http_code}' -u deploy:local-only http://tomcat1:8080/manager/text/list)"

echo "모두 통과: ${PASSED}개"
