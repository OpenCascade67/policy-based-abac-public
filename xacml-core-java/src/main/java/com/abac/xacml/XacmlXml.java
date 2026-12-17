package com.abac.xacml;

import com.abac.xacml.XacmlIds.DataTypes;
import com.abac.xacml.json.XacmlJson;
import com.abac.xacml.model.XacmlAllOf;
import com.abac.xacml.model.XacmlAnyOf;
import com.abac.xacml.model.XacmlAssignmentExpression;
import com.abac.xacml.model.XacmlAttributeValue;
import com.abac.xacml.model.XacmlChildKind;
import com.abac.xacml.model.XacmlDesignator;
import com.abac.xacml.model.XacmlDocument;
import com.abac.xacml.model.XacmlDocumentKind;
import com.abac.xacml.model.XacmlEffect;
import com.abac.xacml.model.XacmlEffectExpression;
import com.abac.xacml.model.XacmlExpression;
import com.abac.xacml.model.XacmlIdReference;
import com.abac.xacml.model.XacmlMatch;
import com.abac.xacml.model.XacmlPolicy;
import com.abac.xacml.model.XacmlPolicySet;
import com.abac.xacml.model.XacmlPolicySetChild;
import com.abac.xacml.model.XacmlResultAssignment;
import com.abac.xacml.model.XacmlResultNote;
import com.abac.xacml.model.XacmlRule;
import com.abac.xacml.model.XacmlTarget;
import com.abac.xacml.model.XacmlVariableDefinition;
import com.abac.xacml.xml.XmlTree;
import com.abac.xacml.xml.XmlTree.Comment;
import com.abac.xacml.xml.XmlTree.Element;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Reads and writes XACML 3.0 XML (namespace urn:oasis:names:tc:xacml:3.0:core:schema:wd-17), in schema order. A rule
 * taken from PAP's Shared Library is written inline with the RuleId {@code urn:zappfoundry:pap:shared-rule:{id}}, so
 * that reading it back in PAP restores the reference.
 */
public final class XacmlXml {

    public static final String SHARED_RULE_PREFIX = "urn:zappfoundry:pap:shared-rule:";
    public static final String SHARED_TARGET_COMMENT_PREFIX = "pap:shared-target:";
    /** Marks a Shared Library component (condition group, match, attribute or value) in XML. */
    public static final String SHARED_COMMENT_PREFIX = "pap:shared:";
    private static final String NS = XacmlIds.NAMESPACE;
    private static final Pattern VERSION = Pattern.compile("^(\\d+\\.)*\\d+$");

    /** The XML could not be read as XACML 3.0; each error names its line. */
    public static final class XacmlFormatException extends RuntimeException {
        private final List<String> errors;

        public XacmlFormatException(List<String> errors) {
            super(String.join(System.lineSeparator(), errors));
            this.errors = List.copyOf(errors);
        }

        public List<String> errors() {
            return errors;
        }
    }

    public record ReadResult(XacmlDocument document, List<String> warnings) {
    }

    private XacmlXml() {
    }

    private static Element el(String name) {
        return new Element(NS, name);
    }

    // ── Writing ───────────────────────────────────────────────────────────────────────────────────

    /**
     * The document as XACML 3.0. With the Shared Library, every shared item is written in full and marked (a rule by
     * its RuleId, anything else by a comment as its first node) so that reading it back restores the reference.
     */
    public static String write(XacmlDocument document, XacmlSharedLibrary library) {
        XacmlDocument expanded = XacmlValueLists.expand(library == null ? document : library.expand(document, true));
        return XmlTree.write(expanded.getKind() == XacmlDocumentKind.POLICY
                ? policyElement(expanded.getPolicy() != null ? expanded.getPolicy() : new XacmlPolicy())
                : policySetElement(expanded.getPolicySet() != null ? expanded.getPolicySet() : new XacmlPolicySet()));
    }

    public static String write(XacmlDocument document) {
        return write(document, null);
    }

    /** One rule as a standalone &lt;Rule&gt; element (the Shared Library's view). */
    public static String writeRule(XacmlRule rule, XacmlSharedLibrary library) {
        return XmlTree.write(ruleElement(XacmlValueLists.expand(library == null ? rule : library.expand(rule, true))));
    }

    /** One target as a standalone &lt;Target&gt; element (the Shared Library's view). */
    public static String writeTarget(XacmlTarget target, XacmlSharedLibrary library) {
        return XmlTree.write(targetElement(XacmlValueLists.expand(library == null ? target : library.expand(target, true))));
    }

    /** One Shared Library component as its XACML element: an AttributeDesignator, AttributeValue, expression, Match or AnyOf. */
    public static String writeComponent(XacmlComponent component, XacmlSharedLibrary library) {
        Element element;
        if (component.attribute() != null) {
            element = designatorElement(component.attribute());
        } else if (component.value() != null) {
            XacmlAttributeValue v = component.value();
            element = XacmlValueLists.isList(v) ? expressionElement(XacmlValueLists.asExpression(v)) : valueElement(v);
        } else if (component.match() != null) {
            XacmlMatch m = library == null ? component.match() : library.expand(component.match(), true);
            XacmlAnyOf alternatives = XacmlValueLists.alternatives(m);
            element = alternatives.getAllOf().size() == 1 && alternatives.getAllOf().get(0).getMatches().size() == 1
                    ? matchElement(alternatives.getAllOf().get(0).getMatches().get(0))
                    : anyOfElement(alternatives);
        } else if (component.conditionGroup() != null) {
            element = anyOfElement(XacmlValueLists.expand(library == null ? component.conditionGroup()
                    : library.expand(component.conditionGroup(), true)));
        } else {
            element = el("Target");
        }
        return XmlTree.write(element);
    }

    private static Element policySetElement(XacmlPolicySet set) {
        Element e = el("PolicySet")
                .attr("PolicySetId", set.getPolicySetId())
                .attr("Version", set.getVersion())
                .attr("PolicyCombiningAlgId", set.getPolicyCombiningAlgId())
                .add(description(set.getDescription()))
                .add(targetElement(set.getTarget()));
        for (XacmlPolicySetChild c : set.getChildren()) {
            e.add(switch (c.getKind()) {
                case POLICY -> policyElement(c.getPolicy() != null ? c.getPolicy() : new XacmlPolicy());
                case POLICY_SET -> policySetElement(c.getPolicySet() != null ? c.getPolicySet() : new XacmlPolicySet());
                default -> referenceElement(c.getKind() == XacmlChildKind.POLICY_SET_ID_REFERENCE ? "PolicySetIdReference" : "PolicyIdReference",
                        c.getReference() != null ? c.getReference() : new XacmlIdReference());
            });
        }
        return e.add(effectExpressions(set.getObligations(), true)).add(effectExpressions(set.getAdvice(), false));
    }

    private static Element policyElement(XacmlPolicy policy) {
        Element e = el("Policy")
                .attr("PolicyId", policy.getPolicyId())
                .attr("Version", policy.getVersion())
                .attr("RuleCombiningAlgId", policy.getRuleCombiningAlgId())
                .add(description(policy.getDescription()))
                .add(targetElement(policy.getTarget()));
        for (XacmlVariableDefinition v : policy.getVariables())
            e.add(el("VariableDefinition").attr("VariableId", v.getVariableId()).add(expressionElement(v.getExpression())));
        for (XacmlRule r : policy.getRules()) e.add(ruleElement(r));
        return e.add(effectExpressions(policy.getObligations(), true)).add(effectExpressions(policy.getAdvice(), false));
    }

    private static Element ruleElement(XacmlRule rule) {
        boolean hasRuleTarget = rule.getTarget().getSharedTargetId() != null || !rule.getTarget().getAnyOf().isEmpty();
        return el("Rule")
                .attr("RuleId", rule.getSharedRuleId() != null ? SHARED_RULE_PREFIX + rule.getSharedRuleId() : rule.getRuleId())
                .attr("Effect", XacmlJson.pascal(rule.getEffect()))
                .add(description(rule.getDescription()))
                .add(hasRuleTarget ? targetElement(rule.getTarget()) : null)
                .add(rule.getCondition() != null ? el("Condition").add(expressionElement(rule.getCondition())) : null)
                .add(effectExpressions(rule.getObligations(), true))
                .add(effectExpressions(rule.getAdvice(), false));
    }

    private static Element description(String text) {
        return text == null || text.isEmpty() ? null : el("Description").text(text);
    }

    private static Comment marker(UUID id) {
        return id == null ? null : new Comment(SHARED_COMMENT_PREFIX + id);
    }

    private static Element targetElement(XacmlTarget target) {
        Element e = el("Target");
        if (target.getSharedTargetId() != null) e.add(new Comment(SHARED_TARGET_COMMENT_PREFIX + target.getSharedTargetId()));
        for (XacmlAnyOf a : target.getAnyOf()) e.add(anyOfElement(a));
        return e;
    }

    private static Element anyOfElement(XacmlAnyOf anyOf) {
        Element e = el("AnyOf").add(marker(anyOf.getSharedComponentId()));
        for (XacmlAllOf all : anyOf.getAllOf()) {
            Element allOf = el("AllOf");
            for (XacmlMatch m : all.getMatches()) allOf.add(matchElement(m));
            e.add(allOf);
        }
        return e;
    }

    private static Element matchElement(XacmlMatch m) {
        return el("Match")
                .add(marker(m.getSharedComponentId()))
                .attr("MatchId", m.getMatchId())
                .add(valueElement(m.getValue()))
                .add(designatorElement(m.getDesignator()));
    }

    private static Element valueElement(XacmlAttributeValue value) {
        return el("AttributeValue").add(marker(value.getSharedComponentId())).attr("DataType", value.getDataType()).text(value.getValue());
    }

    private static Element designatorElement(XacmlDesignator d) {
        return el("AttributeDesignator")
                .add(marker(d.getSharedComponentId()))
                .attr("Category", d.getCategory())
                .attr("AttributeId", d.getAttributeId())
                .attr("DataType", d.getDataType())
                .attr("Issuer", d.getIssuer() == null || d.getIssuer().isEmpty() ? null : d.getIssuer())
                .attr("MustBePresent", d.isMustBePresent() ? "true" : "false");
    }

    /** An expression; a shared attribute or value carries its marker on the element itself. */
    private static Element expressionElement(XacmlExpression e) {
        Element element = switch (e.getKind()) {
            case APPLY -> {
                Element apply = el("Apply").attr("FunctionId", e.getFunctionId() == null ? "" : e.getFunctionId())
                        .add(description(e.getDescription()));
                for (XacmlExpression a : e.getArguments()) apply.add(expressionElement(a));
                yield apply;
            }
            case VALUE -> valueElement(e.getValue() != null ? e.getValue() : new XacmlAttributeValue());
            case DESIGNATOR -> designatorElement(e.getDesignator() != null ? e.getDesignator() : new XacmlDesignator());
            case FUNCTION -> el("Function").attr("FunctionId", e.getFunctionId() == null ? "" : e.getFunctionId());
            case VARIABLE_REFERENCE -> el("VariableReference").attr("VariableId", e.getVariableId() == null ? "" : e.getVariableId());
        };
        if (e.getSharedComponentId() != null && element.comments().isEmpty())
            element.children().add(0, marker(e.getSharedComponentId()));
        return element;
    }

    private static Element effectExpressions(List<XacmlEffectExpression> items, boolean obligations) {
        if (items.isEmpty()) return null;
        String container = obligations ? "ObligationExpressions" : "AdviceExpressions";
        String element = obligations ? "ObligationExpression" : "AdviceExpression";
        String idName = obligations ? "ObligationId" : "AdviceId";
        String effectName = obligations ? "FulfillOn" : "AppliesTo";
        Element c = el(container);
        for (XacmlEffectExpression item : items) {
            Element e = el(element).attr(idName, item.getId()).attr(effectName, XacmlJson.pascal(item.getEffect()));
            for (XacmlAssignmentExpression a : item.getAssignments())
                e.add(el("AttributeAssignmentExpression")
                        .attr("AttributeId", a.getAttributeId())
                        .attr("Category", a.getCategory() == null || a.getCategory().isEmpty() ? null : a.getCategory())
                        .attr("Issuer", a.getIssuer() == null || a.getIssuer().isEmpty() ? null : a.getIssuer())
                        .add(expressionElement(a.getExpression())));
            c.add(e);
        }
        return c;
    }

    private static Element referenceElement(String name, XacmlIdReference r) {
        return el(name)
                .attr("Version", r.getVersion() == null || r.getVersion().isEmpty() ? null : r.getVersion())
                .attr("EarliestVersion", r.getEarliestVersion() == null || r.getEarliestVersion().isEmpty() ? null : r.getEarliestVersion())
                .attr("LatestVersion", r.getLatestVersion() == null || r.getLatestVersion().isEmpty() ? null : r.getLatestVersion())
                .text(r.getId());
    }

    /** A XACML 3.0 &lt;Response&gt; for a decision. */
    public static String writeResponse(XacmlDecisionResult result, boolean includePolicyIds) {
        Element status = el("Status").add(el("StatusCode").attr("Value", result.statusCode()));
        if (result.statusMessage() != null && !result.statusMessage().isEmpty())
            status.add(el("StatusMessage").text(result.statusMessage()));
        Element r = el("Result")
                .add(el("Decision").text(XacmlJson.pascal(result.decision())))
                .add(status);
        if (!result.obligations().isEmpty()) {
            Element obligations = el("Obligations");
            for (XacmlResultNote o : result.obligations())
                obligations.add(el("Obligation").attr("ObligationId", o.getId()).addAll(assignments(o)));
            r.add(obligations);
        }
        if (!result.advice().isEmpty()) {
            Element advice = el("AssociatedAdvice");
            for (XacmlResultNote a : result.advice())
                advice.add(el("Advice").attr("AdviceId", a.getId()).addAll(assignments(a)));
            r.add(advice);
        }
        if (includePolicyIds && !result.decidingPolicies().isEmpty()) {
            Element list = el("PolicyIdentifierList");
            for (XacmlPolicyIdentifier p : result.decidingPolicies())
                list.add(el(p.isPolicySet() ? "PolicySetIdReference" : "PolicyIdReference").attr("Version", p.version()).text(p.id()));
            r.add(list);
        }
        return XmlTree.write(el("Response").add(r));
    }

    public static String writeResponse(XacmlDecisionResult result) {
        return writeResponse(result, true);
    }

    private static List<Element> assignments(XacmlResultNote note) {
        List<Element> result = new ArrayList<>();
        for (XacmlResultAssignment a : note.getAssignments())
            result.add(el("AttributeAssignment")
                    .attr("AttributeId", a.getAttributeId())
                    .attr("Category", a.getCategory())
                    .attr("Issuer", a.getIssuer())
                    .attr("DataType", a.getDataType())
                    .text(a.getValue()));
        return result;
    }

    // ── Reading ───────────────────────────────────────────────────────────────────────────────────

    private static Element parse(String xml) {
        try {
            return XmlTree.parse(xml);
        } catch (XmlTree.ParseException ex) {
            throw new XacmlFormatException(List.of("Line " + ex.line() + ": the XML is not well-formed. " + ex.getMessage()));
        }
    }

    /** Reads a &lt;Policy&gt; or &lt;PolicySet&gt;; throws {@link XacmlFormatException} listing every problem. */
    public static ReadResult read(String xml) {
        Element root = parse(xml);
        Reader reader = new Reader();
        if (!root.namespace().equals(NS)) {
            throw new XacmlFormatException(List.of(root.namespace().contains("xacml:2.0")
                    ? "This is XACML 2.0. Only XACML 3.0 (namespace " + NS + ") can be imported."
                    : "Line " + root.line() + ": expected a XACML 3.0 <Policy> or <PolicySet> in namespace " + NS + "."));
        }
        XacmlDocument document = switch (root.name()) {
            case "Policy" -> XacmlDocument.of(reader.policy(root));
            case "PolicySet" -> XacmlDocument.of(reader.policySet(root));
            case "Rule" -> throw new XacmlFormatException(List.of("A single <Rule> cannot be imported as a policy; wrap it in a <Policy>."));
            default -> throw new XacmlFormatException(List.of("Line " + root.line() + ": expected <Policy> or <PolicySet>, not <" + root.name() + ">."));
        };
        if (!reader.errors.isEmpty()) throw new XacmlFormatException(reader.errors);
        return new ReadResult(document, List.copyOf(reader.warnings));
    }

    /** Reads a single &lt;Rule&gt; (the Shared Library's XML view). */
    public static XacmlRule readRule(String xml) {
        Element root = parse(xml);
        if (!root.namespace().equals(NS) || !root.name().equals("Rule"))
            throw new XacmlFormatException(List.of("Expected a XACML 3.0 <Rule> in namespace " + NS + "."));
        Reader reader = new Reader();
        XacmlRule rule = reader.rule(root);
        if (!reader.errors.isEmpty()) throw new XacmlFormatException(reader.errors);
        return rule;
    }

    private static final Set<String> DROPPED = Set.of("PolicyIssuer", "PolicyDefaults", "PolicySetDefaults", "CombinerParameters",
            "RuleCombinerParameters", "PolicyCombinerParameters", "PolicySetCombinerParameters");

    private static final class Reader {
        final List<String> errors = new ArrayList<>();
        final List<String> warnings = new ArrayList<>();

        private void error(Element at, String message) {
            errors.add("Line " + at.line() + ": " + message);
        }

        private String required(Element e, String attribute) {
            String value = e.attribute(attribute);
            if (value == null) error(e, "<" + e.name() + "> is missing the " + attribute + " attribute.");
            return value == null ? "" : value;
        }

        private List<Element> children(Element e, String... allowed) {
            List<Element> result = new ArrayList<>();
            Set<String> allowedSet = Set.of(allowed);
            for (Element child : e.elements()) {
                String name = child.name();
                if (!child.namespace().equals(NS)) {
                    error(child, "<" + (child.namespace().isEmpty() ? name : "{" + child.namespace() + "}" + name) + "> is not a XACML 3.0 element.");
                    continue;
                }
                if (DROPPED.contains(name)) {
                    warnings.add("Line " + child.line() + ": <" + name + "> is not supported and was dropped.");
                    continue;
                }
                if (name.equals("AttributeSelector")) {
                    error(child, "<AttributeSelector> (XPath) is not supported.");
                    continue;
                }
                if (!allowedSet.contains(name)) {
                    error(child, "<" + name + "> is not allowed inside <" + e.name() + ">.");
                    continue;
                }
                result.add(child);
            }
            return result;
        }

        private void ignoredAttributes(Element e) {
            if (e.attribute("MaxDelegationDepth") != null)
                warnings.add("Line " + e.line() + ": MaxDelegationDepth (delegation profile) is not supported and was dropped.");
        }

        private String version(Element e) {
            String version = e.attribute("Version") != null ? e.attribute("Version") : "1.0";
            if (!VERSION.matcher(version).matches()) error(e, "Version '" + version + "' is not a valid version (digits separated by dots).");
            return version;
        }

        XacmlPolicySet policySet(Element e) {
            ignoredAttributes(e);
            XacmlPolicySet set = new XacmlPolicySet();
            set.setPolicySetId(required(e, "PolicySetId"));
            set.setVersion(version(e));
            set.setPolicyCombiningAlgId(required(e, "PolicyCombiningAlgId"));
            boolean hasTarget = false;
            for (Element child : children(e, "Description", "Target", "Policy", "PolicySet", "PolicyIdReference",
                    "PolicySetIdReference", "ObligationExpressions", "AdviceExpressions")) {
                switch (child.name()) {
                    case "Description" -> set.setDescription(child.value());
                    case "Target" -> {
                        set.setTarget(target(child));
                        hasTarget = true;
                    }
                    case "Policy" -> set.getChildren().add(XacmlPolicySetChild.of(policy(child)));
                    case "PolicySet" -> set.getChildren().add(XacmlPolicySetChild.of(policySet(child)));
                    case "PolicyIdReference" -> set.getChildren().add(XacmlPolicySetChild.reference(reference(child), false));
                    case "PolicySetIdReference" -> set.getChildren().add(XacmlPolicySetChild.reference(reference(child), true));
                    case "ObligationExpressions" -> set.setObligations(effectExpressions(child, true));
                    case "AdviceExpressions" -> set.setAdvice(effectExpressions(child, false));
                    default -> { }
                }
            }
            if (!hasTarget) warnings.add("Line " + e.line() + ": <PolicySet> has no <Target>; an empty target (matches everything) was assumed.");
            return set;
        }

        XacmlPolicy policy(Element e) {
            ignoredAttributes(e);
            XacmlPolicy policy = new XacmlPolicy();
            policy.setPolicyId(required(e, "PolicyId"));
            policy.setVersion(version(e));
            policy.setRuleCombiningAlgId(required(e, "RuleCombiningAlgId"));
            boolean hasTarget = false;
            for (Element child : children(e, "Description", "Target", "VariableDefinition", "Rule", "ObligationExpressions", "AdviceExpressions")) {
                switch (child.name()) {
                    case "Description" -> policy.setDescription(child.value());
                    case "Target" -> {
                        policy.setTarget(target(child));
                        hasTarget = true;
                    }
                    case "VariableDefinition" -> policy.getVariables().add(new XacmlVariableDefinition(required(child, "VariableId"), singleExpression(child)));
                    case "Rule" -> policy.getRules().add(rule(child));
                    case "ObligationExpressions" -> policy.setObligations(effectExpressions(child, true));
                    case "AdviceExpressions" -> policy.setAdvice(effectExpressions(child, false));
                    default -> { }
                }
            }
            if (!hasTarget) warnings.add("Line " + e.line() + ": <Policy> has no <Target>; an empty target (matches everything) was assumed.");
            return policy;
        }

        XacmlRule rule(Element e) {
            String ruleId = required(e, "RuleId");
            XacmlRule rule = new XacmlRule();
            rule.setRuleId(ruleId);
            rule.setEffect(effect(e, "Effect"));
            if (ruleId.startsWith(SHARED_RULE_PREFIX)) {
                UUID shared = uuid(ruleId.substring(SHARED_RULE_PREFIX.length()));
                if (shared != null) rule.setSharedRuleId(shared);
            }
            for (Element child : children(e, "Description", "Target", "Condition", "ObligationExpressions", "AdviceExpressions")) {
                switch (child.name()) {
                    case "Description" -> rule.setDescription(child.value());
                    case "Target" -> rule.setTarget(target(child));
                    case "Condition" -> rule.setCondition(singleExpression(child));
                    case "ObligationExpressions" -> rule.setObligations(effectExpressions(child, true));
                    case "AdviceExpressions" -> rule.setAdvice(effectExpressions(child, false));
                    default -> { }
                }
            }
            return rule;
        }

        private XacmlEffect effect(Element e, String attribute) {
            String value = required(e, attribute);
            if (value.equals("Deny")) return XacmlEffect.DENY;
            if (!value.equals("Permit") && !value.isEmpty()) error(e, attribute + " must be Permit or Deny, not '" + value + "'.");
            return XacmlEffect.PERMIT;
        }

        private XacmlTarget target(Element e) {
            XacmlTarget target = new XacmlTarget();
            target.setSharedTargetId(marker(e, SHARED_TARGET_COMMENT_PREFIX));
            for (Element any : children(e, "AnyOf")) {
                XacmlAnyOf anyOf = new XacmlAnyOf();
                anyOf.setSharedComponentId(marker(any, SHARED_COMMENT_PREFIX));
                List<XacmlAllOf> alternatives = new ArrayList<>();
                for (Element all : children(any, "AllOf")) {
                    List<XacmlMatch> matches = new ArrayList<>();
                    for (Element m : children(all, "Match")) matches.add(match(m));
                    if (matches.isEmpty()) error(all, "<AllOf> needs at least one <Match>.");
                    alternatives.add(new XacmlAllOf(matches));
                }
                if (alternatives.isEmpty()) error(any, "<AnyOf> needs at least one <AllOf>.");
                // A shared list was written as one alternative per value; with the references restored they are the same.
                Set<String> seen = new LinkedHashSet<>();
                List<XacmlAllOf> distinct = new ArrayList<>();
                for (XacmlAllOf a : alternatives) if (seen.add(XacmlValueLists.referenceKey(a))) distinct.add(a);
                anyOf.setAllOf(distinct);
                target.getAnyOf().add(anyOf);
            }
            return target;
        }

        private XacmlMatch match(Element e) {
            XacmlMatch match = new XacmlMatch();
            match.setMatchId(required(e, "MatchId"));
            match.setSharedComponentId(marker(e, SHARED_COMMENT_PREFIX));
            List<Element> parts = children(e, "AttributeValue", "AttributeDesignator");
            Element value = parts.stream().filter(p -> p.name().equals("AttributeValue")).findFirst().orElse(null);
            Element designator = parts.stream().filter(p -> p.name().equals("AttributeDesignator")).findFirst().orElse(null);
            if (value == null || designator == null || parts.size() != 2)
                error(e, "<Match> needs one <AttributeValue> followed by one <AttributeDesignator>.");
            if (value != null) match.setValue(attributeValue(value));
            if (designator != null) match.setDesignator(designator(designator));
            return match;
        }

        private XacmlAttributeValue attributeValue(Element e) {
            if (e.hasElements()) error(e, "AttributeValue with XML content is not supported.");
            String declared = required(e, "DataType");
            String dataType = DataTypes.resolve(declared);
            if (dataType == null && !declared.isEmpty()) error(e, "Unsupported DataType '" + declared + "'.");
            XacmlAttributeValue v = new XacmlAttributeValue(dataType != null ? dataType : declared, e.value());
            v.setSharedComponentId(marker(e, SHARED_COMMENT_PREFIX));
            return v;
        }

        private XacmlDesignator designator(Element e) {
            String declared = required(e, "DataType");
            String dataType = DataTypes.resolve(declared);
            if (dataType == null && !declared.isEmpty()) error(e, "Unsupported DataType '" + declared + "'.");
            String mustBePresent = e.attribute("MustBePresent");
            if (mustBePresent == null) warnings.add("Line " + e.line() + ": MustBePresent is required in XACML 3.0; false was assumed.");
            XacmlDesignator d = new XacmlDesignator();
            d.setSharedComponentId(marker(e, SHARED_COMMENT_PREFIX));
            d.setCategory(required(e, "Category"));
            d.setAttributeId(required(e, "AttributeId"));
            d.setDataType(dataType != null ? dataType : declared);
            d.setIssuer(e.attribute("Issuer"));
            d.setMustBePresent("true".equals(mustBePresent) || "1".equals(mustBePresent));
            return d;
        }

        private XacmlExpression singleExpression(Element e) {
            List<Element> children = children(e, "Apply", "AttributeValue", "AttributeDesignator", "Function", "VariableReference");
            if (children.size() != 1) {
                error(e, "<" + e.name() + "> needs exactly one expression.");
                return XacmlExpression.value(new XacmlAttributeValue(DataTypes.BOOLEAN, "false"));
            }
            return expression(children.get(0));
        }

        /** The Shared Library id in an element's marker comment, if it has one. */
        private static UUID marker(Element e, String prefix) {
            for (Comment c : e.comments()) {
                String v = c.value().strip();
                if (v.startsWith(prefix)) return uuid(v.substring(prefix.length()));
            }
            return null;
        }

        private XacmlExpression expression(Element e) {
            XacmlExpression expression = plainExpression(e);
            // A shared attribute or value also marks its inner element, which the expression then refers to.
            expression.setSharedComponentId(marker(e, SHARED_COMMENT_PREFIX));
            if (expression.getValue() != null) expression.getValue().setSharedComponentId(null);
            if (expression.getDesignator() != null) expression.getDesignator().setSharedComponentId(null);
            return expression;
        }

        private XacmlExpression plainExpression(Element e) {
            switch (e.name()) {
                case "Apply" -> {
                    List<XacmlExpression> args = new ArrayList<>();
                    for (Element c : children(e, "Description", "Apply", "AttributeValue", "AttributeDesignator", "Function", "VariableReference"))
                        if (!c.name().equals("Description")) args.add(expression(c));
                    XacmlExpression apply = XacmlExpression.apply(required(e, "FunctionId"), args);
                    Element description = e.element("Description");
                    apply.setDescription(description == null ? null : description.value());
                    return apply;
                }
                case "AttributeValue" -> {
                    return XacmlExpression.value(attributeValue(e));
                }
                case "AttributeDesignator" -> {
                    return XacmlExpression.designator(designator(e));
                }
                case "Function" -> {
                    return XacmlExpression.function(required(e, "FunctionId"));
                }
                default -> {
                    return XacmlExpression.variable(required(e, "VariableId"));
                }
            }
        }

        private List<XacmlEffectExpression> effectExpressions(Element e, boolean obligations) {
            String element = obligations ? "ObligationExpression" : "AdviceExpression";
            String idName = obligations ? "ObligationId" : "AdviceId";
            String effectName = obligations ? "FulfillOn" : "AppliesTo";
            List<XacmlEffectExpression> items = new ArrayList<>();
            for (Element item : children(e, element)) {
                XacmlEffectExpression x = new XacmlEffectExpression();
                x.setId(required(item, idName));
                x.setEffect(effect(item, effectName));
                for (Element a : children(item, "AttributeAssignmentExpression")) {
                    XacmlAssignmentExpression assignment = new XacmlAssignmentExpression();
                    assignment.setAttributeId(required(a, "AttributeId"));
                    assignment.setCategory(a.attribute("Category"));
                    assignment.setIssuer(a.attribute("Issuer"));
                    assignment.setExpression(singleExpression(a));
                    x.getAssignments().add(assignment);
                }
                items.add(x);
            }
            if (items.isEmpty()) error(e, "<" + e.name() + "> needs at least one <" + element + ">.");
            return items;
        }

        private XacmlIdReference reference(Element e) {
            XacmlIdReference r = new XacmlIdReference(e.value().strip());
            r.setVersion(e.attribute("Version"));
            r.setEarliestVersion(e.attribute("EarliestVersion"));
            r.setLatestVersion(e.attribute("LatestVersion"));
            return r;
        }
    }

    static UUID uuid(String text) {
        try {
            String t = text.strip();
            if (t.length() == 32) t = t.replaceFirst("(\\p{XDigit}{8})(\\p{XDigit}{4})(\\p{XDigit}{4})(\\p{XDigit}{4})(\\p{XDigit}{12})", "$1-$2-$3-$4-$5");
            if (t.startsWith("{") && t.endsWith("}")) t = t.substring(1, t.length() - 1);
            if (t.length() != 36) return null;
            return UUID.fromString(t);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
