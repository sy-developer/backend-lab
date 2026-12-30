package lab.ownercheck;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

/** 회원 1001이 번호를 1001 ~ 1100으로 바꿔 가며 부를 때 남의 내역이 몇 건 보이는지 센다. */
@SpringBootTest(properties = "lab.unsafe-api=true")
@AutoConfigureMockMvc
class BeforeAfterTest {

    @Autowired
    MockMvc mvc;

    @Test
    void 막기_전에는_남의_내역이_다_보이고_막은_후에는_하나도_안_보인다() throws Exception {
        int before = countOthersVisible("/unsafe/members/{id}/payments");
        int after = countOthersVisible("/api/members/{id}/payments");

        System.out.printf("측정: 다른 회원 99명 중 내역이 보인 사람 - 막기 전 %d명, 막은 후 %d명%n", before, after);
        assertThat(before).isEqualTo(99);
        assertThat(after).isZero();
    }

    private int countOthersVisible(String url) throws Exception {
        int visible = 0;
        for (int memberId = 1002; memberId <= 1100; memberId++) {
            var response = mvc.perform(get(url, memberId).with(httpBasic("1001", "demo"))).andReturn().getResponse();
            if (response.getStatus() == 200 && response.getContentAsString().contains("\"memberId\":" + memberId)) {
                visible++;
            }
        }
        return visible;
    }
}
