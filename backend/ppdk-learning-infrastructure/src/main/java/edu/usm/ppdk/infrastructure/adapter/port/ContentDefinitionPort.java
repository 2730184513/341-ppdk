package edu.usm.ppdk.infrastructure.adapter.port;

import edu.usm.ppdk.domain.curriculum.adapter.port.IContentDefinitionPort;
import edu.usm.ppdk.domain.curriculum.model.aggregate.ActivityVersionAggregate;

public final class ContentDefinitionPort implements IContentDefinitionPort {
    private final ActivityDefinitionCodec codec;
    private final ContentResourceVerifier resources;
    public ContentDefinitionPort(ActivityDefinitionCodec codec, ContentResourceVerifier resources) { this.codec=codec; this.resources=resources; }
    public ActivityVersionAggregate decodeAndVerify(String definition) {
        var value = codec.read(definition); resources.verify(value); return value;
    }
}
