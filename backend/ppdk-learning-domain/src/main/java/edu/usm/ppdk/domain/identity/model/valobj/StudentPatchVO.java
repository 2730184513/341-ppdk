package edu.usm.ppdk.domain.identity.model.valobj;

import edu.usm.ppdk.types.exception.BusinessException;

/** null 表示未提供该字段；HTTP 适配层另行拒绝显式 JSON null。 */
public record StudentPatchVO(String alias, AvatarKeyVO avatarKey, SupportSettingsVO settings, Boolean archived) {
    public StudentPatchVO {
        if (alias == null && avatarKey == null && settings == null && archived == null) {
            throw BusinessException.invalid("$", "At least one profile field is required");
        }
        if (Boolean.FALSE.equals(archived)) {
            throw BusinessException.invalid("archived", "Archiving cannot be reversed");
        }
    }
}
