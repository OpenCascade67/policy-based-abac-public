package com.abac.xacml.model;

import java.util.ArrayList;
import java.util.List;

/** Model lists are never null and always mutable (the editor and the engine change documents in place). */
final class Lists {

    private Lists() {
    }

    static <T> List<T> mutable(List<T> items) {
        return items == null ? new ArrayList<>() : new ArrayList<>(items);
    }
}
