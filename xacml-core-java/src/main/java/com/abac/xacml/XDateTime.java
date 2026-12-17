package com.abac.xacml;

import java.time.OffsetDateTime;

/** A parsed dateTime; {@code hasOffset} records whether the text gave a zone (otherwise UTC was assumed). */
public record XDateTime(OffsetDateTime value, boolean hasOffset) {
}
