package com.pap.web.dto.sharedlibrary;

import com.abac.xacml.model.SharedComponentKind;
import com.abac.xacml.model.XacmlAnyOf;
import com.abac.xacml.model.XacmlAttributeValue;
import com.abac.xacml.model.XacmlDesignator;
import com.abac.xacml.model.XacmlMatch;
import com.pap.domain.model.SharedComponent;
import com.pap.web.dto.Ids;

import java.time.Instant;
import java.util.List;

/** A Shared Library attribute, value, match or condition group; only the member for {@code kind} is set. */
public record SharedComponentDto(
        String id,
        SharedComponentKind kind,
        String name,
        String description,
        XacmlDesignator attribute,
        XacmlAttributeValue value,
        XacmlMatch match,
        XacmlAnyOf conditionGroup,
        List<String> usedByPolicies,
        String createdById,
        String lastModifiedById,
        Instant createdAt,
        Instant lastModifiedAt) {

    public static SharedComponentDto from(SharedComponent c) {
        return new SharedComponentDto(
                Ids.format(c.getId()),
                c.getKind(),
                c.getName(),
                c.getDescription(),
                c.getAttribute(),
                c.getValue(),
                c.getMatch(),
                c.getConditionGroup(),
                c.getUsedByPolicies().stream().map(Ids::format).toList(),
                Ids.format(c.getCreatedById()),
                Ids.format(c.getLastModifiedById()),
                c.getCreatedAt(),
                c.getLastModifiedAt());
    }
}
