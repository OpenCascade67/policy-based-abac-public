package com.pdp.domain.model;

import com.abac.xacml.legacy.LegacyXacml;
import com.abac.xacml.model.XacmlRule;
import com.fasterxml.jackson.databind.JsonNode;

import java.util.UUID;

/**
 * A rule from the PAP's Shared Library ({@code shared-rules.json}). A rule saved before the PAP's XACML editor holds
 * an effect, target and condition instead; they are read as the XACML rule the PAP would convert them to.
 */
public record SharedRule(UUID id, UUID domainId, String name, String description, XacmlRule rule,
                         JsonNode effect, JsonNode target, JsonNode condition) {

    public SharedRule {
        if (present(effect) || present(target) || present(condition)) {
            rule = LegacyXacml.convertSharedRule(id, description, effect, target, condition);
        }
        if (rule == null) rule = new XacmlRule();
        effect = null;
        target = null;
        condition = null;
    }

    public UUID effectiveDomainId() {
        return Domains.effective(domainId);
    }

    private static boolean present(JsonNode node) {
        return node != null && !node.isNull() && !node.isMissingNode();
    }
}
