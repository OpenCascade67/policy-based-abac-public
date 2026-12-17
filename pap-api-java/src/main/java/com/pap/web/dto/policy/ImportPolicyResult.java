package com.pap.web.dto.policy;

import java.util.List;

public record ImportPolicyResult(PolicyDto policy, boolean replaced, List<String> warnings) {
}
