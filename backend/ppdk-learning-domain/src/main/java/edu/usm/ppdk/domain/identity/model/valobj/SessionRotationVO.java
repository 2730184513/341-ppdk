package edu.usm.ppdk.domain.identity.model.valobj;

import edu.usm.ppdk.domain.identity.model.aggregate.BrowserSessionAggregate;

/** For a case to give the HTTP adapter a new cookie. Keep the full object out of serialized responses. */
public record SessionRotationVO(BrowserSessionAggregate session, String credential) {
    @Override public String toString() { return "SessionRotationVO[redacted]"; }
}
