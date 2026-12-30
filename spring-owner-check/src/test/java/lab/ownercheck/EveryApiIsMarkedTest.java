package lab.ownercheck;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Collection;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

/** 새 API를 만들고 {@link OwnerOnly} 나 {@link AnyMember} 를 빠뜨리면 실패한다. */
@SpringBootTest
class EveryApiIsMarkedTest {

    @Autowired
    RequestMappingHandlerMapping mapping;

    @Test
    void 모든_API에_보호_표시가_있다() {
        Collection<HandlerMethod> apis = mapping.getHandlerMethods().values();

        assertThat(apis).anyMatch(api -> api.hasMethodAnnotation(OwnerOnly.class));
        assertThat(unmarked(apis)).as("보호 표시가 빠진 API").isEmpty();
    }

    @Test
    void 표시를_빠뜨린_API를_찾아낸다() throws Exception {
        var forgotten = new HandlerMethod(new ForgottenController(), "byPath", long.class);

        assertThat(unmarked(List.of(forgotten))).containsExactly("ForgottenController.byPath");
    }

    private static List<String> unmarked(Collection<HandlerMethod> apis) {
        return apis.stream()
                // 스프링이 만든 /error 는 뺀다
                .filter(api -> api.getBeanType().getPackageName().startsWith("lab."))
                .filter(api -> !api.hasMethodAnnotation(OwnerOnly.class) && !api.hasMethodAnnotation(AnyMember.class))
                .map(api -> api.getBeanType().getSimpleName() + "." + api.getMethod().getName())
                .toList();
    }

    /** 스프링에 등록하지 않는다. 등록하면 위 첫 테스트가 실패한다. */
    static class ForgottenController {

        @GetMapping("/api/members/{memberId}/cards")
        public String byPath(@PathVariable long memberId) {
            return "카드";
        }
    }
}
