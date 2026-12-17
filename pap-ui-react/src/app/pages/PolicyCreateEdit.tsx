// Create or edit a XACML 3.0 policy or policy set: a form and an XML view of the same document.

import React, { useEffect, useState } from 'react';
import { useNavigate, useParams, useSearchParams } from 'react-router';
import {
  Alert, Box, Button, CircularProgress, Paper, Stack, Tab, Tabs, TextField, ToggleButton, ToggleButtonGroup, Typography,
} from '@mui/material';
import { ArrowBack, FactCheck, Save, Sync } from '@mui/icons-material';
import { policiesApi } from '../api/policies';
import { xacmlApi } from '../api/xacml';
import type { XacmlDocument, XacmlDocumentKind, XacmlIssue } from '../api/types';
import { XacmlDataProvider } from '../components/xacml/XacmlContext';
import { PolicyForm, PolicySetForm, describeError } from '../components/xacml/DocumentForms';
import { IssuesList, XmlEditor, issuesOf } from '../components/xacml/XacmlPanels';
import { newDocument, normalizeDocument } from '../components/xacml/model';

export default function PolicyCreateEdit() {
  return (
    <XacmlDataProvider withDocuments>
      <PolicyEditorPage />
    </XacmlDataProvider>
  );
}

function PolicyEditorPage() {
  const { policyId } = useParams();
  const [search] = useSearchParams();
  const navigate = useNavigate();
  const isEditMode = !!policyId;

  const [name, setName] = useState('');
  const [description, setDescription] = useState('');
  const [document, setDocument] = useState<XacmlDocument>(() =>
    newDocument(search.get('kind') === 'PolicySet' ? 'PolicySet' : 'Policy'));
  const [issues, setIssues] = useState<XacmlIssue[]>([]);
  const [error, setError] = useState('');
  const [notice, setNotice] = useState('');
  const [loading, setLoading] = useState(isEditMode);
  const [saving, setSaving] = useState(false);
  const [tab, setTab] = useState<'form' | 'xml'>('form');
  const [xml, setXml] = useState('');
  const [xmlDirty, setXmlDirty] = useState(false);
  const [xmlWarnings, setXmlWarnings] = useState<string[]>([]);

  useEffect(() => {
    if (!policyId) return;
    setLoading(true);
    policiesApi.getById(policyId)
      .then(p => { setName(p.name); setDescription(p.description); setDocument(normalizeDocument(p.document)); })
      .catch(() => setError('Policy not found'))
      .finally(() => setLoading(false));
  }, [policyId]);

  const isSet = document.kind === 'PolicySet';
  const noun = isSet ? 'Policy Set' : 'Policy';

  const switchKind = (kind: XacmlDocumentKind | null) => {
    if (!kind || kind === document.kind) return;
    setDocument(newDocument(kind));
    setIssues([]);
  };

  const showXml = async () => {
    setTab('xml');
    setXmlWarnings([]);
    try { setXml(await xacmlApi.xml({ document })); setXmlDirty(false); }
    catch (e) { setError(describeError(e)); }
  };

  const applyXml = async () => {
    try {
      const result = await xacmlApi.parse(xml);
      if (!isEditMode || result.document.kind === document.kind) {
        setDocument(normalizeDocument(result.document));
        setXmlDirty(false);
        setXmlWarnings(result.warnings);
        setNotice('The XML was applied to the form.');
      } else {
        setError(`This is a ${document.kind === 'Policy' ? 'policy' : 'policy set'}; the XML must be one too.`);
      }
    } catch (e) {
      setError(describeError(e));
    }
  };

  const validate = async () => {
    try {
      const found = await xacmlApi.validate(document);
      setIssues(found);
      setNotice(found.length === 0 ? 'No problems found.' : '');
    } catch (e) { setError(describeError(e)); }
  };

  const handleSave = async () => {
    if (!name.trim()) { setError(`${noun} name is required`); return; }
    if (tab === 'xml' && xmlDirty) { setError('Apply the XML to the form, or discard it by switching back, before saving.'); return; }
    setSaving(true);
    setError('');
    try {
      const payload = { name, description, document };
      if (isEditMode) await policiesApi.update(policyId!, payload);
      else await policiesApi.create(payload);
      navigate('/policies');
    } catch (e) {
      setIssues(issuesOf(e));
      setError(describeError(e));
      setSaving(false);
    }
  };

  if (loading) {
    return <Box sx={{ display: 'flex', justifyContent: 'center', mt: 4 }}><CircularProgress /></Box>;
  }

  return (
    <Box>
      <Button startIcon={<ArrowBack />} onClick={() => navigate('/policies')} sx={{ mb: 2 }}>Back to Policies</Button>

      <Typography variant="h4" gutterBottom sx={{ fontWeight: 600 }}>
        {isEditMode ? `Edit ${noun}` : `Create ${noun}`}
      </Typography>
      <Typography variant="body2" color="text.secondary" sx={{ mb: 3 }}>
        {isSet
          ? 'A XACML 3.0 policy set combines policies and other policy sets, defined here or referred to by id and version.'
          : 'A XACML 3.0 policy: a target, rules (defined here or from the Shared Library), obligations and advice.'}
      </Typography>

      {error && <Alert severity="error" sx={{ mb: 2 }} onClose={() => setError('')}>{error}</Alert>}
      {notice && <Alert severity="success" sx={{ mb: 2 }} onClose={() => setNotice('')}>{notice}</Alert>}
      <Box sx={{ mb: issues.length ? 2 : 0 }}><IssuesList issues={issues} /></Box>

      <Stack spacing={3}>
        <Paper sx={{ p: 3 }}>
          <Stack spacing={2}>
            {!isEditMode && (
              <ToggleButtonGroup exclusive size="small" value={document.kind} onChange={(_, k) => switchKind(k)}>
                <ToggleButton value="Policy">Policy</ToggleButton>
                <ToggleButton value="PolicySet">Policy set</ToggleButton>
              </ToggleButtonGroup>
            )}
            <TextField label={`${noun} name`} value={name} onChange={e => setName(e.target.value)} fullWidth required
              helperText="The name the PAP shows; the XACML id is set below." />
            <TextField label="Description" value={description} onChange={e => setDescription(e.target.value)} fullWidth multiline rows={2} />
          </Stack>
        </Paper>

        <Paper sx={{ p: 3 }}>
          <Tabs value={tab} onChange={(_, v) => (v === 'xml' ? showXml() : setTab('form'))} sx={{ mb: 2 }}>
            <Tab value="form" label="Form" />
            <Tab value="xml" label="XML" />
          </Tabs>
          {tab === 'form' ? (
            isSet
              ? <PolicySetForm policySet={document.policySet!} onChange={policySet => setDocument({ kind: 'PolicySet', policySet })} />
              : <PolicyForm policy={document.policy!} onChange={policy => setDocument({ kind: 'Policy', policy })} />
          ) : (
            <Stack spacing={1.5}>
              <Typography variant="body2" color="text.secondary">
                Edit the XACML 3.0 XML and apply it to the form, or switch back to the form to discard the changes.
              </Typography>
              {xmlWarnings.length > 0 && (
                <Alert severity="warning"><ul style={{ margin: 0, paddingLeft: 20 }}>{xmlWarnings.map((w, i) => <li key={i}>{w}</li>)}</ul></Alert>
              )}
              <XmlEditor value={xml} readOnly={false} height={560} onChange={v => { setXml(v); setXmlDirty(true); }} />
              <Box>
                <Button variant="outlined" startIcon={<Sync />} disabled={!xmlDirty} onClick={applyXml}>Apply XML to form</Button>
              </Box>
            </Stack>
          )}
        </Paper>

        <Box sx={{ display: 'flex', gap: 2, justifyContent: 'flex-end' }}>
          <Button variant="outlined" onClick={() => navigate('/policies')} disabled={saving}>Cancel</Button>
          <Button variant="outlined" startIcon={<FactCheck />} onClick={validate} disabled={saving}>Validate</Button>
          <Button variant="contained" startIcon={saving ? <CircularProgress size={20} color="inherit" /> : <Save />}
            onClick={handleSave} disabled={saving}>
            {saving ? 'Saving...' : isEditMode ? `Update ${noun}` : `Create ${noun}`}
          </Button>
        </Box>
      </Stack>
    </Box>
  );
}
