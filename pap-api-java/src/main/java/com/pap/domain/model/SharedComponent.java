package com.pap.domain.model;

import com.abac.xacml.XacmlComponent;
import com.abac.xacml.model.SharedComponentKind;
import com.abac.xacml.model.XacmlAnyOf;
import com.abac.xacml.model.XacmlAttributeValue;
import com.abac.xacml.model.XacmlDesignator;
import com.abac.xacml.model.XacmlMatch;
import com.fasterxml.jackson.annotation.JsonPropertyOrder;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * A Shared Library building block smaller than a rule or a target: an attribute, a value, a match or a condition
 * group. Exactly the member for its {@link #getKind() kind} is set.
 */
@JsonPropertyOrder({"id", "domainId", "kind", "name", "description", "attribute", "value", "match", "conditionGroup",
        "usedByPolicies", "createdAt", "createdById", "lastModifiedAt", "lastModifiedById"})
public class SharedComponent extends AuditableEntity implements DomainScoped, SharedItem {

    private UUID domainId = UNASSIGNED;
    private SharedComponentKind kind = SharedComponentKind.ATTRIBUTE;
    private String name = "";
    private String description = "";
    private XacmlDesignator attribute;
    private XacmlAttributeValue value;
    private XacmlMatch match;
    private XacmlAnyOf conditionGroup;
    private List<UUID> usedByPolicies = new ArrayList<>();

    @Override public UUID getDomainId() { return domainId; }
    @Override public void setDomainId(UUID domainId) { this.domainId = domainId == null ? UNASSIGNED : domainId; }

    public SharedComponentKind getKind() { return kind; }
    public void setKind(SharedComponentKind kind) { this.kind = kind == null ? SharedComponentKind.ATTRIBUTE : kind; }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }

    public XacmlDesignator getAttribute() { return attribute; }
    public void setAttribute(XacmlDesignator attribute) { this.attribute = attribute; }

    public XacmlAttributeValue getValue() { return value; }
    public void setValue(XacmlAttributeValue value) { this.value = value; }

    public XacmlMatch getMatch() { return match; }
    public void setMatch(XacmlMatch match) { this.match = match; }

    public XacmlAnyOf getConditionGroup() { return conditionGroup; }
    public void setConditionGroup(XacmlAnyOf conditionGroup) { this.conditionGroup = conditionGroup; }

    @Override public List<UUID> getUsedByPolicies() { return usedByPolicies; }
    public void setUsedByPolicies(List<UUID> usedByPolicies) {
        this.usedByPolicies = usedByPolicies == null ? new ArrayList<>() : new ArrayList<>(usedByPolicies);
    }

    /** The engine's view of this component. */
    public XacmlComponent toXacml() {
        return new XacmlComponent(getId(), kind, name, attribute, value, match, conditionGroup);
    }
}
