package com.pap.repository;

import com.abac.xacml.legacy.LegacyXacml;
import com.pap.domain.model.SharedRule;
import org.springframework.stereotype.Repository;

import java.util.UUID;

@Repository
public class SharedRuleRepository extends SharedItemRepository<SharedRule> {

    public SharedRuleRepository(JsonFileStore store, CurrentDomainProvider domainProvider) {
        super(store, "shared-rules.json", SharedRule.class, domainProvider);
    }

    @Override
    protected void assignId(SharedRule entity, UUID id) {
        entity.setId(id);
    }

    /** A rule saved before the XACML editor holds an effect, target and condition; they become a XACML rule. */
    @Override
    protected void upgrade(SharedRule rule) {
        if (!rule.hasLegacyContent()) return;
        rule.setRule(LegacyXacml.convertSharedRule(rule.getId(), rule.getDescription(), rule.getEffect(), rule.getTarget(), rule.getCondition()));
        rule.clearLegacyContent();
    }
}
