package com.abac.xacml;

import java.util.List;

/** x500Name: relative distinguished names, most specific first, normalised for comparison. */
public record XX500Name(String text, List<String> rdns) {
}
