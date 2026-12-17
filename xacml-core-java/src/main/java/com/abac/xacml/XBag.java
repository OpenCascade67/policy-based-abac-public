package com.abac.xacml;

import java.util.List;

/** A bag: an unordered collection of values of one data type, possibly empty and with duplicates. */
public record XBag(String dataType, List<XValue> values) {

    public XBag {
        values = List.copyOf(values);
    }
}
