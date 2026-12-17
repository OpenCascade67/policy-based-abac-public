package com.pdp.domain.model;

import com.abac.xacml.XacmlComponent;
import com.abac.xacml.model.SharedComponentKind;
import com.abac.xacml.model.XacmlAnyOf;
import com.abac.xacml.model.XacmlAttributeValue;
import com.abac.xacml.model.XacmlDesignator;
import com.abac.xacml.model.XacmlMatch;

import java.util.UUID;

/** An attribute, value, match or condition group from the PAP's Shared Library ({@code shared-components.json}). */
public record SharedComponent(UUID id, UUID domainId, SharedComponentKind kind, String name, XacmlDesignator attribute,
                              XacmlAttributeValue value, XacmlMatch match, XacmlAnyOf conditionGroup) {

    public UUID effectiveDomainId() {
        return Domains.effective(domainId);
    }

    public XacmlComponent toXacml() {
        return new XacmlComponent(id, kind, name, attribute, value, match, conditionGroup);
    }
}
