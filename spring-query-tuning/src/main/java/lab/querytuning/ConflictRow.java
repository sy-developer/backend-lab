package lab.querytuning;

import java.time.LocalDate;
import java.time.LocalTime;

/** 다른 회의와 시간이 겹치는 회의 한 건. 참석자 한 명마다 한 행이다. */
public record ConflictRow(
        Long memberId,
        String memberName,
        String team,
        Long bookingId,
        String title,
        String roomName,
        String organizer,
        LocalDate bookingDate,
        LocalTime startTime,
        LocalTime endTime) {
}
