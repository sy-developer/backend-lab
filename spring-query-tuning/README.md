# spring-query-tuning

회의 예약 데이터에서 같은 시간에 회의가 두 개 이상 잡힌 사람을 찾는 API입니다.

**문제**: 한 달을 조회하는 데 약 4초가 걸립니다.

**원인**
- 겹치는 사람 목록을 구한 뒤, 사람마다 상세 쿼리를 다시 부릅니다. 41명이면 쿼리가 42번 나갑니다(N+1).
- 쿼리마다 무거운 뷰를 두 번 계산합니다. 뷰는 행마다 함수를 부르고, 그 함수는 다시 테이블을 조회합니다.
- 뷰에 `DISTINCT`가 있어 「이 사람만」이라는 조건이 뷰 안으로 들어가지 못합니다. 한 사람을 볼 때도 한 달 전체를 계산합니다.

**해결** ([SQL](src/main/resources/mapper/ConflictMapper.xml))
1. 목록과 상세 쿼리를 하나로 합쳐 반복 호출을 없앴습니다.
2. 뷰 결과를 `MATERIALIZED` CTE에 한 번만 담아 두고 다시 썼습니다. 뷰는 고치지 않았습니다.

**검증**
- 기간 20개 × 팀·최소 겹침 시간 조건 28개, 모두 560가지에서 세 방식의 행, 값, 순서를 비교했습니다.
- 세 방식이 똑같이 틀릴 수도 있어서, SQL 없이 자바로 따로 계산한 답과도 비교합니다.
- 끝과 시작이 맞닿은 회의, 취소된 회의, 동명이인, 주최자 없는 회의는 답을 손으로 정해 확인합니다.
- 부하 테스트와 같은 크기의 데이터에서도 12개월 결과가 모두 같았습니다(`-PfullData`).

## 측정 결과

모두 이 저장소의 코드를 PC 한 대에서 돌려 잰 값입니다. 운영 환경의 수치가 아닙니다.

**쿼리 튜닝: 시간이 겹치는 참석자 찾기** (동시 사용자 3명, 방식마다 20초, 요청 1건 = 한 달 조회)

| 방식 | 쿼리 수 | 함수 호출 수 | 평균 | p95 | 처리량 |
|---|---|---|---|---|---|
| 개선 전: N+1 | 42번 | 270,228번 | 4,220ms | 4,758ms | 0.71건/초 |
| 중간: 단일 쿼리 | 1번 | 6,434번 | 397ms | 524ms | 7.56건/초 |
| **개선 후: 단일 쿼리 + MATERIALIZED CTE** | **1번** | **3,217번** | **58ms** | **70ms** | **51.88건/초** |

- 쿼리 수와 함수 호출 수는 2026년 3월 한 달을 한 번 조회할 때의 값입니다.
- 개선 전 방식은 느려서 20초 동안 15건만 처리했습니다. 표본이 적어 p95는 참고용입니다.

<details>
<summary>측정 환경</summary>

- 2026-12-30, Windows 11 Pro, AMD Ryzen 7 5700G(8코어), RAM 64GB
- 앱은 Windows에서, DB·Redis·k6는 Docker Desktop(CPU 8개, 메모리 2GB)에서 실행. DB 컨테이너는 메모리 512MB로 제한
- PostgreSQL 17.11, Redis 7, k6 1.8.3, JDK 21.0.7, Node 24.19
- 쿼리 튜닝 데이터: 참석자 1,000명, 예약 14,400건, 참석 기록 43,156건
- 다른 프로그램이 켜진 업무용 PC에서 쟀으므로 다시 재면 값이 조금 달라집니다.

</details>

## 실행

Docker와 JDK 21이 필요합니다. DB는 15432, 앱은 18080 포트를 씁니다.

```bash
cd spring-query-tuning
docker compose up -d --build --wait db
./gradlew bootRun
```

다른 터미널에서 두 방식을 불러 봅니다. 응답의 `X-Query-Count` 헤더가 실제로 나간 쿼리 수입니다.
Windows PowerShell에서는 `curl` 대신 `curl.exe`를 씁니다.

```bash
curl -i "http://localhost:18080/api/attendee-conflicts/n-plus-one?from=2026-03-01&to=2026-03-31"
curl -i "http://localhost:18080/api/attendee-conflicts/materialized?from=2026-03-01&to=2026-03-31"
```

중간 단계는 `single-query`입니다. `team=개발`, `minOverlapMinutes=30` 조건도 붙일 수 있습니다.

앱을 켠 채로 부하 테스트를 돌립니다(약 1분 30초).

```bash
docker compose build k6
docker compose run --rm k6
```

끝나면 `docker compose down -v`로 정리합니다.

## 테스트

테스트용 DB는 Testcontainers가 따로 띄우므로 Docker만 켜져 있으면 됩니다.

```bash
./gradlew test             # 약 40초
./gradlew test -PfullData  # 큰 데이터로 비교, 약 1분 30초
```

## 한계

- 측정은 PC 한 대에서 짧게 했습니다. 개선 폭은 데이터 크기, 겹치는 사람 수, 함수 비용에 따라 달라집니다.
- PostgreSQL 12부터는 두 번 이상 참조하는 CTE를 알아서 한 번만 계산합니다. 여기서 `MATERIALIZED`는 그 의도를 분명히 하고, 나중에 쿼리가 바뀌어도 유지하려고 붙였습니다.
- 뷰와 함수 자체는 그대로입니다. 뷰를 고칠 수 있다면 함수를 조인으로 바꾸는 편이 더 빠를 수 있습니다.
