package com.abac.xacml.model;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class XacmlAnyOf {

    /** PAP extension: the Shared Library condition group with this id, resolved when evaluated or exported. */
    private UUID sharedComponentId;
    private List<XacmlAllOf> allOf = new ArrayList<>();

    public UUID getSharedComponentId() { return sharedComponentId; }
    public void setSharedComponentId(UUID sharedComponentId) { this.sharedComponentId = sharedComponentId; }

    public List<XacmlAllOf> getAllOf() { return allOf; }
    public void setAllOf(List<XacmlAllOf> allOf) { this.allOf = Lists.mutable(allOf); }
}
