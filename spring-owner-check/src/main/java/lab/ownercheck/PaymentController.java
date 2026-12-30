package lab.ownercheck;

import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/** 막은 후. 회원 번호가 경로, 쿼리, 본문에 있는 경우를 하나씩 둔다. */
@RestController
public class PaymentController {

    public record RefundRequest(Long memberId, long paymentId) {
    }

    private final PaymentStore store;

    public PaymentController(PaymentStore store) {
        this.store = store;
    }

    @OwnerOnly(value = "#memberId", allow = Role.ADMIN)
    @GetMapping("/api/members/{memberId}/payments")
    public List<Payment> byPath(@PathVariable long memberId) {
        return store.findByMember(memberId);
    }

    @OwnerOnly(value = "#memberId", allow = Role.ADMIN)
    @GetMapping("/api/payments")
    public List<Payment> byQuery(@RequestParam long memberId) {
        return store.findByMember(memberId);
    }

    /** 환불 신청은 관리자도 대신할 수 없다. */
    @OwnerOnly("#request.memberId")
    @PostMapping("/api/refunds")
    public Payment byBody(@RequestBody RefundRequest request) {
        return store.findOne(request.memberId(), request.paymentId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    @AnyMember
    @GetMapping("/api/plans")
    public List<String> plans() {
        return List.of("베이직", "스탠다드", "프리미엄");
    }
}
