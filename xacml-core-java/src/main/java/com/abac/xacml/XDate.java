package com.abac.xacml;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;

/** A parsed date with an optional offset; without one the date is in UTC. */
public record XDate(LocalDate date, ZoneOffset offset) {

    public Instant start() {
        return date.atStartOfDay().toInstant(offset == null ? ZoneOffset.UTC : offset);
    }
}
