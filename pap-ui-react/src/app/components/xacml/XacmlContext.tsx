// What every XACML editor part needs besides its node: the catalog, the Shared Library and the stored documents.

import React, { createContext, useCallback, useContext, useEffect, useMemo, useState } from 'react';
import type {
  PolicyDto, SharedComponentDto, SharedComponentKind, SharedRuleDto, SharedTargetDto, XacmlCatalog,
} from '../../api/types';
import { xacmlApi } from '../../api/xacml';
import { sharedComponentsApi, sharedRulesApi, sharedTargetsApi } from '../../api/sharedLibrary';
import { policiesApi } from '../../api/policies';

export const ALL_KINDS: SharedComponentKind[] = ['Attribute', 'Value', 'Match', 'ConditionGroup'];

/** The kinds a component of this kind may use: only those below it. */
export function allowedKinds(kind: SharedComponentKind): SharedComponentKind[] {
  if (kind === 'ConditionGroup') return ['Match', 'Attribute', 'Value'];
  if (kind === 'Match') return ['Attribute', 'Value'];
  return [];
}

export const KIND_LABELS: Record<SharedComponentKind, { one: string; many: string }> = {
  Attribute: { one: 'Attribute', many: 'Attributes' },
  Value: { one: 'Value', many: 'Values' },
  Match: { one: 'Match', many: 'Matches' },
  ConditionGroup: { one: 'Condition group', many: 'Condition groups' },
};

interface XacmlData {
  catalog: XacmlCatalog | null;
  sharedRules: SharedRuleDto[];
  sharedTargets: SharedTargetDto[];
  components: SharedComponentDto[];
  /** Stored policies and policy sets, for references. */
  documents: PolicyDto[];
  reload: () => Promise<void>;
}

interface XacmlScope {
  readOnly: boolean;
  /** Component kinds "use a shared item" pickers offer. */
  kinds: SharedComponentKind[];
  allowSharedTargets: boolean;
  allowSharedRules: boolean;
  /** Variable ids a VariableReference may name (the enclosing policy's). */
  variableIds: string[];
}

const DataContext = createContext<XacmlData>({
  catalog: null, sharedRules: [], sharedTargets: [], components: [], documents: [], reload: async () => {},
});

const ScopeContext = createContext<XacmlScope>({
  readOnly: false, kinds: ALL_KINDS, allowSharedTargets: true, allowSharedRules: true, variableIds: [],
});

/** Loads the catalog, the Shared Library and (optionally) the stored documents once for all editor parts. */
export function XacmlDataProvider({ children, withDocuments = false }: { children: React.ReactNode; withDocuments?: boolean }) {
  const [catalog, setCatalog] = useState<XacmlCatalog | null>(null);
  const [sharedRules, setSharedRules] = useState<SharedRuleDto[]>([]);
  const [sharedTargets, setSharedTargets] = useState<SharedTargetDto[]>([]);
  const [components, setComponents] = useState<SharedComponentDto[]>([]);
  const [documents, setDocuments] = useState<PolicyDto[]>([]);

  const reload = useCallback(async () => {
    const [rules, targets, comps, docs] = await Promise.all([
      sharedRulesApi.getAll().catch(() => []),
      sharedTargetsApi.getAll().catch(() => []),
      sharedComponentsApi.getAll().catch(() => []),
      withDocuments ? policiesApi.getAll(0, 1000).then(r => r.items).catch(() => []) : Promise.resolve([]),
    ]);
    setSharedRules(rules);
    setSharedTargets(targets);
    setComponents(comps);
    setDocuments(docs);
  }, [withDocuments]);

  useEffect(() => {
    xacmlApi.catalog().then(setCatalog).catch(() => setCatalog(null));
    reload();
  }, [reload]);

  const value = useMemo(() => ({ catalog, sharedRules, sharedTargets, components, documents, reload }),
    [catalog, sharedRules, sharedTargets, components, documents, reload]);
  return <DataContext.Provider value={value}>{children}</DataContext.Provider>;
}

/** Narrows what the editor parts below may do (read only, which shared kinds they offer, ...). */
export function XacmlScopeProvider({ children, ...override }: Partial<XacmlScope> & { children: React.ReactNode }) {
  const parent = useContext(ScopeContext);
  const defined = Object.fromEntries(Object.entries(override).filter(([, v]) => v !== undefined)) as Partial<XacmlScope>;
  const value = useMemo(() => ({ ...parent, ...defined }),
    // eslint-disable-next-line react-hooks/exhaustive-deps
    [parent, override.readOnly, override.kinds, override.allowSharedTargets, override.allowSharedRules, override.variableIds]);
  return <ScopeContext.Provider value={value}>{children}</ScopeContext.Provider>;
}

export const useXacmlData = () => useContext(DataContext);
export const useXacmlScope = () => useContext(ScopeContext);

/** Shared components of one kind, if the scope offers that kind. */
export function useComponents(kind: SharedComponentKind): SharedComponentDto[] {
  const { components } = useXacmlData();
  const { kinds } = useXacmlScope();
  return kinds.includes(kind) ? components.filter(c => c.kind === kind) : [];
}
