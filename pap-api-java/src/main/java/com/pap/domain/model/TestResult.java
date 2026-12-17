package com.pap.domain.model;

import com.abac.xacml.model.XacmlResultNote;

import java.time.Instant;
import java.util.List;

/** The latest run of a test case: the XACML decision with its status, obligations and advice. */
public record TestResult(TestDecision decision, List<String> matchedPolicies, Instant executedAt,
                         String statusCode, String statusMessage, List<XacmlResultNote> obligations,
                         List<XacmlResultNote> advice) {

    public TestResult {
        decision = decision == null ? TestDecision.PERMIT : decision;
        matchedPolicies = matchedPolicies == null ? List.of() : matchedPolicies;
        obligations = obligations == null ? List.of() : obligations;
        advice = advice == null ? List.of() : advice;
    }
}
