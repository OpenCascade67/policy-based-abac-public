package com.pap.repository;

import com.pap.domain.model.SharedComponent;
import org.springframework.stereotype.Repository;

import java.util.UUID;

@Repository
public class SharedComponentRepository extends SharedItemRepository<SharedComponent> {

    public SharedComponentRepository(JsonFileStore store, CurrentDomainProvider domainProvider) {
        super(store, "shared-components.json", SharedComponent.class, domainProvider);
    }

    @Override
    protected void assignId(SharedComponent entity, UUID id) {
        entity.setId(id);
    }
}
