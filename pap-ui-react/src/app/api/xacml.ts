import { apiRequest } from './client';
import type { XacmlCatalog, XacmlDocument, XacmlIssue, XacmlRule, XacmlTarget } from './types';
import type { SharedComponentPayload } from './sharedLibrary';

export interface XmlPreviewRequest {
  document?: XacmlDocument;
  rule?: XacmlRule;
  target?: XacmlTarget;
  component?: SharedComponentPayload;
}

export const xacmlApi = {
  catalog: () => apiRequest<XacmlCatalog>('/api/xacml/catalog'),
  validate: (document: XacmlDocument) =>
    apiRequest<XacmlIssue[]>('/api/xacml/validate', { method: 'POST', body: JSON.stringify({ document }) }),
  /** XACML 3.0 XML of a draft; shared items are written inline. */
  xml: (request: XmlPreviewRequest) =>
    apiRequest<{ xml: string }>('/api/xacml/xml', { method: 'POST', body: JSON.stringify(request) }).then(r => r.xml),
  /** Reads XACML XML of a Policy or PolicySet into the editor's model. */
  parse: (content: string) =>
    apiRequest<{ document: XacmlDocument; warnings: string[] }>('/api/xacml/parse', { method: 'POST', body: JSON.stringify({ content }) }),
};
