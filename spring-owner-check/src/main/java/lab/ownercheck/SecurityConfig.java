package lab.ownercheck;

import jakarta.servlet.DispatcherType;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.SecurityFilterChain;

/** 로그인했는지는 여기서, 본인인지는 {@link OwnerCheckAspect} 에서 확인한다. */
@Configuration
public class SecurityConfig {

    @Bean
    SecurityFilterChain security(HttpSecurity http) throws Exception {
        return http
                .authorizeHttpRequests(requests -> requests
                        // 403, 404 응답을 만드는 내부 이동까지 막으면 모두 401로 바뀐다
                        .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                        .anyRequest().authenticated())
                .httpBasic(Customizer.withDefaults())
                // 로그인 정보를 쿠키가 아니라 요청마다 헤더로 받고 세션을 만들지 않는다
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .csrf(AbstractHttpConfigurer::disable)
                .build();
    }

    /** 예제용 계정. 아이디가 곧 회원 번호이고 비밀번호는 모두 demo 다. */
    @Bean
    UserDetailsService users() {
        return new InMemoryUserDetailsManager(
                user("1001", Role.MEMBER), user("1002", Role.MEMBER), user("9001", Role.ADMIN));
    }

    private static UserDetails user(String memberId, Role role) {
        return User.withUsername(memberId).password("{noop}demo").roles(role.name()).build();
    }
}
