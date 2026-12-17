import { apiRequest } from './client';
import type { PolicyDto, PagedResult, XacmlDocument, ImportPolicyResult } from './types';

export interface PolicyPayload {
  name: string;
  description: string;
  document: XacmlDocument;
}

export type ExportFormat = 'xml' | 'json' | 'md';

export const policiesApi = {
  getAll: (page = 0, pageSize = 10, search?: string) =>
    apiRequest<PagedResult<PolicyDto>>(
      `/api/policies?page=${page}&pageSize=${pageSize}${search ? `&search=${encodeURIComponent(search)}` : ''}`
    ),
  getById: (id: string) => apiRequest<PolicyDto>(`/api/policies/${id}`),
  create: (data: PolicyPayload) =>
    apiRequest<PolicyDto>('/api/policies', { method: 'POST', body: JSON.stringify(data) }),
  update: (id: string, data: PolicyPayload) =>
    apiRequest<PolicyDto>(`/api/policies/${id}`, { method: 'PUT', body: JSON.stringify(data) }),
  delete: (id: string) => apiRequest<void>(`/api/policies/${id}`, { method: 'DELETE' }),
  /** XACML 3.0 XML or PAP's JSON export; refused (409) for an existing id and version unless replace is set. */
  import: (data: { content: string; name?: string; replace: boolean }) =>
    apiRequest<ImportPolicyResult>('/api/policies/import', { method: 'POST', body: JSON.stringify(data) }),
  export: (id: string, format: ExportFormat) =>
    apiRequest<string>(`/api/policies/${id}/export/${format}`, { responseType: 'text' }),
};
