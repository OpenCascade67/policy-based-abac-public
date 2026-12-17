package com.abac.xacml;

import com.abac.xacml.json.XacmlJson;
import com.abac.xacml.model.XacmlAllOf;
import com.abac.xacml.model.XacmlAnyOf;
import com.abac.xacml.model.XacmlAssignmentExpression;
import com.abac.xacml.model.XacmlAttributeValue;
import com.abac.xacml.model.XacmlDesignator;
import com.abac.xacml.model.XacmlDocument;
import com.abac.xacml.model.XacmlEffectExpression;
import com.abac.xacml.model.XacmlExpression;
import com.abac.xacml.model.XacmlExpressionKind;
import com.abac.xacml.model.XacmlMatch;
import com.abac.xacml.model.XacmlPolicy;
import com.abac.xacml.model.XacmlPolicySet;
import com.abac.xacml.model.XacmlPolicySetChild;
import com.abac.xacml.model.XacmlRule;
import com.abac.xacml.model.XacmlTarget;
import com.abac.xacml.model.XacmlVariableDefinition;

import java.util.ArrayList;
import java.util.List;

/**
 * Lists of values (a PAP extension: {@link XacmlAttributeValue#getValues()}). XACML has no literal bag, so a list is
 * written out as plain XACML before anything evaluates, validates or writes a document:
 * <ul>
 * <li>in a target, a match whose value is a list means "any of these": its AllOf is repeated once per value (with
 * several lists, once per combination), which the AnyOf around it already reads as "or";</li>
 * <li>in an expression, a list is the bag function of its type, e.g. string-bag("a", "b").</li>
 * </ul>
 */
public final class XacmlValueLists {

    /** More combinations than this are left as they are (and reported by the validator). */
    private static final int MAX_ALTERNATIVES = 1000;

    private XacmlValueLists() {
    }

    public static boolean isList(XacmlAttributeValue v) {
        return v != null && v.getValues() != null && !v.getValues().isEmpty();
    }

    /** The values a value stands for: the list's, or its single value. */
    public static List<String> items(XacmlAttributeValue v) {
        return isList(v) ? v.getValues() : List.of(v.getValue());
    }

    public static XacmlDocument expand(XacmlDocument d) {
        return has(d) ? walk(XacmlDocuments.copy(d)) : d;
    }

    public static XacmlRule expand(XacmlRule r) {
        return has(r) ? walk(XacmlDocuments.copy(r)) : r;
    }

    public static XacmlTarget expand(XacmlTarget t) {
        return has(t) ? walk(XacmlDocuments.copy(t)) : t;
    }

    public static XacmlAnyOf expand(XacmlAnyOf a) {
        return has(a) ? walk(XacmlDocuments.copy(a)) : a;
    }

    public static XacmlExpression expand(XacmlExpression e) {
        return has(e) ? walk(XacmlDocuments.copy(e)) : e;
    }

    /** A single match as a condition group: one alternative per value of its list. */
    public static XacmlAnyOf alternatives(XacmlMatch m) {
        XacmlAnyOf a = new XacmlAnyOf();
        a.setAllOf(List.of(new XacmlAllOf(List.of(m))));
        return expand(a);
    }

    /** A value as an expression: the value itself, or the bag function of its type over the list. */
    public static XacmlExpression asExpression(XacmlAttributeValue v) {
        return walk(XacmlExpression.value(XacmlDocuments.copy(v)));
    }

    /**
     * What an alternative is once its references are restored: shared matches, values and attributes reduced to their
     * ids. Reading XML uses it to merge the copies a shared list was written as.
     */
    public static String referenceKey(XacmlAllOf all) {
        List<XacmlMatch> reduced = new ArrayList<>();
        for (XacmlMatch m : all.getMatches()) {
            XacmlMatch r = new XacmlMatch();
            if (m.getSharedComponentId() != null) {
                r.setSharedComponentId(m.getSharedComponentId());
            } else {
                r.setMatchId(m.getMatchId());
                if (m.getValue().getSharedComponentId() != null) {
                    XacmlAttributeValue v = new XacmlAttributeValue();
                    v.setSharedComponentId(m.getValue().getSharedComponentId());
                    r.setValue(v);
                } else {
                    r.setValue(m.getValue());
                }
                if (m.getDesignator().getSharedComponentId() != null) {
                    XacmlDesignator d = new XacmlDesignator();
                    d.setSharedComponentId(m.getDesignator().getSharedComponentId());
                    r.setDesignator(d);
                } else {
                    r.setDesignator(m.getDesignator());
                }
            }
            reduced.add(r);
        }
        return XacmlJson.write(reduced);
    }

    // ── Finding lists ─────────────────────────────────────────────────────────────────────────────

    private static boolean has(XacmlDocument d) {
        return d.getPolicy() != null ? has(d.getPolicy()) : d.getPolicySet() != null && has(d.getPolicySet());
    }

    private static boolean has(XacmlPolicySet s) {
        if (has(s.getTarget()) || has(s.getObligations()) || has(s.getAdvice())) return true;
        for (XacmlPolicySetChild c : s.getChildren())
            if ((c.getPolicy() != null && has(c.getPolicy())) || (c.getPolicySet() != null && has(c.getPolicySet()))) return true;
        return false;
    }

    private static boolean has(XacmlPolicy p) {
        if (has(p.getTarget()) || has(p.getObligations()) || has(p.getAdvice())) return true;
        for (XacmlVariableDefinition v : p.getVariables()) if (has(v.getExpression())) return true;
        for (XacmlRule r : p.getRules()) if (has(r)) return true;
        return false;
    }

    private static boolean has(XacmlRule r) {
        return has(r.getTarget()) || (r.getCondition() != null && has(r.getCondition())) || has(r.getObligations()) || has(r.getAdvice());
    }

    private static boolean has(XacmlTarget t) {
        for (XacmlAnyOf a : t.getAnyOf()) if (has(a)) return true;
        return false;
    }

    private static boolean has(XacmlAnyOf a) {
        for (XacmlAllOf all : a.getAllOf())
            for (XacmlMatch m : all.getMatches()) if (isList(m.getValue())) return true;
        return false;
    }

    private static boolean has(XacmlExpression e) {
        if (e.getKind() == XacmlExpressionKind.VALUE && isList(e.getValue())) return true;
        for (XacmlExpression a : e.getArguments()) if (has(a)) return true;
        return false;
    }

    private static boolean has(List<XacmlEffectExpression> notes) {
        for (XacmlEffectExpression n : notes)
            for (XacmlAssignmentExpression a : n.getAssignments()) if (has(a.getExpression())) return true;
        return false;
    }

    // ── Writing them out (on copies) ──────────────────────────────────────────────────────────────

    private static XacmlDocument walk(XacmlDocument d) {
        if (d.getPolicy() != null) walk(d.getPolicy());
        if (d.getPolicySet() != null) walk(d.getPolicySet());
        return d;
    }

    private static void walk(XacmlPolicySet s) {
        walk(s.getTarget());
        for (XacmlPolicySetChild c : s.getChildren()) {
            if (c.getPolicy() != null) walk(c.getPolicy());
            if (c.getPolicySet() != null) walk(c.getPolicySet());
        }
        walk(s.getObligations());
        walk(s.getAdvice());
    }

    private static void walk(XacmlPolicy p) {
        walk(p.getTarget());
        for (XacmlVariableDefinition v : p.getVariables()) v.setExpression(walk(v.getExpression()));
        for (XacmlRule r : p.getRules()) walk(r);
        walk(p.getObligations());
        walk(p.getAdvice());
    }

    private static XacmlRule walk(XacmlRule r) {
        walk(r.getTarget());
        if (r.getCondition() != null) r.setCondition(walk(r.getCondition()));
        walk(r.getObligations());
        walk(r.getAdvice());
        return r;
    }

    private static XacmlTarget walk(XacmlTarget t) {
        for (XacmlAnyOf a : t.getAnyOf()) walk(a);
        return t;
    }

    private static XacmlAnyOf walk(XacmlAnyOf a) {
        List<XacmlAllOf> split = new ArrayList<>();
        for (XacmlAllOf all : a.getAllOf()) split.addAll(split(all));
        a.setAllOf(split);
        return a;
    }

    /** An alternative with list values, as one alternative per combination of their values. */
    private static List<XacmlAllOf> split(XacmlAllOf all) {
        if (all.getMatches().stream().noneMatch(m -> isList(m.getValue()))) return List.of(all);
        long combinations = 1;
        for (XacmlMatch m : all.getMatches()) {
            combinations *= items(m.getValue()).size();
            if (combinations > MAX_ALTERNATIVES) return List.of(all);
        }
        List<List<XacmlMatch>> result = new ArrayList<>();
        result.add(new ArrayList<>());
        for (XacmlMatch m : all.getMatches()) {
            List<XacmlMatch> choices = new ArrayList<>();
            if (isList(m.getValue())) for (String v : m.getValue().getValues()) choices.add(single(m, v));
            else choices.add(m);
            List<List<XacmlMatch>> next = new ArrayList<>();
            for (List<XacmlMatch> prefix : result)
                for (XacmlMatch c : choices) {
                    List<XacmlMatch> combo = new ArrayList<>(prefix);
                    combo.add(c);
                    next.add(combo);
                }
            result = next;
        }
        List<XacmlAllOf> alternatives = new ArrayList<>();
        for (List<XacmlMatch> matches : result) alternatives.add(new XacmlAllOf(matches));
        return alternatives;
    }

    private static XacmlMatch single(XacmlMatch m, String value) {
        XacmlMatch s = new XacmlMatch();
        s.setSharedComponentId(m.getSharedComponentId());
        s.setMatchId(m.getMatchId());
        s.setDesignator(XacmlDocuments.copy(m.getDesignator()));
        XacmlAttributeValue v = new XacmlAttributeValue(m.getValue().getDataType(), value);
        v.setSharedComponentId(m.getValue().getSharedComponentId());
        s.setValue(v);
        return s;
    }

    private static XacmlExpression walk(XacmlExpression e) {
        if (e.getKind() == XacmlExpressionKind.VALUE && isList(e.getValue())) {
            XacmlAttributeValue v = e.getValue();
            List<XacmlExpression> args = new ArrayList<>();
            for (String item : v.getValues()) args.add(XacmlExpression.value(new XacmlAttributeValue(v.getDataType(), item)));
            XacmlExpression bag = XacmlExpression.apply(bagFunction(v.getDataType()), args);
            bag.setSharedComponentId(e.getSharedComponentId() != null ? e.getSharedComponentId() : v.getSharedComponentId());
            return bag;
        }
        List<XacmlExpression> args = e.getArguments();
        for (int i = 0; i < args.size(); i++) args.set(i, walk(args.get(i)));
        return e;
    }

    private static void walk(List<XacmlEffectExpression> notes) {
        for (XacmlEffectExpression n : notes)
            for (XacmlAssignmentExpression a : n.getAssignments()) a.setExpression(walk(a.getExpression()));
    }

    /** The "…-bag" function for a data type. */
    public static String bagFunction(String dataType) {
        for (XacmlFunction f : XacmlFunctions.all())
            if (f.returnsBag() && dataType.equals(f.returnType()) && f.name().endsWith("-bag")) return f.id();
        return "urn:oasis:names:tc:xacml:1.0:function:" + XacmlIds.DataTypes.shortName(dataType) + "-bag";
    }
}
