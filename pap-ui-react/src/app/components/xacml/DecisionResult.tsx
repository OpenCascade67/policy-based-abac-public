// The outcome of a test run: decision, status, deciding policies, obligations, advice and the XACML response.

import React from 'react';
import {
  Accordion, AccordionDetails, AccordionSummary, Alert, Box, Chip, Stack, Table, TableBody, TableCell, TableHead,
  TableRow, Typography,
} from '@mui/material';
import { ExpandMore } from '@mui/icons-material';
import { format } from 'date-fns';
import type { RunTestCaseResponse } from '../../api/testCases';
import type { XacmlResultNote } from '../../api/types';
import { XmlEditor } from './XacmlPanels';

const SEVERITY = { Permit: 'success', Deny: 'error', NotApplicable: 'info', Indeterminate: 'warning' } as const;
const OK = 'urn:oasis:names:tc:xacml:1.0:status:ok';

const short = (urn?: string) => (urn ? urn.substring(urn.lastIndexOf(':') + 1) : '');

function Notes({ title, notes }: { title: string; notes: XacmlResultNote[] }) {
  if (notes.length === 0) return null;
  return (
    <Box>
      <Typography variant="subtitle2" gutterBottom>{title}</Typography>
      <Stack spacing={1}>
        {notes.map((n, i) => (
          <Box key={i} sx={{ border: 1, borderColor: 'divider', borderRadius: 1, p: 1 }}>
            <Typography variant="body2" sx={{ fontFamily: 'monospace', wordBreak: 'break-all', mb: n.assignments.length ? 1 : 0 }}>
              {n.id}
            </Typography>
            {n.assignments.length > 0 && (
              <Table size="small">
                <TableHead>
                  <TableRow><TableCell>Attribute</TableCell><TableCell>Value</TableCell><TableCell>Type</TableCell></TableRow>
                </TableHead>
                <TableBody>
                  {n.assignments.map((a, j) => (
                    <TableRow key={j}>
                      <TableCell sx={{ wordBreak: 'break-all' }}>{a.attributeId}</TableCell>
                      <TableCell sx={{ wordBreak: 'break-all' }}>{a.value}</TableCell>
                      <TableCell>{short(a.dataType).replace(/^.*#/, '')}</TableCell>
                    </TableRow>
                  ))}
                </TableBody>
              </Table>
            )}
          </Box>
        ))}
      </Stack>
    </Box>
  );
}

export function DecisionResult({ result }: { result: RunTestCaseResponse }) {
  const status = result.statusCode && result.statusCode !== OK ? short(result.statusCode) : '';
  return (
    <Stack spacing={2} sx={{ mt: 2 }}>
      <Alert severity={SEVERITY[result.decision] ?? 'warning'}>
        <Typography variant="subtitle2" gutterBottom>Decision: {result.decision}</Typography>
        {status && (
          <Typography variant="body2">Status: {status}{result.statusMessage ? ` - ${result.statusMessage}` : ''}</Typography>
        )}
        <Typography variant="body2">Deciding policies: {result.matchedPolicies.join(', ') || 'None'}</Typography>
        <Stack direction="row" spacing={1} alignItems="center" sx={{ mt: 0.5 }}>
          {result.requestFormat && <Chip size="small" variant="outlined" label={`Request read as ${result.requestFormat}`} />}
          <Typography variant="caption" color="text.secondary">Executed at {format(new Date(result.executedAt), 'PPpp')}</Typography>
        </Stack>
      </Alert>
      <Notes title="Obligations" notes={result.obligations ?? []} />
      <Notes title="Advice" notes={result.advice ?? []} />
      {result.responseXml && (
        <Accordion variant="outlined" disableGutters>
          <AccordionSummary expandIcon={<ExpandMore />}><Typography variant="subtitle2">XACML response</Typography></AccordionSummary>
          <AccordionDetails><XmlEditor value={result.responseXml} height={260} /></AccordionDetails>
        </Accordion>
      )}
    </Stack>
  );
}
