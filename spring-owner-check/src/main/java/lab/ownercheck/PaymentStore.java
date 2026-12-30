package lab.ownercheck;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.stream.LongStream;
import org.springframework.stereotype.Repository;

/** DB 대신 쓰는 가짜 데이터. 회원 1001 ~ 1100 이 결제를 한 건씩 갖는다. */
@Repository
public class PaymentStore {

    private final List<Payment> payments = LongStream.rangeClosed(1001, 1100)
            .mapToObj(memberId -> new Payment(memberId + 4000, memberId, "스탠다드", 9900, LocalDate.of(2026, 3, 1)))
            .toList();

    public List<Payment> findByMember(long memberId) {
        return payments.stream().filter(payment -> payment.memberId() == memberId).toList();
    }

    /** 결제 번호만으로 찾지 않고 주인도 함께 맞춘다. */
    public Optional<Payment> findOne(long memberId, long paymentId) {
        return findByMember(memberId).stream().filter(payment -> payment.id() == paymentId).findFirst();
    }
}
