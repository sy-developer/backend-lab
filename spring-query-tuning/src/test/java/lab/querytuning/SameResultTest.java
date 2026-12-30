package lab.querytuning;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;

/** 개선 전후의 결과가 행, 값, 순서까지 같은지 본다. */
class SameResultTest extends PostgresTest {

    static final List<String> TEAMS = Arrays.asList(null, "개발", "디자인", "영업", "인사", "재무", "없는팀");
    static final List<Integer> MIN_OVERLAPS = List.of(1, 30, 60, 90);

    @Autowired
    ConflictService service;

    record Period(LocalDate from, LocalDate to) {
        @Override
        public String toString() {
            return from + " ~ " + to;
        }
    }

    static Stream<Period> periods() {
        Stream<Period> months = IntStream.rangeClosed(1, 12)
                .mapToObj(m -> YearMonth.of(2026, m))
                .map(ym -> new Period(ym.atDay(1), ym.atEndOfMonth()));
        if (FULL_DATA) {
            return months;
        }
        return Stream.concat(months, Stream.of(
                new Period(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 3, 31)),
                new Period(LocalDate.of(2026, 4, 1), LocalDate.of(2026, 6, 30)),
                new Period(LocalDate.of(2026, 7, 1), LocalDate.of(2026, 9, 30)),
                new Period(LocalDate.of(2026, 10, 1), LocalDate.of(2026, 12, 31)),
                new Period(LocalDate.of(2026, 1, 1), LocalDate.of(2027, 12, 31)),
                new Period(LocalDate.of(2026, 5, 20), LocalDate.of(2026, 6, 10)),
                new Period(EdgeCases.DAY, EdgeCases.DAY),
                new Period(LocalDate.of(2030, 1, 1), LocalDate.of(2030, 1, 31))));
    }

    static List<ConflictCondition> conditions(Period period) {
        // 큰 데이터에서는 개선 전 방식이 느려서 기본 조건만 본다
        List<String> teams = FULL_DATA ? Arrays.asList((String) null) : TEAMS;
        List<Integer> overlaps = FULL_DATA ? List.of(1) : MIN_OVERLAPS;
        return teams.stream()
                .flatMap(team -> overlaps.stream()
                        .map(min -> new ConflictCondition(period.from(), period.to(), team, min)))
                .toList();
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("periods")
    void 세_방식의_결과가_행_값_순서까지_같다(Period period) {
        int rows = conditions(period).parallelStream().mapToInt(condition -> {
            List<ConflictRow> before = service.findRows(Strategy.N_PLUS_ONE, condition);

            assertThat(service.findRows(Strategy.SINGLE_QUERY, condition)).as("%s", condition)
                    .containsExactlyElementsOf(before);
            assertThat(service.findRows(Strategy.MATERIALIZED, condition)).as("%s", condition)
                    .containsExactlyElementsOf(before);
            return before.size();
        }).sum();
        System.out.printf("비교 %s: 조건 %d개, 행 %d개%n", period, conditions(period).size(), rows);

        // 빈 결과끼리만 비교하고 통과하는 일을 막는다
        if (period.from().getYear() < 2030) {
            assertThat(rows).isPositive();
        } else {
            assertThat(rows).isZero();
        }
    }

    /** 세 방식이 똑같이 틀렸을 수도 있다. SQL을 쓰지 않고 자바로 따로 계산한 답과도 비교한다. */
    @ParameterizedTest(name = "{0}")
    @MethodSource("periods")
    void 자바로_따로_계산한_답과도_같다(Period period) {
        List<Attendance> attendances = loadAttendances(period);
        for (ConflictCondition condition : conditions(period)) {
            assertThat(service.findRows(Strategy.MATERIALIZED, condition)).as("%s", condition)
                    .extracting(ConflictRow::memberId, ConflictRow::bookingId)
                    .containsExactlyElementsOf(bruteForce(attendances, condition).stream()
                            .map(a -> tuple(a.memberId(), a.bookingId()))
                            .toList());
        }
    }

    @Test
    void 경계_사례는_손으로_정한_답과_같다() {
        assertThat(titles(1)).containsExactly(
                "경계-같은시각:D1", "경계-같은시각:D2",
                "경계-동명:E1", "경계-동명:E2",
                "경계-동명:E1", "경계-동명:E2",
                "경계-세건:B1", "경계-세건:B2", "경계-세건:B3");
        // 45분 이상만: B1(30분)이 빠진다
        assertThat(titles(45)).containsExactly(
                "경계-같은시각:D1", "경계-같은시각:D2",
                "경계-동명:E1", "경계-동명:E2",
                "경계-동명:E1", "경계-동명:E2",
                "경계-세건:B2", "경계-세건:B3");
    }

    private List<String> titles(int minOverlap) {
        return service.findRows(Strategy.MATERIALIZED,
                        new ConflictCondition(EdgeCases.DAY, EdgeCases.DAY, null, minOverlap))
                .stream()
                .map(row -> row.memberName() + ":" + row.title())
                .toList();
    }

    record Attendance(Long memberId, String memberName, String team, Long bookingId,
                      LocalDate date, LocalTime start, LocalTime end) {

        boolean overlaps(Attendance other, int minMinutes) {
            LocalTime latestStart = start.isAfter(other.start) ? start : other.start;
            LocalTime earliestEnd = end.isBefore(other.end) ? end : other.end;
            return !bookingId.equals(other.bookingId)
                    && date.equals(other.date)
                    && latestStart.plusMinutes(minMinutes).compareTo(earliestEnd) <= 0;
        }
    }

    private List<Attendance> loadAttendances(Period period) {
        return jdbc.query("""
                        SELECT m.id, m.name, m.team, b.id, b.booking_date, b.start_time, b.end_time
                          FROM booking b
                          JOIN booking_attendee a ON a.booking_id = b.id
                          JOIN member m ON m.id = a.member_id
                         WHERE b.status = 'CONFIRMED' AND b.booking_date BETWEEN ? AND ?
                        """,
                (rs, i) -> new Attendance(rs.getLong(1), rs.getString(2), rs.getString(3), rs.getLong(4),
                        rs.getObject(5, LocalDate.class), rs.getObject(6, LocalTime.class),
                        rs.getObject(7, LocalTime.class)),
                period.from(), period.to());
    }

    private static List<Attendance> bruteForce(List<Attendance> all, ConflictCondition condition) {
        Map<Long, List<Attendance>> byMember = new HashMap<>();
        all.forEach(a -> byMember.computeIfAbsent(a.memberId(), id -> new ArrayList<>()).add(a));
        return all.stream()
                .filter(a -> condition.team() == null || condition.team().equals(a.team()))
                .filter(a -> byMember.get(a.memberId()).stream()
                        .anyMatch(b -> a.overlaps(b, condition.minOverlapMinutes())))
                .sorted(Comparator.comparing(Attendance::memberName)
                        .thenComparing(Attendance::memberId)
                        .thenComparing(Attendance::date)
                        .thenComparing(Attendance::start)
                        .thenComparing(Attendance::bookingId))
                .toList();
    }
}
