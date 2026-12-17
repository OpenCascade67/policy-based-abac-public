// Validation issues and the XACML XML view of a draft.

import React, { useEffect, useState } from 'react';
import { Alert, AlertTitle, Box, Button, CircularProgress, Paper, Stack, Typography } from '@mui/material';
import { Refresh } from '@mui/icons-material';
import Editor from '@monaco-editor/react';
import type { XacmlIssue } from '../../api/types';
import { xacmlApi, type XmlPreviewRequest } from '../../api/xacml';
import { describeError } from './DocumentForms';

/** Errors block saving; warnings do not. */
export function IssuesList({ issues, title }: { issues: XacmlIssue[]; title?: string }) {
  if (issues.length === 0) return null;
  const errors = issues.filter(i => i.isError);
  const warnings = issues.filter(i => !i.isError);
  return (
    <Stack spacing={1}>
      {errors.length > 0 && (
        <Alert severity="error">
          <AlertTitle>{title ?? 'Fix these before saving'}</AlertTitle>
          <ul style={{ margin: 0, paddingLeft: 20 }}>
            {errors.map((i, n) => <li key={n}><code>{i.location}</code>: {i.message}</li>)}
          </ul>
        </Alert>
      )}
      {warnings.length > 0 && (
        <Alert severity="warning">
          <AlertTitle>Warnings</AlertTitle>
          <ul style={{ margin: 0, paddingLeft: 20 }}>
            {warnings.map((i, n) => <li key={n}><code>{i.location}</code>: {i.message}</li>)}
          </ul>
        </Alert>
      )}
    </Stack>
  );
}

/** The issues the server reported with a refused save, if it sent any. */
export function issuesOf(e: unknown): XacmlIssue[] {
  const details = (e as { details?: { issues?: XacmlIssue[] } })?.details;
  return Array.isArray(details?.issues) ? details!.issues! : [];
}

export function XmlEditor({ value, onChange, readOnly = true, height = 480 }: {
  value: string; onChange?: (v: string) => void; readOnly?: boolean; height?: number;
}) {
  return (
    <Paper variant="outlined">
      <Editor height={`${height}px`} defaultLanguage="xml" value={value}
        onChange={v => onChange?.(v ?? '')}
        options={{ readOnly, minimap: { enabled: false }, wordWrap: 'on', scrollBeyondLastLine: false }} />
    </Paper>
  );
}

/** The XACML XML of a draft rule, target, component or document (shared items written inline), read only. */
export function XmlPreview({ request, height }: { request: XmlPreviewRequest; height?: number }) {
  const [xml, setXml] = useState('');
  const [error, setError] = useState('');
  const [loading, setLoading] = useState(false);

  const load = async () => {
    setLoading(true);
    try { setXml(await xacmlApi.xml(request)); setError(''); }
    catch (e) { setError(describeError(e)); }
    finally { setLoading(false); }
  };

  // eslint-disable-next-line react-hooks/exhaustive-deps
  useEffect(() => { load(); }, []);

  return (
    <Stack spacing={1}>
      <Stack direction="row" alignItems="center" spacing={1}>
        <Typography variant="body2" color="text.secondary" sx={{ flex: 1 }}>
          XACML 3.0 XML. Shared items are written in place, marked so an import can link them again.
        </Typography>
        <Button size="small" startIcon={loading ? <CircularProgress size={14} /> : <Refresh />} onClick={load} disabled={loading}>
          Refresh
        </Button>
      </Stack>
      {error ? <Alert severity="error">{error}</Alert> : <Box><XmlEditor value={xml} height={height} /></Box>}
    </Stack>
  );
}
