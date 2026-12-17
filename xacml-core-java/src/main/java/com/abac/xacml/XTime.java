package com.abac.xacml;

import java.time.ZoneOffset;

/**
 * A parsed time: nanoseconds since midnight (24:00:00 is allowed) and an optional offset. A time without a zone is
 * taken to be in UTC (the PDP's implicit zone).
 */
public record XTime(long nanosOfDay, ZoneOffset offset) {

    public static final long NANOS_PER_DAY = 86_400_000_000_000L;

    /** The time of day in UTC, wrapped into one day. */
    public long utc() {
        long t = nanosOfDay - (offset == null ? 0 : offset.getTotalSeconds() * 1_000_000_000L);
        return ((t % NANOS_PER_DAY) + NANOS_PER_DAY) % NANOS_PER_DAY;
    }
}
