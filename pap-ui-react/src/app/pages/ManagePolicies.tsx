// Manage XACML 3.0 policies and policy sets: list, import, export (XML, JSON, Markdown) and delete.

import React, { useState, useEffect, useCallback, useRef } from 'react';
import {
  Box, Typography, Button, Paper, Table, TableBody, TableCell, TableContainer, TableHead, TableRow,
  IconButton, TextField, InputAdornment, TablePagination, Menu, MenuItem, ListItemIcon, ListItemText,
  CircularProgress, Alert, Chip, Dialog, DialogTitle, DialogContent, DialogActions, FormControlLabel,
  Checkbox, Stack, Tooltip,
} from '@mui/material';
import { Add, Edit, Delete, Search, Download, MoreVert, UploadFile, AccountTree } from '@mui/icons-material';
import { useNavigate } from 'react-router';
import { format } from 'date-fns';
import { policiesApi, type ExportFormat } from '../api/policies';
import { ApiError } from '../api/client';
import type { PolicyDto, XacmlIssue } from '../api/types';
import { documentInfo } from '../components/xacml/model';
import { describeError } from '../components/xacml/DocumentForms';
import { IssuesList, issuesOf } from '../components/xacml/XacmlPanels';

const EXPORTS: { format: ExportFormat; label: string; mime: string }[] = [
  { format: 'xml', label: 'XACML 3.0 XML', mime: 'application/xml' },
  { format: 'json', label: 'JSON (PAP export)', mime: 'application/json' },
  { format: 'md', label: 'Markdown (plain-language description)', mime: 'text/markdown' },
];

function childCount(policy: PolicyDto): string {
  const d = policy.document;
  if (d.kind === 'PolicySet') {
    const n = d.policySet?.children?.length ?? 0;
    return `${n} ${n === 1 ? 'child' : 'children'}`;
  }
  const n = d.policy?.rules?.length ?? 0;
  return `${n} ${n === 1 ? 'rule' : 'rules'}`;
}

export default function ManagePolicies() {
  const [policies, setPolicies] = useState<PolicyDto[]>([]);
  const [totalCount, setTotalCount] = useState(0);
  const [searchQuery, setSearchQuery] = useState('');
  const [page, setPage] = useState(0);
  const [rowsPerPage, setRowsPerPage] = useState(10);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [notice, setNotice] = useState('');
  const [createAnchor, setCreateAnchor] = useState<null | HTMLElement>(null);
  const [exportMenuAnchor, setExportMenuAnchor] = useState<null | HTMLElement>(null);
  const [selectedPolicy, setSelectedPolicy] = useState<PolicyDto | null>(null);
  const [importOpen, setImportOpen] = useState(false);
  const navigate = useNavigate();

  const loadPolicies = useCallback(async () => {
    setLoading(true);
    try {
      const result = await policiesApi.getAll(page, rowsPerPage, searchQuery || undefined);
      setPolicies(result.items);
      setTotalCount(result.totalCount);
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Failed to load policies');
    } finally {
      setLoading(false);
    }
  }, [page, rowsPerPage, searchQuery]);

  useEffect(() => { loadPolicies(); }, [loadPolicies]);

  const handleDelete = async (policy: PolicyDto) => {
    if (!window.confirm(`Delete "${policy.name}"?`)) return;
    try {
      await policiesApi.delete(policy.id);
      await loadPolicies();
    } catch (err) {
      setError(describeError(err));
    }
  };

  const closeExportMenu = () => { setExportMenuAnchor(null); setSelectedPolicy(null); };

  const handleExport = async (fmt: ExportFormat) => {
    if (!selectedPolicy) return;
    const policy = selectedPolicy;
    closeExportMenu();
    try {
      const content = await policiesApi.export(policy.id, fmt);
      const mime = EXPORTS.find(x => x.format === fmt)!.mime;
      const url = window.URL.createObjectURL(new Blob([content], { type: mime }));
      const link = document.createElement('a');
      link.href = url;
      link.download = `${policy.name.replace(/[^\w.-]+/g, '_')}.${fmt}`;
      document.body.appendChild(link);
      link.click();
      document.body.removeChild(link);
      window.URL.revokeObjectURL(url);
    } catch (err) {
      setError(describeError(err));
    }
  };

  return (
    <Box>
      <Box sx={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', mb: 3, gap: 2 }}>
        <Box>
          <Typography variant="h4" gutterBottom sx={{ fontWeight: 600 }}>Manage Access Control Policies</Typography>
          <Typography variant="body2" color="text.secondary">
            XACML 3.0 policies and policy sets. Policies the PDP evaluates together are those no policy set refers to.
          </Typography>
        </Box>
        <Stack direction="row" spacing={1}>
          <Button variant="outlined" startIcon={<UploadFile />} onClick={() => setImportOpen(true)}>Import</Button>
          <Button variant="contained" startIcon={<Add />} onClick={e => setCreateAnchor(e.currentTarget)}>Create</Button>
        </Stack>
      </Box>

      {error && <Alert severity="error" sx={{ mb: 2 }} onClose={() => setError('')}>{error}</Alert>}
      {notice && <Alert severity="success" sx={{ mb: 2 }} onClose={() => setNotice('')}>{notice}</Alert>}

      <Paper sx={{ p: 2, mb: 2 }}>
        <TextField
          fullWidth
          placeholder="Search policies by name..."
          value={searchQuery}
          onChange={e => { setSearchQuery(e.target.value); setPage(0); }}
          slotProps={{ input: { startAdornment: <InputAdornment position="start"><Search /></InputAdornment> } }}
        />
      </Paper>

      <TableContainer component={Paper}>
        <Table>
          <TableHead>
            <TableRow>
              <TableCell>Name</TableCell>
              <TableCell>Kind</TableCell>
              <TableCell>XACML id / version</TableCell>
              <TableCell>Contents</TableCell>
              <TableCell>Last Modified</TableCell>
              <TableCell align="right">Actions</TableCell>
            </TableRow>
          </TableHead>
          <TableBody>
            {loading ? (
              <TableRow>
                <TableCell colSpan={6} align="center" sx={{ py: 4 }}><CircularProgress size={32} /></TableCell>
              </TableRow>
            ) : policies.map(policy => {
              const info = documentInfo(policy.document);
              const isSet = policy.document.kind === 'PolicySet';
              return (
                <TableRow key={policy.id} hover>
                  <TableCell>
                    <Typography variant="body2" sx={{ fontWeight: 600 }}>{policy.name}</Typography>
                    {policy.description && (
                      <Typography variant="caption" color="text.secondary">{policy.description}</Typography>
                    )}
                  </TableCell>
                  <TableCell>
                    <Chip size="small" variant="outlined" color={isSet ? 'secondary' : 'primary'}
                      icon={isSet ? <AccountTree /> : undefined} label={isSet ? 'Policy set' : 'Policy'} />
                  </TableCell>
                  <TableCell>
                    <Typography variant="body2" sx={{ fontFamily: 'monospace', wordBreak: 'break-all' }}>{info.id}</Typography>
                    <Typography variant="caption" color="text.secondary">v{info.version}</Typography>
                  </TableCell>
                  <TableCell>{childCount(policy)}</TableCell>
                  <TableCell>{format(new Date(policy.lastModifiedAt), 'PP')}</TableCell>
                  <TableCell align="right" sx={{ whiteSpace: 'nowrap' }}>
                    <Tooltip title="Edit">
                      <IconButton size="small" onClick={() => navigate(`/policies/edit/${policy.id}`)} aria-label="edit policy">
                        <Edit fontSize="small" />
                      </IconButton>
                    </Tooltip>
                    <Tooltip title="Delete">
                      <IconButton size="small" onClick={() => handleDelete(policy)} aria-label="delete policy">
                        <Delete fontSize="small" />
                      </IconButton>
                    </Tooltip>
                    <Tooltip title="Export">
                      <IconButton size="small" aria-label="export policy"
                        onClick={e => { setExportMenuAnchor(e.currentTarget); setSelectedPolicy(policy); }}>
                        <MoreVert fontSize="small" />
                      </IconButton>
                    </Tooltip>
                  </TableCell>
                </TableRow>
              );
            })}
          </TableBody>
        </Table>
        <TablePagination
          component="div"
          count={totalCount}
          page={page}
          onPageChange={(_, newPage) => setPage(newPage)}
          rowsPerPage={rowsPerPage}
          onRowsPerPageChange={e => { setRowsPerPage(parseInt(e.target.value, 10)); setPage(0); }}
        />
      </TableContainer>

      {!loading && policies.length === 0 && (
        <Box sx={{ textAlign: 'center', py: 4 }}>
          <Typography variant="body1" color="text.secondary">
            {searchQuery ? 'No policies match your search' : 'No policies created yet'}
          </Typography>
        </Box>
      )}

      <Menu anchorEl={createAnchor} open={Boolean(createAnchor)} onClose={() => setCreateAnchor(null)}>
        <MenuItem onClick={() => navigate('/policies/create?kind=Policy')}>
          <ListItemText primary="Policy" secondary="Rules with a combining algorithm" />
        </MenuItem>
        <MenuItem onClick={() => navigate('/policies/create?kind=PolicySet')}>
          <ListItemText primary="Policy set" secondary="Policies and policy sets, inline or by reference" />
        </MenuItem>
      </Menu>

      <Menu anchorEl={exportMenuAnchor} open={Boolean(exportMenuAnchor)} onClose={closeExportMenu}>
        {EXPORTS.map(x => (
          <MenuItem key={x.format} onClick={() => handleExport(x.format)}>
            <ListItemIcon><Download /></ListItemIcon>
            <ListItemText>{x.label}</ListItemText>
          </MenuItem>
        ))}
      </Menu>

      {importOpen && (
        <ImportDialog
          onClose={() => setImportOpen(false)}
          onImported={(message) => { setImportOpen(false); setNotice(message); loadPolicies(); }}
        />
      )}
    </Box>
  );
}

/** Imports XACML 3.0 XML or a PAP JSON export, offering to replace a document with the same id and version. */
function ImportDialog({ onClose, onImported }: { onClose: () => void; onImported: (message: string) => void }) {
  const [content, setContent] = useState('');
  const [fileName, setFileName] = useState('');
  const [name, setName] = useState('');
  const [replace, setReplace] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [issues, setIssues] = useState<XacmlIssue[]>([]);
  const [conflict, setConflict] = useState(false);
  const [warnings, setWarnings] = useState<string[]>([]);
  const [doneMessage, setDoneMessage] = useState('');
  const fileInput = useRef<HTMLInputElement>(null);

  const pickFile = async (file?: File) => {
    if (!file) return;
    setFileName(file.name);
    setContent(await file.text());
    setError(''); setIssues([]); setConflict(false);
  };

  const submit = async () => {
    setBusy(true);
    setError(''); setIssues([]); setConflict(false);
    try {
      const result = await policiesApi.import({ content, name: name.trim() || undefined, replace });
      const message = `${result.replaced ? 'Replaced' : 'Imported'} "${result.policy.name}".`;
      if (result.warnings.length) { setWarnings(result.warnings); setDoneMessage(message); }
      else onImported(message);
    } catch (e) {
      setConflict(e instanceof ApiError && e.status === 409);
      setIssues(issuesOf(e));
      setError(describeError(e));
    } finally {
      setBusy(false);
    }
  };

  if (doneMessage) {
    return (
      <Dialog open onClose={() => onImported(doneMessage)} maxWidth="sm" fullWidth>
        <DialogTitle>Imported with warnings</DialogTitle>
        <DialogContent>
          <Alert severity="success" sx={{ mb: 2 }}>{doneMessage}</Alert>
          <Alert severity="warning">
            <ul style={{ margin: 0, paddingLeft: 20 }}>{warnings.map((w, i) => <li key={i}>{w}</li>)}</ul>
          </Alert>
        </DialogContent>
        <DialogActions><Button variant="contained" onClick={() => onImported(doneMessage)}>Done</Button></DialogActions>
      </Dialog>
    );
  }

  return (
    <Dialog open onClose={busy ? undefined : onClose} maxWidth="md" fullWidth>
      <DialogTitle>Import a policy or policy set</DialogTitle>
      <DialogContent>
        <Stack spacing={2} sx={{ pt: 1 }}>
          <Typography variant="body2" color="text.secondary">
            XACML 3.0 XML (a &lt;Policy&gt; or &lt;PolicySet&gt;) or a JSON file exported from the PAP.
            Shared items are linked again when they come from this library.
          </Typography>
          <Box>
            <input ref={fileInput} type="file" accept=".xml,.json,application/xml,application/json" hidden
              onChange={e => pickFile(e.target.files?.[0])} />
            <Button variant="outlined" startIcon={<UploadFile />} onClick={() => fileInput.current?.click()}>Choose file</Button>
            {fileName && <Typography component="span" variant="body2" sx={{ ml: 2 }}>{fileName}</Typography>}
          </Box>
          <TextField label="Or paste the content" multiline minRows={8} maxRows={18} fullWidth value={content}
            onChange={e => { setContent(e.target.value); setFileName(''); }}
            slotProps={{ input: { sx: { fontFamily: 'monospace', fontSize: 13 } } }} />
          <TextField label="Name (optional)" value={name} onChange={e => setName(e.target.value)} fullWidth
            helperText="Defaults to the existing name, else the description, else the XACML id." />
          <FormControlLabel control={<Checkbox checked={replace} onChange={e => setReplace(e.target.checked)} />}
            label="Replace a stored document with the same id and version" />
          {error && (
            <Alert severity="error" action={conflict && !replace ? (
              <Button color="inherit" size="small" onClick={() => setReplace(true)}>Replace it</Button>
            ) : undefined}>{error}</Alert>
          )}
          <IssuesList issues={issues} />
        </Stack>
      </DialogContent>
      <DialogActions>
        <Button onClick={onClose} disabled={busy}>Cancel</Button>
        <Button variant="contained" onClick={submit} disabled={busy || !content.trim()}
          startIcon={busy ? <CircularProgress size={18} color="inherit" /> : undefined}>
          {replace ? 'Import and replace' : 'Import'}
        </Button>
      </DialogActions>
    </Dialog>
  );
}
