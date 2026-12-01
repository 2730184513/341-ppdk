package edu.usm.ppdk.domain.curriculum.model.valobj;

import edu.usm.ppdk.types.exception.BusinessException;

public record ActivityKeyVO(String id, int version) {
    public ActivityKeyVO {
        if (id == null || !id.matches("[a-z][a-z0-9-]{0,63}") || version < 1) {
            throw BusinessException.invalid("activity", "Activity slug and positive version are required");
        }
    }
}
