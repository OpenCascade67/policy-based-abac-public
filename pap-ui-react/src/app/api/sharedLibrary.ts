import { apiRequest } from './client';
import type {
  SharedRuleDto, SharedTargetDto, SharedComponentDto, SharedComponentKind,
  XacmlRule, XacmlTarget, XacmlDesignator, XacmlAttributeValue, XacmlMatch, XacmlAnyOf,
} from './types';

export interface SharedRulePayload { name: string; description: string; category: string; rule: XacmlRule }
export interface SharedTargetPayload { name: string; description: string; category: string; target: XacmlTarget }
export interface SharedComponentPayload {
  kind: SharedComponentKind;
  name: string;
  description: string;
  attribute?: XacmlDesignator;
  value?: XacmlAttributeValue;
  match?: XacmlMatch;
  conditionGroup?: XacmlAnyOf;
}

const json = (method: string, data: unknown) => ({ method, body: JSON.stringify(data) });

export const sharedRulesApi = {
  getAll: () => apiRequest<SharedRuleDto[]>('/api/shared-rules'),
  create: (data: SharedRulePayload) => apiRequest<SharedRuleDto>('/api/shared-rules', json('POST', data)),
  update: (id: string, data: SharedRulePayload) => apiRequest<SharedRuleDto>(`/api/shared-rules/${id}`, json('PUT', data)),
  delete: (id: string) => apiRequest<void>(`/api/shared-rules/${id}`, { method: 'DELETE' }),
};

export const sharedTargetsApi = {
  getAll: () => apiRequest<SharedTargetDto[]>('/api/shared-targets'),
  create: (data: SharedTargetPayload) => apiRequest<SharedTargetDto>('/api/shared-targets', json('POST', data)),
  update: (id: string, data: SharedTargetPayload) => apiRequest<SharedTargetDto>(`/api/shared-targets/${id}`, json('PUT', data)),
  delete: (id: string) => apiRequest<void>(`/api/shared-targets/${id}`, { method: 'DELETE' }),
};

export const sharedComponentsApi = {
  getAll: (kind?: SharedComponentKind) =>
    apiRequest<SharedComponentDto[]>(`/api/shared-components${kind ? `?kind=${kind}` : ''}`),
  create: (data: SharedComponentPayload) => apiRequest<SharedComponentDto>('/api/shared-components', json('POST', data)),
  /** The stored kind is kept. */
  update: (id: string, data: SharedComponentPayload) =>
    apiRequest<SharedComponentDto>(`/api/shared-components/${id}`, json('PUT', data)),
  /** Refused (409) while another component uses it. */
  delete: (id: string) => apiRequest<void>(`/api/shared-components/${id}`, { method: 'DELETE' }),
};
