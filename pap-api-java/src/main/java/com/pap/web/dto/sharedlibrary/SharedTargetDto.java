package com.pap.web.dto.sharedlibrary;

import com.abac.xacml.model.XacmlTarget;
import com.pap.domain.model.SharedTarget;
import com.pap.web.dto.Ids;

import java.time.Instant;
import java.util.List;

public record SharedTargetDto(
        String id,
        String name,
        String description,
        String category,
        XacmlTarget target,
        List<String> usedByPolicies,
        String createdById,
        String lastModifiedById,
        Instant createdAt,
        Instant lastModifiedAt) {

    public static SharedTargetDto from(SharedTarget target) {
        return new SharedTargetDto(
                Ids.format(target.getId()),
                target.getName(),
                target.getDescription(),
                target.getCategory(),
                target.getTarget(),
                target.getUsedByPolicies().stream().map(Ids::format).toList(),
                Ids.format(target.getCreatedById()),
                Ids.format(target.getLastModifiedById()),
                target.getCreatedAt(),
                target.getLastModifiedAt());
    }
}
