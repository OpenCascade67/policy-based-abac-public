package com.pap.web.dto.policy;

/**
 * A XACML 3.0 XML file (or PAP's JSON export) to add as a policy or policy set.
 *
 * @param name    the PAP name; defaults to the document's description or id
 * @param replace replace a stored document with the same id and version instead of refusing the import
 */
public record ImportPolicyRequest(String content, String name, boolean replace) {

    public ImportPolicyRequest {
        content = content == null ? "" : content;
    }
}
