package lab.ownercheck;

import java.util.Arrays;
import org.aspectj.lang.JoinPoint;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.annotation.Before;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.context.expression.MethodBasedEvaluationContext;
import org.springframework.core.DefaultParameterNameDiscoverer;
import org.springframework.expression.spel.standard.SpelExpressionParser;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

/**
 * {@link OwnerOnly} 가 붙은 메서드를 실행하기 직전에 회원 번호를 확인한다.
 * 스프링이 이미 변환한 인자를 보므로 번호가 경로, 쿼리, 본문 어디에 있든 방법이 같고,
 * 검사한 값과 실제 조회에 쓰는 값이 어긋나지 않는다.
 */
@Aspect
@Component
public class OwnerCheckAspect {

    private final SpelExpressionParser parser = new SpelExpressionParser();
    private final DefaultParameterNameDiscoverer parameterNames = new DefaultParameterNameDiscoverer();

    @Before("@annotation(rule)")
    public void check(JoinPoint call, OwnerOnly rule) {
        Authentication login = SecurityContextHolder.getContext().getAuthentication();
        Object requestedId = requestedId(call, rule.value());

        // 번호를 찾지 못하면(null) 통과시키지 않는다
        boolean owner = requestedId != null && requestedId.toString().equals(login.getName());
        if (!owner && !hasAllowedRole(login, rule)) {
            throw new AccessDeniedException("본인의 정보만 볼 수 있습니다.");
        }
    }

    private Object requestedId(JoinPoint call, String expression) {
        var method = ((MethodSignature) call.getSignature()).getMethod();
        var context = new MethodBasedEvaluationContext(call.getTarget(), method, call.getArgs(), parameterNames);
        return parser.parseExpression(expression).getValue(context);
    }

    private static boolean hasAllowedRole(Authentication login, OwnerOnly rule) {
        return Arrays.stream(rule.allow()).anyMatch(role -> login.getAuthorities().stream()
                .anyMatch(authority -> authority.getAuthority().equals("ROLE_" + role)));
    }
}
