package lab.ownercheck;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.client.TestRestTemplate;

/** MockMvc는 오류 화면으로 넘어가는 과정을 거치지 않으므로, 실제 서버를 띄워 상태 코드를 확인한다. */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
class RealServerTest {

    @Autowired
    TestRestTemplate http;

    @Test
    void 실제_서버에서도_본인_200_남_403_로그인_안_함_401이다() {
        String url = "/api/members/1001/payments";

        assertThat(status("1001", url)).isEqualTo(200);
        assertThat(status("1002", url)).isEqualTo(403);
        assertThat(http.getForEntity(url, String.class).getStatusCode().value()).isEqualTo(401);
    }

    @Test
    void 없는_주소는_404다() {
        assertThat(status("1001", "/unsafe/members/1002/payments")).isEqualTo(404);
    }

    private int status(String loginId, String url) {
        return http.withBasicAuth(loginId, "demo").getForEntity(url, String.class).getStatusCode().value();
    }
}
