package com.abac.xacml;

import com.abac.xacml.XacmlIds.Algorithms;
import com.abac.xacml.XacmlIds.Categories;
import com.abac.xacml.XacmlIds.DataTypes;
import com.abac.xacml.XacmlIds.Status;
import com.abac.xacml.model.XacmlAllOf;
import com.abac.xacml.model.XacmlAnyOf;
import com.abac.xacml.model.XacmlAssignmentExpression;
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

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.regex.Pattern;

/**
 * The XACML 3.0 decision engine (core specification §7 and Appendix C): targets, conditions, variables, every standard
 * combining algorithm with extended Indeterminate values, obligations and advice, and policy references.
 */
public final class XacmlEvaluator {

    private static final int MAX_REFERENCE_DEPTH = 32;

    private final XacmlResolver resolver;
    private final Clock clock;

    public XacmlEvaluator(XacmlResolver resolver) {
        this(resolver, Clock.systemUTC());
    }

    public XacmlEvaluator(XacmlResolver resolver, Clock clock) {
        this.resolver = resolver;
        this.clock = clock == null ? Clock.systemUTC() : clock;
    }

    /** Evaluates one document, or several combined with deny-overrides (an implicit root policy set). */
    public XacmlDecisionResult evaluate(List<XacmlDocument> documents, XacmlRequest request) {
        List<XacmlDocument> expanded = new ArrayList<>();
        for (XacmlDocument d : documents) expanded.add(prepare(d));
        Run run = new Run(request, OffsetDateTime.now(clock));
        Outcome outcome;
        if (expanded.size() == 1) {
            outcome = run.document(expanded.get(0));
        } else {
            List<Supplier<Outcome>> members = new ArrayList<>();
            for (XacmlDocument d : expanded) members.add(() -> run.document(d));
            outcome = run.combine(Algorithms.Kind.DENY_OVERRIDES, members);
        }
        return outcome.toResult();
    }

    public XacmlDecisionResult evaluate(XacmlDocument document, XacmlRequest request) {
        return evaluate(List.of(document), request);
    }

    private XacmlDocument prepare(XacmlDocument d) {
        XacmlSharedLibrary library = resolver.library();
        return XacmlValueLists.expand(library == null ? d : library.expand(d, false));
    }

    private enum Ext { NONE, D, P, DP }

    private record Outcome(XacmlDecision decision, Ext ext, String statusCode, String statusMessage,
                           List<XacmlResultNote> obligations, List<XacmlResultNote> advice,
                           List<XacmlPolicyIdentifier> deciding) {

        static final Outcome NOT_APPLICABLE = of(XacmlDecision.NOT_APPLICABLE);

        static Outcome of(XacmlDecision decision) {
            return new Outcome(decision, Ext.NONE, null, null, List.of(), List.of(), List.of());
        }

        static Outcome of(XacmlEffect effect) {
            return of(effect == XacmlEffect.PERMIT ? XacmlDecision.PERMIT : XacmlDecision.DENY);
        }

        static Outcome error(Ext ext, XacmlIndeterminateException ex) {
            return new Outcome(XacmlDecision.INDETERMINATE, ext, ex.statusCode(), ex.getMessage(), List.of(), List.of(), List.of());
        }

        boolean isDecided() {
            return decision == XacmlDecision.PERMIT || decision == XacmlDecision.DENY;
        }

        Outcome withExt(Ext value) {
            return new Outcome(decision, value, statusCode, statusMessage, obligations, advice, deciding);
        }

        Outcome withNotes(List<XacmlResultNote> o, List<XacmlResultNote> a, List<XacmlPolicyIdentifier> d) {
            return new Outcome(decision, ext, statusCode, statusMessage, o, a, d);
        }

        XacmlDecisionResult toResult() {
            return new XacmlDecisionResult(decision, statusCode == null ? Status.OK : statusCode, statusMessage,
                    obligations, advice, deciding);
        }
    }

    private enum TargetResult { MATCH, NO_MATCH, INDETERMINATE }

    private static <T> List<T> concat(List<T> a, List<T> b) {
        List<T> r = new ArrayList<>(a);
        r.addAll(b);
        return r;
    }

    /** The state of one evaluation: the request, variable values, the reference stack and the first error. */
    private final class Run {
        private final XacmlRequest request;
        private final OffsetDateTime now;
        private final Deque<String> references = new ArrayDeque<>();
        private Map<String, XacmlVariableDefinition> variables = new HashMap<>();
        private final Map<String, Object> variableValues = new HashMap<>();
        private final Set<String> evaluatingVariables = new HashSet<>();
        private XacmlIndeterminateException targetError;

        Run(XacmlRequest request, OffsetDateTime now) {
            this.request = request;
            this.now = now;
        }

        Outcome document(XacmlDocument document) {
            if (document.getKind() == XacmlDocumentKind.POLICY)
                return document.getPolicy() != null ? policy(document.getPolicy())
                        : Outcome.error(Ext.DP, XacmlIndeterminateException.processing("The document has no policy."));
            return document.getPolicySet() != null ? policySet(document.getPolicySet())
                    : Outcome.error(Ext.DP, XacmlIndeterminateException.processing("The document has no policy set."));
        }

        // ── Policy sets and policies (§7.13, §7.14) ───────────────────────────────────────────────

        private Outcome policySet(XacmlPolicySet set) {
            Algorithms.Kind algorithm = Algorithms.resolve(set.getPolicyCombiningAlgId(), true);
            if (algorithm == null)
                return Outcome.error(Ext.DP, XacmlIndeterminateException.syntax("Unknown policy-combining algorithm '"
                        + set.getPolicyCombiningAlgId() + "' in policy set '" + set.getPolicySetId() + "'."));

            TargetResult target = target(set.getTarget());
            if (target == TargetResult.NO_MATCH) return Outcome.NOT_APPLICABLE;
            XacmlIndeterminateException error = targetError;

            Outcome combined;
            if (algorithm == Algorithms.Kind.ONLY_ONE_APPLICABLE) {
                combined = onlyOneApplicable(set.getChildren());
            } else {
                List<Supplier<Outcome>> members = new ArrayList<>();
                for (XacmlPolicySetChild c : set.getChildren()) members.add(() -> child(c));
                combined = combine(algorithm, members);
            }
            return finish(combined, target, error, set.getObligations(), set.getAdvice(),
                    new XacmlPolicyIdentifier(true, set.getPolicySetId(), set.getVersion()));
        }

        private Outcome policy(XacmlPolicy policy) {
            Algorithms.Kind algorithm = Algorithms.resolve(policy.getRuleCombiningAlgId(), false);
            if (algorithm == null || algorithm == Algorithms.Kind.ONLY_ONE_APPLICABLE)
                return Outcome.error(Ext.DP, XacmlIndeterminateException.syntax("Unknown rule-combining algorithm '"
                        + policy.getRuleCombiningAlgId() + "' in policy '" + policy.getPolicyId() + "'."));

            // Variables are scoped to their policy; a nested evaluation (a referenced policy) gets its own.
            Map<String, XacmlVariableDefinition> outerVariables = variables;
            Map<String, Object> outerValues = new HashMap<>(variableValues);
            variables = new HashMap<>();
            for (XacmlVariableDefinition v : policy.getVariables()) variables.putIfAbsent(v.getVariableId(), v);
            variableValues.clear();
            try {
                TargetResult target = target(policy.getTarget());
                if (target == TargetResult.NO_MATCH) return Outcome.NOT_APPLICABLE;
                XacmlIndeterminateException error = targetError;
                List<Supplier<Outcome>> members = new ArrayList<>();
                for (XacmlRule r : policy.getRules()) members.add(() -> rule(r));
                Outcome combined = combine(algorithm, members);
                return finish(combined, target, error, policy.getObligations(), policy.getAdvice(),
                        new XacmlPolicyIdentifier(false, policy.getPolicyId(), policy.getVersion()));
            } finally {
                variables = outerVariables;
                variableValues.clear();
                variableValues.putAll(outerValues);
            }
        }

        /** Applies an Indeterminate target (Table 7) and adds this element's obligations, advice and identity. */
        private Outcome finish(Outcome combined, TargetResult target, XacmlIndeterminateException error,
                               List<XacmlEffectExpression> obligations, List<XacmlEffectExpression> advice,
                               XacmlPolicyIdentifier id) {
            if (target == TargetResult.INDETERMINATE) {
                return switch (combined.decision()) {
                    case NOT_APPLICABLE -> Outcome.NOT_APPLICABLE;
                    case PERMIT -> Outcome.error(Ext.P, error);
                    case DENY -> Outcome.error(Ext.D, error);
                    default -> combined;
                };
            }
            if (!combined.isDecided())
                return combined.decision() == XacmlDecision.INDETERMINATE
                        ? combined.withNotes(combined.obligations(), combined.advice(), concat(combined.deciding(), List.of(id)))
                        : combined;

            try {
                XacmlEffect effect = combined.decision() == XacmlDecision.PERMIT ? XacmlEffect.PERMIT : XacmlEffect.DENY;
                return combined.withNotes(concat(combined.obligations(), notes(obligations, effect)),
                        concat(combined.advice(), notes(advice, effect)), concat(combined.deciding(), List.of(id)));
            } catch (XacmlIndeterminateException ex) {
                return Outcome.error(combined.decision() == XacmlDecision.PERMIT ? Ext.P : Ext.D, ex);
            }
        }

        private Outcome child(XacmlPolicySetChild child) {
            switch (child.getKind()) {
                case POLICY -> {
                    if (child.getPolicy() != null) return policy(child.getPolicy());
                }
                case POLICY_SET -> {
                    if (child.getPolicySet() != null) return policySet(child.getPolicySet());
                }
                case POLICY_ID_REFERENCE, POLICY_SET_ID_REFERENCE -> {
                    if (child.getReference() != null)
                        return reference(child.getReference(), child.getKind() == XacmlChildKind.POLICY_SET_ID_REFERENCE);
                }
            }
            return Outcome.error(Ext.DP, XacmlIndeterminateException.syntax("A policy set member is incomplete."));
        }

        private Outcome reference(XacmlIdReference reference, boolean isPolicySet) {
            XacmlDocument target;
            try {
                target = resolve(reference, isPolicySet);
            } catch (XacmlIndeterminateException ex) {
                return Outcome.error(Ext.DP, ex);
            }

            String key = (isPolicySet ? "set:" : "policy:") + reference.getId();
            if (references.contains(key) || references.size() >= MAX_REFERENCE_DEPTH)
                return Outcome.error(Ext.DP, XacmlIndeterminateException.processing("Circular or too deep reference to '" + reference.getId() + "'."));
            references.push(key);
            try {
                return document(target);
            } finally {
                references.pop();
            }
        }

        private XacmlDocument resolve(XacmlIdReference reference, boolean isPolicySet) {
            XacmlDocument found = null;
            for (XacmlDocument d : resolver.find(reference.getId(), isPolicySet)) {
                if (!versionMatches(d.version(), reference)) continue;
                if (found == null || VERSION_ORDER.compare(d.version(), found.version()) > 0) found = d;
            }
            if (found == null)
                throw XacmlIndeterminateException.processing("No " + (isPolicySet ? "policy set" : "policy") + " '"
                        + reference.getId() + "' matches the reference.");
            return prepare(found);
        }

        /** only-one-applicable (§C.9): exactly one member's target may match, which then decides. */
        private Outcome onlyOneApplicable(List<XacmlPolicySetChild> children) {
            Supplier<Outcome> selected = null;
            for (XacmlPolicySetChild child : children) {
                TargetResult applies;
                Supplier<Outcome> evaluate;
                XacmlChildKind kind = child.getKind();
                if (kind == XacmlChildKind.POLICY && child.getPolicy() != null) {
                    XacmlPolicy p = child.getPolicy();
                    applies = target(p.getTarget());
                    evaluate = () -> policy(p);
                } else if (kind == XacmlChildKind.POLICY_SET && child.getPolicySet() != null) {
                    XacmlPolicySet s = child.getPolicySet();
                    applies = target(s.getTarget());
                    evaluate = () -> policySet(s);
                } else if (child.holdsReference() && child.getReference() != null) {
                    XacmlIdReference r = child.getReference();
                    boolean isSet = kind == XacmlChildKind.POLICY_SET_ID_REFERENCE;
                    XacmlDocument doc;
                    try {
                        doc = resolve(r, isSet);
                    } catch (XacmlIndeterminateException ex) {
                        return Outcome.error(Ext.DP, ex);
                    }
                    applies = target(doc.getKind() == XacmlDocumentKind.POLICY ? doc.getPolicy().getTarget() : doc.getPolicySet().getTarget());
                    evaluate = () -> reference(r, isSet);
                } else {
                    return Outcome.error(Ext.DP, XacmlIndeterminateException.syntax("A policy set member is incomplete."));
                }
                if (applies == TargetResult.INDETERMINATE) return Outcome.error(Ext.DP, targetError);
                if (applies == TargetResult.NO_MATCH) continue;
                if (selected != null)
                    return Outcome.error(Ext.DP, XacmlIndeterminateException.processing("only-one-applicable: more than one policy applies."));
                selected = evaluate;
            }
            return selected != null ? selected.get() : Outcome.NOT_APPLICABLE;
        }

        // ── Combining algorithms (Appendix C) ─────────────────────────────────────────────────────

        Outcome combine(Algorithms.Kind algorithm, List<Supplier<Outcome>> members) {
            List<Outcome> evaluated = new ArrayList<>();
            Function<Supplier<Outcome>, Outcome> eval = member -> {
                Outcome o = member.get();
                evaluated.add(o);
                return o;
            };

            Outcome decision;
            switch (algorithm) {
                case DENY_OVERRIDES -> decision = overrides(members, eval, XacmlDecision.DENY);
                case PERMIT_OVERRIDES -> decision = overrides(members, eval, XacmlDecision.PERMIT);
                case FIRST_APPLICABLE -> {
                    decision = Outcome.NOT_APPLICABLE;
                    for (Supplier<Outcome> member : members) {
                        Outcome o = eval.apply(member);
                        if (o.decision() != XacmlDecision.NOT_APPLICABLE) {
                            decision = o;
                            break;
                        }
                    }
                }
                case DENY_UNLESS_PERMIT -> decision = unless(members, eval, XacmlDecision.PERMIT);
                case PERMIT_UNLESS_DENY -> decision = unless(members, eval, XacmlDecision.DENY);
                default -> {
                    return Outcome.error(Ext.DP, XacmlIndeterminateException.processing("only-one-applicable applies to policies only."));
                }
            }

            // Obligations and advice come from the members whose result was the combined decision.
            if (!decision.isDecided() && decision.decision() != XacmlDecision.INDETERMINATE) return decision;
            List<XacmlResultNote> obligations = new ArrayList<>();
            List<XacmlResultNote> advice = new ArrayList<>();
            Set<XacmlPolicyIdentifier> deciding = new LinkedHashSet<>();
            for (Outcome o : evaluated) {
                if (o.decision() != decision.decision()) continue;
                if (decision.isDecided()) {
                    obligations.addAll(o.obligations());
                    advice.addAll(o.advice());
                }
                deciding.addAll(o.deciding());
            }
            return decision.withNotes(obligations, advice, new ArrayList<>(deciding));
        }

        /** deny-overrides (§C.2) with {@code wins} = Deny, permit-overrides (§C.4) with Permit. */
        private static Outcome overrides(List<Supplier<Outcome>> members, Function<Supplier<Outcome>, Outcome> eval, XacmlDecision wins) {
            XacmlDecision loses = wins == XacmlDecision.DENY ? XacmlDecision.PERMIT : XacmlDecision.DENY;
            Ext winsExt = wins == XacmlDecision.DENY ? Ext.D : Ext.P;
            Ext losesExt = wins == XacmlDecision.DENY ? Ext.P : Ext.D;
            boolean errorWins = false, errorLoses = false, errorBoth = false, anyLoses = false;
            Outcome firstError = null;
            for (Supplier<Outcome> member : members) {
                Outcome o = eval.apply(member);
                if (o.decision() == wins) return Outcome.of(wins);
                if (o.decision() == loses) {
                    anyLoses = true;
                    continue;
                }
                if (o.decision() != XacmlDecision.INDETERMINATE) continue;
                if (firstError == null) firstError = o;
                if (o.ext() == winsExt) errorWins = true;
                else if (o.ext() == losesExt) errorLoses = true;
                else errorBoth = true;
            }
            if (errorBoth || (errorWins && (errorLoses || anyLoses))) return firstError.withExt(Ext.DP);
            if (errorWins) return firstError.withExt(winsExt);
            if (anyLoses) return Outcome.of(loses);
            if (errorLoses) return firstError.withExt(losesExt);
            return Outcome.NOT_APPLICABLE;
        }

        /** deny-unless-permit (§C.10) and permit-unless-deny (§C.11): never NotApplicable or Indeterminate. */
        private static Outcome unless(List<Supplier<Outcome>> members, Function<Supplier<Outcome>, Outcome> eval, XacmlDecision wins) {
            for (Supplier<Outcome> member : members)
                if (eval.apply(member).decision() == wins) return Outcome.of(wins);
            return Outcome.of(wins == XacmlDecision.PERMIT ? XacmlDecision.DENY : XacmlDecision.PERMIT);
        }

        // ── Rules (§7.11) ─────────────────────────────────────────────────────────────────────────

        private Outcome rule(XacmlRule rule) {
            if (rule.getSharedRuleId() != null) {
                XacmlRule shared = resolver.sharedRule(rule.getSharedRuleId());
                if (shared == null)
                    return Outcome.error(Ext.DP, XacmlIndeterminateException.processing("Shared rule " + rule.getSharedRuleId() + " no longer exists."));
                rule = shared;
            }

            Ext ext = rule.getEffect() == XacmlEffect.PERMIT ? Ext.P : Ext.D;
            switch (target(rule.getTarget())) {
                case NO_MATCH -> {
                    return Outcome.NOT_APPLICABLE;
                }
                case INDETERMINATE -> {
                    return Outcome.error(ext, targetError);
                }
                default -> { }
            }

            try {
                if (rule.getCondition() != null && !bool(evaluate(rule.getCondition()), "The condition"))
                    return Outcome.NOT_APPLICABLE;
                return Outcome.of(rule.getEffect()).withNotes(notes(rule.getObligations(), rule.getEffect()),
                        notes(rule.getAdvice(), rule.getEffect()), List.of());
            } catch (XacmlIndeterminateException ex) {
                return Outcome.error(ext, ex);
            }
        }

        private List<XacmlResultNote> notes(List<XacmlEffectExpression> expressions, XacmlEffect effect) {
            List<XacmlResultNote> result = new ArrayList<>();
            for (XacmlEffectExpression e : expressions) {
                if (e.getEffect() != effect) continue;
                List<XacmlResultAssignment> assignments = new ArrayList<>();
                for (XacmlAssignmentExpression a : e.getAssignments()) assignments.addAll(assign(a));
                result.add(new XacmlResultNote(e.getId(), assignments));
            }
            return result;
        }

        /** A bag result gives one assignment per value; an empty bag gives none. */
        private List<XacmlResultAssignment> assign(XacmlAssignmentExpression assignment) {
            Object value = evaluate(assignment.getExpression());
            List<XValue> values;
            if (value instanceof XValue v) values = List.of(v);
            else if (value instanceof XBag b) values = b.values();
            else throw XacmlIndeterminateException.processing("Attribute assignment '" + assignment.getAttributeId() + "' did not produce a value.");
            List<XacmlResultAssignment> result = new ArrayList<>();
            for (XValue v : values)
                result.add(new XacmlResultAssignment(assignment.getAttributeId(), assignment.getCategory(), assignment.getIssuer(),
                        v.dataType(), XacmlValues.format(v)));
            return result;
        }

        // ── Targets (§7.7) ────────────────────────────────────────────────────────────────────────

        /** AND of AnyOf (OR of AllOf (AND of Match)). An Indeterminate result leaves its cause in targetError. */
        private TargetResult target(XacmlTarget target) {
            targetError = null;
            if (target != null && target.getSharedTargetId() != null) {
                UUID sharedTargetId = target.getSharedTargetId();
                XacmlTarget shared = resolver.sharedTarget(sharedTargetId);
                if (shared != null) {
                    target = shared;
                } else if (target.getAnyOf().isEmpty()) {
                    targetError = XacmlIndeterminateException.processing("Shared target " + sharedTargetId + " no longer exists.");
                    return TargetResult.INDETERMINATE;
                }
            }
            TargetResult result = TargetResult.MATCH;
            if (target == null) return result;
            for (XacmlAnyOf anyOf : target.getAnyOf()) {
                if (anyOf.getSharedComponentId() != null) {
                    if (targetError == null)
                        targetError = XacmlIndeterminateException.processing("Shared condition group " + anyOf.getSharedComponentId() + " no longer exists.");
                    result = TargetResult.INDETERMINATE;
                    continue;
                }
                TargetResult any = TargetResult.NO_MATCH;
                for (XacmlAllOf allOf : anyOf.getAllOf()) {
                    TargetResult all = TargetResult.MATCH;
                    for (XacmlMatch match : allOf.getMatches()) {
                        TargetResult m = match(match);
                        if (m == TargetResult.NO_MATCH) {
                            all = TargetResult.NO_MATCH;
                            break;
                        }
                        if (m == TargetResult.INDETERMINATE) all = TargetResult.INDETERMINATE;
                    }
                    if (all == TargetResult.MATCH) {
                        any = TargetResult.MATCH;
                        break;
                    }
                    if (all == TargetResult.INDETERMINATE) any = TargetResult.INDETERMINATE;
                }
                if (any == TargetResult.NO_MATCH) return TargetResult.NO_MATCH;
                if (any == TargetResult.INDETERMINATE) result = TargetResult.INDETERMINATE;
            }
            return result;
        }

        private TargetResult match(XacmlMatch match) {
            try {
                UUID missing = match.getSharedComponentId() != null ? match.getSharedComponentId()
                        : match.getValue().getSharedComponentId() != null ? match.getValue().getSharedComponentId()
                        : match.getDesignator().getSharedComponentId();
                if (missing != null) throw XacmlIndeterminateException.processing("Shared item " + missing + " no longer exists.");
                XacmlFunction function = XacmlFunctions.find(match.getMatchId());
                if (function == null) throw XacmlIndeterminateException.syntax("Unknown match function '" + match.getMatchId() + "'.");
                XValue literal = XacmlValues.parse(match.getValue().getDataType(), match.getValue().getValue());
                XBag bag = designator(match.getDesignator());
                XacmlIndeterminateException error = null;
                for (XValue value : bag.values()) {
                    try {
                        if (bool(function.invokeWith(List.of(literal, value)), "Match function " + function.name())) return TargetResult.MATCH;
                    } catch (XacmlIndeterminateException ex) {
                        if (error == null) error = ex;
                    }
                }
                if (error == null) return TargetResult.NO_MATCH;
                if (targetError == null) targetError = error;
                return TargetResult.INDETERMINATE;
            } catch (XacmlIndeterminateException ex) {
                if (targetError == null) targetError = ex;
                return TargetResult.INDETERMINATE;
            }
        }

        // ── Expressions (§7.9, §7.10) ─────────────────────────────────────────────────────────────

        private Object evaluate(XacmlExpression e) {
            // Expansion resolved every reference it could; one that is left points at a deleted Shared Library item.
            if (e.getSharedComponentId() != null)
                throw XacmlIndeterminateException.processing("Shared item " + e.getSharedComponentId() + " no longer exists.");
            switch (e.getKind()) {
                case VALUE -> {
                    if (e.getValue() == null) throw XacmlIndeterminateException.syntax("An AttributeValue is empty.");
                    if (e.getValue().getSharedComponentId() != null)
                        throw XacmlIndeterminateException.processing("Shared value " + e.getValue().getSharedComponentId() + " no longer exists.");
                    return XacmlValues.parse(e.getValue().getDataType(), e.getValue().getValue());
                }
                case DESIGNATOR -> {
                    if (e.getDesignator() == null) throw XacmlIndeterminateException.syntax("An AttributeDesignator is empty.");
                    return designator(e.getDesignator());
                }
                case FUNCTION -> {
                    XacmlFunction f = XacmlFunctions.find(e.getFunctionId());
                    if (f == null) throw XacmlIndeterminateException.syntax("Unknown function '" + e.getFunctionId() + "'.");
                    return new XFunctionRef(f);
                }
                case VARIABLE_REFERENCE -> {
                    return variable(e.getVariableId() == null ? "" : e.getVariableId());
                }
                case APPLY -> {
                    XacmlFunction function = XacmlFunctions.find(e.getFunctionId());
                    if (function == null) throw XacmlIndeterminateException.syntax("Unknown function '" + e.getFunctionId() + "'.");
                    List<Supplier<Object>> args = new ArrayList<>();
                    for (XacmlExpression a : e.getArguments()) args.add(() -> evaluate(a));
                    return function.invoke(args);
                }
                default -> throw XacmlIndeterminateException.syntax("Unknown expression kind '" + e.getKind() + "'.");
            }
        }

        private Object variable(String id) {
            if (variableValues.containsKey(id)) return variableValues.get(id);
            XacmlVariableDefinition definition = variables.get(id);
            if (definition == null) throw XacmlIndeterminateException.syntax("Variable '" + id + "' is not defined in this policy.");
            if (!evaluatingVariables.add(id)) throw XacmlIndeterminateException.syntax("Variable '" + id + "' refers to itself.");
            try {
                Object value = evaluate(definition.getExpression());
                variableValues.put(id, value);
                return value;
            } finally {
                evaluatingVariables.remove(id);
            }
        }

        private XBag designator(XacmlDesignator d) {
            if (d.getSharedComponentId() != null)
                throw XacmlIndeterminateException.processing("Shared attribute " + d.getSharedComponentId() + " no longer exists.");
            XBag bag = request.find(d.getCategory(), d.getAttributeId(), d.getDataType(), d.getIssuer());
            if (bag.values().isEmpty()) {
                XBag clockBag = XacmlRequest.clock(d.getCategory(), d.getAttributeId(), d.getDataType(), now);
                if (clockBag != null) bag = clockBag;
            }
            if (bag.values().isEmpty() && d.isMustBePresent())
                throw new XacmlIndeterminateException(Status.MISSING_ATTRIBUTE, "Missing attribute '" + d.getAttributeId() + "' ("
                        + Categories.label(d.getCategory()) + ", " + DataTypes.shortName(d.getDataType()) + ").");
            return bag;
        }

        private static boolean bool(Object value, String what) {
            if (value instanceof XValue v && DataTypes.BOOLEAN.equals(v.dataType()) && v.raw() instanceof Boolean b) return b;
            throw XacmlIndeterminateException.processing(what + " must produce a single boolean.");
        }
    }

    // ── Versions (§5.13: VersionType and VersionMatchType) ────────────────────────────────────────

    /** Orders versions number by number ("1.10" after "1.9"). */
    public static final Comparator<String> VERSION_ORDER = (x, y) -> {
        String[] a = (x == null ? "" : x).split("\\.", -1);
        String[] b = (y == null ? "" : y).split("\\.", -1);
        for (int i = 0; i < Math.max(a.length, b.length); i++) {
            int c = Integer.compare(i < a.length ? number(a[i]) : 0, i < b.length ? number(b[i]) : 0);
            if (c != 0) return c;
        }
        return 0;
    };

    private static int number(String part) {
        try {
            return Integer.parseInt(part);
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    public static boolean versionMatches(String version, XacmlIdReference reference) {
        return (reference.getVersion() == null || pattern(reference.getVersion(), version))
                && (reference.getEarliestVersion() == null || VERSION_ORDER.compare(version, bound(reference.getEarliestVersion(), "0")) >= 0)
                && (reference.getLatestVersion() == null || VERSION_ORDER.compare(version, bound(reference.getLatestVersion(), String.valueOf(Integer.MAX_VALUE))) <= 0);
    }

    /** A bound pattern as a plain version: wildcards become the lowest or highest number. */
    private static String bound(String pattern, String fill) {
        List<String> parts = new ArrayList<>();
        for (String p : pattern.split("\\.", -1)) parts.add(p.equals("*") || p.equals("+") ? fill : p);
        return String.join(".", parts);
    }

    /** "*" matches any one number; a trailing "+" matches any further numbers. */
    private static boolean pattern(String pattern, String version) {
        StringBuilder regex = new StringBuilder("^");
        String[] parts = pattern.split("\\.", -1);
        for (int i = 0; i < parts.length; i++) {
            String p = parts[i];
            if (p.equals("+")) {
                // ".+" matches zero or more further numbers; a lone "+" at the start matches one or more.
                if (i == 0) regex.append("\\d+(\\.\\d+)*");
                else regex.append("(\\.\\d+)*");
                continue;
            }
            if (i > 0) regex.append("\\.");
            regex.append(p.equals("*") ? "\\d+" : Pattern.quote(p));
        }
        regex.append("$");
        return Pattern.matches(regex.toString(), version);
    }
}
