package com.abac.xacml.model;

import java.util.UUID;

/** MatchId(literal, each value of the designated attribute): true when any value matches. */
public class XacmlMatch {

    /** PAP extension: the Shared Library match with this id, resolved when evaluated or exported. */
    private UUID sharedComponentId;
    private String matchId = "";
    private XacmlAttributeValue value = new XacmlAttributeValue();
    private XacmlDesignator designator = new XacmlDesignator();

    public UUID getSharedComponentId() { return sharedComponentId; }
    public void setSharedComponentId(UUID sharedComponentId) { this.sharedComponentId = sharedComponentId; }

    public String getMatchId() { return matchId; }
    public void setMatchId(String matchId) { this.matchId = matchId == null ? "" : matchId; }

    public XacmlAttributeValue getValue() { return value; }
    public void setValue(XacmlAttributeValue value) { this.value = value == null ? new XacmlAttributeValue() : value; }

    public XacmlDesignator getDesignator() { return designator; }
    public void setDesignator(XacmlDesignator designator) { this.designator = designator == null ? new XacmlDesignator() : designator; }
}
