package com.abac.xacml;

import com.abac.xacml.model.XacmlDocument;
import com.abac.xacml.model.XacmlRule;
import com.abac.xacml.model.XacmlTarget;

import java.util.UUID;

/** Finds what a document refers to: policies and policy sets by reference, and PAP's Shared Library. */
public interface XacmlResolver {

    /** All stored policies (or policy sets) with this id; the evaluator picks the version. */
    Iterable<XacmlDocument> find(String id, boolean isPolicySet);

    /** The Shared Library; documents are expanded with it before they are evaluated. */
    default XacmlSharedLibrary library() {
        return null;
    }

    default XacmlRule sharedRule(UUID id) {
        XacmlSharedLibrary library = library();
        return library == null ? null : library.rule(id);
    }

    default XacmlTarget sharedTarget(UUID id) {
        XacmlSharedLibrary library = library();
        return library == null ? null : library.target(id);
    }
}
