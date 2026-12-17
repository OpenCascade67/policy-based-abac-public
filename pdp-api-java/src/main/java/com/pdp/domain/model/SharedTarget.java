package com.pdp.domain.model;

import com.abac.xacml.model.XacmlTarget;

import java.util.UUID;

/** A target from the PAP's Shared Library ({@code shared-targets.json}). */
public record SharedTarget(UUID id, UUID domainId, String name, XacmlTarget target) {

    public SharedTarget {
        if (target == null) target = new XacmlTarget();
    }

    public UUID effectiveDomainId() {
        return Domains.effective(domainId);
    }
}
