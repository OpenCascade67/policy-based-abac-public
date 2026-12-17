package com.pap.service.xacml;

import com.abac.xacml.XacmlComponent;
import com.abac.xacml.XacmlSharedLibrary;
import com.abac.xacml.XacmlSharedLibrary.Named;
import com.abac.xacml.model.XacmlRule;
import com.abac.xacml.model.XacmlTarget;
import com.pap.domain.model.SharedComponent;
import com.pap.repository.SharedComponentRepository;
import com.pap.repository.SharedRuleRepository;
import com.pap.repository.SharedTargetRepository;
import org.springframework.stereotype.Component;

import java.util.List;

/** Builds the engine's view of the current domain's Shared Library. */
@Component
public class SharedLibraryLoader {

    private final SharedRuleRepository rules;
    private final SharedTargetRepository targets;
    private final SharedComponentRepository components;

    public SharedLibraryLoader(SharedRuleRepository rules, SharedTargetRepository targets, SharedComponentRepository components) {
        this.rules = rules;
        this.targets = targets;
        this.components = components;
    }

    /** Rules, targets and components: what a policy may use. */
    public XacmlSharedLibrary load() {
        return build(true, true);
    }

    /** Targets and components: what a shared rule may use. */
    public XacmlSharedLibrary withoutRules() {
        return build(false, true);
    }

    /** Components only: what a shared target or another component may use. */
    public XacmlSharedLibrary componentsOnly() {
        return build(false, false);
    }

    private XacmlSharedLibrary build(boolean withRules, boolean withTargets) {
        List<Named<XacmlRule>> ruleList = withRules
                ? rules.findAll().stream().map(r -> new Named<>(r.getId(), r.getName(), r.getRule())).toList()
                : List.of();
        List<Named<XacmlTarget>> targetList = withTargets
                ? targets.findAll().stream().map(t -> new Named<>(t.getId(), t.getName(), t.getTarget())).toList()
                : List.of();
        List<XacmlComponent> componentList = components.findAll().stream().map(SharedComponent::toXacml).toList();
        return new XacmlSharedLibrary(ruleList, targetList, componentList);
    }
}
