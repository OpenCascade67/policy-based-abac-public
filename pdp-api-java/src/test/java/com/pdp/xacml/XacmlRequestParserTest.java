package com.pdp.xacml;

import com.abac.xacml.XacmlRequest;
import com.abac.xacml.XacmlRequestAttribute;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pdp.common.exception.BadRequestException;
import com.pdp.xacml.XacmlModel.ParsedRequest;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class XacmlRequestParserTest {

    private static final String STRING = "http://www.w3.org/2001/XMLSchema#string";
    private static final String INTEGER = "http://www.w3.org/2001/XMLSchema#integer";

    private final ObjectMapper mapper = new ObjectMapper();
    private final XacmlRequestParser parser = new XacmlRequestParser();

    @Test
    void readsShorthandCategoriesIntoEngineRequests() {
        ParsedRequest request = parse("""
                {"Request": {
                  "ReturnPolicyIdList": true,
                  "AccessSubject": {"Attribute": [
                    {"AttributeId": "urn:oasis:names:tc:xacml:1.0:subject:subject-id", "Value": "alice", "IncludeInResult": true},
                    {"AttributeId": "role", "Value": ["admin", "user"]}]},
                  "Action": {"Attribute": [{"AttributeId": "id", "Value": "read"}]},
                  "Environment": {"Attribute": [{"AttributeId": "hour", "Value": 9}]}}}
                """);

        assertThat(request.returnPolicyIdList()).isTrue();
        assertThat(request.individualRequests()).hasSize(1);
        XacmlRequest engine = request.individualRequests().getFirst().request();
        assertThat(engine.format()).isEqualTo(XacmlRequest.FORMAT_XACML_JSON);
        assertThat(engine.attributes()).containsExactlyInAnyOrder(
                new XacmlRequestAttribute(XacmlCategories.ACCESS_SUBJECT, "urn:oasis:names:tc:xacml:1.0:subject:subject-id", null, STRING, "alice"),
                new XacmlRequestAttribute(XacmlCategories.ACCESS_SUBJECT, "role", null, STRING, "admin"),
                new XacmlRequestAttribute(XacmlCategories.ACCESS_SUBJECT, "role", null, STRING, "user"),
                new XacmlRequestAttribute(XacmlCategories.ACTION, "id", null, STRING, "read"),
                new XacmlRequestAttribute(XacmlCategories.ENVIRONMENT, "hour", null, INTEGER, "9"));
        assertThat(request.individualRequests().getFirst().includedInResult())
                .singleElement()
                .satisfies(c -> assertThat(c.categoryId()).isEqualTo(XacmlCategories.ACCESS_SUBJECT));
    }

    @Test
    void keepsDeclaredDataTypesAndIssuers() {
        ParsedRequest request = parse("""
                {"Request": {"Category": [{"CategoryId": "urn:oasis:names:tc:xacml:3.0:attribute-category:resource",
                  "Attribute": [{"AttributeId": "size", "Value": "12", "DataType": "integer", "Issuer": "dms"}]}]}}
                """);
        assertThat(attributes(request, 0)).containsExactly(
                new XacmlRequestAttribute(XacmlCategories.RESOURCE, "size", "dms", INTEGER, "12"));
    }

    @Test
    void acceptsShorthandNamesAsCategoryIds() {
        ParsedRequest request = parse("""
                {"Request": {"Category": [{"CategoryId": "Resource", "Attribute": [{"AttributeId": "id", "Value": "doc"}]}]}}
                """);
        assertThat(attributes(request, 0)).extracting(XacmlRequestAttribute::category).containsExactly(XacmlCategories.RESOURCE);
    }

    @Test
    void expandsRepeatedCategoriesIntoEveryCombination() {
        ParsedRequest request = parse("""
                {"Request": {
                  "AccessSubject": {"Attribute": [{"AttributeId": "id", "Value": "alice"}]},
                  "Resource": [{"Attribute": [{"AttributeId": "id", "Value": "doc-1"}]},
                               {"Attribute": [{"AttributeId": "id", "Value": "doc-2"}]}],
                  "Action": [{"Attribute": [{"AttributeId": "id", "Value": "read"}]},
                             {"Attribute": [{"AttributeId": "id", "Value": "write"}]}]}}
                """);
        assertThat(request.individualRequests()).hasSize(4)
                .extracting(r -> text(r.request(), XacmlCategories.RESOURCE) + "/" + text(r.request(), XacmlCategories.ACTION))
                .containsExactlyInAnyOrder("doc-1/read", "doc-1/write", "doc-2/read", "doc-2/write");
    }

    @Test
    void buildsRequestsFromMultiRequestReferences() {
        ParsedRequest request = parse("""
                {"Request": {
                  "AccessSubject": {"Id": "s1", "Attribute": [{"AttributeId": "id", "Value": "alice"}]},
                  "Resource": [{"Id": "r1", "Attribute": [{"AttributeId": "id", "Value": "doc-1"}]},
                               {"Id": "r2", "Attribute": [{"AttributeId": "id", "Value": "doc-2"}]}],
                  "MultiRequests": {"RequestReference": [{"ReferenceId": ["s1", "r2"]}]}}}
                """);
        assertThat(request.individualRequests()).singleElement()
                .satisfies(r -> assertThat(text(r.request(), XacmlCategories.RESOURCE)).isEqualTo("doc-2"));
    }

    @Test
    void rejectsMalformedRequests() {
        assertThatThrownBy(() -> parse("{\"NotARequest\": {}}")).isInstanceOf(XacmlSyntaxException.class);
        assertThatThrownBy(() -> parse("{\"Request\": {\"Category\": [{\"Attribute\": []}]}}"))
                .isInstanceOf(XacmlSyntaxException.class).hasMessageContaining("CategoryId");
        assertThatThrownBy(() -> parse("{\"Request\": {\"Action\": {\"Attribute\": [{\"AttributeId\": \"id\"}]}}}"))
                .isInstanceOf(XacmlSyntaxException.class).hasMessageContaining("Value");
        assertThatThrownBy(() -> parse("""
                {"Request": {"Action": {"Attribute": [{"AttributeId": "id", "Value": "x", "DataType": "no-such-type"}]}}}"""))
                .isInstanceOf(XacmlSyntaxException.class).hasMessageContaining("DataType");
        assertThatThrownBy(() -> parse("""
                {"Request": {"Resource": {"Id": "r1", "Attribute": []},
                 "MultiRequests": {"RequestReference": [{"ReferenceId": ["missing"]}]}}}"""))
                .isInstanceOf(XacmlSyntaxException.class).hasMessageContaining("missing");
    }

    @Test
    void limitsTheNumberOfIndividualDecisions() {
        String request = """
                {"Request": {"Resource": [{"Attribute": []}, {"Attribute": []}],
                             "Action": [{"Attribute": []}, {"Attribute": []}]}}""";
        assertThatThrownBy(() -> parser.parse(json(request), 3)).isInstanceOf(BadRequestException.class);
    }

    private static List<XacmlRequestAttribute> attributes(ParsedRequest request, int index) {
        return request.individualRequests().get(index).request().attributes();
    }

    private static String text(XacmlRequest request, String category) {
        return request.attributes().stream().filter(a -> a.category().equals(category))
                .map(XacmlRequestAttribute::text).findFirst().orElse(null);
    }

    private ParsedRequest parse(String body) {
        return parser.parse(json(body), 100);
    }

    private JsonNode json(String text) {
        try {
            return mapper.readTree(text);
        } catch (Exception e) {
            throw new IllegalArgumentException(e);
        }
    }
}
