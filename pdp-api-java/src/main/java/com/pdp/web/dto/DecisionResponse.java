package com.pdp.web.dto;

import com.abac.xacml.XacmlDecision;
import com.abac.xacml.model.XacmlResultNote;
import com.pdp.service.DecisionService;

import java.util.List;

/**
 * A decision in the PAP's test-case format.
 *
 * @param decision        "Permit", "Deny", "NotApplicable" or "Indeterminate"
 * @param matchedPolicies PAP names of the policies that produced the decision
 * @param obligations     obligations the PEP must fulfil along with the decision
 * @param advice          advice the PEP may act on
 * @param statusCode      the XACML status code ({@code urn:oasis:names:tc:xacml:1.0:status:ok} unless Indeterminate)
 * @param statusMessage   why the decision is Indeterminate, when it is
 */
public record DecisionResponse(XacmlDecision decision, List<String> matchedPolicies, List<XacmlResultNote> obligations,
                               List<XacmlResultNote> advice, String statusCode, String statusMessage) {

    public static DecisionResponse from(DecisionService.Decision decision) {
        var result = decision.result();
        return new DecisionResponse(result.decision(), decision.matchedPolicies(), result.obligations(), result.advice(),
                result.statusCode(), result.statusMessage());
    }
}
