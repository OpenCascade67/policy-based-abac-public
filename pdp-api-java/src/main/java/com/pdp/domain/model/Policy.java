package com.pdp.domain.model;

import com.abac.xacml.legacy.LegacyXacml;
import com.abac.xacml.model.XacmlDocument;
import com.fasterxml.jackson.databind.JsonNode;

import java.util.UUID;

/**
 * A policy or policy set as stored by the PAP ({@code policies.json}); audit fields are not needed for decisions.
 * A policy saved before the PAP's XACML editor holds a {@code policyDefinition} instead of a document; it is read as
 * the XACML policy the PAP would convert it to.
 */
public record Policy(UUID id, UUID domainId, String name, String description, XacmlDocument document, JsonNode policyDefinition) {

    public Policy {
        name = name == null ? "" : name;
        if ((document == null || document.empty()) && policyDefinition != null && !policyDefinition.isNull()) {
            document = LegacyXacml.convertPolicy(id, description, policyDefinition);
        }
        if (document == null) document = new XacmlDocument();
        policyDefinition = null;
    }

    public UUID effectiveDomainId() {
        return Domains.effective(domainId);
    }
}
