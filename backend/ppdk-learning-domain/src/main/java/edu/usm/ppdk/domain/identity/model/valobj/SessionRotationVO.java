package edu.usm.ppdk.domain.identity.model.valobj;

import edu.usm.ppdk.domain.identity.model.aggregate.BrowserSessionAggregate;

/** 仅供Case向HTTP入口交付新Cookie，不允许整体序列化。 */
public record SessionRotationVO(BrowserSessionAggregate session, String credential) {
    @Override public String toString() { return "SessionRotationVO[redacted]"; }
}
