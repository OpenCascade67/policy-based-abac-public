package com.pdp.service;

import com.abac.xacml.XacmlDecisionResult;
import com.abac.xacml.XacmlEvaluator;
import com.abac.xacml.XacmlIndeterminateException;
import com.abac.xacml.XacmlPolicyIdentifier;
import com.abac.xacml.XacmlRequest;
import com.abac.xacml.XacmlResolver;
import com.abac.xacml.XacmlSharedLibrary;
import com.abac.xacml.model.XacmlDocument;
import com.fasterxml.jackson.databind.JsonNode;
import com.pdp.common.exception.BadRequestException;
import com.pdp.common.exception.ForbiddenException;
import com.pdp.common.exception.NotFoundException;
import com.pdp.config.PdpProperties;
import com.pdp.domain.model.Domain;
import com.pdp.domain.model.Policy;
import com.pdp.security.ApiClient;
import com.pdp.store.PolicySnapshot;
import com.pdp.store.PolicyStore;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.util.List;
import java.util.UUID;

/**
 * Makes XACML 3.0 authorization decisions for one administration domain with the same engine the PAP tests with.
 * Without a policy id the domain's top-level documents (those no stored policy set refers to) are combined with
 * deny-overrides. All requests in a call are evaluated against the same policy snapshot, so a batch never mixes old
 * and new policies.
 */
@Service
public class DecisionService {

    private static final Logger audit = LoggerFactory.getLogger("com.pdp.audit");

    /**
     * The documents a client may decide against: one domain (or a single policy in it) from one snapshot.
     *
     * @param policyId the single policy selected, or {@code null} for the domain's top-level documents
     */
    public record DecisionScope(ApiClient client, UUID domainId, UUID policyId, List<Policy> roots,
                                List<Policy> stored, XacmlSharedLibrary library) {
    }

    /**
     * @param matchedPolicies PAP names of the documents that produced the decision (the XACML id of an inline one)
     */
    public record Decision(XacmlDecisionResult result, List<String> matchedPolicies) {
    }

    private final PolicyStore store;
    private final Clock clock;
    private final int maxBatchSize;

    public DecisionService(PolicyStore store, PdpProperties properties, Clock clock) {
        this.store = store;
        this.clock = clock;
        this.maxBatchSize = properties.maxBatchSize();
    }

    /**
     * Checks the client may use the domain and that it exists and is active.
     *
     * @param policyId restrict decisions to this policy, or {@code null} for all policies of the domain
     * @throws ForbiddenException if the client is not allowed in the domain or the domain is inactive
     * @throws NotFoundException  if the domain or policy does not exist
     */
    public DecisionScope scope(ApiClient client, UUID domainId, UUID policyId) {
        if (!client.mayAccess(domainId)) {
            throw new ForbiddenException("Client '%s' may not request decisions for domain '%s'.".formatted(client.name(), domainId));
        }
        PolicySnapshot snapshot = store.current();
        Domain domain = snapshot.domain(domainId).orElseThrow(() -> new NotFoundException("Domain", domainId));
        if (!domain.isActive()) throw new ForbiddenException("Domain '%s' is inactive.".formatted(domainId));

        List<Policy> stored = snapshot.policiesIn(domainId);
        List<Policy> roots = policyId == null
                ? snapshot.topLevelIn(domainId)
                : List.of(stored.stream()
                        .filter(p -> policyId.equals(p.id()))
                        .findFirst()
                        .orElseThrow(() -> new NotFoundException("Policy", policyId)));
        return new DecisionScope(client, domainId, policyId, roots, stored, snapshot.libraryOf(domainId));
    }

    /** Decides several native requests independently; results are in request order. */
    public List<Decision> decideAll(DecisionScope scope, List<JsonNode> requests) {
        checkBatchSize(requests.size());
        return requests.stream().map(request -> decide(scope, request)).toList();
    }

    /**
     * Decides a native request: PAP's simple JSON ({"subject": {...}, "resource": {...}, ...}) or a XACML JSON
     * Profile object ({"Request": {...}}). One that cannot be read is Indeterminate with a syntax-error status.
     */
    public Decision decide(DecisionScope scope, JsonNode body) {
        XacmlRequest request;
        try {
            JsonNode profile = body.get("Request");
            request = profile != null && profile.isObject()
                    ? XacmlRequest.parseJsonProfile(profile)
                    : XacmlRequest.parseSimpleJson(body);
        } catch (XacmlIndeterminateException ex) {
            return unreadable(scope, XacmlDecisionResult.indeterminate(ex));
        }
        return evaluate(scope, request);
    }

    /** @throws BadRequestException when one call asks for more decisions than allowed */
    public void checkBatchSize(int requested) {
        if (requested > maxBatchSize) {
            throw new BadRequestException("A request may contain at most %d decisions; %d were requested."
                    .formatted(maxBatchSize, requested));
        }
    }

    public Decision evaluate(DecisionScope scope, XacmlRequest request) {
        long started = System.nanoTime();
        XacmlResolver resolver = new XacmlResolver() {
            @Override
            public Iterable<XacmlDocument> find(String id, boolean isPolicySet) {
                return scope.stored().stream().map(Policy::document)
                        .filter(d -> d.id().equals(id) && d.holdsPolicySet() == isPolicySet).toList();
            }

            @Override
            public XacmlSharedLibrary library() {
                return scope.library();
            }
        };
        XacmlDecisionResult result = new XacmlEvaluator(resolver, clock)
                .evaluate(scope.roots().stream().map(Policy::document).toList(), request);
        Decision decision = new Decision(result, result.decidingPolicies().stream()
                .map(p -> nameOf(p, scope.stored())).distinct().toList());
        audit.info("client={} domain={} policy={} decision={} status={} matched={} micros={}",
                scope.client().name(), scope.domainId(), scope.policyId() == null ? "*" : scope.policyId(),
                result.decision(), result.statusCode(), decision.matchedPolicies(), (System.nanoTime() - started) / 1_000);
        return decision;
    }

    /** An Indeterminate decision for a request that could not be read, logged like any other. */
    public Decision unreadable(DecisionScope scope, XacmlDecisionResult result) {
        audit.info("client={} domain={} policy={} decision={} status={} matched=[] micros=0",
                scope.client().name(), scope.domainId(), scope.policyId() == null ? "*" : scope.policyId(),
                result.decision(), result.statusCode());
        return new Decision(result, List.of());
    }

    private static String nameOf(XacmlPolicyIdentifier id, List<Policy> stored) {
        return stored.stream()
                .filter(s -> s.document().holdsPolicySet() == id.isPolicySet()
                        && s.document().id().equals(id.id()) && s.document().version().equals(id.version()))
                .map(Policy::name)
                .findFirst()
                .orElse(id.id());
    }
}
