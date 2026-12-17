package com.pap.web.controller;

import com.abac.xacml.XacmlIssue;
import com.pap.service.xacml.XacmlToolsService;
import com.pap.web.dto.xacml.ParseXmlRequest;
import com.pap.web.dto.xacml.ParseXmlResult;
import com.pap.web.dto.xacml.ValidateRequest;
import com.pap.web.dto.xacml.XacmlCatalogDto;
import com.pap.web.dto.xacml.XmlDto;
import com.pap.web.dto.xacml.XmlPreviewRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Tag(name = "XACML")
@RestController
@RequestMapping("/api/xacml")
public class XacmlController {

    private static final XacmlCatalogDto CATALOG = XacmlCatalogDto.create();

    private final XacmlToolsService tools;

    public XacmlController(XacmlToolsService tools) {
        this.tools = tools;
    }

    @Operation(summary = "The data types, categories, functions and combining algorithms the editor offers")
    @GetMapping("/catalog")
    public XacmlCatalogDto catalog() {
        return CATALOG;
    }

    @Operation(summary = "Check a draft document without saving it", description = "Returns errors (which block saving) and warnings.")
    @PostMapping("/validate")
    public List<XacmlIssue> validate(@RequestBody ValidateRequest request) {
        return tools.validate(request.document());
    }

    @Operation(summary = "Write a draft document, rule, target or component as XACML 3.0 XML")
    @PostMapping("/xml")
    public XmlDto xml(@RequestBody XmlPreviewRequest request) {
        return new XmlDto(tools.xml(request));
    }

    @Operation(summary = "Read XACML 3.0 XML of a Policy or PolicySet into the editor's model")
    @PostMapping("/parse")
    public ParseXmlResult parse(@RequestBody ParseXmlRequest request) {
        return tools.parse(request.content());
    }
}
