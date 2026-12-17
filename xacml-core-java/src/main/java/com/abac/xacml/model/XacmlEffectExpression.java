package com.abac.xacml.model;

import java.util.ArrayList;
import java.util.List;

/** An ObligationExpression (effect is FulfillOn) or an AdviceExpression (effect is AppliesTo). */
public class XacmlEffectExpression {

    private String id = "";
    private XacmlEffect effect = XacmlEffect.PERMIT;
    private List<XacmlAssignmentExpression> assignments = new ArrayList<>();

    public String getId() { return id; }
    public void setId(String id) { this.id = id == null ? "" : id; }

    public XacmlEffect getEffect() { return effect; }
    public void setEffect(XacmlEffect effect) { this.effect = effect == null ? XacmlEffect.PERMIT : effect; }

    public List<XacmlAssignmentExpression> getAssignments() { return assignments; }
    public void setAssignments(List<XacmlAssignmentExpression> assignments) { this.assignments = Lists.mutable(assignments); }
}
