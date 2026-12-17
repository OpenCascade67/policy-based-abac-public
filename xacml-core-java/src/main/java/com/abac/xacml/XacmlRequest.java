package com.abac.xacml;

import com.abac.xacml.XacmlIds.Categories;
import com.abac.xacml.XacmlIds.CategoryName;
import com.abac.xacml.XacmlIds.DataTypes;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.json.JsonMapper;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import java.io.IOException;
import java.io.StringReader;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** A decision request: attributes by category, from any of the three supported input formats. */
public final class XacmlRequest {

    /** The category of simple-JSON attributes given outside any category object: they match every category. */
    public static final String ANY_CATEGORY = "*";

    public static final String FORMAT_SIMPLE_JSON = "Simple JSON";
    public static final String FORMAT_XACML_JSON = "XACML JSON";
    public static final String FORMAT_XACML_XML = "XACML XML";

    private static final ObjectMapper JSON = JsonMapper.builder()
            .enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS)
            .enable(DeserializationFeature.USE_BIG_INTEGER_FOR_INTS)
            .build();

    private static final String[][] SIMPLE_CATEGORIES = {
            {"subject", Categories.ACCESS_SUBJECT}, {"resource", Categories.RESOURCE},
            {"action", Categories.ACTION}, {"environment", Categories.ENVIRONMENT},
    };

    private final List<XacmlRequestAttribute> attributes = new ArrayList<>();
    private boolean returnPolicyIdList;
    private final String format;
    private final boolean lenient;

    public XacmlRequest() {
        this(FORMAT_SIMPLE_JSON, false);
    }

    /**
     * @param lenient simple JSON only: values take whatever data type a designator asks for, an attribute missing
     *                from its category is also looked up among the uncategorised ones, and "action-id" stands for any
     *                URN ending in ":action-id".
     */
    public XacmlRequest(String format, boolean lenient) {
        this.format = format;
        this.lenient = lenient;
    }

    public List<XacmlRequestAttribute> attributes() { return attributes; }

    public boolean returnPolicyIdList() { return returnPolicyIdList; }

    public void setReturnPolicyIdList(boolean value) { this.returnPolicyIdList = value; }

    /** "Simple JSON", "XACML JSON" or "XACML XML". */
    public String format() { return format; }

    public boolean lenient() { return lenient; }

    public XacmlRequest add(String category, String attributeId, String issuer, String dataType, String text) {
        attributes.add(new XacmlRequestAttribute(category, attributeId, issuer, dataType, text));
        return this;
    }

    /** The bag a designator selects; values the requested data type cannot represent are left out. */
    public XBag find(String category, String attributeId, String dataType, String issuer) {
        List<XacmlRequestAttribute> values = select(category, attributeId, issuer);
        if (values.isEmpty() && lenient) {
            String shortId = attributeId.substring(attributeId.lastIndexOf(':') + 1);
            values = new ArrayList<>(select(category, shortId, issuer));
            values.addAll(select(ANY_CATEGORY, attributeId, issuer));
            values.addAll(select(ANY_CATEGORY, shortId, issuer));
        }

        List<XValue> bag = new ArrayList<>();
        for (XacmlRequestAttribute a : values) {
            if (a.dataType() != null && !a.dataType().equals(dataType)) continue;
            XValue value = XacmlValues.tryParse(dataType, a.text());
            if (value != null) bag.add(value);
            else if (a.dataType() != null)
                throw XacmlIndeterminateException.syntax("Attribute '" + attributeId + "' has an invalid "
                        + DataTypes.shortName(dataType) + " value '" + a.text() + "'.");
        }
        return new XBag(dataType, bag);
    }

    private List<XacmlRequestAttribute> select(String category, String attributeId, String issuer) {
        List<XacmlRequestAttribute> result = new ArrayList<>();
        for (XacmlRequestAttribute a : attributes)
            if (a.category().equals(category) && a.attributeId().equals(attributeId) && (issuer == null || issuer.equals(a.issuer())))
                result.add(a);
        return result;
    }

    // ── Parsing ───────────────────────────────────────────────────────────────────────────────────

    /**
     * Reads a request in any supported format: XACML XML (starts with "&lt;"), the XACML JSON profile
     * ({"Request": …}) or PAP's simple JSON ({"subject": {…}, "resource": {…}, "action": {…}, "environment": {…}}).
     * Throws a syntax-error Indeterminate when the input cannot be read.
     */
    public static XacmlRequest parse(String input) {
        String text = input == null ? "" : input.strip();
        if (text.startsWith("<")) return parseXml(text);

        JsonNode root;
        try {
            root = JSON.readTree(text);
        } catch (JsonProcessingException ex) {
            throw XacmlIndeterminateException.syntax("The input is neither XML nor valid JSON: " + ex.getOriginalMessage());
        }
        if (root == null || !root.isObject()) throw XacmlIndeterminateException.syntax("The input must be a JSON object.");
        JsonNode request = root.get("Request");
        return request != null && request.isObject() ? parseJsonProfile(request) : parseSimpleJson(root);
    }

    /** Reads PAP's simple JSON from an already-parsed object. */
    public static XacmlRequest parseSimpleJson(JsonNode root) {
        XacmlRequest request = new XacmlRequest(FORMAT_SIMPLE_JSON, true);
        Iterator<Map.Entry<String, JsonNode>> fields = root.fields();
        while (fields.hasNext()) {
            Map.Entry<String, JsonNode> property = fields.next();
            String name = property.getKey();
            String category = null;
            for (String[] c : SIMPLE_CATEGORIES) if (c[0].equalsIgnoreCase(name)) category = c[1];
            if (category == null)
                for (CategoryName c : Categories.ALL) if (c.id().equals(name) || c.shortName().equals(name)) category = c.id();
            if (category == null && name.contains(":")) category = name;
            if (category != null && property.getValue().isObject()) addFlattened(request, category, "", property.getValue());
            else addFlattened(request, ANY_CATEGORY, name, property.getValue());
        }
        return request;
    }

    /** Nested objects become dotted ids ("dept.name"); arrays become several values of one attribute. */
    private static void addFlattened(XacmlRequest request, String category, String id, JsonNode value) {
        if (value == null || value.isNull() || value.isMissingNode()) return;
        if (value.isObject()) {
            Iterator<Map.Entry<String, JsonNode>> fields = value.fields();
            while (fields.hasNext()) {
                Map.Entry<String, JsonNode> p = fields.next();
                addFlattened(request, category, id.isEmpty() ? p.getKey() : id + "." + p.getKey(), p.getValue());
            }
        } else if (value.isArray()) {
            for (JsonNode item : value)
                if (!item.isObject() && !item.isArray() && !item.isNull())
                    request.attributes.add(new XacmlRequestAttribute(category, id, null, null, jsonText(item)));
        } else if (!id.isEmpty()) {
            request.attributes.add(new XacmlRequestAttribute(category, id, null, null, jsonText(value)));
        }
    }

    private static String jsonText(JsonNode e) {
        if (e.isTextual()) return e.textValue();
        if (e.isBigDecimal()) return e.decimalValue().toString();
        return e.asText();
    }

    /** XACML JSON Profile 1.0/1.1: "Category" arrays and the shorthand categories, with DataType inferred when absent. */
    public static XacmlRequest parseJsonProfile(JsonNode r) {
        XacmlRequest request = new XacmlRequest(FORMAT_XACML_JSON, false);
        JsonNode rp = r.get("ReturnPolicyIdList");
        if (rp != null && rp.isBoolean() && rp.booleanValue()) request.returnPolicyIdList = true;

        Iterator<Map.Entry<String, JsonNode>> fields = r.fields();
        while (fields.hasNext()) {
            Map.Entry<String, JsonNode> property = fields.next();
            if (property.getKey().equals("Category")) {
                for (JsonNode c : items(property.getValue())) {
                    JsonNode cid = c.get("CategoryId");
                    String id = cid != null && cid.isTextual() ? cid.textValue() : null;
                    if (id == null) throw XacmlIndeterminateException.syntax("A Category object needs a CategoryId.");
                    String category = id;
                    for (CategoryName k : Categories.ALL) if (k.shortName().equals(id)) category = k.id();
                    addJsonCategory(request, category, c);
                }
            } else {
                for (CategoryName k : Categories.ALL)
                    if (k.shortName().equals(property.getKey()))
                        for (JsonNode c : items(property.getValue())) addJsonCategory(request, k.id(), c);
            }
        }
        return request;
    }

    private static List<JsonNode> items(JsonNode e) {
        List<JsonNode> result = new ArrayList<>();
        if (e == null) return result;
        if (e.isArray()) e.forEach(result::add);
        else if (e.isObject()) result.add(e);
        return result;
    }

    /** Adds the attributes of one JSON-profile category object. */
    public static void addJsonCategory(XacmlRequest request, String category, JsonNode c) {
        JsonNode attributes = c.get("Attribute");
        if (attributes == null) return;
        for (JsonNode a : items(attributes)) {
            JsonNode idElement = a.get("AttributeId");
            if (idElement == null || !idElement.isTextual()) throw XacmlIndeterminateException.syntax("Every Attribute needs an AttributeId.");
            JsonNode value = a.get("Value");
            if (value == null) throw XacmlIndeterminateException.syntax("Attribute '" + idElement.textValue() + "' has no Value.");
            JsonNode dt = a.get("DataType");
            String declared = dt != null && dt.isTextual() ? dt.textValue() : null;
            String dataType = null;
            if (declared != null) {
                dataType = DataTypes.resolve(declared);
                if (dataType == null) throw XacmlIndeterminateException.syntax("Unknown DataType '" + declared + "'.");
            }
            JsonNode iss = a.get("Issuer");
            String issuer = iss != null && iss.isTextual() ? iss.textValue() : null;

            List<JsonNode> values = new ArrayList<>();
            if (value.isArray()) value.forEach(values::add);
            else values.add(value);
            for (JsonNode v : values) {
                String type = dataType;
                if (type == null) {
                    if (v.isBoolean()) type = DataTypes.BOOLEAN;
                    else if (v.isNumber()) {
                        String raw = jsonText(v);
                        type = raw.indexOf('.') >= 0 || raw.indexOf('e') >= 0 || raw.indexOf('E') >= 0 || v.isFloatingPointNumber()
                                ? DataTypes.DOUBLE : DataTypes.INTEGER;
                    } else type = DataTypes.STRING;
                }
                request.attributes.add(new XacmlRequestAttribute(category, idElement.textValue(), issuer, type, jsonText(v)));
            }
        }
    }

    private static XacmlRequest parseXml(String text) {
        Document xml;
        try {
            xml = secureBuilder().parse(new InputSource(new StringReader(text)));
        } catch (SAXException | IOException ex) {
            throw XacmlIndeterminateException.syntax("The XML request is not well-formed: " + ex.getMessage());
        }

        Element root = xml.getDocumentElement();
        if (!"Request".equals(root.getLocalName()) || !XacmlIds.NAMESPACE.equals(root.getNamespaceURI()))
            throw XacmlIndeterminateException.syntax("Expected a XACML 3.0 <Request> in namespace " + XacmlIds.NAMESPACE + ".");

        XacmlRequest request = new XacmlRequest(FORMAT_XACML_XML, false);
        String rp = root.getAttribute("ReturnPolicyIdList");
        request.returnPolicyIdList = rp.equals("true") || rp.equals("1");
        for (Element attributes : children(root, "Attributes")) {
            if (!attributes.hasAttribute("Category")) throw XacmlIndeterminateException.syntax("<Attributes> needs a Category.");
            String category = attributes.getAttribute("Category");
            for (Element attribute : children(attributes, "Attribute")) {
                if (!attribute.hasAttribute("AttributeId")) throw XacmlIndeterminateException.syntax("<Attribute> needs an AttributeId.");
                String id = attribute.getAttribute("AttributeId");
                String issuer = attribute.hasAttribute("Issuer") ? attribute.getAttribute("Issuer") : null;
                for (Element value : children(attribute, "AttributeValue")) {
                    if (!value.hasAttribute("DataType"))
                        throw XacmlIndeterminateException.syntax("An AttributeValue of '" + id + "' has no DataType.");
                    String declared = value.getAttribute("DataType");
                    String dataType = DataTypes.resolve(declared);
                    if (dataType == null) throw XacmlIndeterminateException.syntax("Unsupported DataType '" + declared + "'.");
                    request.attributes.add(new XacmlRequestAttribute(category, id, issuer, dataType, value.getTextContent()));
                }
            }
        }
        return request;
    }

    private static List<Element> children(Element parent, String localName) {
        List<Element> result = new ArrayList<>();
        for (Node n = parent.getFirstChild(); n != null; n = n.getNextSibling())
            if (n instanceof Element e && localName.equals(e.getLocalName()) && XacmlIds.NAMESPACE.equals(e.getNamespaceURI()))
                result.add(e);
        return result;
    }

    /** A namespace-aware DOM builder with DOCTYPEs and external entities disabled. */
    static DocumentBuilder secureBuilder() {
        try {
            DocumentBuilderFactory f = DocumentBuilderFactory.newInstance();
            f.setNamespaceAware(true);
            f.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            f.setFeature("http://xml.org/sax/features/external-general-entities", false);
            f.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
            f.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            f.setXIncludeAware(false);
            f.setExpandEntityReferences(false);
            DocumentBuilder builder = f.newDocumentBuilder();
            builder.setErrorHandler(null);
            return builder;
        } catch (ParserConfigurationException e) {
            throw new IllegalStateException(e);
        }
    }

    /** The current date and time attributes the PDP supplies when a request does not. */
    static XBag clock(String category, String attributeId, String dataType, OffsetDateTime now) {
        if (!Categories.ENVIRONMENT.equals(category)) return null;
        Object raw = null;
        if (XacmlIds.Attributes.CURRENT_TIME.equals(attributeId) && DataTypes.TIME.equals(dataType))
            raw = new XTime(now.toLocalTime().toNanoOfDay(), now.getOffset());
        else if (XacmlIds.Attributes.CURRENT_DATE.equals(attributeId) && DataTypes.DATE.equals(dataType))
            raw = new XDate(now.toLocalDate(), now.getOffset());
        else if (XacmlIds.Attributes.CURRENT_DATE_TIME.equals(attributeId) && DataTypes.DATE_TIME.equals(dataType))
            raw = new XDateTime(now, true);
        return raw == null ? null : new XBag(dataType, List.of(new XValue(dataType, raw)));
    }

    @Override
    public String toString() {
        return String.format(Locale.ROOT, "XacmlRequest[%s, %d attributes]", format, attributes.size());
    }
}
