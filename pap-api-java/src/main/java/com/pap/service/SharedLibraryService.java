package com.pap.service;

import com.abac.xacml.XacmlInvalidException;
import com.abac.xacml.XacmlIssue;
import com.abac.xacml.XacmlSharedLibrary;
import com.abac.xacml.XacmlValidator;
import com.abac.xacml.model.SharedComponentKind;
import com.abac.xacml.model.XacmlAnyOf;
import com.abac.xacml.model.XacmlAttributeValue;
import com.abac.xacml.model.XacmlDesignator;
import com.abac.xacml.model.XacmlMatch;
import com.abac.xacml.model.XacmlRule;
import com.abac.xacml.model.XacmlTarget;
import com.pap.common.exception.ConflictException;
import com.pap.common.exception.NotFoundException;
import com.pap.common.validation.Validator;
import com.pap.domain.model.SharedComponent;
import com.pap.domain.model.SharedRule;
import com.pap.domain.model.SharedTarget;
import com.pap.repository.SharedComponentRepository;
import com.pap.repository.SharedRuleRepository;
import com.pap.repository.SharedTargetRepository;
import com.pap.security.CurrentUser;
import com.pap.service.xacml.SharedLibraryLoader;
import com.pap.web.dto.sharedlibrary.SharedComponentDto;
import com.pap.web.dto.sharedlibrary.SharedComponentRequest;
import com.pap.web.dto.sharedlibrary.SharedRuleDto;
import com.pap.web.dto.sharedlibrary.SharedRuleRequest;
import com.pap.web.dto.sharedlibrary.SharedTargetDto;
import com.pap.web.dto.sharedlibrary.SharedTargetRequest;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/**
 * The Shared Library: XACML rules, targets and smaller components (attributes, values, matches and condition groups)
 * that policies reference instead of repeating them. Each item is valid XACML on its own, and may only use items
 * below it: a rule may use targets and components, a target components, and a component the kinds
 * {@link XacmlSharedLibrary#allowed(SharedComponentKind)} lists.
 */
@Service
public class SharedLibraryService {

    private static final String SHARED_RULE = "SharedRule";
    private static final String SHARED_TARGET = "SharedTarget";
    private static final String SHARED_COMPONENT = "SharedComponent";

    private final SharedRuleRepository rules;
    private final SharedTargetRepository targets;
    private final SharedComponentRepository components;
    private final SharedLibraryLoader library;
    private final CurrentUser currentUser;
    private final Clock clock;

    public SharedLibraryService(SharedRuleRepository rules, SharedTargetRepository targets, SharedComponentRepository components,
                                SharedLibraryLoader library, CurrentUser currentUser, Clock clock) {
        this.rules = rules;
        this.targets = targets;
        this.components = components;
        this.library = library;
        this.currentUser = currentUser;
        this.clock = clock;
    }

    // ── Rules ───────────────────────────────────────────────────────────────────────────────────

    public List<SharedRuleDto> listRules() {
        return rules.findAll().stream().map(SharedRuleDto::from).toList();
    }

    public SharedRuleDto getRule(UUID id) {
        return SharedRuleDto.from(findRule(id));
    }

    public SharedRuleDto createRule(SharedRuleRequest request) {
        validateName(request.name());
        UUID id = UUID.randomUUID();
        SharedRule rule = new SharedRule();
        rule.setId(id);
        applyRule(rule, request);
        rule.markCreated(clock.instant(), currentUser.userIdOrNull());
        return SharedRuleDto.from(rules.add(rule));
    }

    public SharedRuleDto updateRule(UUID id, SharedRuleRequest request) {
        validateName(request.name());
        SharedRule rule = findRule(id);
        applyRule(rule, request);
        rule.markModified(clock.instant(), currentUser.userIdOrNull());
        return SharedRuleDto.from(rules.update(rule));
    }

    public void deleteRule(UUID id) {
        if (!rules.existsById(id)) throw new NotFoundException(SHARED_RULE, id);
        rules.deleteById(id);
    }

    private SharedRule findRule(UUID id) {
        return rules.findById(id).orElseThrow(() -> new NotFoundException(SHARED_RULE, id));
    }

    /** A shared rule is a complete XACML rule on its own; its RuleId is the library id. */
    private void applyRule(SharedRule rule, SharedRuleRequest request) {
        XacmlRule xacml = request.rule();
        xacml.setSharedRuleId(null);
        xacml.setRuleId(rule.getId().toString());
        throwIfInvalid(XacmlValidator.validateRule(xacml, library.withoutRules()));
        rule.setName(request.name());
        rule.setDescription(request.description());
        rule.setCategory(request.category());
        rule.setRule(xacml);
    }

    // ── Targets ─────────────────────────────────────────────────────────────────────────────────

    public List<SharedTargetDto> listTargets() {
        return targets.findAll().stream().map(SharedTargetDto::from).toList();
    }

    public SharedTargetDto getTarget(UUID id) {
        return SharedTargetDto.from(findTarget(id));
    }

    public SharedTargetDto createTarget(SharedTargetRequest request) {
        validateName(request.name());
        SharedTarget target = new SharedTarget();
        target.setId(UUID.randomUUID());
        applyTarget(target, request);
        target.markCreated(clock.instant(), currentUser.userIdOrNull());
        return SharedTargetDto.from(targets.add(target));
    }

    public SharedTargetDto updateTarget(UUID id, SharedTargetRequest request) {
        validateName(request.name());
        SharedTarget target = findTarget(id);
        applyTarget(target, request);
        target.markModified(clock.instant(), currentUser.userIdOrNull());
        return SharedTargetDto.from(targets.update(target));
    }

    public void deleteTarget(UUID id) {
        if (!targets.existsById(id)) throw new NotFoundException(SHARED_TARGET, id);
        targets.deleteById(id);
    }

    private SharedTarget findTarget(UUID id) {
        return targets.findById(id).orElseThrow(() -> new NotFoundException(SHARED_TARGET, id));
    }

    private void applyTarget(SharedTarget target, SharedTargetRequest request) {
        XacmlTarget xacml = request.target();
        xacml.setSharedTargetId(null);
        throwIfInvalid(XacmlValidator.validateTargetOnly(xacml, library.componentsOnly()));
        target.setName(request.name());
        target.setDescription(request.description());
        target.setCategory(request.category());
        target.setTarget(xacml);
    }

    // ── Components ──────────────────────────────────────────────────────────────────────────────

    /** @param kind only components of this kind; {@code null} for all */
    public List<SharedComponentDto> listComponents(SharedComponentKind kind) {
        return components.findAll().stream()
                .filter(c -> kind == null || c.getKind() == kind)
                .sorted(Comparator.comparing(SharedComponent::getName, String.CASE_INSENSITIVE_ORDER))
                .map(SharedComponentDto::from)
                .toList();
    }

    public SharedComponentDto getComponent(UUID id) {
        return SharedComponentDto.from(findComponent(id));
    }

    public SharedComponentDto createComponent(SharedComponentRequest request) {
        validateName(request.name());
        SharedComponent component = new SharedComponent();
        component.setId(UUID.randomUUID());
        component.setKind(request.kind());
        applyComponent(component, request);
        component.markCreated(clock.instant(), currentUser.userIdOrNull());
        return SharedComponentDto.from(components.add(component));
    }

    /** Changes a component's name, description and content; its kind stays. */
    public SharedComponentDto updateComponent(UUID id, SharedComponentRequest request) {
        validateName(request.name());
        SharedComponent component = findComponent(id);
        applyComponent(component, request);
        component.markModified(clock.instant(), currentUser.userIdOrNull());
        return SharedComponentDto.from(components.update(component));
    }

    /** Refused while another component uses this one. */
    public void deleteComponent(UUID id) {
        List<SharedComponent> all = components.findAll();
        if (all.stream().noneMatch(c -> c.getId().equals(id))) throw new NotFoundException(SHARED_COMPONENT, id);
        if (all.stream().anyMatch(c -> !c.getId().equals(id) && XacmlSharedLibrary.references(c.toXacml()).contains(id))) {
            throw new ConflictException("Another shared item uses this one. Change that item first.");
        }
        components.deleteById(id);
    }

    private SharedComponent findComponent(UUID id) {
        return components.findById(id).orElseThrow(() -> new NotFoundException(SHARED_COMPONENT, id));
    }

    /** A component keeps only the member for its kind, and may only use components below it. */
    private void applyComponent(SharedComponent component, SharedComponentRequest request) {
        SharedComponentKind kind = component.getKind();
        XacmlDesignator attribute = kind == SharedComponentKind.ATTRIBUTE ? orNew(request.attribute(), XacmlDesignator::new) : null;
        XacmlAttributeValue value = kind == SharedComponentKind.VALUE ? orNew(request.value(), XacmlAttributeValue::new) : null;
        XacmlMatch match = kind == SharedComponentKind.MATCH ? orNew(request.match(), XacmlMatch::new) : null;
        XacmlAnyOf group = kind == SharedComponentKind.CONDITION_GROUP ? orNew(request.conditionGroup(), XacmlAnyOf::new) : null;
        // The component's own top-level element cannot itself be a reference.
        if (attribute != null) attribute.setSharedComponentId(null);
        if (value != null) value.setSharedComponentId(null);
        if (match != null) match.setSharedComponentId(null);
        if (group != null) group.setSharedComponentId(null);

        SharedComponent candidate = new SharedComponent();
        candidate.setId(component.getId());
        candidate.setKind(kind);
        candidate.setName(request.name());
        candidate.setAttribute(attribute);
        candidate.setValue(value);
        candidate.setMatch(match);
        candidate.setConditionGroup(group);
        throwIfInvalid(XacmlValidator.validateComponent(candidate.toXacml(), library.componentsOnly()));

        component.setName(request.name());
        component.setDescription(request.description());
        component.setAttribute(attribute);
        component.setValue(value);
        component.setMatch(match);
        component.setConditionGroup(group);
    }

    // ── Shared ──────────────────────────────────────────────────────────────────────────────────

    private static void validateName(String name) {
        Validator.create()
                .notEmpty("Request.Name", name)
                .maxLength("Request.Name", name, 200)
                .validate();
    }

    private static void throwIfInvalid(List<XacmlIssue> issues) {
        if (issues.stream().anyMatch(XacmlIssue::isError)) throw new XacmlInvalidException(issues);
    }

    private static <T> T orNew(T value, java.util.function.Supplier<T> factory) {
        return value != null ? value : factory.get();
    }
}
