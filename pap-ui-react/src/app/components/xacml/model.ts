// Factories and immutable-update helpers for the XACML editor.

import type {
  XacmlAllOf, XacmlAnyOf, XacmlAttributeValue, XacmlDesignator, XacmlDocument, XacmlDocumentKind,
  XacmlEffectExpression, XacmlExpression, XacmlExpressionKind, XacmlMatch, XacmlPolicy, XacmlPolicySet,
  XacmlPolicySetChild, XacmlRule, XacmlTarget, XacmlVariableDefinition, XacmlCatalog, XacmlFunctionInfo,
} from '../../api/types';

export const XS = 'http://www.w3.org/2001/XMLSchema#';
export const STRING = `${XS}string`;
export const BOOLEAN = `${XS}boolean`;
export const ACCESS_SUBJECT = 'urn:oasis:names:tc:xacml:1.0:subject-category:access-subject';
export const STRING_EQUAL = 'urn:oasis:names:tc:xacml:1.0:function:string-equal';
export const RULE_DENY_OVERRIDES = 'urn:oasis:names:tc:xacml:3.0:rule-combining-algorithm:deny-overrides';
export const POLICY_DENY_OVERRIDES = 'urn:oasis:names:tc:xacml:3.0:policy-combining-algorithm:deny-overrides';

/** Random lower-case hex digits. */
export function hex(length: number): string {
  let s = '';
  while (s.length < length) s += Math.floor(Math.random() * 0x100000000).toString(16).padStart(8, '0');
  return s.slice(0, length);
}

export const newPolicyId = () => `urn:pap:policy:${hex(32)}`;
export const newPolicySetId = () => `urn:pap:policy-set:${hex(32)}`;
export const newRuleId = () => `rule-${hex(8)}`;
export const newVariableId = () => `var-${hex(6)}`;

export const newValue = (dataType = STRING): XacmlAttributeValue => ({ dataType, value: '' });

export const newDesignator = (category = ACCESS_SUBJECT, dataType = STRING): XacmlDesignator =>
  ({ category, attributeId: '', dataType, mustBePresent: false });

export const newMatch = (): XacmlMatch => ({ matchId: STRING_EQUAL, value: newValue(), designator: newDesignator() });
export const newAllOf = (): XacmlAllOf => ({ matches: [newMatch()] });
export const newAnyOf = (): XacmlAnyOf => ({ allOf: [newAllOf()] });
export const emptyTarget = (): XacmlTarget => ({ anyOf: [] });

export function newExpression(kind: XacmlExpressionKind = 'Apply'): XacmlExpression {
  switch (kind) {
    case 'Value': return { kind, arguments: [], value: newValue() };
    case 'Designator': return { kind, arguments: [], designator: newDesignator() };
    case 'Function': return { kind, arguments: [], functionId: STRING_EQUAL };
    case 'VariableReference': return { kind, arguments: [], variableId: '' };
    default: return { kind: 'Apply', arguments: [], functionId: 'urn:oasis:names:tc:xacml:1.0:function:and' };
  }
}

export const newEffectExpression = (effect: 'Permit' | 'Deny' = 'Permit'): XacmlEffectExpression =>
  ({ id: '', effect, assignments: [] });

export const newRule = (): XacmlRule =>
  ({ ruleId: newRuleId(), effect: 'Permit', target: emptyTarget(), obligations: [], advice: [] });

export const newVariable = (): XacmlVariableDefinition => ({ variableId: newVariableId(), expression: newExpression('Value') });

export const newPolicy = (): XacmlPolicy => ({
  policyId: newPolicyId(), version: '1.0', ruleCombiningAlgId: RULE_DENY_OVERRIDES, target: emptyTarget(),
  variables: [], rules: [newRule()], obligations: [], advice: [],
});

export const newPolicySet = (): XacmlPolicySet => ({
  policySetId: newPolicySetId(), version: '1.0', policyCombiningAlgId: POLICY_DENY_OVERRIDES, target: emptyTarget(),
  children: [], obligations: [], advice: [],
});

export const newDocument = (kind: XacmlDocumentKind): XacmlDocument =>
  kind === 'Policy' ? { kind, policy: newPolicy() } : { kind, policySet: newPolicySet() };

export function newChild(kind: XacmlPolicySetChild['kind']): XacmlPolicySetChild {
  switch (kind) {
    case 'Policy': return { kind, policy: newPolicy() };
    case 'PolicySet': return { kind, policySet: newPolicySet() };
    default: return { kind, reference: { id: '' } };
  }
}

/** The document's own id, version and description. */
export function documentInfo(document: XacmlDocument) {
  const p = document.kind === 'Policy' ? document.policy : document.policySet;
  const id = document.kind === 'Policy' ? document.policy?.policyId : document.policySet?.policySetId;
  return { id: id ?? '', version: p?.version ?? '1.0', description: p?.description };
}

/** Fills in the lists the API may leave out, so the editor never meets undefined. */
export function normalizeDocument(d: XacmlDocument): XacmlDocument {
  if (d.kind === 'PolicySet') return { kind: 'PolicySet', policySet: normalizePolicySet(d.policySet ?? newPolicySet()) };
  return { kind: 'Policy', policy: normalizePolicy(d.policy ?? newPolicy()) };
}

export function normalizePolicy(p: XacmlPolicy): XacmlPolicy {
  return {
    ...p, version: p.version ?? '1.0', target: normalizeTarget(p.target), variables: p.variables ?? [],
    rules: (p.rules ?? []).map(normalizeRule), obligations: p.obligations ?? [], advice: p.advice ?? [],
  };
}

export function normalizePolicySet(s: XacmlPolicySet): XacmlPolicySet {
  return {
    ...s, version: s.version ?? '1.0', target: normalizeTarget(s.target), obligations: s.obligations ?? [], advice: s.advice ?? [],
    children: (s.children ?? []).map(c => ({
      ...c,
      policy: c.policy ? normalizePolicy(c.policy) : undefined,
      policySet: c.policySet ? normalizePolicySet(c.policySet) : undefined,
    })),
  };
}

export function normalizeRule(r: XacmlRule): XacmlRule {
  return { ...r, target: normalizeTarget(r.target), obligations: r.obligations ?? [], advice: r.advice ?? [] };
}

export function normalizeTarget(t?: XacmlTarget): XacmlTarget {
  return { ...(t ?? {}), anyOf: (t?.anyOf ?? []).map(a => ({ ...a, allOf: (a.allOf ?? []).map(all => ({ matches: all.matches ?? [] })) })) };
}

// ── Lists ──────────────────────────────────────────────────────────────────────────────────────

export const replaceAt = <T,>(list: T[], index: number, item: T): T[] => list.map((x, i) => (i === index ? item : x));
export const removeAt = <T,>(list: T[], index: number): T[] => list.filter((_, i) => i !== index);
export function move<T>(list: T[], index: number, delta: number): T[] {
  const to = index + delta;
  if (to < 0 || to >= list.length) return list;
  const copy = [...list];
  [copy[index], copy[to]] = [copy[to], copy[index]];
  return copy;
}

// ── Catalog lookups ────────────────────────────────────────────────────────────────────────────

export function shortType(catalog: XacmlCatalog | null, id: string): string {
  return catalog?.dataTypes.find(t => t.id === id)?.shortName ?? id.replace(XS, '');
}

export function categoryLabel(catalog: XacmlCatalog | null, id: string): string {
  return catalog?.categories.find(c => c.id === id)?.label ?? id;
}

/** Functions a Match may use: two single-value arguments (value first, attribute second) giving a boolean. */
export function matchFunctions(catalog: XacmlCatalog | null): XacmlFunctionInfo[] {
  return (catalog?.functions ?? []).filter(f => f.isPredicate && !f.higherOrder && !f.variadic
    && f.parameters.length === 2 && f.parameters.every(p => !p.isBag && !p.isFunction));
}

export function functionLabel(catalog: XacmlCatalog | null, id?: string): string {
  if (!id) return '';
  return catalog?.functions.find(f => f.id === id)?.name ?? id.substring(id.lastIndexOf(':') + 1);
}
