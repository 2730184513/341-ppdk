package edu.usm.ppdk.infrastructure.dao;
import edu.usm.ppdk.infrastructure.dao.po.*;
import org.apache.ibatis.annotations.*;
import java.time.Instant;
@Mapper
public interface IAttemptDao {
    AttemptReferencePO reference(String id);
    AttemptPO find(@Param("id")String id,@Param("owner")String owner,@Param("detail")boolean detail);
    int insert(AttemptPO attempt);
    int insertItem(ItemResultPO item);
    int insertReward(@Param("id")String id,@Param("kind")String kind,@Param("grantedAt")Instant grantedAt);
}
