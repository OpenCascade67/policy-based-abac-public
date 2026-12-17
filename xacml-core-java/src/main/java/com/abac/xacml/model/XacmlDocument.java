package com.abac.xacml.model;

/**
 * A stored document: one top-level Policy or PolicySet.
 * <p>
 * The model follows the XACML 3.0 core policy language (OASIS xacml-3.0-core-spec-os, schema wd-17) and keeps the
 * identifiers XACML uses (URNs for data types, categories, functions and algorithms), so a document converts to and
 * from XACML XML without loss. Not modelled: AttributeSelector and the XPath functions, PolicyIssuer,
 * MaxDelegationDepth and PolicyDefaults, and combiner parameters (no standard combining algorithm reads them).
 */
public class XacmlDocument {

    private XacmlDocumentKind kind = XacmlDocumentKind.POLICY;
    private XacmlPolicy policy;
    private XacmlPolicySet policySet;

    public static XacmlDocument of(XacmlPolicy policy) {
        XacmlDocument d = new XacmlDocument();
        d.kind = XacmlDocumentKind.POLICY;
        d.policy = policy;
        return d;
    }

    public static XacmlDocument of(XacmlPolicySet policySet) {
        XacmlDocument d = new XacmlDocument();
        d.kind = XacmlDocumentKind.POLICY_SET;
        d.policySet = policySet;
        return d;
    }

    public XacmlDocumentKind getKind() { return kind; }
    public void setKind(XacmlDocumentKind kind) { this.kind = kind == null ? XacmlDocumentKind.POLICY : kind; }

    public XacmlPolicy getPolicy() { return policy; }
    public void setPolicy(XacmlPolicy policy) { this.policy = policy; }

    public XacmlPolicySet getPolicySet() { return policySet; }
    public void setPolicySet(XacmlPolicySet policySet) { this.policySet = policySet; }

    public boolean holdsPolicySet() { return kind == XacmlDocumentKind.POLICY_SET; }

    /** True when the member for {@link #getKind()} is missing. */
    public boolean empty() { return kind == XacmlDocumentKind.POLICY ? policy == null : policySet == null; }

    /** PolicyId or PolicySetId. */
    public String id() {
        String id = kind == XacmlDocumentKind.POLICY ? (policy == null ? null : policy.getPolicyId())
                : (policySet == null ? null : policySet.getPolicySetId());
        return id == null ? "" : id;
    }

    public String version() {
        String v = kind == XacmlDocumentKind.POLICY ? (policy == null ? null : policy.getVersion())
                : (policySet == null ? null : policySet.getVersion());
        return v == null ? "1.0" : v;
    }

    /** The document's own Description. */
    public String description() {
        return kind == XacmlDocumentKind.POLICY ? (policy == null ? null : policy.getDescription())
                : (policySet == null ? null : policySet.getDescription());
    }
}
