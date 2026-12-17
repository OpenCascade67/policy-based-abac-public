package com.pap.web.dto.sharedlibrary;

import com.abac.xacml.model.XacmlTarget;

/** Body for creating or updating a Shared Library target. */
public record SharedTargetRequest(String name, String description, String category, XacmlTarget target) {

    public SharedTargetRequest {
        name = name == null ? "" : name;
        description = description == null ? "" : description;
        category = category == null ? "" : category;
        target = target == null ? new XacmlTarget() : target;
    }
}
