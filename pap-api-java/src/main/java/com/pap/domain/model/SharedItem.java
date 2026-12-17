package com.pap.domain.model;

import java.util.List;
import java.util.UUID;

/** A Shared Library item whose "used by" list names the policies that reference it. */
public interface SharedItem {

    UUID getId();

    List<UUID> getUsedByPolicies();
}
