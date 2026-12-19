package edu.usm.ppdk.domain.identity.service;

import edu.usm.ppdk.domain.identity.model.valobj.UsernameVO;
import edu.usm.ppdk.types.common.TeacherId;

/** 封装教师种子账号的幂等校验与受控写入，避免 Case 直接访问教师仓储与密码端口。 */
public interface ITeacherSeedService {
    void seedTeacher(TeacherId id, UsernameVO username, String rawPassword);
}
