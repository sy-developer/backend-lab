# spring-dual-write

DB 이전 상황을 재현합니다. MySQL에서 PostgreSQL로 옮기는 동안 상품을 두 DB에 함께 저장합니다.

**문제**: 저장이 실패했다고 응답했는데 한쪽 DB에는 저장돼 있습니다. 두 DB의 값이 어긋납니다.

**원인**: 두 저장이 따로 확정됩니다. 앞의 MySQL 저장이 끝난 뒤 PostgreSQL 저장이 실패해도 앞쪽은 되돌아가지 않습니다.

**해결** ([저장](src/main/java/lab/dualwrite/DualWriter.java), [대조](src/main/java/lab/dualwrite/Reconciler.java))

```java
oldTx.executeWithoutResult(old -> newTx.executeWithoutResult(inner -> work.run()));
```

1. 트랜잭션 두 개를 겹쳐, 어느 쪽 저장이 실패해도 둘 다 되돌립니다.
2. 커밋은 안쪽(PostgreSQL)이 먼저입니다. 새로 붙인 쪽이 실패할 가능성이 더 크고, 먼저 하는 커밋이 실패하면 나머지를 되돌릴 수 있기 때문입니다.
3. 그래도 남는 틈은 두 DB를 비교해 어긋난 행을 찾는 대조 기능으로 보완합니다.

**`ChainedTransactionManager`를 쓰지 않은 이유**: 두 트랜잭션을 차례로 커밋해 주는 클래스지만 Spring Data 2.5부터 지원 중단(deprecated)됐고 [공식 문서](https://docs.spring.io/spring-data/commons/docs/current/api/org/springframework/data/transaction/ChainedTransactionManager.html)도 권하지 않습니다. 트랜잭션을 겹치면 같은 순서로 동작하면서 한 줄로 끝나고, 어느 쪽이 먼저 커밋되는지 코드에 보입니다.

## 묶어도 어긋날 수 있는 경우

두 커밋은 동시에 일어나지 않습니다. 첫 커밋이 끝난 뒤 둘째 커밋이 실패하면 첫 번째는 되돌릴 수 없습니다.

| 실패한 곳 | MySQL(기존) | PostgreSQL(새것) |
|---|---|---|
| 저장 중, 어느 쪽이든 | 되돌림 | 되돌림 |
| 첫 커밋(PostgreSQL) | 되돌림 | 되돌림 |
| **둘째 커밋(MySQL)** | **되돌림** | **남음** |

테스트에서는 첫 커밋 직후 MySQL 연결을 `KILL`로 실제로 끊어 마지막 줄을 재현하고, 대조 기능이 그 행을 찾는지 봅니다.

## 새 DB의 컬럼이 NOT NULL로 바뀌면

메모(`note`)가 비어 있는 상품은 기존 DB가 받아 주는데도 저장이 모두 실패합니다. 새 DB의 제약 하나가 지금 쓰는 기능을 멈추게 합니다.
컬럼에 `DEFAULT ''`를 함께 줘도 INSERT가 NULL을 직접 넣으므로 소용없습니다.

그래서 함께 쓰는 동안에는 새 DB의 제약을 바꾸기 전에 두 DB에 쓰는 코드부터 확인해야 합니다. 빈 값을 채우는 코드를 먼저 배포하고 제약을 나중에 바꿉니다.

**검증**: 모두 실제 MySQL과 PostgreSQL을 띄워 확인합니다([테스트](src/test/java/lab/dualwrite/DualWriteTest.java)).

## 측정 결과

| 항목 | 따로 저장 | 묶어서 저장 |
|---|---|---|
| 100번 중 10번 PostgreSQL이 실패할 때 어긋난 행 | 10건 | **0건** |

| 저장 한 번에 걸린 시간 (500번의 중앙값) | |
|---|---|
| 기존 DB에만 저장 | 2.98ms |
| 두 DB에 묶어서 저장 | 6.75ms |

- 함께 쓰는 만큼 느려집니다. 테스트를 돌리면 두 표의 값이 「측정:」으로 시작하는 줄에 나옵니다.
- 2026-12-30, Windows 11 Pro, AMD Ryzen 7 5700G(8코어), RAM 64GB. 앱은 Windows에서, DB는 Docker Desktop(CPU 8개, 메모리 2GB)에서 실행
- MySQL 8.4, PostgreSQL 17, JDK 21.0.7. 다른 프로그램이 켜진 업무용 PC에서 쟀으므로 다시 재면 값이 달라집니다.

## 실행

Docker와 JDK 21이 필요합니다. MySQL은 13306, PostgreSQL은 15434, 앱은 18083 포트를 씁니다.

```bash
cd spring-dual-write
docker compose up -d --build --wait
./gradlew bootRun
```

다른 터미널에서 새 DB의 메모 컬럼을 NOT NULL로 바꾼 뒤, 메모 없는 상품을 두 방식으로 저장합니다. 둘 다 500이 나옵니다.
Windows에서는 Git Bash에서 실행합니다.

```bash
docker compose exec new-db psql -U demo -c "ALTER TABLE product ALTER COLUMN note SET NOT NULL"
curl -i -H "Content-Type: application/json" -d '{"id":1,"name":"pen","price":1500}' http://localhost:18083/api/products/separately
curl -i -H "Content-Type: application/json" -d '{"id":2,"name":"book","price":3000}' http://localhost:18083/api/products/together
```

어긋난 행을 찾습니다. 따로 저장한 1번만 나오고, 묶어서 저장한 2번은 어느 쪽에도 없습니다.

```bash
curl http://localhost:18083/api/mismatches
```

끝나면 `docker compose down -v`로 정리합니다.

## 테스트

테스트용 DB는 Testcontainers가 따로 띄우므로 Docker만 켜져 있으면 됩니다.

```bash
./gradlew test    # 약 40초
```

## 한계

- 두 커밋 사이의 틈은 없앤 것이 아니라 찾아낼 수 있게 한 것입니다. 틈을 없애려면 2단계 커밋(XA)이 필요하고, 그만큼 느리고 복잡해집니다.
- 대조는 찾기만 합니다. 어느 쪽이 맞는지는 사람이 판단하고 다시 저장합니다.
- 대조는 두 테이블을 모두 메모리에 올립니다. 큰 테이블이라면 번호 구간으로 나눠야 합니다. 저장 중에 돌리면 방금 바뀐 행이 잠깐 어긋나 보일 수 있습니다.
- 어느 한쪽 DB가 멈추면 저장도 멈춥니다. 옮기는 동안만 쓰고 끝나면 걷어내야 하는 구조입니다.
- 함께 쓰기 전부터 있던 데이터를 옮기는 작업은 다루지 않습니다.
