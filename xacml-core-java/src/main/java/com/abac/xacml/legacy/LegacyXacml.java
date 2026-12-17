package com.abac.xacml.legacy;

import com.abac.xacml.XacmlIds.Algorithms;
import com.abac.xacml.XacmlIds.Categories;
import com.abac.xacml.XacmlIds.DataTypes;
import com.abac.xacml.XacmlValues;
import com.abac.xacml.model.XacmlAllOf;
import com.abac.xacml.model.XacmlAnyOf;
import com.abac.xacml.model.XacmlAssignmentExpression;
import com.abac.xacml.model.XacmlAttributeValue;
import com.abac.xacml.model.XacmlDesignator;
import com.abac.xacml.model.XacmlDocument;
import com.abac.xacml.model.XacmlEffect;
import com.abac.xacml.model.XacmlEffectExpression;
import com.abac.xacml.model.XacmlExpression;
import com.abac.xacml.model.XacmlMatch;
import com.abac.xacml.model.XacmlPolicy;
import com.abac.xacml.model.XacmlRule;
import com.abac.xacml.model.XacmlTarget;
import com.fasterxml.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Upgrades PAP's pre-XACML policies and shared rules (read as raw JSON, in the stored camelCase form or the API's
 * PascalCase form) to the XACML model, keeping their meaning:
 * <ul>
 * <li>A rule target's attributes (all of which had to match) become one AllOf; each category keeps its URN.</li>
 * <li>Untyped values get the data type they read as (integer, double, boolean, date/time, otherwise string). Equals
 * becomes the typed -equal function, or string-equal-ignore-case for text, as the old engine compared text
 * case-insensitively. Contains (now case-sensitive) becomes string-contains, Regex string-regexp-match, and
 * GreaterThan/LessThan the typed comparison with the arguments in Match order.</li>
 * <li>Condition matches named no category: "subject.x", "resource.x", "action.x" and "environment.x" pick theirs,
 * anything else is looked up in the environment.</li>
 * <li>An obligation for "Both" effects becomes two obligation expressions.</li>
 * </ul>
 */
public final class LegacyXacml {

    private enum MatchFunction { EQUALS, CONTAINS, GREATER_THAN, LESS_THAN, REGEX }

    private static final String F1 = "urn:oasis:names:tc:xacml:1.0:function:";
    private static final String F3 = "urn:oasis:names:tc:xacml:3.0:function:";
    private static final Pattern DOUBLE = Pattern.compile("^\\s*[+-]?(\\d+\\.?\\d*|\\.\\d+)([eE][+-]?\\d+)?\\s*$");
    private static final String[] DATA_TYPES = {DataTypes.STRING, DataTypes.INTEGER, DataTypes.BOOLEAN, DataTypes.DOUBLE,
            DataTypes.DATE, DataTypes.TIME, DataTypes.DATE_TIME, DataTypes.ANY_URI};
    private static final String[] DATA_TYPE_NAMES = {"string", "integer", "boolean", "double", "date", "time", "datetime", "anyuri"};

    private LegacyXacml() {
    }

    /** A pre-XACML policy ({@code policyDefinition}) as a XACML policy. */
    public static XacmlDocument convertPolicy(UUID policyId, String description, JsonNode pd) {
        pd = pd == null ? com.fasterxml.jackson.databind.node.NullNode.getInstance() : pd;
        List<XacmlRule> rules = new ArrayList<>();
        JsonNode references = field(pd, "ruleReferences");
        if (references != null && references.isArray() && !references.isEmpty()) {
            for (JsonNode r : references) {
                String type = text(field(r, "type"));
                UUID sharedId = uuid(field(r, "sharedRuleId"));
                JsonNode inline = field(r, "inlineRule");
                if ("shared".equalsIgnoreCase(type) && sharedId != null) {
                    rules.add(XacmlRule.shared(sharedId));
                } else if (inline != null && inline.isObject()) {
                    rules.add(rule(text(field(inline, "ruleId")), field(inline, "effect"), text(field(inline, "description")),
                            field(inline, "target"), field(inline, "condition")));
                }
            }
        } else {
            JsonNode list = field(pd, "rules");
            if (list != null && list.isArray())
                for (JsonNode r : list)
                    rules.add(rule(text(field(r, "ruleId")), field(r, "effect"), text(field(r, "description")),
                            field(r, "target"), field(r, "condition")));
        }

        XacmlPolicy policy = new XacmlPolicy();
        String id = text(field(pd, "policyId"));
        policy.setPolicyId(id == null || id.isBlank() ? String.valueOf(policyId) : id);
        policy.setVersion("1.0");
        policy.setDescription(description == null || description.isEmpty() ? null : description);
        String algorithm = normalise(text(field(pd, "ruleCombiningAlgorithm")));
        policy.setRuleCombiningAlgId(switch (algorithm) {
            case "denyoverrides", "1" -> Algorithms.RULE_DENY_OVERRIDES;
            case "firstapplicable", "2" -> Algorithms.RULE_FIRST_APPLICABLE;
            default -> Algorithms.RULE_PERMIT_OVERRIDES;
        });
        policy.setRules(rules);
        List<XacmlEffectExpression> obligations = new ArrayList<>();
        JsonNode list = field(pd, "obligations");
        if (list != null && list.isArray()) for (JsonNode o : list) obligations.addAll(obligations(o));
        policy.setObligations(obligations);
        return XacmlDocument.of(policy);
    }

    /** A pre-XACML shared rule (its effect, target and condition) as a XACML rule. */
    public static XacmlRule convertSharedRule(UUID id, String description, JsonNode effect, JsonNode target, JsonNode condition) {
        return rule(String.valueOf(id), effect, description, target, condition);
    }

    private static XacmlRule rule(String ruleId, JsonNode effect, String description, JsonNode target, JsonNode condition) {
        XacmlRule rule = new XacmlRule();
        rule.setRuleId(ruleId == null || ruleId.isBlank() ? "rule-" + UUID.randomUUID().toString().replace("-", "") : ruleId);
        String e = normalise(text(effect));
        rule.setEffect(e.equals("deny") || e.equals("1") ? XacmlEffect.DENY : XacmlEffect.PERMIT);
        rule.setDescription(description == null || description.isEmpty() ? null : description);
        rule.setTarget(target(target));
        JsonNode conditions = condition == null ? null : field(condition, "conditions");
        rule.setCondition(conditions == null || !conditions.isArray() || conditions.isEmpty() ? null : condition(condition));
        return rule;
    }

    private static XacmlTarget target(JsonNode target) {
        List<XacmlMatch> matches = new ArrayList<>();
        String[][] categories = {{"subjects", Categories.ACCESS_SUBJECT}, {"resources", Categories.RESOURCE},
                {"actions", Categories.ACTION}, {"environments", Categories.ENVIRONMENT}};
        if (target != null && target.isObject()) {
            for (String[] c : categories) {
                JsonNode list = field(target, c[0]);
                if (list == null || !list.isArray()) continue;
                for (JsonNode m : list) {
                    MatchFunction function = matchFunction(field(m, "matchFunction"));
                    matches.add(match(nonNull(text(field(m, "attributeId"))), function == null ? MatchFunction.EQUALS : function,
                            valueText(field(m, "value")), c[1]));
                }
            }
        }
        XacmlTarget result = new XacmlTarget();
        if (!matches.isEmpty()) {
            XacmlAnyOf anyOf = new XacmlAnyOf();
            anyOf.setAllOf(List.of(new XacmlAllOf(matches)));
            result.setAnyOf(List.of(anyOf));
        }
        return result;
    }

    private static XacmlMatch match(String attributeId, MatchFunction function, String value, String category) {
        String[] fn = function(function, value);
        XacmlMatch match = new XacmlMatch();
        match.setMatchId(fn[0]);
        match.setValue(new XacmlAttributeValue(fn[1], value));
        match.setDesignator(new XacmlDesignator(category, attributeId, fn[1]));
        return match;
    }

    /** The XACML predicate f(literal, attribute) for an old match "attribute OP literal": {functionId, dataType}. */
    private static String[] function(MatchFunction function, String value) {
        String type = infer(value, function == MatchFunction.GREATER_THAN || function == MatchFunction.LESS_THAN);
        String name = DataTypes.shortName(type);
        return switch (function) {
            case EQUALS -> type.equals(DataTypes.STRING)
                    ? new String[] {F3 + "string-equal-ignore-case", type}
                    : new String[] {F1 + name + "-equal", type};
            case CONTAINS -> new String[] {F3 + "string-contains", DataTypes.STRING};
            case GREATER_THAN -> new String[] {F1 + name + "-less-than", type};
            case LESS_THAN -> new String[] {F1 + name + "-greater-than", type};
            case REGEX -> new String[] {F1 + "string-regexp-match", DataTypes.STRING};
        };
    }

    private static String infer(String value, boolean ordered) {
        if (XacmlValues.tryParse(DataTypes.INTEGER, value) != null) return DataTypes.INTEGER;
        if (DOUBLE.matcher(value).matches() || value.strip().equals("Infinity") || value.strip().equals("-Infinity")
                || value.strip().equals("NaN")) return DataTypes.DOUBLE;
        if (!ordered && (value.equals("true") || value.equals("false"))) return DataTypes.BOOLEAN;
        for (String t : List.of(DataTypes.DATE_TIME, DataTypes.DATE, DataTypes.TIME))
            if (XacmlValues.tryParse(t, value) != null) return t;
        return DataTypes.STRING;
    }

    private static XacmlExpression condition(JsonNode condition) {
        String op = text(field(condition, "operator"));
        List<XacmlExpression> args = new ArrayList<>();
        JsonNode items = field(condition, "conditions");
        if (items != null && items.isArray())
            for (JsonNode item : items) {
                XacmlExpression e = conditionItem(item);
                if (e != null) args.add(e);
            }
        return XacmlExpression.apply(F1 + ("OR".equalsIgnoreCase(op) ? "or" : "and"), args);
    }

    private static XacmlExpression conditionItem(JsonNode item) {
        if (item == null || !item.isObject()) return null;
        JsonNode children = field(item, "conditions");
        if (children != null && children.isArray()) return condition(item);
        JsonNode id = field(item, "attributeId");
        MatchFunction function = matchFunction(field(item, "matchFunction"));
        if (id != null && id.isTextual() && function != null)
            return anyOf(id.textValue(), function, valueText(field(item, "value")));
        return null;
    }

    /** A condition match: any-of(predicate, literal, the attribute's bag). */
    private static XacmlExpression anyOf(String attributeId, MatchFunction function, String value) {
        String category = Categories.ENVIRONMENT;
        String[][] prefixes = {{"subject.", Categories.ACCESS_SUBJECT}, {"resource.", Categories.RESOURCE},
                {"action.", Categories.ACTION}, {"environment.", Categories.ENVIRONMENT}};
        for (String[] p : prefixes) {
            if (!attributeId.toLowerCase(Locale.ROOT).startsWith(p[0])) continue;
            category = p[1];
            attributeId = attributeId.substring(p[0].length());
            break;
        }
        XacmlMatch match = match(attributeId, function, value, category);
        return XacmlExpression.apply(F3 + "any-of", List.of(
                XacmlExpression.function(match.getMatchId()),
                XacmlExpression.value(match.getValue()),
                XacmlExpression.designator(match.getDesignator())));
    }

    private static MatchFunction matchFunction(JsonNode e) {
        if (e == null || e.isNull()) return null;
        if (e.isInt()) {
            int n = e.intValue();
            return n >= 0 && n < MatchFunction.values().length ? MatchFunction.values()[n] : null;
        }
        if (!e.isTextual()) return null;
        String name = normalise(e.textValue());
        for (MatchFunction f : MatchFunction.values())
            if (normalise(f.name()).equals(name)) return f;
        return null;
    }

    private static List<XacmlEffectExpression> obligations(JsonNode o) {
        String fulfillOn = normalise(text(field(o, "fulfillOn")));
        List<XacmlEffect> effects = switch (fulfillOn) {
            case "permit", "0", "" -> List.of(XacmlEffect.PERMIT);
            case "deny", "1" -> List.of(XacmlEffect.DENY);
            default -> List.of(XacmlEffect.PERMIT, XacmlEffect.DENY);
        };
        List<XacmlEffectExpression> result = new ArrayList<>();
        for (XacmlEffect effect : effects) {
            XacmlEffectExpression e = new XacmlEffectExpression();
            e.setId(nonNull(text(field(o, "obligationId"))));
            e.setEffect(effect);
            JsonNode assignments = field(o, "attributeAssignments");
            if (assignments != null && assignments.isArray()) {
                for (JsonNode a : assignments) {
                    XacmlAssignmentExpression assignment = new XacmlAssignmentExpression();
                    assignment.setAttributeId(nonNull(text(field(a, "attributeId"))));
                    assignment.setExpression(XacmlExpression.value(new XacmlAttributeValue(dataType(field(a, "dataType")), valueText(field(a, "value")))));
                    e.getAssignments().add(assignment);
                }
            }
            result.add(e);
        }
        return result;
    }

    private static String dataType(JsonNode type) {
        if (type == null || type.isNull()) return DataTypes.STRING;
        if (type.isInt()) {
            int n = type.intValue();
            return n >= 0 && n < DATA_TYPES.length ? DATA_TYPES[n] : DataTypes.STRING;
        }
        String name = normalise(type.asText());
        for (int i = 0; i < DATA_TYPE_NAMES.length; i++) if (DATA_TYPE_NAMES[i].equals(name)) return DATA_TYPES[i];
        return DataTypes.STRING;
    }

    // ── JSON helpers ──────────────────────────────────────────────────────────────────────────────

    /** A property by name, ignoring case (stored files are camelCase, API payloads PascalCase). */
    private static JsonNode field(JsonNode node, String name) {
        if (node == null || !node.isObject()) return null;
        JsonNode exact = node.get(name);
        if (exact != null) return exact;
        var it = node.fieldNames();
        while (it.hasNext()) {
            String n = it.next();
            if (n.equalsIgnoreCase(name)) return node.get(n);
        }
        return null;
    }

    private static String text(JsonNode node) {
        if (node == null || node.isNull()) return null;
        return node.asText();
    }

    /** A JSON value as the text the old engine compared: a string as is, anything else as its JSON. */
    private static String valueText(JsonNode node) {
        if (node == null || node.isNull() || node.isMissingNode()) return "";
        return node.isTextual() ? node.textValue() : node.toString();
    }

    private static UUID uuid(JsonNode node) {
        if (node == null || !node.isTextual()) return null;
        try {
            return UUID.fromString(node.textValue());
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static String nonNull(String s) {
        return s == null ? "" : s;
    }

    private static String normalise(String s) {
        return s == null ? "" : s.replaceAll("[^A-Za-z0-9]", "").toLowerCase(Locale.ROOT);
    }
}
