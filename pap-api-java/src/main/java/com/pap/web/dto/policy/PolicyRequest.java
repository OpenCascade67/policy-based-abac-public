package com.pap.web.dto.policy;

import com.abac.xacml.model.XacmlDocument;

/** Body for creating or updating a policy or policy set. */
public record PolicyRequest(String name, String description, XacmlDocument document) {

    public PolicyRequest {
        name = name == null ? "" : name;
        description = description == null ? "" : description;
        document = document == null ? new XacmlDocument() : document;
    }
}
