package com.abac.xacml;

import com.abac.xacml.json.XacmlJson;
import com.abac.xacml.model.XacmlAllOf;
import com.abac.xacml.model.XacmlAnyOf;
import com.abac.xacml.model.XacmlAssignmentExpression;
import com.abac.xacml.model.XacmlChildKind;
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
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** Walks documents: their rules, references, targets, expressions and Shared Library references. */
public final class XacmlDocuments {

    /** A policy or policy set reference and which of the two it is. */
    public record Reference(XacmlIdReference reference, boolean isPolicySet) {
    }

    /** A place in a document that can refer to a Shared Library component, the id it holds (or null) and how to clear it. */
    public record ComponentReference(UUID id, Runnable clear) {
    }

    private XacmlDocuments() {
    }

    /** Every rule in the document, including those of inline policies within policy sets. */
    public static List<XacmlRule> rules(XacmlDocument document) {
        List<XacmlRule> result = new ArrayList<>();
        if (document.getKind() == XacmlDocumentKind.POLICY) {
            if (document.getPolicy() != null) result.addAll(document.getPolicy().getRules());
        } else {
            rules(document.getPolicySet(), result);
        }
        return result;
    }

    private static void rules(XacmlPolicySet set, List<XacmlRule> result) {
        if (set == null) return;
        for (XacmlPolicySetChild c : set.getChildren()) {
            if (c.getKind() == XacmlChildKind.POLICY && c.getPolicy() != null) result.addAll(c.getPolicy().getRules());
            else if (c.getKind() == XacmlChildKind.POLICY_SET) rules(c.getPolicySet(), result);
        }
    }

    /** Every policy and policy set reference in the document, at any depth. */
    public static List<Reference> references(XacmlDocument document) {
        List<Reference> result = new ArrayList<>();
        if (document.getKind() == XacmlDocumentKind.POLICY_SET) references(document.getPolicySet(), result);
        return result;
    }

    private static void references(XacmlPolicySet set, List<Reference> result) {
        if (set == null) return;
        for (XacmlPolicySetChild c : set.getChildren()) {
            switch (c.getKind()) {
                case POLICY_ID_REFERENCE -> { if (c.getReference() != null) result.add(new Reference(c.getReference(), false)); }
                case POLICY_SET_ID_REFERENCE -> { if (c.getReference() != null) result.add(new Reference(c.getReference(), true)); }
                case POLICY_SET -> references(c.getPolicySet(), result);
                default -> { }
            }
        }
    }

    /** Shared rules the document uses. */
    public static Set<UUID> sharedRuleIds(XacmlDocument document) {
        Set<UUID> ids = new LinkedHashSet<>();
        for (XacmlRule r : rules(document)) if (r.getSharedRuleId() != null) ids.add(r.getSharedRuleId());
        return ids;
    }

    /** Every target in the document (policy set, policy, inline children, and rules). */
    public static List<XacmlTarget> targets(XacmlDocument document) {
        List<XacmlTarget> result = new ArrayList<>();
        if (document.getKind() == XacmlDocumentKind.POLICY) {
            if (document.getPolicy() != null) targets(document.getPolicy(), result);
        } else if (document.getPolicySet() != null) {
            targets(document.getPolicySet(), result);
        }
        return result;
    }

    private static void targets(XacmlPolicy p, List<XacmlTarget> result) {
        result.add(p.getTarget());
        for (XacmlRule r : p.getRules()) result.add(r.getTarget());
    }

    private static void targets(XacmlPolicySet set, List<XacmlTarget> result) {
        result.add(set.getTarget());
        for (XacmlPolicySetChild child : set.getChildren()) {
            if (child.getKind() == XacmlChildKind.POLICY && child.getPolicy() != null) targets(child.getPolicy(), result);
            else if (child.getKind() == XacmlChildKind.POLICY_SET && child.getPolicySet() != null) targets(child.getPolicySet(), result);
        }
    }

    /** Shared targets the document uses. */
    public static Set<UUID> sharedTargetIds(XacmlDocument document) {
        Set<UUID> ids = new LinkedHashSet<>();
        for (XacmlTarget t : targets(document)) if (t.getSharedTargetId() != null) ids.add(t.getSharedTargetId());
        return ids;
    }

    /** Every expression in the document at any depth: variables, conditions, assignments and their arguments. */
    public static List<XacmlExpression> expressions(XacmlDocument document) {
        List<XacmlExpression> result = new ArrayList<>();
        if (document.getKind() == XacmlDocumentKind.POLICY) {
            if (document.getPolicy() != null) expressions(document.getPolicy(), result);
        } else if (document.getPolicySet() != null) {
            expressions(document.getPolicySet(), result);
        }
        return result;
    }

    private static void expressions(XacmlPolicySet set, List<XacmlExpression> result) {
        notes(set.getObligations(), result);
        notes(set.getAdvice(), result);
        for (XacmlPolicySetChild c : set.getChildren()) {
            if (c.getKind() == XacmlChildKind.POLICY && c.getPolicy() != null) expressions(c.getPolicy(), result);
            else if (c.getKind() == XacmlChildKind.POLICY_SET && c.getPolicySet() != null) expressions(c.getPolicySet(), result);
        }
    }

    private static void expressions(XacmlPolicy policy, List<XacmlExpression> result) {
        for (XacmlVariableDefinition v : policy.getVariables()) tree(v.getExpression(), result);
        for (XacmlRule r : policy.getRules()) result.addAll(expressions(r));
        notes(policy.getObligations(), result);
        notes(policy.getAdvice(), result);
    }

    /** Every expression in a rule: its condition and its obligation and advice assignments. */
    public static List<XacmlExpression> expressions(XacmlRule rule) {
        List<XacmlExpression> result = new ArrayList<>();
        if (rule.getCondition() != null) tree(rule.getCondition(), result);
        notes(rule.getObligations(), result);
        notes(rule.getAdvice(), result);
        return result;
    }

    private static void notes(List<XacmlEffectExpression> notes, List<XacmlExpression> result) {
        for (XacmlEffectExpression n : notes)
            for (XacmlAssignmentExpression a : n.getAssignments()) tree(a.getExpression(), result);
    }

    /** An expression and all its arguments, depth first. */
    public static List<XacmlExpression> tree(XacmlExpression e) {
        List<XacmlExpression> result = new ArrayList<>();
        tree(e, result);
        return result;
    }

    private static void tree(XacmlExpression e, List<XacmlExpression> result) {
        result.add(e);
        for (XacmlExpression a : e.getArguments()) tree(a, result);
    }

    /** Every condition group in the document's targets. */
    public static List<XacmlAnyOf> conditionGroups(XacmlDocument document) {
        List<XacmlAnyOf> result = new ArrayList<>();
        for (XacmlTarget t : targets(document)) result.addAll(t.getAnyOf());
        return result;
    }

    /** Every match in the document's targets. */
    public static List<XacmlMatch> matches(XacmlDocument document) {
        List<XacmlMatch> result = new ArrayList<>();
        for (XacmlAnyOf a : conditionGroups(document))
            for (XacmlAllOf all : a.getAllOf()) result.addAll(all.getMatches());
        return result;
    }

    /** The Shared Library components (condition groups, matches, attributes, values) the document uses. */
    public static Set<UUID> sharedComponentIds(XacmlDocument document) {
        Set<UUID> ids = new LinkedHashSet<>();
        for (ComponentReference r : componentReferences(document)) if (r.id() != null) ids.add(r.id());
        return ids;
    }

    /** Every place in the document that can refer to a Shared Library component, with the id it holds (or null). */
    public static List<ComponentReference> componentReferences(XacmlDocument document) {
        List<ComponentReference> result = new ArrayList<>();
        for (XacmlAnyOf g : conditionGroups(document))
            result.add(new ComponentReference(g.getSharedComponentId(), () -> g.setSharedComponentId(null)));
        for (XacmlMatch m : matches(document)) {
            result.add(new ComponentReference(m.getSharedComponentId(), () -> m.setSharedComponentId(null)));
            result.add(new ComponentReference(m.getValue().getSharedComponentId(), () -> m.getValue().setSharedComponentId(null)));
            result.add(new ComponentReference(m.getDesignator().getSharedComponentId(), () -> m.getDesignator().setSharedComponentId(null)));
        }
        for (XacmlExpression e : expressions(document))
            result.add(new ComponentReference(e.getSharedComponentId(), () -> e.setSharedComponentId(null)));
        return result;
    }

    /** A deep copy (documents are mutable and shared between the store, the editor and the evaluator). */
    @SuppressWarnings("unchecked")
    public static <T> T copy(T value) {
        return value == null ? null : XacmlJson.copy(value, (Class<T>) value.getClass());
    }
}
