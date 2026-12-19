package edu.usm.ppdk.domain.learning.service.impl;
import edu.usm.ppdk.domain.learning.service.IItemEvidenceValidator;
import edu.usm.ppdk.domain.learning.model.valobj.*;
import java.util.*;
/** 精确版本选择，不按未知版本回退；新增引擎只注册实现，不修改通用Counts/奖励派生。 */
public final class EvidenceValidatorRegistry {
    private final Map<EvidenceFormatVO,IItemEvidenceValidator> validators;
    public EvidenceValidatorRegistry(List<IItemEvidenceValidator> values) {
        var map=new HashMap<EvidenceFormatVO,IItemEvidenceValidator>();
        for(var validator:values)if(map.putIfAbsent(validator.format(),validator)!=null)throw new IllegalArgumentException("Duplicate evidence validator format");
        validators=Map.copyOf(map);
    }
    public IItemEvidenceValidator forType(String type,int schemaVersion,int payloadVersion) {
        var validator=validators.get(new EvidenceFormatVO(type,schemaVersion,payloadVersion));
        if(validator==null)throw EvidenceRules.invalid("format","Unsupported activity, schema or evidence payload version");return validator;
    }
}
