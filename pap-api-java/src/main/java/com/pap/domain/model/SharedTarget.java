package com.pap.domain.model;

import com.abac.xacml.model.XacmlTarget;
import com.fasterxml.jackson.annotation.JsonPropertyOrder;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** A XACML target in the Shared Library that policies and rules reference ({@code XacmlTarget.sharedTargetId}). */
@JsonPropertyOrder({"id", "domainId", "name", "description", "category", "target", "usedByPolicies",
        "createdAt", "createdById", "lastModifiedAt", "lastModifiedById"})
public class SharedTarget extends AuditableEntity implements DomainScoped, SharedItem {

    private UUID domainId = UNASSIGNED;
    private String name = "";
    private String description = "";
    private String category = "";
    private XacmlTarget target = new XacmlTarget();
    private List<UUID> usedByPolicies = new ArrayList<>();

    @Override public UUID getDomainId() { return domainId; }
    @Override public void setDomainId(UUID domainId) { this.domainId = domainId == null ? UNASSIGNED : domainId; }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }

    public String getCategory() { return category; }
    public void setCategory(String category) { this.category = category; }

    public XacmlTarget getTarget() { return target; }
    public void setTarget(XacmlTarget target) { this.target = target == null ? new XacmlTarget() : target; }

    @Override public List<UUID> getUsedByPolicies() { return usedByPolicies; }
    public void setUsedByPolicies(List<UUID> usedByPolicies) {
        this.usedByPolicies = usedByPolicies == null ? new ArrayList<>() : new ArrayList<>(usedByPolicies);
    }
}
