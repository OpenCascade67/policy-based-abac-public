package com.abac.xacml.model;

import java.util.ArrayList;
import java.util.List;

public class XacmlPolicy {

    private String policyId = "";
    private String version = "1.0";
    private String description;
    private String ruleCombiningAlgId = "";
    private XacmlTarget target = new XacmlTarget();
    private List<XacmlVariableDefinition> variables = new ArrayList<>();
    private List<XacmlRule> rules = new ArrayList<>();
    private List<XacmlEffectExpression> obligations = new ArrayList<>();
    private List<XacmlEffectExpression> advice = new ArrayList<>();

    public String getPolicyId() { return policyId; }
    public void setPolicyId(String policyId) { this.policyId = policyId == null ? "" : policyId; }

    public String getVersion() { return version; }
    public void setVersion(String version) { this.version = version == null ? "1.0" : version; }

    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }

    public String getRuleCombiningAlgId() { return ruleCombiningAlgId; }
    public void setRuleCombiningAlgId(String id) { this.ruleCombiningAlgId = id == null ? "" : id; }

    public XacmlTarget getTarget() { return target; }
    public void setTarget(XacmlTarget target) { this.target = target == null ? new XacmlTarget() : target; }

    public List<XacmlVariableDefinition> getVariables() { return variables; }
    public void setVariables(List<XacmlVariableDefinition> variables) { this.variables = Lists.mutable(variables); }

    public List<XacmlRule> getRules() { return rules; }
    public void setRules(List<XacmlRule> rules) { this.rules = Lists.mutable(rules); }

    public List<XacmlEffectExpression> getObligations() { return obligations; }
    public void setObligations(List<XacmlEffectExpression> obligations) { this.obligations = Lists.mutable(obligations); }

    public List<XacmlEffectExpression> getAdvice() { return advice; }
    public void setAdvice(List<XacmlEffectExpression> advice) { this.advice = Lists.mutable(advice); }
}
