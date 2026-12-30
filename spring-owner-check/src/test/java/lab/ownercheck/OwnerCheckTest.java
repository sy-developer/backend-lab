package lab.ownercheck;

import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.is;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** 회원 1001의 정보를 본인, 남, 관리자, 로그인 안 한 사람이 부른다. */
@SpringBootTest
@AutoConfigureMockMvc
class OwnerCheckTest {

    private static final String ME = "1001";
    private static final String OTHER = "1002";
    private static final String ADMIN = "9001";

    /** 회원 번호가 들어가는 자리 */
    enum Place {
        PATH, QUERY, BODY;

        MockHttpServletRequestBuilder requestFor(String memberId) {
            return switch (this) {
                case PATH -> get("/api/members/" + memberId + "/payments");
                case QUERY -> get("/api/payments").param("memberId", memberId);
                case BODY -> refund("{\"memberId\": " + memberId + ", \"paymentId\": 5001}");
            };
        }
    }

    @Autowired
    MockMvc mvc;

    @ParameterizedTest
    @EnumSource(Place.class)
    void 본인은_볼_수_있다(Place place) throws Exception {
        call(ME, place.requestFor(ME)).andExpect(status().isOk());
    }

    @ParameterizedTest
    @EnumSource(Place.class)
    void 남은_403이고_내용이_새지_않는다(Place place) throws Exception {
        call(OTHER, place.requestFor(ME)).andExpect(status().isForbidden()).andExpect(content().string(""));
    }

    @ParameterizedTest
    @EnumSource(Place.class)
    void 로그인하지_않으면_401이다(Place place) throws Exception {
        mvc.perform(place.requestFor(ME)).andExpect(status().isUnauthorized());
    }

    @ParameterizedTest
    @EnumSource(value = Place.class, names = {"PATH", "QUERY"})
    void 관리자는_남의_내역을_볼_수_있다(Place place) throws Exception {
        call(ADMIN, place.requestFor(ME)).andExpect(status().isOk());
    }

    @Test
    void 관리자도_허용하지_않은_API는_403이다() throws Exception {
        call(ADMIN, Place.BODY.requestFor(ME)).andExpect(status().isForbidden());
    }

    @Test
    void 본문에_회원_번호가_없으면_막는다() throws Exception {
        call(ME, refund("{\"paymentId\": 5001}")).andExpect(status().isForbidden());
    }

    @Test
    void 회원_번호는_내_것이고_결제_번호만_남의_것이면_404다() throws Exception {
        call(ME, refund("{\"memberId\": 1001, \"paymentId\": 5002}")).andExpect(status().isNotFound());
    }

    @Test
    void 쿼리에_번호를_두_개_넣어도_내_것만_나온다() throws Exception {
        call(ME, get("/api/payments?memberId=1001&memberId=1002"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].memberId", everyItem(is(1001))));
        call(ME, get("/api/payments?memberId=1002&memberId=1001")).andExpect(status().isForbidden());
    }

    @Test
    void 막기_전_API는_기본으로_꺼져_있다() throws Exception {
        call(ME, get("/unsafe/members/1001/payments")).andExpect(status().isNotFound());
    }

    private ResultActions call(String loginId, MockHttpServletRequestBuilder request) throws Exception {
        return mvc.perform(request.with(httpBasic(loginId, "demo")));
    }

    private static MockHttpServletRequestBuilder refund(String json) {
        return post("/api/refunds").contentType(MediaType.APPLICATION_JSON).content(json);
    }
}
