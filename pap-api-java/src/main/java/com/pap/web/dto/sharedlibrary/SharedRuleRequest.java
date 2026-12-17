package com.pap.web.dto.sharedlibrary;

import com.abac.xacml.model.XacmlRule;

/** Body for creating or updating a Shared Library rule. */
public record SharedRuleRequest(String name, String description, String category, XacmlRule rule) {

    public SharedRuleRequest {
        name = name == null ? "" : name;
        description = description == null ? "" : description;
        category = category == null ? "" : category;
        rule = rule == null ? new XacmlRule() : rule;
    }
}
