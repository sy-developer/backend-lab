package lab.ownercheck;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** 요청에 담긴 회원 번호가 로그인한 본인의 번호일 때만 메서드를 실행한다. */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface OwnerOnly {

    /** 회원 번호가 있는 곳. 예: "#memberId", "#request.memberId" */
    String value();

    /** 남의 번호여도 통과시킬 권한. 기본값은 없음이다. */
    Role[] allow() default {};
}
