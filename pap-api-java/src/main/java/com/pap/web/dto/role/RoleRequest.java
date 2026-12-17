package com.pap.web.dto.role;

import java.util.List;

/** Body for creating or updating a custom role; blank and repeated permissions are dropped. */
public record RoleRequest(String name, String description, List<String> permissions) {

    public RoleRequest {
        name = name == null ? "" : name;
        description = description == null ? "" : description;
        permissions = permissions == null ? List.of() : permissions;
    }

    public List<String> cleanPermissions() {
        return permissions.stream().filter(p -> p != null && !p.isBlank()).distinct().toList();
    }
}
