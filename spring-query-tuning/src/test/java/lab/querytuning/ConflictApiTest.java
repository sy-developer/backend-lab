package lab.querytuning;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;

/** API 응답과 쿼리 호출 횟수 */
@AutoConfigureMockMvc
class ConflictApiTest extends PostgresTest {

    private static final String MARCH = "?from=2026-03-01&to=2026-03-31";

    @Autowired
    MockMvc mvc;

    @Test
    void 응답_본문이_바이트까지_같다() throws Exception {
        byte[] before = call(Strategy.N_PLUS_ONE).getContentAsByteArray();

        assertThat(call(Strategy.SINGLE_QUERY).getContentAsByteArray()).isEqualTo(before);
        assertThat(call(Strategy.MATERIALIZED).getContentAsByteArray()).isEqualTo(before);
    }

    @Test
    void 개선_전은_사람_수만큼_쿼리가_늘고_개선_후는_한_번이다() throws Exception {
        MockHttpServletResponse before = call(Strategy.N_PLUS_ONE);
        int members = JsonPath.<Integer>read(before.getContentAsString(), "$.length()");

        assertThat(members).isGreaterThan(1);
        assertThat(queryCount(before)).isEqualTo(1 + members);
        assertThat(queryCount(call(Strategy.SINGLE_QUERY))).isEqualTo(1);
        assertThat(queryCount(call(Strategy.MATERIALIZED))).isEqualTo(1);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "/unknown?from=2026-03-01&to=2026-03-31",
            "/materialized?from=2026-03-31&to=2026-03-01",
            "/materialized?from=2026-03-01",
            "/materialized?from=2026-13-01&to=2026-03-31",
            "/materialized?from=2026-03-01&to=2026-03-31&minOverlapMinutes=0"})
    void 잘못된_요청은_400이다(String path) throws Exception {
        mvc.perform(get("/api/attendee-conflicts" + path)).andExpect(status().isBadRequest());
    }

    private MockHttpServletResponse call(Strategy strategy) throws Exception {
        return mvc.perform(get("/api/attendee-conflicts/" + strategy.path() + MARCH))
                .andExpect(status().isOk())
                .andReturn().getResponse();
    }

    private static int queryCount(MockHttpServletResponse response) {
        return Integer.parseInt(response.getHeader(ConflictController.QUERY_COUNT_HEADER));
    }
}
