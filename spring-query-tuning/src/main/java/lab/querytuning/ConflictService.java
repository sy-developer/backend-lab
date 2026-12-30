package lab.querytuning;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;

@Service
public class ConflictService {

    private final ConflictMapper mapper;

    public ConflictService(ConflictMapper mapper) {
        this.mapper = mapper;
    }

    public List<MemberConflicts> find(Strategy strategy, ConflictCondition condition) {
        return group(findRows(strategy, condition));
    }

    List<ConflictRow> findRows(Strategy strategy, ConflictCondition condition) {
        return switch (strategy) {
            case N_PLUS_ONE -> findOneByOne(condition);
            case SINGLE_QUERY -> mapper.findAllBySingleQuery(condition);
            case MATERIALIZED -> mapper.findAllByMaterializedCte(condition);
        };
    }

    /** 개선 전 구조. 겹치는 사람이 N명이면 쿼리가 1 + N번 나간다. */
    private List<ConflictRow> findOneByOne(ConflictCondition condition) {
        List<ConflictRow> rows = new ArrayList<>();
        for (ConflictedMember member : mapper.findConflictedMembers(condition)) {
            rows.addAll(mapper.findConflictsOfMember(condition, member.memberId()));
        }
        return rows;
    }

    /** 쿼리가 정한 순서를 그대로 지키며 사람별로 묶는다. */
    private static List<MemberConflicts> group(List<ConflictRow> rows) {
        Map<Long, MemberConflicts> grouped = new LinkedHashMap<>();
        for (ConflictRow row : rows) {
            grouped.computeIfAbsent(row.memberId(),
                            id -> new MemberConflicts(id, row.memberName(), row.team(), new ArrayList<>()))
                    .bookings()
                    .add(MemberConflicts.Booking.from(row));
        }
        return List.copyOf(grouped.values());
    }
}
