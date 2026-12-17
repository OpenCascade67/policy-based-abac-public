package com.abac.xacml;

/** rfc822Name: the local part compares case-sensitively, the domain case-insensitively. */
public record XRfc822Name(String local, String domain) {
}
