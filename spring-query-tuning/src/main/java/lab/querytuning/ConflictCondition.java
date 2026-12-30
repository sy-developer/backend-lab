package lab.querytuning;

import java.time.LocalDate;

/** team 이 null 이면 모든 팀을 본다. */
public record ConflictCondition(LocalDate from, LocalDate to, String team, int minOverlapMinutes) {
}
