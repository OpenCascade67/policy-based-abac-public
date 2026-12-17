package com.pap.web.dto.sharedlibrary;

import com.abac.xacml.model.SharedComponentKind;
import com.abac.xacml.model.XacmlAnyOf;
import com.abac.xacml.model.XacmlAttributeValue;
import com.abac.xacml.model.XacmlDesignator;
import com.abac.xacml.model.XacmlMatch;

/**
 * A new or changed Shared Library component; only the member for {@code kind} is used. On update the stored kind
 * is kept.
 */
public record SharedComponentRequest(
        SharedComponentKind kind,
        String name,
        String description,
        XacmlDesignator attribute,
        XacmlAttributeValue value,
        XacmlMatch match,
        XacmlAnyOf conditionGroup) {

    public SharedComponentRequest {
        kind = kind == null ? SharedComponentKind.ATTRIBUTE : kind;
        name = name == null ? "" : name;
        description = description == null ? "" : description;
    }
}
