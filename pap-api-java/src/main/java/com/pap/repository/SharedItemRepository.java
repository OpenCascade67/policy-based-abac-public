package com.pap.repository;

import com.pap.domain.model.SharedItem;

import java.util.Set;
import java.util.UUID;

/** A Shared Library file whose items keep a "used by" list of the policies that reference them. */
public abstract class SharedItemRepository<T extends SharedItem> extends JsonFileRepository<T> {

    protected SharedItemRepository(JsonFileStore store, String fileName, Class<T> type, CurrentDomainProvider domainProvider) {
        super(store, fileName, type, domainProvider);
    }

    @Override
    protected UUID idOf(T entity) {
        return entity.getId();
    }

    /**
     * Brings every item's "used by" list in step with one policy: listed where {@code usedIds} holds the item,
     * removed everywhere else. Items of every domain are visited, since a deleted policy may be listed anywhere.
     */
    public void syncUsage(UUID policyId, Set<UUID> usedIds) {
        boolean changed = findAllUnscoped().stream()
                .anyMatch(item -> usedIds.contains(item.getId()) != item.getUsedByPolicies().contains(policyId));
        if (!changed) return;
        modifyAll(all -> {
            for (T item : all) {
                boolean using = usedIds.contains(item.getId());
                if (using && !item.getUsedByPolicies().contains(policyId)) item.getUsedByPolicies().add(policyId);
                else if (!using) item.getUsedByPolicies().remove(policyId);
            }
            return null;
        });
    }
}
