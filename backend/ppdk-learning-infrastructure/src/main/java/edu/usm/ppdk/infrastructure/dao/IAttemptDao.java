package edu.usm.ppdk.infrastructure.dao;
import edu.usm.ppdk.infrastructure.dao.po.*;
import org.apache.ibatis.annotations.*;
import java.time.Instant;
import java.util.List;
@Mapper
public interface IAttemptDao {
    AttemptReferencePO reference(String id);
    AttemptPO find(@Param("id")String id,@Param("owner")String owner,@Param("detail")boolean detail);
    int insert(AttemptPO attempt);
    int insertItem(ItemResultPO item);
    int insertItems(@Param("items")List<ItemResultPO> items);
    int insertReward(@Param("id")String id,@Param("kind")String kind,@Param("grantedAt")Instant grantedAt);
}
