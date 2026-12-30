package lab.ownercheck;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 로그인한 회원 누구에게나 같은 내용을 주는 API라는 표시. 검사는 하지 않는다.
 * 모든 API는 이것과 {@link OwnerOnly} 중 하나를 붙여야 한다(EveryApiIsMarkedTest).
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface AnyMember {
}
