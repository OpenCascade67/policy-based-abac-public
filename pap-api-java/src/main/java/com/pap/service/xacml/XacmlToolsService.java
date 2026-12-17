package com.pap.service.xacml;

import com.abac.xacml.XacmlIssue;
import com.abac.xacml.XacmlSharedLibrary;
import com.abac.xacml.XacmlValidator;
import com.abac.xacml.XacmlXml;
import com.abac.xacml.model.XacmlDocument;
import com.pap.common.exception.ValidationException;
import com.pap.domain.model.SharedComponent;
import com.pap.web.dto.sharedlibrary.SharedComponentRequest;
import com.pap.web.dto.xacml.ParseXmlResult;
import com.pap.web.dto.xacml.XmlPreviewRequest;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;

/** The editor's helpers: validating a draft and converting between the form and XACML XML. */
@Service
public class XacmlToolsService {

    private final SharedLibraryLoader library;

    public XacmlToolsService(SharedLibraryLoader library) {
        this.library = library;
    }

    public List<XacmlIssue> validate(XacmlDocument document) {
        return XacmlValidator.validate(document == null ? new XacmlDocument() : document, library.load());
    }

    /** XACML XML of a draft; shared items are written inline, marked so import can link them again. */
    public String xml(XmlPreviewRequest request) {
        XacmlSharedLibrary lib = library.load();
        if (request.document() != null) return XacmlXml.write(request.document(), lib);
        if (request.rule() != null) return XacmlXml.writeRule(request.rule(), lib);
        if (request.target() != null) return XacmlXml.writeTarget(request.target(), lib);
        if (request.component() != null) {
            SharedComponentRequest c = request.component();
            SharedComponent component = new SharedComponent();
            component.setKind(c.kind());
            component.setName(c.name());
            component.setAttribute(c.attribute());
            component.setValue(c.value());
            component.setMatch(c.match());
            component.setConditionGroup(c.conditionGroup());
            return XacmlXml.writeComponent(component.toXacml(), lib);
        }
        throw new ValidationException(Map.of("Request", List.of("Give a document, a rule, a target or a component.")));
    }

    /** Reads XACML XML typed in the editor back into the form's model. */
    public ParseXmlResult parse(String content) {
        XacmlXml.ReadResult result = XacmlXml.read(content);
        return new ParseXmlResult(result.document(), result.warnings());
    }
}
