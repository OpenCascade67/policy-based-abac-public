package com.pap.web.dto.xacml;

import com.abac.xacml.model.XacmlDocument;
import com.abac.xacml.model.XacmlRule;
import com.abac.xacml.model.XacmlTarget;
import com.pap.web.dto.sharedlibrary.SharedComponentRequest;

/** What to write as XACML XML: the first of a document, a rule, a target or a component that is set. */
public record XmlPreviewRequest(XacmlDocument document, XacmlRule rule, XacmlTarget target, SharedComponentRequest component) {
}
