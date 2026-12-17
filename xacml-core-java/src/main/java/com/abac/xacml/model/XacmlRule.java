package com.abac.xacml.model;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class XacmlRule {

    private String ruleId = "";
    private XacmlEffect effect = XacmlEffect.PERMIT;
    private String description;
    private XacmlTarget target = new XacmlTarget();
    private XacmlExpression condition;
    private List<XacmlEffectExpression> obligations = new ArrayList<>();
    private List<XacmlEffectExpression> advice = new ArrayList<>();
    /**
     * PAP extension: this rule is the Shared Library entry with this id, resolved when evaluated or exported. The
     * other members are then ignored. XACML has no rule references, so exported XML carries the rule inline.
     */
    private UUID sharedRuleId;

    public static XacmlRule shared(UUID sharedRuleId) {
        XacmlRule r = new XacmlRule();
        r.ruleId = sharedRuleId.toString();
        r.sharedRuleId = sharedRuleId;
        return r;
    }

    public String getRuleId() { return ruleId; }
    public void setRuleId(String ruleId) { this.ruleId = ruleId == null ? "" : ruleId; }

    public XacmlEffect getEffect() { return effect; }
    public void setEffect(XacmlEffect effect) { this.effect = effect == null ? XacmlEffect.PERMIT : effect; }

    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }

    public XacmlTarget getTarget() { return target; }
    public void setTarget(XacmlTarget target) { this.target = target == null ? new XacmlTarget() : target; }

    public XacmlExpression getCondition() { return condition; }
    public void setCondition(XacmlExpression condition) { this.condition = condition; }

    public List<XacmlEffectExpression> getObligations() { return obligations; }
    public void setObligations(List<XacmlEffectExpression> obligations) { this.obligations = Lists.mutable(obligations); }

    public List<XacmlEffectExpression> getAdvice() { return advice; }
    public void setAdvice(List<XacmlEffectExpression> advice) { this.advice = Lists.mutable(advice); }

    public UUID getSharedRuleId() { return sharedRuleId; }
    public void setSharedRuleId(UUID sharedRuleId) { this.sharedRuleId = sharedRuleId; }
}
