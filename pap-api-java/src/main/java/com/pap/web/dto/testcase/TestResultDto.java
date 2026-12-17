package com.pap.web.dto.testcase;

import com.abac.xacml.model.XacmlResultNote;
import com.pap.domain.model.TestDecision;
import com.pap.domain.model.TestResult;
import com.pap.json.EnumNames;

import java.time.Instant;
import java.util.List;

/** {@code decision} is one of "Permit", "Deny", "NotApplicable", "Indeterminate". */
public record TestResultDto(String decision, List<String> matchedPolicies, Instant executedAt,
                            String statusCode, String statusMessage, List<XacmlResultNote> obligations,
                            List<XacmlResultNote> advice) {

    public TestResultDto {
        decision = decision == null ? "" : decision;
        matchedPolicies = matchedPolicies == null ? List.of() : matchedPolicies;
        obligations = obligations == null ? List.of() : obligations;
        advice = advice == null ? List.of() : advice;
    }

    public static TestResultDto from(TestResult result) {
        return new TestResultDto(EnumNames.pascal(result.decision()), result.matchedPolicies(), result.executedAt(),
                result.statusCode(), result.statusMessage(), result.obligations(), result.advice());
    }

    /** @throws IllegalArgumentException if {@code decision} is not an exact decision name */
    public TestResult toTestResult() {
        return new TestResult(EnumNames.parseExact(TestDecision.class, decision), matchedPolicies, executedAt,
                statusCode, statusMessage, obligations, advice);
    }
}
