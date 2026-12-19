package edu.usm.ppdk.infrastructure.dao;

import edu.usm.ppdk.infrastructure.dao.po.BrowserSessionPO;
import edu.usm.ppdk.infrastructure.dao.po.TeacherAccountPO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import java.time.Instant;

@Mapper
public interface IIdentityDao {
    TeacherAccountPO findTeacher(@Param("username") String username);
    int insertTeacher(@Param("account") TeacherAccountPO account, @Param("createdAt") Instant createdAt);
    BrowserSessionPO findSession(@Param("hash") String hash);
    BrowserSessionPO lockSession(@Param("hash") String hash);
    int insertSession(BrowserSessionPO session);
    int updateSession(BrowserSessionPO session);
    int touchSessionIfStale(@Param("id") String id, @Param("lastSeenAt") Instant lastSeenAt, @Param("staleBefore") Instant staleBefore);
    int revokeActiveLearnerSessions(@Param("contextId") String contextId, @Param("revokedAt") Instant revokedAt);
    int deleteExpiredOrRevokedSessions(@Param("now") Instant now, @Param("cutoff") Instant cutoff, @Param("limit") int limit);
}
