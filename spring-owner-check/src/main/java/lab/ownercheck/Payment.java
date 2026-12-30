package lab.ownercheck;

import java.time.LocalDate;

/** 구독 서비스의 결제 내역 한 건 */
public record Payment(long id, long memberId, String plan, int amount, LocalDate paidOn) {
}
