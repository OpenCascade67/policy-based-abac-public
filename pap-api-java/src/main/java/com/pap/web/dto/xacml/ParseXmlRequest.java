package com.pap.web.dto.xacml;

/** XACML 3.0 XML of a Policy or PolicySet, as typed in the editor's XML view. */
public record ParseXmlRequest(String content) {

    public ParseXmlRequest {
        content = content == null ? "" : content;
    }
}
