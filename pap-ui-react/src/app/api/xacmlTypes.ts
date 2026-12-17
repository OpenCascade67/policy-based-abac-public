// XACML 3.0 model as the PAP API sends it (enum values in PascalCase). Mirrors com.abac.xacml.model.

export type XacmlDocumentKind = 'Policy' | 'PolicySet';
export type XacmlEffect = 'Permit' | 'Deny';
export type XacmlChildKind = 'Policy' | 'PolicySet' | 'PolicyIdReference' | 'PolicySetIdReference';
export type XacmlExpressionKind = 'Apply' | 'Value' | 'Designator' | 'Function' | 'VariableReference';
export type SharedComponentKind = 'Attribute' | 'Value' | 'Match' | 'ConditionGroup';

export interface XacmlAttributeValue {
  sharedComponentId?: string;
  dataType: string;
  value: string;
  /** Several values: in a match one AllOf per value, in an expression a bag. */
  values?: string[];
}

export interface XacmlDesignator {
  sharedComponentId?: string;
  category: string;
  attributeId: string;
  dataType: string;
  issuer?: string;
  mustBePresent: boolean;
}

export interface XacmlMatch {
  sharedComponentId?: string;
  matchId: string;
  value: XacmlAttributeValue;
  designator: XacmlDesignator;
}

export interface XacmlAllOf {
  matches: XacmlMatch[];
}

export interface XacmlAnyOf {
  sharedComponentId?: string;
  allOf: XacmlAllOf[];
}

export interface XacmlTarget {
  sharedTargetId?: string;
  anyOf: XacmlAnyOf[];
}

export interface XacmlExpression {
  kind: XacmlExpressionKind;
  functionId?: string;
  arguments: XacmlExpression[];
  value?: XacmlAttributeValue;
  designator?: XacmlDesignator;
  variableId?: string;
  description?: string;
  sharedComponentId?: string;
}

export interface XacmlVariableDefinition {
  variableId: string;
  expression: XacmlExpression;
}

export interface XacmlAssignmentExpression {
  attributeId: string;
  category?: string;
  issuer?: string;
  expression: XacmlExpression;
}

/** An ObligationExpression or AdviceExpression. */
export interface XacmlEffectExpression {
  id: string;
  effect: XacmlEffect;
  assignments: XacmlAssignmentExpression[];
}

export interface XacmlRule {
  ruleId: string;
  effect: XacmlEffect;
  description?: string;
  target?: XacmlTarget;
  condition?: XacmlExpression;
  obligations: XacmlEffectExpression[];
  advice: XacmlEffectExpression[];
  /** A rule from the Shared Library; its content comes from there. */
  sharedRuleId?: string;
}

export interface XacmlPolicy {
  policyId: string;
  version: string;
  description?: string;
  ruleCombiningAlgId: string;
  target?: XacmlTarget;
  variables: XacmlVariableDefinition[];
  rules: XacmlRule[];
  obligations: XacmlEffectExpression[];
  advice: XacmlEffectExpression[];
}

export interface XacmlIdReference {
  id: string;
  version?: string;
  earliestVersion?: string;
  latestVersion?: string;
}

export interface XacmlPolicySetChild {
  kind: XacmlChildKind;
  policy?: XacmlPolicy;
  policySet?: XacmlPolicySet;
  reference?: XacmlIdReference;
}

export interface XacmlPolicySet {
  policySetId: string;
  version: string;
  description?: string;
  policyCombiningAlgId: string;
  target?: XacmlTarget;
  children: XacmlPolicySetChild[];
  obligations: XacmlEffectExpression[];
  advice: XacmlEffectExpression[];
}

export interface XacmlDocument {
  kind: XacmlDocumentKind;
  policy?: XacmlPolicy;
  policySet?: XacmlPolicySet;
}

/** A problem the validator found; an error blocks saving, a warning does not. */
export interface XacmlIssue {
  isError: boolean;
  location: string;
  message: string;
}

export interface XacmlResultAssignment {
  attributeId: string;
  category?: string;
  issuer?: string;
  dataType: string;
  value: string;
}

/** An obligation or advice in a decision. */
export interface XacmlResultNote {
  id: string;
  assignments: XacmlResultAssignment[];
}

// ── Catalog ────────────────────────────────────────────────────────────────────────────────────

export interface XacmlParam {
  dataType: string;
  isBag: boolean;
  isFunction: boolean;
}

export interface XacmlFunctionInfo {
  id: string;
  name: string;
  group: string;
  returnType: string;
  returnsBag: boolean;
  parameters: XacmlParam[];
  variadic: boolean;
  minArgs: number;
  maxArgs?: number;
  higherOrder: boolean;
  isPredicate: boolean;
  signature: string;
}

export interface XacmlAlgorithmName {
  id: string;
  label: string;
  help: string;
}

export interface XacmlCatalog {
  dataTypes: { id: string; shortName: string }[];
  categories: { id: string; shortName: string; label: string }[];
  functions: XacmlFunctionInfo[];
  ruleCombiningAlgorithms: XacmlAlgorithmName[];
  policyCombiningAlgorithms: XacmlAlgorithmName[];
  commonAttributes: string[];
}
