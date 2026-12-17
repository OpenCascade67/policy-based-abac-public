package com.pap.domain.model;

import com.abac.xacml.model.XacmlRule;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonPropertyOrder;
import com.fasterxml.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** A XACML rule in the Shared Library that policies reference ({@code XacmlRule.sharedRuleId}). */
@JsonPropertyOrder({"id", "domainId", "name", "description", "category", "rule", "usedByPolicies",
        "createdAt", "createdById", "lastModifiedAt", "lastModifiedById"})
public class SharedRule extends AuditableEntity implements DomainScoped, SharedItem {

    private UUID domainId = UNASSIGNED;
    private String name = "";
    private String description = "";
    private String category = "";
    private XacmlRule rule = new XacmlRule();
    private List<UUID> usedByPolicies = new ArrayList<>();
    private JsonNode effect;
    private JsonNode target;
    private JsonNode condition;

    @Override public UUID getDomainId() { return domainId; }
    @Override public void setDomainId(UUID domainId) { this.domainId = domainId == null ? UNASSIGNED : domainId; }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }

    public String getCategory() { return category; }
    public void setCategory(String category) { this.category = category; }

    public XacmlRule getRule() { return rule; }
    public void setRule(XacmlRule rule) { this.rule = rule == null ? new XacmlRule() : rule; }

    @Override public List<UUID> getUsedByPolicies() { return usedByPolicies; }
    public void setUsedByPolicies(List<UUID> usedByPolicies) {
        this.usedByPolicies = usedByPolicies == null ? new ArrayList<>() : new ArrayList<>(usedByPolicies);
    }

    // The pre-XACML format: only read, so stored rules can be upgraded to getRule().

    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    public JsonNode getEffect() { return effect; }
    public void setEffect(JsonNode effect) { this.effect = effect; }

    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    public JsonNode getTarget() { return target; }
    public void setTarget(JsonNode target) { this.target = target; }

    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    public JsonNode getCondition() { return condition; }
    public void setCondition(JsonNode condition) { this.condition = condition; }

    public boolean hasLegacyContent() {
        return present(effect) || present(target) || present(condition);
    }

    public void clearLegacyContent() {
        effect = null;
        target = null;
        condition = null;
    }

    private static boolean present(JsonNode node) {
        return node != null && !node.isNull() && !node.isMissingNode();
    }
}
