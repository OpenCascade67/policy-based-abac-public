package com.abac.xacml.model;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** A target: AND of AnyOf, each an OR of AllOf, each an AND of Match. No AnyOf matches everything. */
public class XacmlTarget {

    /** PAP library link: when set, this target is resolved from the Shared Library on evaluation and XML export. */
    private UUID sharedTargetId;
    private List<XacmlAnyOf> anyOf = new ArrayList<>();

    public UUID getSharedTargetId() { return sharedTargetId; }
    public void setSharedTargetId(UUID sharedTargetId) { this.sharedTargetId = sharedTargetId; }

    public List<XacmlAnyOf> getAnyOf() { return anyOf; }
    public void setAnyOf(List<XacmlAnyOf> anyOf) { this.anyOf = Lists.mutable(anyOf); }
}
