package com.pap.web.dto.xacml;

import com.abac.xacml.model.XacmlDocument;

public record ValidateRequest(XacmlDocument document) {
}
