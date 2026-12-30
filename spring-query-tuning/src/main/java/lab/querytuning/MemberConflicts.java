package lab.querytuning;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

/** API 응답: 참석자 한 명과 그 사람의 겹치는 회의 목록 */
public record MemberConflicts(Long memberId, String memberName, String team, List<Booking> bookings) {

    public record Booking(
            Long bookingId,
            String title,
            String roomName,
            String organizer,
            LocalDate bookingDate,
            LocalTime startTime,
            LocalTime endTime) {

        static Booking from(ConflictRow row) {
            return new Booking(row.bookingId(), row.title(), row.roomName(), row.organizer(),
                    row.bookingDate(), row.startTime(), row.endTime());
        }
    }
}
