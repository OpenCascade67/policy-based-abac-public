package com.pap.service.xacml;

import com.abac.xacml.model.XacmlResultNote;

import java.util.List;

/**
 * @param decision        "Permit", "Deny", "NotApplicable" or "Indeterminate"
 * @param matchedPolicies PAP names (or XACML ids, for nested documents) of the policies that produced the decision
 * @param requestFormat   how the input was read; null when it could not be read
 * @param responseXml     the decision as a XACML 3.0 {@code <Response>}
 */
public record EvaluationResult(String decision, List<String> matchedPolicies, String statusCode, String statusMessage,
                               List<XacmlResultNote> obligations, List<XacmlResultNote> advice,
                               String requestFormat, String responseXml) {
}
