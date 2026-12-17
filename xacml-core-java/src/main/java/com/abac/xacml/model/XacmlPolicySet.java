package com.abac.xacml.model;

import java.util.ArrayList;
import java.util.List;

public class XacmlPolicySet {

    private String policySetId = "";
    private String version = "1.0";
    private String description;
    private String policyCombiningAlgId = "";
    private XacmlTarget target = new XacmlTarget();
    private List<XacmlPolicySetChild> children = new ArrayList<>();
    private List<XacmlEffectExpression> obligations = new ArrayList<>();
    private List<XacmlEffectExpression> advice = new ArrayList<>();

    public String getPolicySetId() { return policySetId; }
    public void setPolicySetId(String policySetId) { this.policySetId = policySetId == null ? "" : policySetId; }

    public String getVersion() { return version; }
    public void setVersion(String version) { this.version = version == null ? "1.0" : version; }

    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }

    public String getPolicyCombiningAlgId() { return policyCombiningAlgId; }
    public void setPolicyCombiningAlgId(String id) { this.policyCombiningAlgId = id == null ? "" : id; }

    public XacmlTarget getTarget() { return target; }
    public void setTarget(XacmlTarget target) { this.target = target == null ? new XacmlTarget() : target; }

    /** Members in document order. */
    public List<XacmlPolicySetChild> getChildren() { return children; }
    public void setChildren(List<XacmlPolicySetChild> children) { this.children = Lists.mutable(children); }

    public List<XacmlEffectExpression> getObligations() { return obligations; }
    public void setObligations(List<XacmlEffectExpression> obligations) { this.obligations = Lists.mutable(obligations); }

    public List<XacmlEffectExpression> getAdvice() { return advice; }
    public void setAdvice(List<XacmlEffectExpression> advice) { this.advice = Lists.mutable(advice); }
}
