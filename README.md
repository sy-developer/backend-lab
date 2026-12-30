# backend-lab

백엔드에서 자주 만나는 문제를 작게 재현하고, 고치고, 재고, 테스트로 확인한 예제 모음입니다.
도메인과 데이터는 모두 이 저장소를 위해 새로 만들었습니다.

| 예제 | 한 줄 요약 | 기술 |
|---|---|---|
| [spring-query-tuning](spring-query-tuning) | 쿼리 42번을 1번으로 줄이고, 결과가 그대로인지 전수 비교 | Java 21, Spring Boot 3, MyBatis, PostgreSQL |
| [nestjs-patterns](nestjs-patterns) | 컨슈머가 죽어도 메시지를 다시 처리하고, 서버가 2대여도 스케줄러는 한 번만 실행 | NestJS, Redis Streams, Prisma |
| [spring-owner-check](spring-owner-check) | 주소의 번호를 바꿔도 남의 정보가 보이지 않게 어노테이션으로 차단 | Java 21, Spring Boot 3, Spring Security, AOP |
| [tomcat-parallel-deploy](tomcat-parallel-deploy) | 요청을 받는 중에 새 버전을 올려도 실패 0건 | Tomcat 10, nginx, Docker Compose, Bash |
| [spring-dual-write](spring-dual-write) | DB를 옮기는 동안 두 DB에 함께 쓰고, 어긋난 행을 찾기 | Java 21, Spring Boot 3, MySQL, PostgreSQL |

각 폴더의 README에 원인, 해결, 측정 환경, 실행 방법, 한계가 있습니다.

## 측정 결과

모두 이 저장소의 코드를 PC 한 대에서 돌려 잰 값입니다. 운영 환경의 수치가 아닙니다.

| 예제 | 항목 | 개선 전 | 개선 후 |
|---|---|---|---|
| spring-query-tuning | 한 달 조회의 쿼리 수 | 42번 | **1번** |
| | 한 달 조회의 평균 응답 시간 | 4,220ms | **58ms** |
| nestjs-patterns | 서버 2대에서 주기당 스케줄러 실행 | 2번 | **1번** |
| | 100만 건에서 7일 조회 (DB 실행 시간) | 133ms | **2.2ms** |
| spring-owner-check | 번호를 바꿔 내역이 보인 다른 회원 (99명 중) | 99명 | **0명** |
| tomcat-parallel-deploy | 배포 중 실패한 요청 (500건 중, 2대 동시 재시작과 비교) | 220건 | **0건** |
| spring-dual-write | 100번 중 10번 실패할 때 어긋난 행 | 10건 | **0건** |

## 1. spring-query-tuning

- **문제**: 시간이 겹치는 회의를 한 달 조회하는 데 약 4초가 걸립니다.
- **해결**: 사람마다 부르던 쿼리를 하나로 합치고, 무거운 뷰는 한 번만 계산합니다.
- **검증**: 조건 560가지에서 개선 전후의 행, 값, 순서를 비교하고, 자바로 따로 계산한 답과도 맞춰 봅니다.

## 2. nestjs-patterns

- **문제**: 컨슈머가 죽으면 처리하던 메시지가 남고, 서버를 늘리면 스케줄러가 두 번 돕니다.
- **해결**: 오래 멈춘 메시지를 다른 서버가 가져와 처리하고, 주기마다 한 서버만 통과하는 락을 둡니다.
- **검증**: 앱을 실제 프로세스로 띄워 강제 종료하고, 프로세스 2개로 실행 횟수를 셉니다.

## 3. spring-owner-check

- **문제**: 로그인만 하면 주소의 회원 번호를 바꿔 남의 결제 내역을 볼 수 있습니다(IDOR).
- **해결**: `@OwnerOnly`를 붙인 API는 요청의 번호가 본인 것인지 실행 직전에 확인합니다.
- **검증**: 본인, 남, 관리자, 로그인 안 한 사람이 경로·쿼리·본문 방식을 부릅니다. 보호 표시가 빠진 API가 생기면 테스트가 실패합니다.

막기 전 API는 비교용이며 기본으로 꺼져 있습니다.

## 4. tomcat-parallel-deploy

- **문제**: Tomcat을 재시작해 배포하면 앱이 다시 뜰 때까지 요청이 실패합니다.
- **해결**: 새 버전을 옛 버전 옆에 띄우는 병렬 배포를 한 대씩 합니다. 새 버전이 뜨지 않으면 멈춥니다.
- **검증**: 요청을 계속 보내며 실패를 셉니다. 버전 9 다음 10이 옛 버전으로 취급되는 문제와, 기동에 실패해도 옛 버전이 답하는지도 봅니다.

## 5. spring-dual-write

- **문제**: DB 이전 중 두 DB에 따로 저장하면, 한쪽이 실패할 때 값이 어긋납니다.
- **해결**: 두 트랜잭션을 겹쳐 함께 되돌립니다. 두 커밋 사이에 실패하면 여전히 어긋날 수 있어 대조 기능으로 찾습니다.
- **검증**: 커밋 사이에 DB 연결을 실제로 끊어 그 한계를 재현하고, 새 DB의 컬럼이 NOT NULL로 바뀌는 상황도 확인합니다.

## 테스트

Docker가 켜져 있어야 합니다. Windows에서는 Git Bash를 씁니다.

```bash
(cd spring-query-tuning && ./gradlew test)
(cd nestjs-patterns && npm install && npm test)
(cd spring-owner-check && ./gradlew test)
(cd tomcat-parallel-deploy && bash test.sh)
(cd spring-dual-write && ./gradlew test)
```

## 라이선스

[MIT](LICENSE)
