package com.pap.web.dto.testcase;

import com.abac.xacml.model.XacmlResultNote;

import java.time.Instant;
import java.util.List;

/**
 * @param requestFormat how the input was read: "Simple JSON", "XACML JSON" or "XACML XML" (null when unreadable)
 * @param responseXml   the decision as a XACML 3.0 {@code <Response>}
 */
public record RunTestCaseResponse(String decision, List<String> matchedPolicies, Instant executedAt,
                                  String statusCode, String statusMessage, List<XacmlResultNote> obligations,
                                  List<XacmlResultNote> advice, String requestFormat, String responseXml) {
}
