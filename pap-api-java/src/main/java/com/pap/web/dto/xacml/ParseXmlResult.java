package com.pap.web.dto.xacml;

import com.abac.xacml.model.XacmlDocument;

import java.util.List;

public record ParseXmlResult(XacmlDocument document, List<String> warnings) {
}
