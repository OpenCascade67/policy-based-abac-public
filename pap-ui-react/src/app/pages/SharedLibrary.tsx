// Shared Library: rules, targets and components (attributes, values, matches, condition groups) that policies use
// by reference. Changing an item here changes every policy that uses it.

import React, { useMemo, useState } from 'react';
import {
  Alert, Box, Button, Chip, Dialog, DialogActions, DialogContent, DialogTitle, IconButton, Paper, Stack, Tab, Table,
  TableBody, TableCell, TableContainer, TableHead, TableRow, Tabs, TextField, Tooltip, Typography,
} from '@mui/material';
import { Add, Delete, Edit } from '@mui/icons-material';
import { format } from 'date-fns';
import type {
  SharedComponentDto, SharedComponentKind, SharedRuleDto, SharedTargetDto, XacmlAnyOf, XacmlAttributeValue,
  XacmlCatalog, XacmlDesignator, XacmlIssue, XacmlMatch, XacmlRule, XacmlTarget,
} from '../api/types';
import {
  sharedComponentsApi, sharedRulesApi, sharedTargetsApi, type SharedComponentPayload,
} from '../api/sharedLibrary';
import type { XmlPreviewRequest } from '../api/xacml';
import {
  ALL_KINDS, KIND_LABELS, XacmlDataProvider, XacmlScopeProvider, allowedKinds, useXacmlData,
} from '../components/xacml/XacmlContext';
import { RuleEditor, describeError } from '../components/xacml/DocumentForms';
import { ConditionGroupEditor, TargetEditor } from '../components/xacml/TargetEditor';
import { DesignatorEditor, MatchEditor, ValueEditor } from '../components/xacml/Fields';
import { IssuesList, XmlPreview, issuesOf } from '../components/xacml/XacmlPanels';
import {
  categoryLabel, emptyTarget, functionLabel, newAnyOf, newDesignator, newMatch, newRule, newValue, normalizeRule,
  normalizeTarget, shortType,
} from '../components/xacml/model';

type TabKey = 'rules' | 'targets' | SharedComponentKind;

const TABS: { key: TabKey; label: string; help: string }[] = [
  { key: 'rules', label: 'Rules', help: 'Whole rules (effect, target, condition, obligations and advice) policies include by reference.' },
  { key: 'targets', label: 'Targets', help: 'Targets a policy, policy set or rule can use instead of defining its own.' },
  { key: 'Attribute', label: KIND_LABELS.Attribute.many, help: 'Attribute designators: category, attribute id, data type and issuer.' },
  { key: 'Value', label: KIND_LABELS.Value.many, help: 'Attribute values, one or several, to compare attributes with.' },
  { key: 'Match', label: KIND_LABELS.Match.many, help: 'Matches: a function comparing a value with an attribute. May use shared attributes and values.' },
  { key: 'ConditionGroup', label: KIND_LABELS.ConditionGroup.many, help: 'Condition groups (XACML AnyOf): alternatives of matches. May use shared matches, attributes and values.' },
];

export default function SharedLibrary() {
  return (
    <XacmlDataProvider withDocuments>
      <SharedLibraryPage />
    </XacmlDataProvider>
  );
}

/** What the editor dialog holds: the item being made or changed, of any of the six kinds. */
type Draft =
  | { tab: 'rules'; id?: string; name: string; description: string; category: string; rule: XacmlRule }
  | { tab: 'targets'; id?: string; name: string; description: string; category: string; target: XacmlTarget }
  | { tab: SharedComponentKind; id?: string; name: string; description: string; component: SharedComponentPayload };

function newDraft(tab: TabKey): Draft {
  if (tab === 'rules') return { tab, name: '', description: '', category: '', rule: newRule() };
  if (tab === 'targets') return { tab, name: '', description: '', category: '', target: emptyTarget() };
  const component: SharedComponentPayload = { kind: tab, name: '', description: '' };
  if (tab === 'Attribute') component.attribute = newDesignator();
  if (tab === 'Value') component.value = newValue();
  if (tab === 'Match') component.match = newMatch();
  if (tab === 'ConditionGroup') component.conditionGroup = newAnyOf();
  return { tab, name: '', description: '', component };
}

function componentSummary(c: SharedComponentDto, catalog: XacmlCatalog | null): string {
  const value = (v?: XacmlAttributeValue) =>
    v ? (v.values?.length ? v.values.join(', ') : v.value) + ` (${shortType(catalog, v.dataType)})` : '';
  const attribute = (d?: XacmlDesignator) => (d ? `${categoryLabel(catalog, d.category)}: ${d.attributeId}` : '');
  switch (c.kind) {
    case 'Attribute': return attribute(c.attribute);
    case 'Value': return value(c.value);
    case 'Match': return c.match ? `${attribute(c.match.designator)} ${functionLabel(catalog, c.match.matchId)} ${value(c.match.value)}` : '';
    case 'ConditionGroup': {
      const n = c.conditionGroup?.allOf?.length ?? 0;
      return `${n} ${n === 1 ? 'alternative' : 'alternatives'}`;
    }
  }
}

function SharedLibraryPage() {
  const { sharedRules, sharedTargets, components, documents, catalog, reload } = useXacmlData();
  const [tab, setTab] = useState<TabKey>('rules');
  const [draft, setDraft] = useState<Draft | null>(null);
  const [error, setError] = useState('');
  const [notice, setNotice] = useState('');

  const policyName = (id: string) => documents.find(d => d.id === id)?.name ?? 'A policy';
  const current = TABS.find(t => t.key === tab)!;

  const rows = useMemo(() => {
    type Row = { id: string; name: string; description: string; detail: string; usedBy: string[]; modified: string; open: () => Draft };
    if (tab === 'rules') {
      return sharedRules.map<Row>((r: SharedRuleDto) => ({
        id: r.id, name: r.name, description: r.description, usedBy: r.usedByPolicies, modified: r.lastModifiedAt,
        detail: [r.effect, r.category].filter(Boolean).join(' · '),
        open: () => ({ tab: 'rules', id: r.id, name: r.name, description: r.description, category: r.category ?? '', rule: normalizeRule(r.rule) }),
      }));
    }
    if (tab === 'targets') {
      return sharedTargets.map<Row>((t: SharedTargetDto) => ({
        id: t.id, name: t.name, description: t.description, usedBy: t.usedByPolicies, modified: t.lastModifiedAt,
        detail: [t.category, `${t.target?.anyOf?.length ?? 0} condition group(s)`].filter(Boolean).join(' · '),
        open: () => ({ tab: 'targets', id: t.id, name: t.name, description: t.description, category: t.category ?? '', target: normalizeTarget(t.target) }),
      }));
    }
    return components.filter(c => c.kind === tab).map<Row>(c => ({
      id: c.id, name: c.name, description: c.description, usedBy: c.usedByPolicies, modified: c.lastModifiedAt,
      detail: componentSummary(c, catalog),
      open: () => ({
        tab: c.kind, id: c.id, name: c.name, description: c.description,
        component: {
          kind: c.kind, name: c.name, description: c.description,
          attribute: c.attribute, value: c.value, match: c.match, conditionGroup: c.conditionGroup,
        },
      }),
    }));
  }, [tab, sharedRules, sharedTargets, components, catalog]);

  const remove = async (id: string, name: string) => {
    if (!window.confirm(`Delete "${name}" from the Shared Library?`)) return;
    try {
      if (tab === 'rules') await sharedRulesApi.delete(id);
      else if (tab === 'targets') await sharedTargetsApi.delete(id);
      else await sharedComponentsApi.delete(id);
      await reload();
      setNotice(`Deleted "${name}".`);
    } catch (e) {
      setError(describeError(e));
    }
  };

  const countOf = (key: TabKey) =>
    key === 'rules' ? sharedRules.length : key === 'targets' ? sharedTargets.length : components.filter(c => c.kind === key).length;

  return (
    <Box>
      <Box sx={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', mb: 3, gap: 2 }}>
        <Box>
          <Typography variant="h4" gutterBottom sx={{ fontWeight: 600 }}>Shared Library</Typography>
          <Typography variant="body2" color="text.secondary">
            Reusable XACML parts. Policies refer to them, so a change here applies everywhere they are used.
            An item in use cannot be deleted.
          </Typography>
        </Box>
        <Button variant="contained" startIcon={<Add />} onClick={() => setDraft(newDraft(tab))}>
          New {tab === 'rules' ? 'rule' : tab === 'targets' ? 'target' : KIND_LABELS[tab].one.toLowerCase()}
        </Button>
      </Box>

      {error && <Alert severity="error" sx={{ mb: 2 }} onClose={() => setError('')}>{error}</Alert>}
      {notice && <Alert severity="success" sx={{ mb: 2 }} onClose={() => setNotice('')}>{notice}</Alert>}

      <Paper sx={{ mb: 2 }}>
        <Tabs value={tab} onChange={(_, v) => setTab(v)} variant="scrollable" scrollButtons="auto">
          {TABS.map(t => (
            <Tab key={t.key} value={t.key} label={
              <Stack direction="row" spacing={1} alignItems="center">
                <span>{t.label}</span><Chip size="small" label={countOf(t.key)} />
              </Stack>
            } />
          ))}
        </Tabs>
      </Paper>
      <Typography variant="body2" color="text.secondary" sx={{ mb: 2 }}>{current.help}</Typography>

      <TableContainer component={Paper}>
        <Table>
          <TableHead>
            <TableRow>
              <TableCell>Name</TableCell>
              <TableCell>{tab === 'rules' ? 'Effect · category' : tab === 'targets' ? 'Category' : 'Content'}</TableCell>
              <TableCell>Used by</TableCell>
              <TableCell>Last Modified</TableCell>
              <TableCell align="right">Actions</TableCell>
            </TableRow>
          </TableHead>
          <TableBody>
            {rows.map(row => (
              <TableRow key={row.id} hover>
                <TableCell>
                  <Typography variant="body2" sx={{ fontWeight: 600 }}>{row.name}</Typography>
                  {row.description && <Typography variant="caption" color="text.secondary">{row.description}</Typography>}
                </TableCell>
                <TableCell><Typography variant="body2" sx={{ wordBreak: 'break-word' }}>{row.detail}</Typography></TableCell>
                <TableCell>
                  {row.usedBy.length === 0 ? (
                    <Typography variant="caption" color="text.secondary">Not used</Typography>
                  ) : (
                    <Tooltip title={row.usedBy.map(policyName).join(', ')}>
                      <Chip size="small" color="info" variant="outlined"
                        label={`${row.usedBy.length} ${row.usedBy.length === 1 ? 'policy' : 'policies'}`} />
                    </Tooltip>
                  )}
                </TableCell>
                <TableCell>{row.modified ? format(new Date(row.modified), 'PP') : ''}</TableCell>
                <TableCell align="right" sx={{ whiteSpace: 'nowrap' }}>
                  <Tooltip title="Edit">
                    <IconButton size="small" onClick={() => setDraft(row.open())} aria-label="edit"><Edit fontSize="small" /></IconButton>
                  </Tooltip>
                  <Tooltip title={row.usedBy.length ? 'In use: remove it from the policies first' : 'Delete'}>
                    <span>
                      <IconButton size="small" onClick={() => remove(row.id, row.name)} aria-label="delete"
                        disabled={row.usedBy.length > 0}>
                        <Delete fontSize="small" />
                      </IconButton>
                    </span>
                  </Tooltip>
                </TableCell>
              </TableRow>
            ))}
            {rows.length === 0 && (
              <TableRow>
                <TableCell colSpan={5} align="center" sx={{ py: 4 }}>
                  <Typography variant="body2" color="text.secondary">Nothing here yet.</Typography>
                </TableCell>
              </TableRow>
            )}
          </TableBody>
        </Table>
      </TableContainer>

      {draft && (
        <ItemDialog
          draft={draft}
          onChange={setDraft}
          onClose={() => setDraft(null)}
          onSaved={async message => { setDraft(null); setNotice(message); await reload(); }}
        />
      )}
    </Box>
  );
}

function ItemDialog({ draft, onChange, onClose, onSaved }: {
  draft: Draft;
  onChange: (d: Draft) => void;
  onClose: () => void;
  onSaved: (message: string) => Promise<void>;
}) {
  const [view, setView] = useState<'form' | 'xml'>('form');
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState('');
  const [issues, setIssues] = useState<XacmlIssue[]>([]);

  const noun = draft.tab === 'rules' ? 'rule' : draft.tab === 'targets' ? 'target' : KIND_LABELS[draft.tab].one.toLowerCase();
  const set = (patch: Partial<Draft>) => onChange({ ...draft, ...patch } as Draft);

  const preview: XmlPreviewRequest =
    draft.tab === 'rules' ? { rule: draft.rule }
      : draft.tab === 'targets' ? { target: draft.target }
        : { component: { ...draft.component, name: draft.name, description: draft.description } };

  const save = async () => {
    if (!draft.name.trim()) { setError('A name is required.'); return; }
    setSaving(true);
    setError(''); setIssues([]);
    try {
      const { name, description } = draft;
      if (draft.tab === 'rules') {
        const payload = { name, description, category: draft.category, rule: draft.rule };
        if (draft.id) await sharedRulesApi.update(draft.id, payload); else await sharedRulesApi.create(payload);
      } else if (draft.tab === 'targets') {
        const payload = { name, description, category: draft.category, target: draft.target };
        if (draft.id) await sharedTargetsApi.update(draft.id, payload); else await sharedTargetsApi.create(payload);
      } else {
        const payload = { ...draft.component, name, description };
        if (draft.id) await sharedComponentsApi.update(draft.id, payload); else await sharedComponentsApi.create(payload);
      }
      await onSaved(`${draft.id ? 'Saved' : 'Added'} "${name}".`);
    } catch (e) {
      setIssues(issuesOf(e));
      setError(describeError(e));
      setSaving(false);
    }
  };

  return (
    <Dialog open onClose={saving ? undefined : onClose} maxWidth="lg" fullWidth>
      <DialogTitle>{draft.id ? `Edit shared ${noun}` : `New shared ${noun}`}</DialogTitle>
      <DialogContent dividers>
        <Stack spacing={2}>
          {error && <Alert severity="error">{error}</Alert>}
          <IssuesList issues={issues} />
          <Stack direction="row" spacing={2} flexWrap="wrap" useFlexGap>
            <TextField label="Name" required value={draft.name} onChange={e => set({ name: e.target.value })}
              sx={{ flex: 2, minWidth: 240 }} slotProps={{ htmlInput: { maxLength: 200 } }} />
            {(draft.tab === 'rules' || draft.tab === 'targets') && (
              <TextField label="Category" value={draft.category} onChange={e => set({ category: e.target.value })}
                sx={{ flex: 1, minWidth: 180 }} />
            )}
          </Stack>
          <TextField label="Description" multiline minRows={2} value={draft.description}
            onChange={e => set({ description: e.target.value })} />

          <Tabs value={view} onChange={(_, v) => setView(v)}>
            <Tab value="form" label="Form" />
            <Tab value="xml" label="XML" />
          </Tabs>
          {view === 'xml' ? <XmlPreview request={preview} height={420} /> : <ItemForm draft={draft} onChange={onChange} />}
        </Stack>
      </DialogContent>
      <DialogActions>
        <Button onClick={onClose} disabled={saving}>Cancel</Button>
        <Button variant="contained" onClick={save} disabled={saving}>{saving ? 'Saving...' : 'Save'}</Button>
      </DialogActions>
    </Dialog>
  );
}

/** The XACML editor for the item's kind, offering only the shared items it may use. */
function ItemForm({ draft, onChange }: { draft: Draft; onChange: (d: Draft) => void }) {
  if (draft.tab === 'rules') {
    return (
      <XacmlScopeProvider allowSharedRules={false} kinds={ALL_KINDS}>
        {!draft.id && (
          <Typography variant="caption" color="text.secondary">The rule id becomes the library item's id when it is saved.</Typography>
        )}
        <RuleEditor rule={draft.rule} fixedId onChange={rule => onChange({ ...draft, rule })} />
      </XacmlScopeProvider>
    );
  }
  if (draft.tab === 'targets') {
    return (
      <XacmlScopeProvider allowSharedTargets={false} kinds={ALL_KINDS}>
        <TargetEditor target={draft.target} onChange={target => onChange({ ...draft, target })} />
      </XacmlScopeProvider>
    );
  }
  const c = draft.component;
  const setComponent = (patch: Partial<SharedComponentPayload>) => onChange({ ...draft, component: { ...c, ...patch } });
  return (
    <XacmlScopeProvider allowSharedTargets={false} kinds={allowedKinds(draft.tab)}>
      {draft.tab === 'Attribute' && (
        <DesignatorEditor designator={c.attribute ?? newDesignator()} onChange={attribute => setComponent({ attribute })} />
      )}
      {draft.tab === 'Value' && (
        <ValueEditor value={c.value ?? newValue()} onChange={value => setComponent({ value })} />
      )}
      {draft.tab === 'Match' && (
        <MatchEditor match={c.match ?? newMatch()} onChange={(match: XacmlMatch) => setComponent({ match })} />
      )}
      {draft.tab === 'ConditionGroup' && (
        <ConditionGroupEditor title="Condition group (any of these alternatives)" anyOf={c.conditionGroup ?? newAnyOf()}
          onChange={(conditionGroup: XacmlAnyOf) => setComponent({ conditionGroup })} />
      )}
    </XacmlScopeProvider>
  );
}
