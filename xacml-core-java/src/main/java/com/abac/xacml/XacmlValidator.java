package com.abac.xacml;

import com.abac.xacml.XacmlIds.Algorithms;
import com.abac.xacml.XacmlIds.DataTypes;
import com.abac.xacml.model.SharedComponentKind;
import com.abac.xacml.model.XacmlAllOf;
import com.abac.xacml.model.XacmlAnyOf;
import com.abac.xacml.model.XacmlAssignmentExpression;
import com.abac.xacml.model.XacmlAttributeValue;
import com.abac.xacml.model.XacmlDesignator;
import com.abac.xacml.model.XacmlDocument;
import com.abac.xacml.model.XacmlDocumentKind;
import com.abac.xacml.model.XacmlEffectExpression;
import com.abac.xacml.model.XacmlExpression;
import com.abac.xacml.model.XacmlIdReference;
import com.abac.xacml.model.XacmlMatch;
import com.abac.xacml.model.XacmlPolicy;
import com.abac.xacml.model.XacmlPolicySet;
import com.abac.xacml.model.XacmlPolicySetChild;
import com.abac.xacml.model.XacmlRule;
import com.abac.xacml.model.XacmlTarget;
import com.abac.xacml.model.XacmlVariableDefinition;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Checks a document against XACML 3.0 before it is saved: required identifiers, known algorithms and functions,
 * argument counts and data types (including higher-order functions), variables and references. Errors block saving;
 * warnings (for example a policy without rules) do not.
 */
public final class XacmlValidator {

    private static final Pattern VERSION = Pattern.compile("^(\\d+\\.)*\\d+$");
    private static final Pattern VERSION_MATCH = Pattern.compile("^((\\d+|\\*)\\.)*(\\d+|\\*|\\+)$");

    private XacmlValidator() {
    }

    /**
     * Checks a document. With the Shared Library, the content of every shared item it uses is checked in place and a
     * reference to something that no longer exists is an error; without it, shared items are not looked into.
     */
    public static List<XacmlIssue> validate(XacmlDocument document, XacmlSharedLibrary library) {
        if (library != null) document = library.expand(document, false);
        document = XacmlValueLists.expand(document);
        Walker v = new Walker(false, library != null);
        if (document.getKind() == XacmlDocumentKind.POLICY && document.getPolicy() != null) v.policy(document.getPolicy(), "Policy");
        else if (document.getKind() == XacmlDocumentKind.POLICY_SET && document.getPolicySet() != null) v.policySet(document.getPolicySet(), "Policy set");
        else v.error("Document", "The document is empty.");
        return v.issues;
    }

    public static List<XacmlIssue> validate(XacmlDocument document) {
        return validate(document, null);
    }

    /** Checks one rule on its own (the Shared Library). Variable references cannot be resolved there. */
    public static List<XacmlIssue> validateRule(XacmlRule rule, XacmlSharedLibrary library) {
        if (library != null) rule = library.expand(rule, false);
        rule = XacmlValueLists.expand(rule);
        Walker v = new Walker(true, library != null);
        v.rule(rule, "Rule");
        return v.issues;
    }

    /** Checks one target on its own (the Shared Library). */
    public static List<XacmlIssue> validateTargetOnly(XacmlTarget target, XacmlSharedLibrary library) {
        if (library != null) target = library.expand(target, false);
        target = XacmlValueLists.expand(target);
        Walker v = new Walker(true, library != null);
        v.target(target, "Target");
        return v.issues;
    }

    /**
     * Checks a Shared Library component: its content, and that it only uses components below it (a condition group
     * uses matches, attributes and values; a match uses attributes and values).
     */
    public static List<XacmlIssue> validateComponent(XacmlComponent component, XacmlSharedLibrary library) {
        Walker v = new Walker(true, true);
        String label = componentLabel(component.kind());
        for (UUID id : new LinkedHashSet<>(XacmlSharedLibrary.references(component))) {
            XacmlComponent used = library.component(id);
            if (used == null) v.error(label, "A shared item it uses no longer exists.");
            else if (!XacmlSharedLibrary.allowed(component.kind()).contains(used.kind()))
                v.error(label, "A shared " + label.toLowerCase(Locale.ROOT) + " cannot use a shared "
                        + componentLabel(used.kind()).toLowerCase(Locale.ROOT) + ".");
        }
        if (!v.issues.isEmpty()) return v.issues;

        switch (component.kind()) {
            case ATTRIBUTE -> {
                if (component.attribute() != null) v.designator(component.attribute(), label);
                else v.error(label, "The item is empty.");
            }
            case VALUE -> {
                if (component.value() != null) v.value(component.value(), label);
                else v.error(label, "The item is empty.");
            }
            case MATCH -> {
                if (component.match() != null) {
                    for (XacmlAllOf all : XacmlValueLists.alternatives(library.expand(component.match(), false)).getAllOf())
                        for (XacmlMatch single : all.getMatches()) v.match(single, label);
                } else {
                    v.error(label, "The item is empty.");
                }
            }
            case CONDITION_GROUP -> {
                if (component.conditionGroup() != null)
                    v.anyOf(XacmlValueLists.expand(library.expand(component.conditionGroup(), false)), label);
                else v.error(label, "The item is empty.");
            }
        }
        return v.issues;
    }

    public static String componentLabel(SharedComponentKind kind) {
        return switch (kind) {
            case CONDITION_GROUP -> "Condition group";
            case ATTRIBUTE -> "Attribute";
            case VALUE -> "Value";
            case MATCH -> "Match";
        };
    }

    public static boolean isVersion(String version) {
        return version != null && VERSION.matcher(version).matches();
    }

    public static boolean isVersionMatch(String pattern) {
        return pattern != null && VERSION_MATCH.matcher(pattern).matches();
    }

    private static boolean blank(String s) {
        return s == null || s.isBlank();
    }

    /** The type of an expression: a primitive or bag of dataType, or a function. */
    private record Type(String dataType, boolean isBag, XacmlFunction function) {
        static Type of(String dataType) { return new Type(dataType, false, null); }
        static Type bag(String dataType) { return new Type(dataType, true, null); }
        static Type fn(XacmlFunction f) { return new Type(null, false, f); }

        @Override
        public String toString() {
            return function != null ? "a function"
                    : (isBag ? "a bag of " : "a ") + (dataType == null ? "value" : DataTypes.shortName(dataType));
        }
    }

    private static final class Walker {
        final List<XacmlIssue> issues = new ArrayList<>();
        final boolean standaloneRule;
        /** The Shared Library was given, so a shared reference still unresolved points at something deleted. */
        final boolean libraryKnown;

        private Map<String, XacmlVariableDefinition> variables = new HashMap<>();
        private final Map<String, Type> variableTypes = new HashMap<>();
        private final Set<String> visiting = new HashSet<>();

        Walker(boolean standaloneRule, boolean libraryKnown) {
            this.standaloneRule = standaloneRule;
            this.libraryKnown = libraryKnown;
        }

        void error(String at, String message) { issues.add(new XacmlIssue(true, at, message)); }

        void warn(String at, String message) { issues.add(new XacmlIssue(false, at, message)); }

        /** A shared reference that the library could not resolve: an error when the library was given. */
        private boolean unresolved(UUID id, String at, String what) {
            if (id == null) return false;
            if (libraryKnown) error(at, "The shared " + what + " it uses no longer exists.");
            return true;
        }

        void policySet(XacmlPolicySet set, String at) {
            if (blank(set.getPolicySetId())) error(at, "PolicySetId is required.");
            version(set.getVersion(), at);
            if (Algorithms.resolve(set.getPolicyCombiningAlgId(), true) == null)
                error(at, "'" + set.getPolicyCombiningAlgId() + "' is not a policy-combining algorithm.");
            target(set.getTarget(), at + " › Target");
            if (set.getChildren().isEmpty()) warn(at, "The policy set has no policies, so it is always NotApplicable.");
            for (int i = 0; i < set.getChildren().size(); i++) {
                XacmlPolicySetChild child = set.getChildren().get(i);
                String where = at + " › member " + (i + 1);
                switch (child.getKind()) {
                    case POLICY -> {
                        if (child.getPolicy() != null) policy(child.getPolicy(), where + " (policy '" + child.getPolicy().getPolicyId() + "')");
                        else error(where, "The member is incomplete.");
                    }
                    case POLICY_SET -> {
                        if (child.getPolicySet() != null) policySet(child.getPolicySet(), where + " (policy set '" + child.getPolicySet().getPolicySetId() + "')");
                        else error(where, "The member is incomplete.");
                    }
                    case POLICY_ID_REFERENCE, POLICY_SET_ID_REFERENCE -> {
                        XacmlIdReference r = child.getReference();
                        if (r == null) {
                            error(where, "The member is incomplete.");
                            break;
                        }
                        if (blank(r.getId())) error(where, "The reference needs an id.");
                        Map<String, String> patterns = new LinkedHashMap<>();
                        patterns.put("Version", r.getVersion());
                        patterns.put("EarliestVersion", r.getEarliestVersion());
                        patterns.put("LatestVersion", r.getLatestVersion());
                        patterns.forEach((name, pattern) -> {
                            if (pattern != null && !pattern.isEmpty() && !isVersionMatch(pattern))
                                error(where, name + " '" + pattern + "' is not a version pattern (e.g. 1.0, 1.*, 2.+).");
                        });
                    }
                }
            }
            notes(set.getObligations(), at + " › Obligation", "ObligationId");
            notes(set.getAdvice(), at + " › Advice", "AdviceId");
        }

        void policy(XacmlPolicy policy, String at) {
            if (blank(policy.getPolicyId())) error(at, "PolicyId is required.");
            version(policy.getVersion(), at);
            Algorithms.Kind algorithm = Algorithms.resolve(policy.getRuleCombiningAlgId(), false);
            if (algorithm == null || algorithm == Algorithms.Kind.ONLY_ONE_APPLICABLE)
                error(at, "'" + policy.getRuleCombiningAlgId() + "' is not a rule-combining algorithm.");
            target(policy.getTarget(), at + " › Target");

            Map<String, XacmlVariableDefinition> outer = variables;
            Map<String, Type> outerTypes = new HashMap<>(variableTypes);
            variables = new HashMap<>();
            variableTypes.clear();
            for (XacmlVariableDefinition variable : policy.getVariables()) {
                if (blank(variable.getVariableId())) error(at + " › Variable", "VariableId is required.");
                else if (variables.putIfAbsent(variable.getVariableId(), variable) != null)
                    error(at + " › Variable '" + variable.getVariableId() + "'", "The VariableId is defined more than once.");
            }
            for (XacmlVariableDefinition variable : policy.getVariables()) variableType(variable.getVariableId());

            if (policy.getRules().isEmpty()) warn(at, "The policy has no rules, so it is always NotApplicable.");
            Map<String, Integer> ruleIds = new LinkedHashMap<>();
            for (XacmlRule r : policy.getRules())
                if (r.getSharedRuleId() == null) ruleIds.merge(r.getRuleId(), 1, Integer::sum);
            ruleIds.forEach((id, count) -> {
                if (count > 1 && !id.isEmpty()) error(at, "RuleId '" + id + "' is used by more than one rule.");
            });
            for (int i = 0; i < policy.getRules().size(); i++) {
                XacmlRule r = policy.getRules().get(i);
                rule(r, at + " › Rule " + (i + 1) + (r.getSharedRuleId() == null && !r.getRuleId().isEmpty() ? " '" + r.getRuleId() + "'" : ""));
            }
            notes(policy.getObligations(), at + " › Obligation", "ObligationId");
            notes(policy.getAdvice(), at + " › Advice", "AdviceId");

            variables = outer;
            variableTypes.clear();
            variableTypes.putAll(outerTypes);
        }

        void rule(XacmlRule rule, String at) {
            if (unresolved(rule.getSharedRuleId(), at, "rule")) return;
            if (blank(rule.getRuleId())) error(at, "RuleId is required.");
            target(rule.getTarget(), at + " › Target");
            if (rule.getCondition() != null) {
                Type type = expression(rule.getCondition(), at + " › Condition");
                if (type != null && (!DataTypes.BOOLEAN.equals(type.dataType()) || type.isBag() || type.function() != null))
                    error(at + " › Condition", "A condition must produce a single boolean, not " + type + ".");
            }
            notes(rule.getObligations(), at + " › Obligation", "ObligationId");
            notes(rule.getAdvice(), at + " › Advice", "AdviceId");
        }

        private void version(String version, String at) {
            if (!isVersion(version)) error(at, "Version '" + version + "' must be numbers separated by dots, such as 1.0.");
        }

        void target(XacmlTarget target, String at) {
            if (unresolved(target.getSharedTargetId(), at, "target")) return;
            for (int a = 0; a < target.getAnyOf().size(); a++) anyOf(target.getAnyOf().get(a), at + " › AnyOf " + (a + 1));
        }

        void anyOf(XacmlAnyOf anyOf, String at) {
            if (unresolved(anyOf.getSharedComponentId(), at, "condition group")) return;
            if (anyOf.getAllOf().isEmpty()) error(at, "An AnyOf needs at least one AllOf.");
            for (int b = 0; b < anyOf.getAllOf().size(); b++) {
                XacmlAllOf allOf = anyOf.getAllOf().get(b);
                if (allOf.getMatches().isEmpty()) error(at + " › AllOf " + (b + 1), "An AllOf needs at least one Match.");
                for (int m = 0; m < allOf.getMatches().size(); m++)
                    match(allOf.getMatches().get(m), at + " › AllOf " + (b + 1) + " › Match " + (m + 1));
            }
        }

        void match(XacmlMatch match, String at) {
            if (unresolved(match.getSharedComponentId(), at, "match")) return;
            boolean valueGone = unresolved(match.getValue().getSharedComponentId(), at, "value");
            boolean attributeGone = unresolved(match.getDesignator().getSharedComponentId(), at, "attribute");
            if (valueGone || attributeGone) return;
            value(match.getValue(), at);
            designator(match.getDesignator(), at);
            XacmlFunction function = XacmlFunctions.find(match.getMatchId());
            if (function == null) {
                error(at, "Unknown match function '" + match.getMatchId() + "'.");
                return;
            }
            if (!function.isPredicate()) {
                error(at, function.name() + " cannot be used in a Match: it must take two values and return a boolean.");
                return;
            }
            String first = function.parameters().get(0).dataType();
            if (first != null && !first.equals(match.getValue().getDataType()))
                error(at, function.name() + " compares a " + DataTypes.shortName(first) + " value, but the value is a "
                        + DataTypes.shortName(match.getValue().getDataType()) + ".");
            String second = function.parameters().get(1).dataType();
            if (second != null && !second.equals(match.getDesignator().getDataType()))
                error(at, function.name() + " needs the attribute's data type to be " + DataTypes.shortName(second) + ", not "
                        + DataTypes.shortName(match.getDesignator().getDataType()) + ".");
        }

        void value(XacmlAttributeValue value, String at) {
            if (unresolved(value.getSharedComponentId(), at, "value")) return;
            if (!XacmlValues.isSupported(value.getDataType())) {
                error(at, "Unsupported data type '" + value.getDataType() + "'.");
                return;
            }
            if (value.getValues() != null && value.getValues().isEmpty()) error(at, "The list has no values.");
            for (String item : XacmlValueLists.items(value)) {
                String problem = XacmlValues.parseError(value.getDataType(), item);
                if (problem != null) error(at, problem);
            }
        }

        void designator(XacmlDesignator d, String at) {
            if (unresolved(d.getSharedComponentId(), at, "attribute")) return;
            if (blank(d.getCategory())) error(at, "The attribute needs a category.");
            if (blank(d.getAttributeId())) error(at, "The attribute needs an AttributeId.");
            if (!XacmlValues.isSupported(d.getDataType()))
                error(at, "Unsupported data type '" + d.getDataType() + "' for attribute '" + d.getAttributeId() + "'.");
        }

        private void notes(List<XacmlEffectExpression> notes, String at, String idName) {
            for (int i = 0; i < notes.size(); i++) {
                XacmlEffectExpression note = notes.get(i);
                String where = at + " " + (i + 1) + (!note.getId().isEmpty() ? " '" + note.getId() + "'" : "");
                if (blank(note.getId())) error(where, idName + " is required.");
                for (int j = 0; j < note.getAssignments().size(); j++) {
                    XacmlAssignmentExpression assignment = note.getAssignments().get(j);
                    String aWhere = where + " › assignment " + (j + 1);
                    if (blank(assignment.getAttributeId())) error(aWhere, "AttributeId is required.");
                    Type type = expression(assignment.getExpression(), aWhere);
                    if (type != null && type.function() != null)
                        error(aWhere, "An attribute assignment must produce a value or a bag, not a function.");
                }
            }
        }

        private Type variableType(String id) {
            if (variableTypes.containsKey(id)) return variableTypes.get(id);
            XacmlVariableDefinition definition = variables.get(id);
            if (definition == null) return null;
            if (!visiting.add(id)) {
                error("Variable '" + id + "'", "The variable refers to itself.");
                variableTypes.put(id, null);
                return null;
            }
            Type type = expression(definition.getExpression(), "Variable '" + id + "'");
            visiting.remove(id);
            variableTypes.put(id, type);
            return type;
        }

        /** The expression's type, or null when it is invalid (and reported) or cannot be known. */
        private Type expression(XacmlExpression e, String at) {
            if (unresolved(e.getSharedComponentId(), at, "attribute, value or variable")) return null;
            switch (e.getKind()) {
                case VALUE -> {
                    if (e.getValue() == null) {
                        error(at, "The value is empty.");
                        return null;
                    }
                    value(e.getValue(), at);
                    return Type.of(e.getValue().getDataType());
                }
                case DESIGNATOR -> {
                    if (e.getDesignator() == null) {
                        error(at, "The attribute is empty.");
                        return null;
                    }
                    designator(e.getDesignator(), at);
                    return Type.bag(e.getDesignator().getDataType());
                }
                case FUNCTION -> {
                    XacmlFunction f = XacmlFunctions.find(e.getFunctionId());
                    if (f == null) {
                        error(at, "Unknown function '" + e.getFunctionId() + "'.");
                        return null;
                    }
                    return Type.fn(f);
                }
                case VARIABLE_REFERENCE -> {
                    if (standaloneRule) {
                        error(at, "Shared Library items cannot refer to policy variables; those belong to a policy.");
                        return null;
                    }
                    if (e.getVariableId() == null || e.getVariableId().isEmpty() || !variables.containsKey(e.getVariableId())) {
                        error(at, "Variable '" + (e.getVariableId() == null ? "" : e.getVariableId()) + "' is not defined in this policy.");
                        return null;
                    }
                    return variableType(e.getVariableId());
                }
                default -> {
                    return apply(e, at);
                }
            }
        }

        private Type apply(XacmlExpression e, String at) {
            XacmlFunction function = XacmlFunctions.find(e.getFunctionId());
            List<Type> args = new ArrayList<>();
            for (int i = 0; i < e.getArguments().size(); i++) args.add(expression(e.getArguments().get(i), at + " › argument " + (i + 1)));
            if (function == null) {
                error(at, "Unknown function '" + e.getFunctionId() + "'.");
                return null;
            }

            String name = function.name();
            Integer max = function.maxArgs();
            if (args.size() < function.minArgs() || (max != null && args.size() > max)) {
                String expected = max != null && max == function.minArgs() ? String.valueOf(function.minArgs()) : "at least " + function.minArgs();
                error(at, name + " takes " + expected + " argument(s), not " + args.size() + ".");
                return result(function, null);
            }
            if (function.higherOrder()) return higherOrder(function, args, at);

            for (int i = 0; i < args.size(); i++) {
                Type actual = args.get(i);
                XacmlParam expected = function.parameterAt(i);
                if (actual == null || expected == null) continue;
                if (actual.function() != null || actual.isBag() != expected.isBag()
                        || (expected.dataType() != null && !expected.dataType().equals(actual.dataType())))
                    error(at + " › argument " + (i + 1), name + " expects " + describe(expected) + " here, not " + actual + ".");
            }
            return result(function, null);
        }

        private Type higherOrder(XacmlFunction function, List<Type> args, String at) {
            String name = function.name();
            Type first = args.get(0);
            if (first != null && first.function() == null) {
                error(at + " › argument 1", name + " needs a function as its first argument.");
                return result(function, null);
            }
            XacmlFunction f = first == null ? null : first.function();
            List<Type> rest = args.subList(1, args.size());
            if (f == null || rest.stream().anyMatch(r -> r == null)) return result(function, f);

            if (f.higherOrder() || f.parameters().stream().anyMatch(p -> p.isBag() || p.isFunction()) || f.returnsBag()) {
                error(at + " › argument 1", name + " can only apply a function of primitive values, not " + f.name() + ".");
                return result(function, f);
            }
            if (!name.equals("map") && !DataTypes.BOOLEAN.equals(f.returnType()))
                error(at + " › argument 1", name + " needs a function that returns a boolean; " + f.name() + " does not.");

            long bags = rest.stream().filter(Type::isBag).count();
            switch (name) {
                case "any-of", "all-of", "map" -> {
                    if (bags != 1) error(at, name + " needs exactly one bag among its arguments after the function.");
                }
                case "all-of-any", "any-of-all", "all-of-all" -> {
                    if (rest.size() != 2 || bags != 2) {
                        error(at, name + " takes a function and two bags.");
                        return result(function, f);
                    }
                }
                default -> { }
            }
            if (f.variadic() ? rest.size() < f.minArgs() : rest.size() != f.parameters().size()) {
                error(at, f.name() + " takes " + f.parameters().size() + " argument(s), but " + name + " would give it " + rest.size() + ".");
                return result(function, f);
            }
            for (int i = 0; i < rest.size(); i++) {
                XacmlParam expected = f.parameterAt(i);
                if (expected.dataType() != null && !expected.dataType().equals(rest.get(i).dataType()))
                    error(at + " › argument " + (i + 2), f.name() + " expects " + DataTypes.shortName(expected.dataType())
                            + " values here, not " + rest.get(i) + ".");
            }
            return result(function, f);
        }

        private static Type result(XacmlFunction function, XacmlFunction applied) {
            if (function.name().equals("map"))
                return applied != null && applied.returnType() != null ? Type.bag(applied.returnType()) : null;
            return new Type(function.returnType(), function.returnsBag(), null);
        }

        private static String describe(XacmlParam p) {
            return p.isFunction() ? "a function"
                    : (p.isBag() ? "a bag of " : "a ") + (p.dataType() == null ? "value" : DataTypes.shortName(p.dataType()));
        }
    }
}
