# spring-owner-check

구독 서비스의 결제 내역 API입니다. 회원 번호를 바꿔 부르면 남의 내역이 보이는 문제(IDOR)를 어노테이션 하나로 막습니다.

**문제**: 회원 1001로 로그인한 뒤 주소의 번호만 1002로 바꾸면 1002의 결제 내역이 나옵니다.

**원인**: 로그인했는지만 확인하고, 요청에 담긴 번호가 로그인한 사람의 것인지는 확인하지 않습니다.

**해결** ([어노테이션](src/main/java/lab/ownercheck/OwnerOnly.java), [검사 코드](src/main/java/lab/ownercheck/OwnerCheckAspect.java))

```java
@OwnerOnly(value = "#memberId", allow = Role.ADMIN)
@GetMapping("/api/members/{memberId}/payments")
public List<Payment> byPath(@PathVariable long memberId)
```

1. `@OwnerOnly`에 회원 번호가 있는 곳을 적으면, 메서드가 실행되기 직전에 로그인한 사람의 번호와 비교합니다. 다르면 403입니다.
2. 스프링이 변환을 마친 인자를 보므로 번호가 경로, 쿼리, 본문 어디에 있어도 방법이 같습니다. 검사한 값과 조회에 쓰는 값도 같습니다.
3. 남의 정보를 볼 수 있는 권한은 API마다 `allow`로 엽니다. 적지 않으면 관리자도 막힙니다.
4. 번호를 찾지 못하면 통과시키지 않고 막습니다.
5. 결제 번호로 찾을 때는 주인도 함께 맞춥니다. 회원 번호는 내 것인데 결제 번호만 남의 것이면 404입니다.

**검증**
- 본인, 남, 관리자, 로그인하지 않은 사람이 경로·쿼리·본문 방식을 각각 부릅니다.
- 모든 API에 `@OwnerOnly`나 `@AnyMember`(누구에게나 같은 내용)가 붙었는지 검사합니다. 새 API에 빠뜨리면 [테스트](src/test/java/lab/ownercheck/EveryApiIsMarkedTest.java)가 실패합니다.
- 실제 서버도 띄워 403과 404가 그대로 나오는지 봅니다. 오류 응답을 만드는 내부 이동까지 로그인을 요구하면 둘 다 401로 바뀌는데, 가짜 요청을 쓰는 MockMvc 테스트로는 이 문제가 보이지 않습니다.

## 측정 결과

회원 1001이 번호를 1002부터 1100까지 바꿔 가며 99번 불렀습니다. 테스트가 같은 내용을 다시 셉니다.

| | 내역이 보인 다른 회원 |
|---|---|
| 막기 전 | 99명 |
| **막은 후** | **0명** |

2026-12-30, JDK 21.0.7, Spring Boot 3.5.16에서 확인했습니다.

## 실행

JDK 21이 필요합니다. 데이터는 메모리에 있어 DB는 없습니다. 앱은 18082 포트를 쓰고 이 PC에서만 접속됩니다.

```bash
cd spring-owner-check
./gradlew bootRun
```

다른 터미널에서 불러 봅니다. 예제용 계정은 회원 `1001`, `1002`와 관리자 `9001`이고 비밀번호는 모두 `demo`입니다.
Windows PowerShell에서는 `curl` 대신 `curl.exe`를 씁니다.

```bash
curl -i -u 1001:demo http://localhost:18082/api/members/1001/payments   # 본인: 200
curl -i -u 1001:demo http://localhost:18082/api/members/1002/payments   # 남: 403
curl -i -u 9001:demo http://localhost:18082/api/members/1002/payments   # 관리자: 200
curl -i http://localhost:18082/api/members/1001/payments                # 로그인 안 함: 401
```

### 막기 전과 비교하기

> 아래 API는 **일부러 취약하게 만든 비교용**입니다. 기본값은 꺼짐이고, 켜지 않으면 404입니다.

앱을 끄고 환경변수를 넣어 다시 켭니다. PowerShell에서는 `$env:UNSAFE_API="true"; ./gradlew bootRun`입니다.

```bash
UNSAFE_API=true ./gradlew bootRun
```

```bash
curl -i -u 1001:demo http://localhost:18082/unsafe/members/1002/payments   # 남의 내역이 200으로 나온다
```

## 테스트

```bash
./gradlew test    # 약 30초
```

## 한계

- Spring Security의 `@PreAuthorize`로도 같은 검사를 할 수 있습니다. 여기서는 규칙을 짧은 이름 하나로 모으고, 빠진 API를 테스트로 찾으려고 따로 만들었습니다.
- 빠진 API를 찾는 테스트는 표시가 있는지만 봅니다. 남의 정보를 주는 API에 `@AnyMember`를 잘못 붙이는 것까지는 막지 못하므로 코드 리뷰가 필요합니다.
- 어노테이션은 컨트롤러 메서드에만 씁니다. 같은 클래스 안에서 직접 부르면 스프링 AOP가 끼어들지 못해 검사되지 않습니다.
- 계정과 비밀번호는 예제용입니다. HTTP Basic은 실제 서비스라면 HTTPS가 꼭 필요합니다.
