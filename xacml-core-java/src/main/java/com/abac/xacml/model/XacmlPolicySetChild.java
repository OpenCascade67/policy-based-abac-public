package com.abac.xacml.model;

/** One member of a PolicySet: an inline Policy or PolicySet, or a reference to one. Only the member for its kind is used. */
public class XacmlPolicySetChild {

    private XacmlChildKind kind = XacmlChildKind.POLICY;
    private XacmlPolicy policy;
    private XacmlPolicySet policySet;
    private XacmlIdReference reference;

    public static XacmlPolicySetChild of(XacmlPolicy policy) {
        XacmlPolicySetChild c = new XacmlPolicySetChild();
        c.kind = XacmlChildKind.POLICY;
        c.policy = policy;
        return c;
    }

    public static XacmlPolicySetChild of(XacmlPolicySet set) {
        XacmlPolicySetChild c = new XacmlPolicySetChild();
        c.kind = XacmlChildKind.POLICY_SET;
        c.policySet = set;
        return c;
    }

    public static XacmlPolicySetChild reference(XacmlIdReference reference, boolean isPolicySet) {
        XacmlPolicySetChild c = new XacmlPolicySetChild();
        c.kind = isPolicySet ? XacmlChildKind.POLICY_SET_ID_REFERENCE : XacmlChildKind.POLICY_ID_REFERENCE;
        c.reference = reference;
        return c;
    }

    public XacmlChildKind getKind() { return kind; }
    public void setKind(XacmlChildKind kind) { this.kind = kind == null ? XacmlChildKind.POLICY : kind; }

    public XacmlPolicy getPolicy() { return policy; }
    public void setPolicy(XacmlPolicy policy) { this.policy = policy; }

    public XacmlPolicySet getPolicySet() { return policySet; }
    public void setPolicySet(XacmlPolicySet policySet) { this.policySet = policySet; }

    public XacmlIdReference getReference() { return reference; }
    public void setReference(XacmlIdReference reference) { this.reference = reference; }

    public boolean holdsReference() {
        return kind == XacmlChildKind.POLICY_ID_REFERENCE || kind == XacmlChildKind.POLICY_SET_ID_REFERENCE;
    }
}
