package lab.querytuning;

import jakarta.validation.constraints.Min;
import java.time.LocalDate;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class ConflictController {

    static final String QUERY_COUNT_HEADER = "X-Query-Count";

    private final ConflictService service;
    private final QueryCounter queryCounter;

    public ConflictController(ConflictService service, QueryCounter queryCounter) {
        this.service = service;
        this.queryCounter = queryCounter;
    }

    /** 기간 안에서 회의 시간이 겹치는 참석자를 찾는다. */
    @GetMapping("/api/attendee-conflicts/{strategy}")
    public ResponseEntity<List<MemberConflicts>> find(
            @PathVariable String strategy,
            @RequestParam LocalDate from,
            @RequestParam LocalDate to,
            @RequestParam(required = false) String team,
            @RequestParam(defaultValue = "1") @Min(1) int minOverlapMinutes) {
        if (from.isAfter(to)) {
            throw new IllegalArgumentException("from 은 to 보다 늦을 수 없습니다.");
        }
        Strategy selected = Strategy.fromPath(strategy);
        queryCounter.reset();
        List<MemberConflicts> body = service.find(selected,
                new ConflictCondition(from, to, team, minOverlapMinutes));
        return ResponseEntity.ok()
                .header(QUERY_COUNT_HEADER, String.valueOf(queryCounter.get()))
                .body(body);
    }

    @ExceptionHandler(IllegalArgumentException.class)
    ProblemDetail badRequest(IllegalArgumentException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, e.getMessage());
    }
}
