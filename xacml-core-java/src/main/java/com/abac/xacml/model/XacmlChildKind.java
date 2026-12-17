package com.abac.xacml.model;

/** What a member of a policy set is: an inline Policy or PolicySet, or a reference to a stored one. */
public enum XacmlChildKind { POLICY, POLICY_SET, POLICY_ID_REFERENCE, POLICY_SET_ID_REFERENCE }
