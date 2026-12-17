package com.abac.xacml;

import com.abac.xacml.model.SharedComponentKind;
import com.abac.xacml.model.XacmlAnyOf;
import com.abac.xacml.model.XacmlAttributeValue;
import com.abac.xacml.model.XacmlDesignator;
import com.abac.xacml.model.XacmlMatch;

import java.util.UUID;

/**
 * A Shared Library component as the engine sees it: an attribute, a value, a match or a condition group. Only the
 * member for its kind is used.
 */
public record XacmlComponent(UUID id, SharedComponentKind kind, String name, XacmlDesignator attribute,
                             XacmlAttributeValue value, XacmlMatch match, XacmlAnyOf conditionGroup) {
}
