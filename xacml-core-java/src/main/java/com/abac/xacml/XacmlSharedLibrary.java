package com.abac.xacml;

import com.abac.xacml.json.XacmlJson;
import com.abac.xacml.model.SharedComponentKind;
import com.abac.xacml.model.XacmlAllOf;
import com.abac.xacml.model.XacmlAnyOf;
import com.abac.xacml.model.XacmlAssignmentExpression;
import com.abac.xacml.model.XacmlAttributeValue;
import com.abac.xacml.model.XacmlDesignator;
import com.abac.xacml.model.XacmlDocument;
import com.abac.xacml.model.XacmlEffectExpression;
import com.abac.xacml.model.XacmlExpression;
import com.abac.xacml.model.XacmlMatch;
import com.abac.xacml.model.XacmlPolicy;
import com.abac.xacml.model.XacmlPolicySet;
import com.abac.xacml.model.XacmlPolicySetChild;
import com.abac.xacml.model.XacmlRule;
import com.abac.xacml.model.XacmlTarget;
import com.abac.xacml.model.XacmlVariableDefinition;
import com.fasterxml.jackson.core.type.TypeReference;

import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * The domain's Shared Library: rules, targets and the smaller components (condition groups, matches, attributes and
 * values) that documents refer to by id. {@link #expand(XacmlDocument, boolean)} copies the content of every
 * reference into a document, which is how the evaluator, the validator and the XML writer see it.
 * <p>
 * References only point down the hierarchy (rule → target → condition group → match → attribute or value), and the
 * library refuses anything else on save, so expansion cannot loop.
 */
public final class XacmlSharedLibrary {

    /** A shared rule or target as the library holds it. */
    public record Named<T>(UUID id, String name, T content) {
    }

    public static final XacmlSharedLibrary EMPTY = new XacmlSharedLibrary(List.of(), List.of(), List.of());

    private static final TypeReference<List<XacmlAnyOf>> ANY_OF_LIST = new TypeReference<>() { };
    private static final TypeReference<List<XacmlAllOf>> ALL_OF_LIST = new TypeReference<>() { };

    private final Map<UUID, Named<XacmlRule>> rules = new HashMap<>();
    private final Map<UUID, Named<XacmlTarget>> targets = new HashMap<>();
    private final Map<UUID, XacmlComponent> components = new HashMap<>();

    public XacmlSharedLibrary(Collection<Named<XacmlRule>> rules, Collection<Named<XacmlTarget>> targets,
                              Collection<XacmlComponent> components) {
        for (Named<XacmlRule> r : rules) this.rules.put(r.id(), r);
        for (Named<XacmlTarget> t : targets) this.targets.put(t.id(), t);
        for (XacmlComponent c : components) this.components.put(c.id(), c);
    }

    public XacmlRule rule(UUID id) {
        Named<XacmlRule> r = rules.get(id);
        return r == null ? null : r.content();
    }

    public XacmlTarget target(UUID id) {
        Named<XacmlTarget> t = targets.get(id);
        return t == null ? null : t.content();
    }

    public XacmlComponent component(UUID id) {
        return components.get(id);
    }

    public XacmlComponent component(UUID id, SharedComponentKind kind) {
        XacmlComponent c = components.get(id);
        return c != null && c.kind() == kind ? c : null;
    }

    /** The Shared Library name of any entry, or null when there is none with this id. */
    public String name(UUID id) {
        if (rules.containsKey(id)) return rules.get(id).name();
        if (targets.containsKey(id)) return targets.get(id).name();
        XacmlComponent c = components.get(id);
        return c == null ? null : c.name();
    }

    /** An attribute or value as the expression it stands for. */
    public XacmlExpression expression(UUID id) {
        XacmlComponent c = components.get(id);
        if (c == null) return null;
        if (c.kind() == SharedComponentKind.ATTRIBUTE && c.attribute() != null) return XacmlExpression.designator(c.attribute());
        if (c.kind() == SharedComponentKind.VALUE && c.value() != null) return XacmlExpression.value(c.value());
        return null;
    }

    // ── Expansion ─────────────────────────────────────────────────────────────────────────────────

    /**
     * A copy of the document with the content of every reference it can resolve. With {@code keepIds} the references
     * stay (for writing and describing); without, resolved references are removed, so whatever still carries an id
     * afterwards refers to something that no longer exists.
     */
    public XacmlDocument expand(XacmlDocument document, boolean keepIds) {
        XacmlDocument copy = XacmlDocuments.copy(document);
        if (copy.getPolicy() != null) policy(copy.getPolicy(), keepIds);
        if (copy.getPolicySet() != null) policySet(copy.getPolicySet(), keepIds);
        return copy;
    }

    public XacmlRule expand(XacmlRule rule, boolean keepIds) {
        XacmlRule copy = XacmlDocuments.copy(rule);
        rule(copy, keepIds);
        return copy;
    }

    public XacmlTarget expand(XacmlTarget target, boolean keepIds) {
        XacmlTarget copy = XacmlDocuments.copy(target);
        target(copy, keepIds);
        return copy;
    }

    public XacmlExpression expand(XacmlExpression e, boolean keepIds) {
        XacmlExpression copy = XacmlDocuments.copy(e);
        expression(copy, keepIds);
        return copy;
    }

    public XacmlMatch expand(XacmlMatch m, boolean keepIds) {
        XacmlMatch copy = XacmlDocuments.copy(m);
        match(copy, keepIds);
        return copy;
    }

    public XacmlAnyOf expand(XacmlAnyOf a, boolean keepIds) {
        XacmlAnyOf copy = XacmlDocuments.copy(a);
        anyOf(copy, keepIds);
        return copy;
    }

    private void policySet(XacmlPolicySet set, boolean keep) {
        target(set.getTarget(), keep);
        for (XacmlPolicySetChild child : set.getChildren()) {
            if (child.getPolicy() != null) policy(child.getPolicy(), keep);
            if (child.getPolicySet() != null) policySet(child.getPolicySet(), keep);
        }
        notes(set.getObligations(), keep);
        notes(set.getAdvice(), keep);
    }

    private void policy(XacmlPolicy policy, boolean keep) {
        target(policy.getTarget(), keep);
        for (XacmlVariableDefinition v : policy.getVariables()) expression(v.getExpression(), keep);
        for (XacmlRule r : policy.getRules()) rule(r, keep);
        notes(policy.getObligations(), keep);
        notes(policy.getAdvice(), keep);
    }

    private void rule(XacmlRule rule, boolean keep) {
        XacmlRule shared = rule.getSharedRuleId() == null ? null : rule(rule.getSharedRuleId());
        if (shared != null) {
            XacmlRule copy = XacmlDocuments.copy(shared);
            rule.setEffect(copy.getEffect());
            rule.setDescription(copy.getDescription());
            rule.setTarget(copy.getTarget());
            rule.setCondition(copy.getCondition());
            rule.setObligations(copy.getObligations());
            rule.setAdvice(copy.getAdvice());
            if (!keep) rule.setSharedRuleId(null);
        }
        target(rule.getTarget(), keep);
        if (rule.getCondition() != null) expression(rule.getCondition(), keep);
        notes(rule.getObligations(), keep);
        notes(rule.getAdvice(), keep);
    }

    private void notes(List<XacmlEffectExpression> notes, boolean keep) {
        for (XacmlEffectExpression n : notes)
            for (XacmlAssignmentExpression a : n.getAssignments()) expression(a.getExpression(), keep);
    }

    private void target(XacmlTarget target, boolean keep) {
        XacmlTarget shared = target.getSharedTargetId() == null ? null : target(target.getSharedTargetId());
        if (shared != null) {
            target.setAnyOf(XacmlJson.copy(shared.getAnyOf(), ANY_OF_LIST));
            if (!keep) target.setSharedTargetId(null);
        }
        for (XacmlAnyOf anyOf : target.getAnyOf()) anyOf(anyOf, keep);
    }

    private void anyOf(XacmlAnyOf anyOf, boolean keep) {
        XacmlComponent shared = anyOf.getSharedComponentId() == null ? null
                : component(anyOf.getSharedComponentId(), SharedComponentKind.CONDITION_GROUP);
        if (shared != null && shared.conditionGroup() != null) {
            anyOf.setAllOf(XacmlJson.copy(shared.conditionGroup().getAllOf(), ALL_OF_LIST));
            if (!keep) anyOf.setSharedComponentId(null);
        }
        for (XacmlAllOf all : anyOf.getAllOf())
            for (XacmlMatch m : all.getMatches()) match(m, keep);
    }

    private void match(XacmlMatch match, boolean keep) {
        XacmlComponent shared = match.getSharedComponentId() == null ? null
                : component(match.getSharedComponentId(), SharedComponentKind.MATCH);
        if (shared != null && shared.match() != null) {
            XacmlMatch copy = XacmlDocuments.copy(shared.match());
            match.setMatchId(copy.getMatchId());
            match.setValue(copy.getValue());
            match.setDesignator(copy.getDesignator());
            if (!keep) match.setSharedComponentId(null);
        }
        value(match.getValue(), keep);
        designator(match.getDesignator(), keep);
    }

    private void value(XacmlAttributeValue value, boolean keep) {
        XacmlComponent shared = value.getSharedComponentId() == null ? null
                : component(value.getSharedComponentId(), SharedComponentKind.VALUE);
        if (shared != null && shared.value() != null) {
            value.setDataType(shared.value().getDataType());
            value.setValue(shared.value().getValue());
            value.setValues(shared.value().getValues());
            if (!keep) value.setSharedComponentId(null);
        }
    }

    private void designator(XacmlDesignator d, boolean keep) {
        XacmlComponent shared = d.getSharedComponentId() == null ? null
                : component(d.getSharedComponentId(), SharedComponentKind.ATTRIBUTE);
        if (shared != null && shared.attribute() != null) {
            XacmlDesignator s = shared.attribute();
            d.setCategory(s.getCategory());
            d.setAttributeId(s.getAttributeId());
            d.setDataType(s.getDataType());
            d.setIssuer(s.getIssuer());
            d.setMustBePresent(s.isMustBePresent());
            if (!keep) d.setSharedComponentId(null);
        }
    }

    private void expression(XacmlExpression e, boolean keep) {
        XacmlExpression shared = e.getSharedComponentId() == null ? null : expression(e.getSharedComponentId());
        if (shared != null) {
            XacmlExpression copy = XacmlDocuments.copy(shared);
            e.setKind(copy.getKind());
            e.setFunctionId(copy.getFunctionId());
            e.setArguments(copy.getArguments());
            e.setValue(copy.getValue());
            e.setDesignator(copy.getDesignator());
            e.setVariableId(copy.getVariableId());
            e.setDescription(copy.getDescription());
            if (!keep) e.setSharedComponentId(null);
        }
        if (e.getValue() != null) value(e.getValue(), keep);
        if (e.getDesignator() != null) designator(e.getDesignator(), keep);
        for (XacmlExpression a : e.getArguments()) expression(a, keep);
    }

    // ── What each kind of component may use ───────────────────────────────────────────────────────

    /** The kinds a component of {@code kind} may refer to: only those below it. */
    public static Set<SharedComponentKind> allowed(SharedComponentKind kind) {
        return switch (kind) {
            case CONDITION_GROUP -> EnumSet.of(SharedComponentKind.MATCH, SharedComponentKind.ATTRIBUTE, SharedComponentKind.VALUE);
            case MATCH -> EnumSet.of(SharedComponentKind.ATTRIBUTE, SharedComponentKind.VALUE);
            default -> EnumSet.noneOf(SharedComponentKind.class);
        };
    }

    /** Every component id a component's content refers to. */
    public static List<UUID> references(XacmlComponent c) {
        List<UUID> ids = new ArrayList<>();
        if (c.conditionGroup() != null) {
            ids.add(c.conditionGroup().getSharedComponentId());
            for (XacmlAllOf all : c.conditionGroup().getAllOf())
                for (XacmlMatch m : all.getMatches()) matchIds(m, ids);
        }
        if (c.match() != null) matchIds(c.match(), ids);
        if (c.attribute() != null) ids.add(c.attribute().getSharedComponentId());
        if (c.value() != null) ids.add(c.value().getSharedComponentId());
        ids.removeIf(java.util.Objects::isNull);
        return ids;
    }

    private static void matchIds(XacmlMatch m, List<UUID> ids) {
        ids.add(m.getSharedComponentId());
        ids.add(m.getValue().getSharedComponentId());
        ids.add(m.getDesignator().getSharedComponentId());
    }
}
