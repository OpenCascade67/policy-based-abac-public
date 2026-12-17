package com.pap.repository;

import com.pap.domain.model.SharedTarget;
import org.springframework.stereotype.Repository;

import java.util.UUID;

@Repository
public class SharedTargetRepository extends SharedItemRepository<SharedTarget> {

    public SharedTargetRepository(JsonFileStore store, CurrentDomainProvider domainProvider) {
        super(store, "shared-targets.json", SharedTarget.class, domainProvider);
    }

    @Override
    protected void assignId(SharedTarget entity, UUID id) {
        entity.setId(id);
    }
}
