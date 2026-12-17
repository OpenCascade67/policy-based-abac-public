package com.abac.xacml.xml;

import org.xml.sax.Attributes;
import org.xml.sax.InputSource;
import org.xml.sax.Locator;
import org.xml.sax.SAXException;
import org.xml.sax.SAXParseException;
import org.xml.sax.ext.DefaultHandler2;

import javax.xml.XMLConstants;
import javax.xml.parsers.ParserConfigurationException;
import javax.xml.parsers.SAXParser;
import javax.xml.parsers.SAXParserFactory;
import java.io.IOException;
import java.io.StringReader;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * A small XML tree that keeps line numbers and comments (both needed to read XACML as PAP writes it), with a parser
 * that refuses DOCTYPEs and external entities, and a writer that indents the way .NET's XmlWriter does (two spaces,
 * LF line ends, an XML declaration, "&lt;Empty /&gt;" for elements without content, mixed content kept inline).
 */
public final class XmlTree {

    private XmlTree() {
    }

    /** A node: an element, a text or a comment. */
    public sealed interface Node permits Element, Text, Comment {
    }

    public record Text(String value) implements Node {
    }

    public record Comment(String value) implements Node {
    }

    public static final class Element implements Node {
        private final String namespace;
        private final String name;
        private final Map<String, String> attributes = new LinkedHashMap<>();
        private final List<Node> children = new ArrayList<>();
        private int line;

        public Element(String namespace, String name) {
            this.namespace = namespace == null ? "" : namespace;
            this.name = name;
        }

        public String namespace() { return namespace; }

        public String name() { return name; }

        public int line() { return line; }

        public Map<String, String> attributes() { return attributes; }

        public List<Node> children() { return children; }

        /** The attribute's value, or null when it is absent. */
        public String attribute(String attributeName) { return attributes.get(attributeName); }

        public Element attr(String attributeName, String value) {
            if (value != null) attributes.put(attributeName, value);
            return this;
        }

        public Element add(Node child) {
            if (child != null) children.add(child);
            return this;
        }

        public Element addAll(List<? extends Node> nodes) {
            for (Node n : nodes) add(n);
            return this;
        }

        public Element text(String value) {
            if (value != null && !value.isEmpty()) children.add(new Text(value));
            return this;
        }

        public List<Element> elements() {
            List<Element> result = new ArrayList<>();
            for (Node n : children) if (n instanceof Element e) result.add(e);
            return result;
        }

        public List<Comment> comments() {
            List<Comment> result = new ArrayList<>();
            for (Node n : children) if (n instanceof Comment c) result.add(c);
            return result;
        }

        public boolean hasElements() {
            return children.stream().anyMatch(n -> n instanceof Element);
        }

        /** The concatenated text of the element and its descendants (comments excluded). */
        public String value() {
            StringBuilder sb = new StringBuilder();
            collect(this, sb);
            return sb.toString();
        }

        private static void collect(Element e, StringBuilder sb) {
            for (Node n : e.children) {
                if (n instanceof Text t) sb.append(t.value());
                else if (n instanceof Element c) collect(c, sb);
            }
        }

        /** The first child element with this local name in this element's namespace, or null. */
        public Element element(String localName) {
            for (Element e : elements()) if (e.name.equals(localName) && e.namespace.equals(namespace)) return e;
            return null;
        }
    }

    // ── Parsing ───────────────────────────────────────────────────────────────────────────────────

    /** The XML is not well-formed. */
    public static final class ParseException extends Exception {
        private final int line;

        ParseException(String message, int line) {
            super(message);
            this.line = line;
        }

        public int line() { return line; }
    }

    public static Element parse(String xml) throws ParseException {
        Handler handler = new Handler();
        try {
            SAXParserFactory factory = SAXParserFactory.newInstance();
            factory.setNamespaceAware(true);
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
            factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
            factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            factory.setXIncludeAware(false);
            SAXParser parser = factory.newSAXParser();
            parser.setProperty("http://xml.org/sax/properties/lexical-handler", handler);
            parser.parse(new InputSource(new StringReader(xml)), handler);
        } catch (SAXParseException ex) {
            throw new ParseException(ex.getMessage(), ex.getLineNumber());
        } catch (SAXException | IOException ex) {
            throw new ParseException(ex.getMessage(), 0);
        } catch (ParserConfigurationException ex) {
            throw new IllegalStateException(ex);
        }
        if (handler.root == null) throw new ParseException("The document has no root element.", 0);
        return handler.root;
    }

    private static final class Handler extends DefaultHandler2 {
        private final Deque<Element> stack = new ArrayDeque<>();
        private Element root;
        private Locator locator;
        private final StringBuilder text = new StringBuilder();

        @Override
        public void setDocumentLocator(Locator locator) {
            this.locator = locator;
        }

        private void flushText() {
            if (text.length() > 0 && !stack.isEmpty()) stack.peek().children.add(new Text(text.toString()));
            text.setLength(0);
        }

        @Override
        public void startElement(String uri, String localName, String qName, Attributes attributes) {
            flushText();
            Element e = new Element(uri, localName);
            e.line = locator == null ? 0 : locator.getLineNumber();
            for (int i = 0; i < attributes.getLength(); i++) {
                String q = attributes.getQName(i);
                if (q.equals("xmlns") || q.startsWith("xmlns:")) continue;
                String attrName = attributes.getURI(i).isEmpty() ? attributes.getLocalName(i) : q;
                e.attributes.put(attrName, attributes.getValue(i));
            }
            if (stack.isEmpty()) root = e;
            else stack.peek().children.add(e);
            stack.push(e);
        }

        @Override
        public void endElement(String uri, String localName, String qName) {
            flushText();
            stack.pop();
        }

        @Override
        public void characters(char[] ch, int start, int length) {
            if (!stack.isEmpty()) text.append(ch, start, length);
        }

        @Override
        public void comment(char[] ch, int start, int length) {
            if (stack.isEmpty()) return;
            flushText();
            stack.peek().children.add(new Comment(new String(ch, start, length)));
        }

        @Override
        public void warning(SAXParseException e) {
            // Ignore warnings.
        }

        @Override
        public void error(SAXParseException e) throws SAXException {
            throw e;
        }
    }

    // ── Writing ───────────────────────────────────────────────────────────────────────────────────

    /** The element as a document: an XML declaration, the root's namespace declared first, two-space indents and LF line ends. */
    public static String write(Element root) {
        StringBuilder sb = new StringBuilder("<?xml version=\"1.0\" encoding=\"utf-8\"?>\n");
        write(root, sb, 0, true, root.namespace);
        return sb.toString();
    }

    private static void write(Element e, StringBuilder sb, int depth, boolean indent, String rootNamespace) {
        if (indent) sb.append("  ".repeat(depth));
        sb.append('<').append(e.name);
        if (depth == 0 && !rootNamespace.isEmpty()) sb.append(" xmlns=\"").append(escapeAttribute(rootNamespace)).append('"');
        for (Map.Entry<String, String> a : e.attributes.entrySet())
            sb.append(' ').append(a.getKey()).append("=\"").append(escapeAttribute(a.getValue())).append('"');
        if (e.children.isEmpty()) {
            sb.append(" />");
            if (indent || depth == 0) sb.append(depth == 0 ? "" : "\n");
            return;
        }
        sb.append('>');
        boolean mixed = !indent || e.children.stream().anyMatch(n -> n instanceof Text);
        if (!mixed) sb.append('\n');
        for (Node n : e.children) {
            if (n instanceof Element c) {
                write(c, sb, depth + 1, !mixed, rootNamespace);
            } else if (n instanceof Comment c) {
                if (!mixed) sb.append("  ".repeat(depth + 1));
                sb.append("<!--").append(c.value()).append("-->");
                if (!mixed) sb.append('\n');
            } else if (n instanceof Text t) {
                sb.append(escapeText(t.value()));
            }
        }
        if (!mixed) sb.append("  ".repeat(depth));
        sb.append("</").append(e.name).append('>');
        if (indent && depth > 0) sb.append('\n');
    }

    private static String escapeText(String s) {
        StringBuilder sb = new StringBuilder(s.length());
        for (char c : s.toCharArray()) {
            switch (c) {
                case '&' -> sb.append("&amp;");
                case '<' -> sb.append("&lt;");
                case '>' -> sb.append("&gt;");
                case '\r' -> sb.append("&#xD;");
                default -> sb.append(c);
            }
        }
        return sb.toString();
    }

    private static String escapeAttribute(String s) {
        StringBuilder sb = new StringBuilder(s.length());
        for (char c : s.toCharArray()) {
            switch (c) {
                case '&' -> sb.append("&amp;");
                case '<' -> sb.append("&lt;");
                case '>' -> sb.append("&gt;");
                case '"' -> sb.append("&quot;");
                case '\n' -> sb.append("&#xA;");
                case '\r' -> sb.append("&#xD;");
                case '\t' -> sb.append("&#x9;");
                default -> sb.append(c);
            }
        }
        return sb.toString();
    }
}
