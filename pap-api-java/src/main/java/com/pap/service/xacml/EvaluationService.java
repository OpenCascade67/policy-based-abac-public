package com.pap.service.xacml;

import com.abac.xacml.XacmlDecisionResult;
import com.abac.xacml.XacmlDocuments;
import com.abac.xacml.XacmlEvaluator;
import com.abac.xacml.XacmlIndeterminateException;
import com.abac.xacml.XacmlPolicyIdentifier;
import com.abac.xacml.XacmlRequest;
import com.abac.xacml.XacmlResolver;
import com.abac.xacml.XacmlSharedLibrary;
import com.abac.xacml.XacmlXml;
import com.abac.xacml.model.XacmlDocument;
import com.pap.domain.model.Policy;
import com.pap.json.EnumNames;
import com.pap.repository.PolicyRepository;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.util.List;
import java.util.UUID;

/**
 * Runs the XACML 3.0 engine over the current domain's documents: the selected policy or policy set, or, for "All
 * Policies", every top-level document (one no stored policy set refers to) combined with deny-overrides, so the
 * result does not depend on their order.
 */
@Service
public class EvaluationService {

    private final PolicyRepository policies;
    private final SharedLibraryLoader library;
    private final Clock clock;

    public EvaluationService(PolicyRepository policies, SharedLibraryLoader library, Clock clock) {
        this.policies = policies;
        this.library = library;
        this.clock = clock;
    }

    /**
     * @param policyId  a stored policy or policy set; {@code null} evaluates every top-level document
     * @param inputData XACML XML, XACML JSON or PAP's simple JSON request
     */
    public EvaluationResult evaluate(UUID policyId, String inputData) {
        XacmlRequest request;
        try {
            request = XacmlRequest.parse(inputData == null ? "" : inputData);
        } catch (XacmlIndeterminateException ex) {
            return toResult(XacmlDecisionResult.indeterminate(ex), List.of(), null);
        }

        List<Policy> stored = policies.findAll();
        XacmlSharedLibrary lib = library.load();
        List<XacmlDocument> roots = stored.stream()
                .filter(p -> policyId != null ? p.getId().equals(policyId) : !isReferenced(p, stored))
                .map(Policy::getDocument)
                .toList();

        XacmlResolver resolver = new XacmlResolver() {
            @Override
            public Iterable<XacmlDocument> find(String id, boolean isPolicySet) {
                return stored.stream().map(Policy::getDocument)
                        .filter(d -> d.id().equals(id) && d.holdsPolicySet() == isPolicySet).toList();
            }

            @Override
            public XacmlSharedLibrary library() {
                return lib;
            }
        };
        XacmlDecisionResult result = new XacmlEvaluator(resolver, clock).evaluate(roots, request);
        return toResult(result, stored, request.format());
    }

    private static boolean isReferenced(Policy policy, List<Policy> all) {
        XacmlDocument document = policy.getDocument();
        boolean isSet = document.holdsPolicySet();
        return all.stream().anyMatch(p -> !p.getId().equals(policy.getId())
                && XacmlDocuments.references(p.getDocument()).stream()
                .anyMatch(r -> r.isPolicySet() == isSet && document.id().equals(r.reference().getId())));
    }

    private static EvaluationResult toResult(XacmlDecisionResult result, List<Policy> stored, String format) {
        // PAP names where the identifier is a stored document, otherwise (an inline policy) its XACML id.
        List<String> matched = result.decidingPolicies().stream()
                .map(p -> nameOf(p, stored))
                .distinct()
                .toList();
        return new EvaluationResult(EnumNames.pascal(result.decision()), matched, result.statusCode(), result.statusMessage(),
                result.obligations(), result.advice(), format, XacmlXml.writeResponse(result));
    }

    private static String nameOf(XacmlPolicyIdentifier id, List<Policy> stored) {
        return stored.stream()
                .filter(s -> s.getDocument().holdsPolicySet() == id.isPolicySet()
                        && s.getDocument().id().equals(id.id()) && s.getDocument().version().equals(id.version()))
                .map(Policy::getName)
                .findFirst()
                .orElse(id.id());
    }
}
