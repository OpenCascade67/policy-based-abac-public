package com.pdp.store;

import com.abac.xacml.XacmlComponent;
import com.abac.xacml.XacmlDocuments;
import com.abac.xacml.XacmlSharedLibrary;
import com.abac.xacml.XacmlSharedLibrary.Named;
import com.abac.xacml.model.XacmlDocument;
import com.abac.xacml.model.XacmlRule;
import com.abac.xacml.model.XacmlTarget;
import com.pdp.domain.model.Domain;
import com.pdp.domain.model.Policy;
import com.pdp.domain.model.SharedComponent;
import com.pdp.domain.model.SharedRule;
import com.pdp.domain.model.SharedTarget;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * An immutable, consistent view of the PAP's policy data, indexed by domain: the stored documents, the top-level
 * ones among them, and each domain's Shared Library.
 */
public final class PolicySnapshot {

    private final Map<UUID, Domain> domains;
    private final Map<UUID, List<Policy>> policiesByDomain;
    private final Map<UUID, List<Policy>> topLevelByDomain;
    private final Map<UUID, XacmlSharedLibrary> librariesByDomain;
    private final int policyCount;
    private final int sharedItemCount;
    private final Instant loadedAt;

    public PolicySnapshot(List<Domain> domains, List<Policy> policies, List<SharedRule> sharedRules,
                          List<SharedTarget> sharedTargets, List<SharedComponent> sharedComponents, Instant loadedAt) {
        this.domains = domains.stream()
                .filter(d -> d.id() != null)
                .collect(Collectors.toUnmodifiableMap(Domain::id, Function.identity(), (a, b) -> a));
        this.policiesByDomain = policies.stream()
                .collect(Collectors.groupingBy(Policy::effectiveDomainId, Collectors.toUnmodifiableList()));
        this.topLevelByDomain = policiesByDomain.entrySet().stream()
                .collect(Collectors.toUnmodifiableMap(Map.Entry::getKey, e -> topLevel(e.getValue())));

        Map<UUID, List<Named<XacmlRule>>> rules = sharedRules.stream().collect(Collectors.groupingBy(SharedRule::effectiveDomainId,
                Collectors.mapping(r -> new Named<>(r.id(), r.name(), r.rule()), Collectors.toList())));
        Map<UUID, List<Named<XacmlTarget>>> targets = sharedTargets.stream().collect(Collectors.groupingBy(SharedTarget::effectiveDomainId,
                Collectors.mapping(t -> new Named<>(t.id(), t.name(), t.target()), Collectors.toList())));
        Map<UUID, List<XacmlComponent>> components = sharedComponents.stream().collect(Collectors.groupingBy(SharedComponent::effectiveDomainId,
                Collectors.mapping(SharedComponent::toXacml, Collectors.toList())));
        Set<UUID> libraryDomains = Stream.of(rules.keySet(), targets.keySet(), components.keySet())
                .flatMap(Set::stream).collect(Collectors.toSet());
        this.librariesByDomain = libraryDomains.stream().collect(Collectors.toUnmodifiableMap(Function.identity(),
                d -> new XacmlSharedLibrary(rules.getOrDefault(d, List.of()), targets.getOrDefault(d, List.of()),
                        components.getOrDefault(d, List.of()))));

        this.policyCount = policies.size();
        this.sharedItemCount = sharedRules.size() + sharedTargets.size() + sharedComponents.size();
        this.loadedAt = loadedAt;
    }

    public static PolicySnapshot empty(Instant at) {
        return new PolicySnapshot(List.of(), List.of(), List.of(), List.of(), List.of(), at);
    }

    public Optional<Domain> domain(UUID id) {
        return Optional.ofNullable(domains.get(id));
    }

    /** Policies and policy sets of the domain, in the order the PAP stores them. */
    public List<Policy> policiesIn(UUID domainId) {
        return policiesByDomain.getOrDefault(domainId, List.of());
    }

    /** The documents of the domain no stored policy set refers to: what "all policies" evaluates. */
    public List<Policy> topLevelIn(UUID domainId) {
        return topLevelByDomain.getOrDefault(domainId, List.of());
    }

    public XacmlSharedLibrary libraryOf(UUID domainId) {
        return librariesByDomain.getOrDefault(domainId, XacmlSharedLibrary.EMPTY);
    }

    public int domainCount() {
        return domains.size();
    }

    public int policyCount() {
        return policyCount;
    }

    /** Shared rules, targets and components across all domains. */
    public int sharedItemCount() {
        return sharedItemCount;
    }

    public Instant loadedAt() {
        return loadedAt;
    }

    /** A document is top-level unless another stored document refers to it. */
    private static List<Policy> topLevel(List<Policy> policies) {
        return policies.stream().filter(p -> {
            XacmlDocument d = p.document();
            return policies.stream().noneMatch(o -> o != p && XacmlDocuments.references(o.document()).stream()
                    .anyMatch(r -> r.isPolicySet() == d.holdsPolicySet() && d.id().equals(r.reference().getId())));
        }).toList();
    }
}
