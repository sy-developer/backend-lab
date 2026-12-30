package lab.ownercheck;

import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/**
 * 막기 전. 일부러 취약하게 둔 비교용 코드이므로 따라 쓰지 않는다.
 * 로그인만 하면 주소의 번호를 바꿔 남의 결제 내역을 볼 수 있다.
 * 기본값은 꺼짐이고 lab.unsafe-api=true 일 때만 등록된다.
 */
@RestController
@ConditionalOnProperty(name = "lab.unsafe-api", havingValue = "true")
public class UnsafePaymentController {

    private final PaymentStore store;

    public UnsafePaymentController(PaymentStore store) {
        this.store = store;
    }

    @GetMapping("/unsafe/members/{memberId}/payments")
    public List<Payment> byPath(@PathVariable long memberId) {
        return store.findByMember(memberId);
    }
}
