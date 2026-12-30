package lab.querytuning;

import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface ConflictMapper {

    List<ConflictedMember> findConflictedMembers(@Param("c") ConflictCondition condition);

    List<ConflictRow> findConflictsOfMember(@Param("c") ConflictCondition condition, @Param("memberId") Long memberId);

    List<ConflictRow> findAllBySingleQuery(@Param("c") ConflictCondition condition);

    List<ConflictRow> findAllByMaterializedCte(@Param("c") ConflictCondition condition);
}
