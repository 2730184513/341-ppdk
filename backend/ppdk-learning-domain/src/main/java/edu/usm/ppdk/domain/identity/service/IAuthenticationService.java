package edu.usm.ppdk.domain.identity.service;

import edu.usm.ppdk.domain.identity.model.valobj.UsernameVO;
import edu.usm.ppdk.types.common.TeacherId;

public interface IAuthenticationService {
    TeacherId authenticate(UsernameVO username, String password);
}
