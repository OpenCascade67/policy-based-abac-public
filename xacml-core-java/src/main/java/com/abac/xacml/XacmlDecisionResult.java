package com.abac.xacml;

import com.abac.xacml.model.XacmlResultNote;

import java.util.List;

/**
 * The outcome of an evaluation.
 *
 * @param decidingPolicies the policies and policy sets whose result was the final decision, outermost last
 */
public record XacmlDecisionResult(XacmlDecision decision, String statusCode, String statusMessage,
                                  List<XacmlResultNote> obligations, List<XacmlResultNote> advice,
                                  List<XacmlPolicyIdentifier> decidingPolicies) {

    public XacmlDecisionResult {
        if (statusCode == null) statusCode = XacmlIds.Status.OK;
        obligations = obligations == null ? List.of() : List.copyOf(obligations);
        advice = advice == null ? List.of() : List.copyOf(advice);
        decidingPolicies = decidingPolicies == null ? List.of() : List.copyOf(decidingPolicies);
    }

    /** An Indeterminate result for an error found before evaluation (for example a request that cannot be read). */
    public static XacmlDecisionResult indeterminate(XacmlIndeterminateException ex) {
        return new XacmlDecisionResult(XacmlDecision.INDETERMINATE, ex.statusCode(), ex.getMessage(), null, null, null);
    }
}
