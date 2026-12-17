// Forms for XACML rules, policies and policy sets.

import React, { useState } from 'react';
import {
  Accordion, AccordionDetails, AccordionSummary, Alert, Autocomplete, Box, Button, Chip, Dialog, DialogActions,
  DialogContent, DialogTitle, IconButton, MenuItem, Stack, TextField, Tooltip, Typography,
} from '@mui/material';
import { ArrowDownward, ArrowUpward, Bookmark, BookmarkAdd, ExpandMore, Lock } from '@mui/icons-material';
import type {
  XacmlChildKind, XacmlEffect, XacmlPolicy, XacmlPolicySet, XacmlPolicySetChild, XacmlRule, XacmlTarget,
} from '../../api/types';
import { sharedRulesApi } from '../../api/sharedLibrary';
import { ApiError } from '../../api/client';
import { ExpressionEditor, NotesEditor } from './ExpressionEditor';
import { AddButton, RemoveButton, TargetEditor } from './TargetEditor';
import { XacmlScopeProvider, useXacmlData, useXacmlScope } from './XacmlContext';
import {
  move, newChild, newExpression, newRule, newVariable, newRuleId, normalizePolicy, normalizePolicySet, normalizeRule,
  removeAt, replaceAt,
} from './model';

const VERSION = /^(\d+\.)*\d+$/;

/** A titled, collapsible part of a form. */
export function Section({ title, children, defaultExpanded = false, extra }: {
  title: string; children: React.ReactNode; defaultExpanded?: boolean; extra?: React.ReactNode;
}) {
  return (
    <Accordion defaultExpanded={defaultExpanded} disableGutters variant="outlined" slotProps={{ transition: { unmountOnExit: true } }}>
      <AccordionSummary expandIcon={<ExpandMore />}>
        <Stack direction="row" spacing={1} alignItems="center">
          <Typography variant="subtitle1" sx={{ fontWeight: 600 }}>{title}</Typography>
          {extra}
        </Stack>
      </AccordionSummary>
      <AccordionDetails>{children}</AccordionDetails>
    </Accordion>
  );
}

function EffectChip({ effect }: { effect: XacmlEffect }) {
  return <Chip size="small" label={effect} color={effect === 'Permit' ? 'success' : 'error'} />;
}

function AlgorithmSelect({ value, onChange, forPolicies }: { value: string; onChange: (v: string) => void; forPolicies: boolean }) {
  const { catalog } = useXacmlData();
  const { readOnly } = useXacmlScope();
  const options = (forPolicies ? catalog?.policyCombiningAlgorithms : catalog?.ruleCombiningAlgorithms) ?? [];
  const known = options.find(a => a.id === value);
  return (
    <TextField select size="small" label={forPolicies ? 'Policy-combining algorithm' : 'Rule-combining algorithm'}
      value={value} disabled={readOnly} sx={{ flex: 1, minWidth: 260 }}
      helperText={known?.help ?? 'Choose how the results combine.'}
      onChange={e => onChange(e.target.value)}>
      {!known && value && <MenuItem value={value}>{value}</MenuItem>}
      {options.map(a => <MenuItem key={a.id} value={a.id}>{a.label}</MenuItem>)}
    </TextField>
  );
}

function IdentityFields({ idLabel, id, version, description, onChange }: {
  idLabel: string; id: string; version: string; description?: string;
  onChange: (patch: { id?: string; version?: string; description?: string }) => void;
}) {
  const { readOnly } = useXacmlScope();
  return (
    <>
      <Stack direction="row" spacing={1} flexWrap="wrap" useFlexGap>
        <TextField size="small" label={idLabel} required disabled={readOnly} value={id} sx={{ flex: 1, minWidth: 320 }}
          helperText="Policy sets refer to it by this id and the version."
          onChange={e => onChange({ id: e.target.value })} />
        <TextField size="small" label="Version" required disabled={readOnly} value={version} sx={{ width: 140 }}
          error={!VERSION.test(version)} helperText={VERSION.test(version) ? ' ' : 'Digits separated by dots, e.g. 1.0'}
          onChange={e => onChange({ version: e.target.value })} />
      </Stack>
      <TextField size="small" label="XACML description" multiline minRows={2} disabled={readOnly} value={description ?? ''}
        onChange={e => onChange({ description: e.target.value || undefined })} />
    </>
  );
}

// ── Rule ──────────────────────────────────────────────────────────────────────────────────────

export function RuleEditor({ rule, onChange, fixedId = false }: {
  rule: XacmlRule; onChange: (r: XacmlRule) => void; fixedId?: boolean;
}) {
  const { readOnly } = useXacmlScope();
  const r = normalizeRule(rule);
  const set = (patch: Partial<XacmlRule>) => onChange({ ...r, ...patch });
  return (
    <Stack spacing={2}>
      <Stack direction="row" spacing={1} flexWrap="wrap" useFlexGap>
        <TextField size="small" label="Rule id" required disabled={readOnly || fixedId} value={r.ruleId} sx={{ flex: 1, minWidth: 220 }}
          onChange={e => set({ ruleId: e.target.value })} />
        <TextField select size="small" label="Effect" value={r.effect} disabled={readOnly} sx={{ width: 140 }}
          onChange={e => set({ effect: e.target.value as XacmlEffect })}>
          <MenuItem value="Permit">Permit</MenuItem>
          <MenuItem value="Deny">Deny</MenuItem>
        </TextField>
      </Stack>
      <TextField size="small" label="Description" multiline minRows={2} disabled={readOnly} value={r.description ?? ''}
        onChange={e => set({ description: e.target.value || undefined })} />
      <Section title="Rule target" defaultExpanded>
        <TargetEditor target={r.target} onChange={(target: XacmlTarget) => set({ target })} />
      </Section>
      <Section title="Condition" extra={r.condition ? <Chip size="small" label="Set" variant="outlined" /> : undefined}>
        {r.condition ? (
          <ExpressionEditor label="Condition" expression={r.condition}
            onChange={condition => set({ condition })} onRemove={() => set({ condition: undefined })} />
        ) : (
          <Stack spacing={1}>
            <Typography variant="body2" color="text.secondary">
              No condition. A condition is a boolean expression checked after the target matches.
            </Typography>
            <Box><AddButton onClick={() => set({ condition: newExpression('Apply') })}>Add condition</AddButton></Box>
          </Stack>
        )}
      </Section>
      <Section title="Obligations" extra={r.obligations.length ? <Chip size="small" label={r.obligations.length} /> : undefined}>
        <NotesEditor noun="Obligation" notes={r.obligations} onChange={obligations => set({ obligations })} />
      </Section>
      <Section title="Advice" extra={r.advice.length ? <Chip size="small" label={r.advice.length} /> : undefined}>
        <NotesEditor noun="Advice" notes={r.advice} onChange={advice => set({ advice })} />
      </Section>
    </Stack>
  );
}

/** Saves an inline rule to the Shared Library and gives back the reference that replaces it. */
function ShareRuleDialog({ rule, onClose, onShared }: {
  rule: XacmlRule | null; onClose: () => void; onShared: (sharedRuleId: string) => void;
}) {
  const { reload } = useXacmlData();
  const [name, setName] = useState('');
  const [category, setCategory] = useState('');
  const [error, setError] = useState('');
  const [saving, setSaving] = useState(false);

  const save = async () => {
    if (!rule) return;
    setSaving(true);
    try {
      const shared = await sharedRulesApi.create({ name, description: rule.description ?? '', category, rule });
      await reload();
      onShared(shared.id);
      setName(''); setCategory(''); setError('');
    } catch (e) {
      setError(describeError(e));
    } finally { setSaving(false); }
  };

  return (
    <Dialog open={!!rule} onClose={onClose} fullWidth maxWidth="sm">
      <DialogTitle>Save as shared rule</DialogTitle>
      <DialogContent>
        <Stack spacing={2} sx={{ mt: 1 }}>
          <Typography variant="body2" color="text.secondary">
            The rule moves to the Shared Library and this policy refers to it. Other policies can then use it too.
          </Typography>
          {error && <Alert severity="error">{error}</Alert>}
          <TextField label="Rule name" required value={name} onChange={e => setName(e.target.value)} />
          <TextField label="Category" value={category} onChange={e => setCategory(e.target.value)} />
        </Stack>
      </DialogContent>
      <DialogActions>
        <Button onClick={onClose}>Cancel</Button>
        <Button variant="contained" disabled={!name.trim() || saving} onClick={save}>Save to Shared Library</Button>
      </DialogActions>
    </Dialog>
  );
}

// ── Policy ────────────────────────────────────────────────────────────────────────────────────

export function PolicyForm({ policy, onChange }: { policy: XacmlPolicy; onChange: (p: XacmlPolicy) => void }) {
  const { sharedRules } = useXacmlData();
  const { readOnly, allowSharedRules } = useXacmlScope();
  const [sharing, setSharing] = useState<number | null>(null);
  const [pick, setPick] = useState('');
  const p = normalizePolicy(policy);
  const set = (patch: Partial<XacmlPolicy>) => onChange({ ...p, ...patch });
  const variableIds = p.variables.map(v => v.variableId).filter(Boolean);

  return (
    <Stack spacing={2}>
      <IdentityFields idLabel="PolicyId" id={p.policyId} version={p.version} description={p.description}
        onChange={c => set({
          ...(c.id !== undefined ? { policyId: c.id } : {}),
          ...(c.version !== undefined ? { version: c.version } : {}),
          ...('description' in c ? { description: c.description } : {}),
        })} />
      <AlgorithmSelect value={p.ruleCombiningAlgId} forPolicies={false} onChange={ruleCombiningAlgId => set({ ruleCombiningAlgId })} />

      <Section title="Policy target">
        <TargetEditor target={p.target} onChange={target => set({ target })} />
      </Section>

      <Section title="Variables" extra={p.variables.length ? <Chip size="small" label={p.variables.length} /> : undefined}>
        <Stack spacing={1.5}>
          {p.variables.length === 0 && (
            <Typography variant="body2" color="text.secondary">No variables. A variable names an expression that conditions can reuse.</Typography>
          )}
          {p.variables.map((v, i) => (
            <Stack key={i} spacing={1}>
              <Stack direction="row" spacing={1} alignItems="center">
                <TextField size="small" label="VariableId" required disabled={readOnly} value={v.variableId} sx={{ flex: 1 }}
                  onChange={e => set({ variables: replaceAt(p.variables, i, { ...v, variableId: e.target.value }) })} />
                <RemoveButton onClick={() => set({ variables: removeAt(p.variables, i) })} />
              </Stack>
              <XacmlScopeProvider variableIds={variableIds}>
                <ExpressionEditor expression={v.expression}
                  onChange={expression => set({ variables: replaceAt(p.variables, i, { ...v, expression }) })} />
              </XacmlScopeProvider>
            </Stack>
          ))}
          <Box><AddButton onClick={() => set({ variables: [...p.variables, newVariable()] })}>Add variable</AddButton></Box>
        </Stack>
      </Section>

      <Box>
        <Stack direction="row" alignItems="center" spacing={1} flexWrap="wrap" useFlexGap sx={{ mb: 1 }}>
          <Typography variant="h6" sx={{ flex: 1 }}>Rules</Typography>
          {!readOnly && allowSharedRules && sharedRules.length > 0 && (
            <>
              <TextField select size="small" label="Shared rule" value={pick} sx={{ minWidth: 240 }}
                onChange={e => setPick(e.target.value)}>
                {sharedRules.map(r => (
                  <MenuItem key={r.id} value={r.id}>{r.name} ({r.rule.effect === 'Permit' ? 'allows' : 'refuses'})</MenuItem>
                ))}
              </TextField>
              <Button size="small" variant="outlined" startIcon={<Bookmark />} disabled={!pick}
                onClick={() => {
                  const shared = sharedRules.find(r => r.id === pick);
                  if (!shared) return;
                  set({ rules: [...p.rules, { ruleId: newRuleId(), effect: shared.rule.effect, sharedRuleId: shared.id, obligations: [], advice: [] }] });
                  setPick('');
                }}>
                Add shared rule
              </Button>
            </>
          )}
          <AddButton onClick={() => set({ rules: [...p.rules, newRule()] })}>Add rule</AddButton>
        </Stack>
        <Typography variant="caption" color="text.secondary" component="p" sx={{ mb: 1 }}>
          Rules are combined with the algorithm above, in this order. Shared rules are maintained in the Shared Library.
        </Typography>
        <Stack spacing={1}>
          {p.rules.map((rule, i) => {
            const shared = rule.sharedRuleId ? sharedRules.find(r => r.id === rule.sharedRuleId) : undefined;
            const effect = shared?.rule.effect ?? rule.effect;
            const title = rule.sharedRuleId ? (shared?.name ?? 'Missing shared rule') : `Rule ${i + 1}: ${rule.ruleId}`;
            return (
              <Accordion key={i} variant="outlined" disableGutters slotProps={{ transition: { unmountOnExit: true } }}>
                <AccordionSummary expandIcon={<ExpandMore />}>
                  <Stack direction="row" spacing={1} alignItems="center" sx={{ flex: 1 }}>
                    <Typography sx={{ fontWeight: 600 }}>{title}</Typography>
                    <EffectChip effect={effect} />
                    {rule.sharedRuleId && <Chip size="small" icon={<Lock />} label="Shared" color="secondary" variant="outlined" />}
                    {(shared?.rule.condition ?? rule.condition) && <Chip size="small" label="Condition" variant="outlined" />}
                  </Stack>
                </AccordionSummary>
                <AccordionDetails>
                  {!readOnly && (
                    <Stack direction="row" spacing={1} sx={{ mb: 2 }}>
                      <Tooltip title="Move up"><span><IconButton size="small" disabled={i === 0}
                        onClick={() => set({ rules: move(p.rules, i, -1) })}><ArrowUpward fontSize="small" /></IconButton></span></Tooltip>
                      <Tooltip title="Move down"><span><IconButton size="small" disabled={i === p.rules.length - 1}
                        onClick={() => set({ rules: move(p.rules, i, 1) })}><ArrowDownward fontSize="small" /></IconButton></span></Tooltip>
                      {!rule.sharedRuleId && allowSharedRules && (
                        <Button size="small" startIcon={<BookmarkAdd />} onClick={() => setSharing(i)}>Save as shared rule</Button>
                      )}
                      <Box sx={{ flex: 1 }} />
                      <RemoveButton onClick={() => set({ rules: removeAt(p.rules, i) })} label="Remove rule" />
                    </Stack>
                  )}
                  {rule.sharedRuleId ? (
                    shared ? (
                      <>
                        <Alert severity="info" sx={{ mb: 2 }}>
                          A shared rule is read-only here. Change it in the Shared Library; the change applies to every policy using it.
                        </Alert>
                        <XacmlScopeProvider readOnly>
                          <RuleEditor rule={shared.rule} onChange={() => {}} fixedId />
                        </XacmlScopeProvider>
                      </>
                    ) : (
                      <Alert severity="error">This rule refers to a shared rule that no longer exists. Remove it or replace it.</Alert>
                    )
                  ) : (
                    <XacmlScopeProvider variableIds={variableIds}>
                      <RuleEditor rule={rule} onChange={next => set({ rules: replaceAt(p.rules, i, next) })} />
                    </XacmlScopeProvider>
                  )}
                </AccordionDetails>
              </Accordion>
            );
          })}
          {p.rules.length === 0 && <Typography variant="body2" color="text.secondary">No rules: the policy is never applicable.</Typography>}
        </Stack>
      </Box>

      <Section title="Obligations" extra={p.obligations.length ? <Chip size="small" label={p.obligations.length} /> : undefined}>
        <NotesEditor noun="Obligation" notes={p.obligations} onChange={obligations => set({ obligations })} />
      </Section>
      <Section title="Advice" extra={p.advice.length ? <Chip size="small" label={p.advice.length} /> : undefined}>
        <NotesEditor noun="Advice" notes={p.advice} onChange={advice => set({ advice })} />
      </Section>

      <ShareRuleDialog
        rule={sharing === null ? null : p.rules[sharing] ?? null}
        onClose={() => setSharing(null)}
        onShared={sharedRuleId => {
          if (sharing === null) return;
          const rule = p.rules[sharing];
          set({ rules: replaceAt(p.rules, sharing, { ruleId: rule.ruleId, effect: rule.effect, sharedRuleId, obligations: [], advice: [] }) });
          setSharing(null);
        }}
      />
    </Stack>
  );
}

// ── Policy set ────────────────────────────────────────────────────────────────────────────────

const CHILD_KINDS: { kind: XacmlChildKind; label: string }[] = [
  { kind: 'PolicyIdReference', label: 'Reference to a policy' },
  { kind: 'PolicySetIdReference', label: 'Reference to a policy set' },
  { kind: 'Policy', label: 'Policy defined here' },
  { kind: 'PolicySet', label: 'Policy set defined here' },
];

function ReferenceEditor({ child, onChange }: { child: XacmlPolicySetChild; onChange: (c: XacmlPolicySetChild) => void }) {
  const { documents } = useXacmlData();
  const { readOnly } = useXacmlScope();
  const isSet = child.kind === 'PolicySetIdReference';
  const ref = child.reference ?? { id: '' };
  const candidates = documents.filter(d => d.document.kind === (isSet ? 'PolicySet' : 'Policy'));
  const idOf = (d: (typeof candidates)[number]) => (isSet ? d.document.policySet?.policySetId : d.document.policy?.policyId) ?? '';
  const ids = Array.from(new Set(candidates.map(idOf).filter(Boolean)));
  const names = candidates.filter(d => idOf(d) === ref.id).map(d => `${d.name} (v${isSet ? d.document.policySet?.version : d.document.policy?.version})`);
  const set = (patch: Partial<typeof ref>) => onChange({ ...child, reference: { ...ref, ...patch } });

  return (
    <Stack spacing={1}>
      <Autocomplete
        freeSolo size="small" disabled={readOnly} options={ids}
        getOptionLabel={id => {
          const d = candidates.find(x => idOf(x) === id);
          return d ? `${id} — ${d.name}` : id;
        }}
        value={ref.id}
        onChange={(_, v) => set({ id: (v ?? '').split(' — ')[0] })}
        onInputChange={(_, v, reason) => { if (reason === 'input') set({ id: v }); }}
        renderInput={params => <TextField {...params} required label={isSet ? 'PolicySetId' : 'PolicyId'}
          helperText={ref.id ? (names.length ? `Stored: ${names.join(', ')}` : 'No stored document has this id yet.') : ' '} />}
      />
      <Stack direction="row" spacing={1} flexWrap="wrap" useFlexGap>
        {(['version', 'earliestVersion', 'latestVersion'] as const).map(key => (
          <TextField key={key} size="small" disabled={readOnly} sx={{ width: 180 }}
            label={key === 'version' ? 'Version' : key === 'earliestVersion' ? 'Earliest version' : 'Latest version'}
            helperText={key === 'version' ? 'e.g. 1.*, empty for any' : ' '}
            value={ref[key] ?? ''} onChange={e => set({ [key]: e.target.value || undefined })} />
        ))}
      </Stack>
    </Stack>
  );
}

export function PolicySetForm({ policySet, onChange }: { policySet: XacmlPolicySet; onChange: (s: XacmlPolicySet) => void }) {
  const { readOnly } = useXacmlScope();
  const s = normalizePolicySet(policySet);
  const set = (patch: Partial<XacmlPolicySet>) => onChange({ ...s, ...patch });

  return (
    <Stack spacing={2}>
      <IdentityFields idLabel="PolicySetId" id={s.policySetId} version={s.version} description={s.description}
        onChange={c => set({
          ...(c.id !== undefined ? { policySetId: c.id } : {}),
          ...(c.version !== undefined ? { version: c.version } : {}),
          ...('description' in c ? { description: c.description } : {}),
        })} />
      <AlgorithmSelect value={s.policyCombiningAlgId} forPolicies onChange={policyCombiningAlgId => set({ policyCombiningAlgId })} />

      <Section title="Policy set target">
        <TargetEditor target={s.target} onChange={target => set({ target })} />
      </Section>

      <Box>
        <Stack direction="row" alignItems="center" spacing={1} sx={{ mb: 1 }}>
          <Typography variant="h6" sx={{ flex: 1 }}>Policies and policy sets</Typography>
          <AddButton onClick={() => set({ children: [...s.children, newChild('PolicyIdReference')] })}>Add member</AddButton>
        </Stack>
        <Stack spacing={1}>
          {s.children.length === 0 && <Typography variant="body2" color="text.secondary">No members: the policy set is never applicable.</Typography>}
          {s.children.map((child, i) => {
            const label = CHILD_KINDS.find(k => k.kind === child.kind)?.label ?? child.kind;
            const title = child.reference?.id || child.policy?.policyId || child.policySet?.policySetId || '';
            return (
              <Accordion key={i} variant="outlined" disableGutters defaultExpanded={!title} slotProps={{ transition: { unmountOnExit: true } }}>
                <AccordionSummary expandIcon={<ExpandMore />}>
                  <Stack direction="row" spacing={1} alignItems="center">
                    <Chip size="small" label={label} variant="outlined" />
                    <Typography sx={{ fontWeight: 600, wordBreak: 'break-all' }}>{title || '(no id yet)'}</Typography>
                  </Stack>
                </AccordionSummary>
                <AccordionDetails>
                  <Stack spacing={2}>
                    {!readOnly && (
                      <Stack direction="row" spacing={1} alignItems="center">
                        <TextField select size="small" label="Member" value={child.kind} sx={{ minWidth: 240 }}
                          onChange={e => set({ children: replaceAt(s.children, i, newChild(e.target.value as XacmlChildKind)) })}>
                          {CHILD_KINDS.map(k => <MenuItem key={k.kind} value={k.kind}>{k.label}</MenuItem>)}
                        </TextField>
                        <IconButton size="small" disabled={i === 0} onClick={() => set({ children: move(s.children, i, -1) })}><ArrowUpward fontSize="small" /></IconButton>
                        <IconButton size="small" disabled={i === s.children.length - 1} onClick={() => set({ children: move(s.children, i, 1) })}><ArrowDownward fontSize="small" /></IconButton>
                        <Box sx={{ flex: 1 }} />
                        <RemoveButton onClick={() => set({ children: removeAt(s.children, i) })} />
                      </Stack>
                    )}
                    {(child.kind === 'PolicyIdReference' || child.kind === 'PolicySetIdReference') && (
                      <ReferenceEditor child={child} onChange={next => set({ children: replaceAt(s.children, i, next) })} />
                    )}
                    {child.kind === 'Policy' && child.policy && (
                      <PolicyForm policy={child.policy} onChange={policy => set({ children: replaceAt(s.children, i, { ...child, policy }) })} />
                    )}
                    {child.kind === 'PolicySet' && child.policySet && (
                      <PolicySetForm policySet={child.policySet}
                        onChange={policySet => set({ children: replaceAt(s.children, i, { ...child, policySet }) })} />
                    )}
                  </Stack>
                </AccordionDetails>
              </Accordion>
            );
          })}
        </Stack>
      </Box>

      <Section title="Obligations" extra={s.obligations.length ? <Chip size="small" label={s.obligations.length} /> : undefined}>
        <NotesEditor noun="Obligation" notes={s.obligations} onChange={obligations => set({ obligations })} />
      </Section>
      <Section title="Advice" extra={s.advice.length ? <Chip size="small" label={s.advice.length} /> : undefined}>
        <NotesEditor noun="Advice" notes={s.advice} onChange={advice => set({ advice })} />
      </Section>
    </Stack>
  );
}

// ── Errors ────────────────────────────────────────────────────────────────────────────────────

/** A readable message for an API failure, with field errors and XML errors where the server sent them. */
export function describeError(e: unknown): string {
  if (e instanceof ApiError) {
    const details = (e.details ?? {}) as { errors?: Record<string, string[]> };
    const fieldErrors = details.errors ? Object.values(details.errors).flat() : [];
    return fieldErrors.length ? `${e.message} ${fieldErrors.join(' ')}` : e.message;
  }
  return e instanceof Error ? e.message : 'Something went wrong.';
}
