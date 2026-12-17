package com.pdp.xacml;

import com.abac.xacml.XacmlDecision;
import com.abac.xacml.XacmlDecisionResult;
import com.abac.xacml.XacmlIds;
import com.abac.xacml.XacmlPolicyIdentifier;
import com.abac.xacml.model.XacmlResultAssignment;
import com.abac.xacml.model.XacmlResultNote;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.pdp.config.PdpProperties;
import com.pdp.security.ApiClient;
import com.pdp.service.DecisionService;
import com.pdp.xacml.XacmlModel.AttributeAssignment;
import com.pdp.xacml.XacmlModel.IdReference;
import com.pdp.xacml.XacmlModel.IndividualRequest;
import com.pdp.xacml.XacmlModel.Obligation;
import com.pdp.xacml.XacmlModel.ParsedRequest;
import com.pdp.xacml.XacmlModel.PolicyIdentifierList;
import com.pdp.xacml.XacmlModel.Response;
import com.pdp.xacml.XacmlModel.Result;
import com.pdp.xacml.XacmlModel.Status;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;

/** Answers XACML 3.0 JSON Profile requests with the same decision engine as the native API. */
@Service
public class XacmlDecisionService {

    private static final JsonNodeFactory NODES = JsonNodeFactory.instance;

    private final XacmlRequestParser parser;
    private final DecisionService decisionService;
    private final int maxBatchSize;

    public XacmlDecisionService(XacmlRequestParser parser, DecisionService decisionService, PdpProperties properties) {
        this.parser = parser;
        this.decisionService = decisionService;
        this.maxBatchSize = properties.maxBatchSize();
    }

    /**
     * Malformed XACML yields a single Indeterminate result with a syntax-error status, as the profile requires;
     * access and domain problems are HTTP errors raised before the body is looked at.
     */
    public Response decide(ApiClient client, UUID domainId, JsonNode body) {
        DecisionService.DecisionScope scope = decisionService.scope(client, domainId, null);
        ParsedRequest request;
        try {
            request = parser.parse(body, maxBatchSize);
        } catch (XacmlSyntaxException e) {
            return single(indeterminate(XacmlIds.Status.SYNTAX_ERROR, e.getMessage()));
        }
        if (request.combinedDecision()) {
            return single(indeterminate(XacmlIds.Status.PROCESSING_ERROR, "CombinedDecision is not supported by this PDP."));
        }

        List<IndividualRequest> individual = request.individualRequests();
        decisionService.checkBatchSize(individual.size());
        List<DecisionService.Decision> decisions = individual.stream()
                .map(i -> decisionService.evaluate(scope, i.request()))
                .toList();

        List<Result> results = IntStream.range(0, individual.size())
                .mapToObj(i -> toResult(decisions.get(i).result(), individual.get(i), request.returnPolicyIdList()))
                .toList();
        return new Response(results);
    }

    private static Result toResult(XacmlDecisionResult result, IndividualRequest request, boolean returnPolicyIdList) {
        Status status = XacmlIds.Status.OK.equals(result.statusCode()) && result.statusMessage() == null
                ? Status.of(XacmlIds.Status.OK, null)
                : Status.of(result.statusCode(), result.statusMessage());
        PolicyIdentifierList policyIds = returnPolicyIdList
                ? new PolicyIdentifierList(references(result.decidingPolicies(), false), references(result.decidingPolicies(), true))
                : null;
        return new Result(result.decision(), status,
                result.obligations().stream().map(XacmlDecisionService::note).toList(),
                result.advice().stream().map(XacmlDecisionService::note).toList(),
                request.includedInResult(), policyIds);
    }

    private static List<IdReference> references(List<XacmlPolicyIdentifier> ids, boolean policySets) {
        return ids.stream().filter(p -> p.isPolicySet() == policySets).map(p -> new IdReference(p.id(), p.version())).toList();
    }

    private static Obligation note(XacmlResultNote note) {
        return new Obligation(note.getId(), note.getAssignments().stream().map(XacmlDecisionService::assignment).toList());
    }

    private static AttributeAssignment assignment(XacmlResultAssignment a) {
        return new AttributeAssignment(a.getAttributeId(), jsonValue(a.getDataType(), a.getValue()), a.getCategory(), a.getDataType(), a.getIssuer());
    }

    /** Booleans and numbers as JSON literals, everything else as text, as the JSON Profile writes them. */
    private static JsonNode jsonValue(String dataType, String value) {
        if (value == null) return NODES.nullNode();
        try {
            if (XacmlIds.DataTypes.BOOLEAN.equals(dataType)) return NODES.booleanNode(Boolean.parseBoolean(value.trim()));
            if (XacmlIds.DataTypes.INTEGER.equals(dataType)) return NODES.numberNode(new BigInteger(value.trim()));
            if (XacmlIds.DataTypes.DOUBLE.equals(dataType)) return NODES.numberNode(new BigDecimal(value.trim()));
        } catch (NumberFormatException e) {
            // INF, -INF and NaN have no JSON number form
        }
        return NODES.textNode(value);
    }

    private static Result indeterminate(String statusCode, String message) {
        return new Result(XacmlDecision.INDETERMINATE, Status.of(statusCode, message), List.of(), List.of(), List.of(), null);
    }

    private static Response single(Result result) {
        return new Response(List.of(result));
    }
}
