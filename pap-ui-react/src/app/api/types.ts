// API DTO types — mirror the pap-api-java DTOs

export interface DomainRoleDto {
  domainId: string;
  roles: string[];
}

export interface UserDto {
  id: string;
  username: string;
  email?: string;
  userType: 'local' | 'email';
  status: 'active' | 'inactive';
  domainRoles: DomainRoleDto[];
  defaultDomainId?: string;
  createdById?: string;
  lastModifiedById?: string;
  createdAt: string;
  lastModifiedAt: string;
}

export interface AuthResponse {
  accessToken: string;
  refreshToken: string;
  expiresAt: string;
  user: UserSummaryDto;
  currentDomainId?: string;
}

export interface UserSummaryDto {
  id: string;
  username: string;
  email?: string;
  userType: string;
  defaultDomainId?: string;
  domainRoles: DomainRoleDto[];
}

export interface RoleDto {
  id: string;
  name: string;
  description: string;
  isSystemRole: boolean;
  permissions: string[];
  createdById?: string;
  lastModifiedById?: string;
  createdAt: string;
  lastModifiedAt: string;
}

export interface DomainDto {
  id: string;
  name: string;
  description: string;
  status: 'active' | 'inactive';
  createdById?: string;
  lastModifiedById?: string;
  createdAt: string;
  lastModifiedAt: string;
}

export * from './xacmlTypes';
import type { XacmlDocument, XacmlRule, XacmlTarget, XacmlDesignator, XacmlAttributeValue, XacmlMatch, XacmlAnyOf, SharedComponentKind, XacmlResultNote } from './xacmlTypes';

export interface PolicyDto {
  id: string;
  name: string;
  description: string;
  /** The XACML 3.0 Policy or PolicySet. */
  document: XacmlDocument;
  createdById?: string;
  lastModifiedById?: string;
  createdAt: string;
  lastModifiedAt: string;
}

export interface ImportPolicyResult {
  policy: PolicyDto;
  replaced: boolean;
  warnings: string[];
}

interface SharedItemAudit {
  id: string;
  name: string;
  description: string;
  usedByPolicies: string[];
  createdById?: string;
  lastModifiedById?: string;
  createdAt: string;
  lastModifiedAt: string;
}

export interface SharedRuleDto extends SharedItemAudit {
  category: string;
  effect: 'Permit' | 'Deny';
  rule: XacmlRule;
}

export interface SharedTargetDto extends SharedItemAudit {
  category: string;
  target: XacmlTarget;
}

export interface SharedComponentDto extends SharedItemAudit {
  kind: SharedComponentKind;
  attribute?: XacmlDesignator;
  value?: XacmlAttributeValue;
  match?: XacmlMatch;
  conditionGroup?: XacmlAnyOf;
}

export interface ScenarioDto {
  id: string;
  name: string;
  description: string;
  value: string;
  testCases: string[];
  createdById?: string;
  lastModifiedById?: string;
  createdAt: string;
  lastModifiedAt: string;
}

export type Decision = 'Permit' | 'Deny' | 'NotApplicable' | 'Indeterminate';

export interface TestResultDto {
  decision: Decision;
  matchedPolicies: string[];
  executedAt: string;
  statusCode?: string;
  statusMessage?: string;
  obligations: XacmlResultNote[];
  advice: XacmlResultNote[];
}

export interface TestCaseDto {
  id: string;
  name: string;
  description: string;
  policyId?: string;
  scenarioId?: string;
  inputData: string;
  result?: TestResultDto;
  createdById?: string;
  lastModifiedById?: string;
  createdAt: string;
  lastModifiedAt: string;
}

export interface AppSettingsDto {
  theme: string;
  colorScheme: string;
}

export interface PagedResult<T> {
  items: T[];
  totalCount: number;
  page: number;
  pageSize: number;
}
