package com.pap.service;

import com.abac.xacml.XacmlDocuments;
import com.abac.xacml.XacmlInvalidException;
import com.abac.xacml.XacmlIssue;
import com.abac.xacml.XacmlNarrative;
import com.abac.xacml.XacmlSharedLibrary;
import com.abac.xacml.XacmlValidator;
import com.abac.xacml.XacmlXml;
import com.abac.xacml.XacmlXml.XacmlFormatException;
import com.abac.xacml.json.XacmlJson;
import com.abac.xacml.model.XacmlDocument;
import com.abac.xacml.model.XacmlDocumentKind;
import com.abac.xacml.model.XacmlRule;
import com.abac.xacml.model.XacmlTarget;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.pap.common.exception.ConflictException;
import com.pap.common.exception.NotFoundException;
import com.pap.common.validation.Validator;
import com.pap.domain.model.Policy;
import com.pap.domain.model.SharedComponent;
import com.pap.domain.model.SharedRule;
import com.pap.domain.model.SharedTarget;
import com.pap.repository.PolicyRepository;
import com.pap.repository.SharedComponentRepository;
import com.pap.repository.SharedRuleRepository;
import com.pap.repository.SharedTargetRepository;
import com.pap.security.CurrentUser;
import com.pap.service.export.ExportedFile;
import com.pap.service.xacml.SharedLibraryLoader;
import com.pap.web.dto.PagedResult;
import com.pap.web.dto.policy.ImportPolicyRequest;
import com.pap.web.dto.policy.ImportPolicyResult;
import com.pap.web.dto.policy.PolicyDto;
import com.pap.web.dto.policy.PolicyRequest;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Policies and policy sets: XACML 3.0 documents. Every saved document is valid XACML and has an id and version no
 * other document of its kind has, so references can tell them apart; each Shared Library item lists the policies
 * that use it.
 */
@Service
public class PolicyService {

    private static final String POLICY = "Policy";

    private final PolicyRepository policies;
    private final SharedRuleRepository sharedRules;
    private final SharedTargetRepository sharedTargets;
    private final SharedComponentRepository sharedComponents;
    private final SharedLibraryLoader library;
    private final CurrentUser currentUser;
    private final Clock clock;

    public PolicyService(PolicyRepository policies, SharedRuleRepository sharedRules, SharedTargetRepository sharedTargets,
                         SharedComponentRepository sharedComponents, SharedLibraryLoader library,
                         CurrentUser currentUser, Clock clock) {
        this.policies = policies;
        this.sharedRules = sharedRules;
        this.sharedTargets = sharedTargets;
        this.sharedComponents = sharedComponents;
        this.library = library;
        this.currentUser = currentUser;
        this.clock = clock;
    }

    public PagedResult<PolicyDto> list(int page, int pageSize, String search) {
        return PagedResult.of(policies.search(search), page, pageSize, PolicyDto::from);
    }

    public PolicyDto get(UUID id) {
        return PolicyDto.from(find(id));
    }

    public PolicyDto create(PolicyRequest request) {
        validateName(request.name());
        check(request.document(), null);
        Policy policy = new Policy();
        policy.setId(UUID.randomUUID());
        policy.setName(request.name());
        policy.setDescription(request.description());
        policy.setDocument(request.document());
        policy.markCreated(clock.instant(), currentUser.userIdOrNull());
        Policy saved = policies.add(policy);
        syncUsage(saved.getId(), saved.getDocument());
        return PolicyDto.from(saved);
    }

    public PolicyDto update(UUID id, PolicyRequest request) {
        validateName(request.name());
        Policy policy = find(id);
        check(request.document(), policy.getId());
        policy.setName(request.name());
        policy.setDescription(request.description());
        policy.setDocument(request.document());
        policy.markModified(clock.instant(), currentUser.userIdOrNull());
        Policy saved = policies.update(policy);
        syncUsage(saved.getId(), saved.getDocument());
        return PolicyDto.from(saved);
    }

    /**
     * Reads XACML 3.0 XML (or PAP's JSON export), validates it and stores it. A shared item exported from this
     * domain's Shared Library is linked to that item again; one from elsewhere is kept as part of the document.
     */
    public ImportPolicyResult importDocument(ImportPolicyRequest request) {
        List<String> warnings = new ArrayList<>();
        XacmlDocument document = read(request.content(), warnings);

        Set<UUID> ruleIds = sharedRules.findAll().stream().map(SharedRule::getId).collect(Collectors.toSet());
        for (XacmlRule rule : XacmlDocuments.rules(document)) {
            if (rule.getSharedRuleId() != null && !ruleIds.contains(rule.getSharedRuleId())) {
                rule.setSharedRuleId(null);
                warnings.add("Rule '%s' came from another Shared Library and was imported as an inline rule.".formatted(rule.getRuleId()));
            }
        }
        Set<UUID> targetIds = sharedTargets.findAll().stream().map(SharedTarget::getId).collect(Collectors.toSet());
        for (XacmlTarget target : XacmlDocuments.targets(document)) {
            if (target.getSharedTargetId() != null && !targetIds.contains(target.getSharedTargetId())) {
                target.setSharedTargetId(null);
                warnings.add("A target came from another Shared Library and was imported as an inline target.");
            }
        }
        Set<UUID> componentIds = sharedComponents.findAll().stream().map(SharedComponent::getId).collect(Collectors.toSet());
        List<XacmlDocuments.ComponentReference> foreign = XacmlDocuments.componentReferences(document).stream()
                .filter(r -> r.id() != null && !componentIds.contains(r.id())).toList();
        foreign.forEach(r -> r.clear().run());
        if (!foreign.isEmpty()) {
            warnings.add("%d shared item(s) came from another Shared Library and were imported as part of the document.".formatted(foreign.size()));
        }

        Policy existing = policies.findAll().stream().filter(p -> sameDocument(p.getDocument(), document)).findFirst().orElse(null);
        if (existing != null && !request.replace()) {
            throw new ConflictException("A document with the same id and version already exists. Choose to replace it, or change the version.");
        }
        check(document, existing == null ? null : existing.getId());

        String description = document.description();
        String name = request.name() == null || request.name().isBlank()
                ? (existing != null ? existing.getName() : firstNonBlank(shorten(description), document.id()))
                : request.name().trim();
        Policy saved;
        if (existing != null) {
            existing.setName(name);
            if (description != null) existing.setDescription(description);
            existing.setDocument(document);
            existing.markModified(clock.instant(), currentUser.userIdOrNull());
            saved = policies.update(existing);
        } else {
            Policy policy = new Policy();
            policy.setId(UUID.randomUUID());
            policy.setName(name);
            policy.setDescription(description == null ? "" : description);
            policy.setDocument(document);
            policy.markCreated(clock.instant(), currentUser.userIdOrNull());
            saved = policies.add(policy);
        }
        syncUsage(saved.getId(), saved.getDocument());
        return new ImportPolicyResult(PolicyDto.from(saved), existing != null, warnings);
    }

    /** Refuses to delete the last version of a document that a stored policy set still refers to. */
    public void delete(UUID id) {
        List<Policy> all = policies.findAll();
        Policy policy = all.stream().filter(p -> p.getId().equals(id)).findFirst()
                .orElseThrow(() -> new NotFoundException(POLICY, id));
        XacmlDocument document = policy.getDocument();
        boolean isSet = document.holdsPolicySet();
        boolean otherVersions = all.stream().anyMatch(p -> !p.getId().equals(id)
                && p.getDocument().getKind() == document.getKind() && p.getDocument().id().equals(document.id()));
        boolean referenced = all.stream().anyMatch(p -> !p.getId().equals(id)
                && XacmlDocuments.references(p.getDocument()).stream()
                .anyMatch(r -> r.isPolicySet() == isSet && document.id().equals(r.reference().getId())));
        if (!otherVersions && referenced) {
            throw new ConflictException("A policy set refers to this policy. Remove the reference before deleting it.");
        }
        policies.deleteById(id);
        syncUsage(id, null);
    }

    /**
     * "xml": XACML 3.0, with shared items written inline. "md": a plain-English summary for business readers.
     * Anything else: PAP's JSON form of the document.
     */
    public ExportedFile export(UUID id, String format) {
        Policy policy = find(id);
        XacmlSharedLibrary lib = library.load();
        String f = format == null ? "" : format.toLowerCase(Locale.ROOT);
        if (f.equals("xml")) {
            return new ExportedFile(XacmlXml.write(policy.getDocument(), lib), MediaType.APPLICATION_XML, policy.getName() + ".xml");
        }
        if (f.equals("md")) {
            List<Policy> documents = policies.findAll();
            XacmlNarrative.Context context = new XacmlNarrative.Context(lib, (xacmlId, isSet) -> documents.stream()
                    .filter(d -> d.getDocument().id().equals(xacmlId) && d.getDocument().holdsPolicySet() == isSet)
                    .map(Policy::getName).findFirst().orElse(null), clock);
            String markdown = XacmlNarrative.toMarkdown(policy.getName(), policy.getDescription(), policy.getDocument(),
                    policy.getLastModifiedAt() == null ? null : policy.getLastModifiedAt().atOffset(ZoneOffset.UTC), context);
            return new ExportedFile(markdown, MediaType.parseMediaType("text/markdown"), policy.getName() + ".md");
        }
        return new ExportedFile(XacmlJson.write(policy.getDocument()), MediaType.APPLICATION_JSON, policy.getName() + ".json");
    }

    private Policy find(UUID id) {
        return policies.findById(id).orElseThrow(() -> new NotFoundException(POLICY, id));
    }

    private static void validateName(String name) {
        Validator.create()
                .notEmpty("Request.Name", name)
                .maxLength("Request.Name", name, 200)
                .validate();
    }

    /**
     * Refuses a document that is not valid XACML, or whose id and version another stored document of the same kind
     * already has.
     */
    private void check(XacmlDocument document, UUID self) {
        List<XacmlIssue> issues = XacmlValidator.validate(document, library.load());
        if (issues.stream().anyMatch(XacmlIssue::isError)) throw new XacmlInvalidException(issues);
        boolean clash = policies.findAll().stream()
                .anyMatch(p -> !p.getId().equals(self) && sameDocument(p.getDocument(), document));
        if (clash) {
            throw new ConflictException("Another %s already has this id and version."
                    .formatted(document.getKind() == XacmlDocumentKind.POLICY ? "policy" : "policy set"));
        }
    }

    private static boolean sameDocument(XacmlDocument a, XacmlDocument b) {
        return a.getKind() == b.getKind() && a.id().equals(b.id()) && a.version().equals(b.version());
    }

    /** Keeps each Shared Library item's "used by" list in step with the policies that reference it. */
    private void syncUsage(UUID policyId, XacmlDocument document) {
        sharedRules.syncUsage(policyId, document == null ? Set.of() : XacmlDocuments.sharedRuleIds(document));
        sharedTargets.syncUsage(policyId, document == null ? Set.of() : XacmlDocuments.sharedTargetIds(document));
        sharedComponents.syncUsage(policyId, document == null ? Set.of() : XacmlDocuments.sharedComponentIds(document));
    }

    private static XacmlDocument read(String content, List<String> warnings) {
        String text = content.strip();
        if (text.startsWith("﻿")) text = text.substring(1).strip();
        if (text.isEmpty()) throw new XacmlFormatException(List.of("The file is empty."));
        if (text.startsWith("{")) {
            try {
                XacmlDocument document = XacmlJson.read(text, XacmlDocument.class);
                if (document == null || document.empty()) {
                    throw new XacmlFormatException(List.of("The JSON is not a PAP policy export."));
                }
                return document;
            } catch (JsonProcessingException ex) {
                throw new XacmlFormatException(List.of("The JSON could not be read: " + ex.getOriginalMessage()));
            }
        }
        XacmlXml.ReadResult result = XacmlXml.read(text);
        warnings.addAll(result.warnings());
        return result.document();
    }

    private static String shorten(String text) {
        if (text == null || text.isBlank()) return null;
        String t = text.trim();
        return t.length() <= 200 ? t : t.substring(0, 197) + "...";
    }

    private static String firstNonBlank(String a, String b) {
        return a != null && !a.isBlank() ? a : b;
    }
}
