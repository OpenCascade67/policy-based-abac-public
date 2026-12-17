package com.pap.web.dto.sharedlibrary;

import com.abac.xacml.json.XacmlJson;
import com.abac.xacml.model.XacmlRule;
import com.pap.domain.model.SharedRule;
import com.pap.web.dto.Ids;

import java.time.Instant;
import java.util.List;

/** A Shared Library rule; {@code effect} ("Permit" or "Deny") repeats the rule's own. */
public record SharedRuleDto(
        String id,
        String name,
        String description,
        String category,
        String effect,
        XacmlRule rule,
        List<String> usedByPolicies,
        String createdById,
        String lastModifiedById,
        Instant createdAt,
        Instant lastModifiedAt) {

    public static SharedRuleDto from(SharedRule rule) {
        return new SharedRuleDto(
                Ids.format(rule.getId()),
                rule.getName(),
                rule.getDescription(),
                rule.getCategory(),
                XacmlJson.pascal(rule.getRule().getEffect()),
                rule.getRule(),
                rule.getUsedByPolicies().stream().map(Ids::format).toList(),
                Ids.format(rule.getCreatedById()),
                Ids.format(rule.getLastModifiedById()),
                rule.getCreatedAt(),
                rule.getLastModifiedAt());
    }
}
