package com.pap.web.dto.policy;

import com.abac.xacml.model.XacmlDocument;
import com.pap.domain.model.Policy;
import com.pap.web.dto.Ids;

import java.time.Instant;

/** A stored policy or policy set; {@code document} is the XACML 3.0 Policy or PolicySet. */
public record PolicyDto(
        String id,
        String name,
        String description,
        XacmlDocument document,
        String createdById,
        String lastModifiedById,
        Instant createdAt,
        Instant lastModifiedAt) {

    public static PolicyDto from(Policy policy) {
        return new PolicyDto(
                Ids.format(policy.getId()),
                policy.getName(),
                policy.getDescription(),
                policy.getDocument(),
                Ids.format(policy.getCreatedById()),
                Ids.format(policy.getLastModifiedById()),
                policy.getCreatedAt(),
                policy.getLastModifiedAt());
    }
}
