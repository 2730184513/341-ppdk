package edu.usm.ppdk.domain.learning.service.impl;
import edu.usm.ppdk.domain.learning.service.IItemEvidenceValidator;
import edu.usm.ppdk.domain.learning.model.valobj.*;
import java.util.*;
/** Select the exact evidence engine version. Register new engines without changing shared count or reward derivation. */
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
